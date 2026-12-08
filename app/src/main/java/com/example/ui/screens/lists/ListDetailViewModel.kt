package com.example.ui.screens.lists

import android.util.Log
import androidx.annotation.StringRes
import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.R
import com.example.core.ui.UiState
import com.example.data.firebase.unwrapFirestoreError
import com.example.data.model.AppMode
import com.example.data.model.CollaboratorApproval
import com.example.data.model.Couple
import com.example.data.model.ItemPriority
import com.example.data.model.ListInvite
import com.example.data.model.ListItem
import com.example.data.model.NotificationType
import com.example.data.model.ShareLinkMetadata
import com.example.data.model.SharedList
import com.example.data.model.UserProfile
import com.example.data.repository.ApprovalsRepository
import com.example.data.repository.ListsRepository
import com.example.data.repository.NotificationsRepository
import com.google.firebase.Timestamp
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

@Immutable
data class ListDetailData(
    val list: SharedList?,
    val activeItems: List<ListItem>,
    val completedItems: List<ListItem>,
    val accessDenied: Boolean = false,
    val shareLinkMetadata: ShareLinkMetadata? = null,
    val existingAccessRequest: CollaboratorApproval? = null,
    val soloInvites: List<ListInvite> = emptyList(),
)

@Immutable
data class DetailSnackbarEvent(
    val id: Long = System.nanoTime(),
    @StringRes val messageRes: Int,
    val deletedItemToUndo: ListItem? = null,
    val parentItemToMarkDone: ListItem? = null,
    val formatArg: Int? = null,
)

@Immutable
data class ListDetailActionState(
    val isDoneSectionExpanded: Boolean = false,
    val activeFilter: TonalNotesFilter = TonalNotesFilter.ALL,
    val activeSort: TonalNotesSort = TonalNotesSort.MANUAL,
    val canUndoToolbarEdit: Boolean = false,
    val editingItem: ListItem? = null,
    val isListSettingsOpen: Boolean = false,
    val isSaving: Boolean = false,
    val isRequestingAccess: Boolean = false,
    val isJoiningList: Boolean = false,
    val listDeletedOrClosed: Boolean = false,
    val snackbarEvent: DetailSnackbarEvent? = null,
)

/**
 * Per-list ViewModel for ListDetailScreen.
 * Observes both /lists/{listId} and /lists/{listId}/items in real time, supports quick-add,
 * item editing, swipe-to-done, swipe-to-delete with Undo, drag-to-reorder persistence,
 * and Phase 8 zero-trust deep-link no-access & request-access flows.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class ListDetailViewModel(
    private val listId: String,
    private val currentUserId: String,
    private val listsRepository: ListsRepository,
    private val notificationsRepository: NotificationsRepository? = null,
    private val approvalsRepository: ApprovalsRepository? = null,
    private val currentUserEmail: String? = null,
    private val actorNameProvider: () -> String = { "" },
) : ViewModel() {

    private val _actionState = MutableStateFlow(ListDetailActionState())
    val actionState: StateFlow<ListDetailActionState> = _actionState.asStateFlow()

    private val undoStack = ArrayDeque<TonalUndoSnapshot>()
    private val retryTrigger = MutableStateFlow(0)

    private val myAccessRequestFlow = approvalsRepository
        ?.observeMyAccessRequestForList(listId, currentUserId, currentUserEmail)
        ?: flowOf(null)

    private val soloInvitesFlow = listsRepository.observeListInvites(listId, currentUserId)

    val detailState: StateFlow<UiState<ListDetailData>> = retryTrigger.flatMapLatest {
        combine(
            listsRepository.observeList(listId, currentUserId),
            listsRepository.observeListItems(listId, currentUserId),
        ) { list, items ->
            if (list == null) {
                val shareMeta = listsRepository.getShareLinkMetadata(listId)
                UiState.Success(
                    ListDetailData(
                        list = null,
                        activeItems = emptyList(),
                        completedItems = emptyList(),
                        accessDenied = true,
                        shareLinkMetadata = shareMeta,
                    ),
                ) as UiState<ListDetailData>
            } else {
                val (done, active) = items.partition { it.isDone }
                UiState.Success(
                    ListDetailData(
                        list = list,
                        activeItems = active,
                        completedItems = done.sortedByDescending { it.doneAt?.seconds ?: it.updatedAt?.seconds ?: 0L },
                        accessDenied = false,
                    ),
                ) as UiState<ListDetailData>
            }
        }
            .catch { error ->
                val firestoreError = error.unwrapFirestoreError()
                if (firestoreError == null && error is CancellationException) throw error
                if (firestoreError?.code == FirebaseFirestoreException.Code.PERMISSION_DENIED) {
                    val shareMeta = listsRepository.getShareLinkMetadata(listId)
                    emit(
                        UiState.Success(
                            ListDetailData(
                                list = null,
                                activeItems = emptyList(),
                                completedItems = emptyList(),
                                accessDenied = true,
                                shareLinkMetadata = shareMeta,
                            ),
                        ),
                    )
                } else {
                    val root = firestoreError ?: error
                    Log.w(TAG, "Error observing list $listId", root)
                    emit(UiState.Error(R.string.state_error_title, root.localizedMessage))
                }
            }
            .combine(myAccessRequestFlow) { state, accessRequest ->
                if (state is UiState.Success && state.data.accessDenied) {
                    UiState.Success(state.data.copy(existingAccessRequest = accessRequest))
                } else {
                    state
                }
            }
            .combine(soloInvitesFlow) { state, invites ->
                if (state is UiState.Success && !state.data.accessDenied && state.data.list?.isSoloList() == true) {
                    UiState.Success(state.data.copy(soloInvites = invites))
                } else {
                    state
                }
            }
            .flowOn(Dispatchers.Default)
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
        initialValue = UiState.Loading,
    )

    fun toggleDoneSectionExpanded() {
        _actionState.update { it.copy(isDoneSectionExpanded = !it.isDoneSectionExpanded) }
    }

    fun setFilter(filter: TonalNotesFilter) {
        _actionState.update { it.copy(activeFilter = filter) }
    }

    fun setSort(sort: TonalNotesSort) {
        _actionState.update { it.copy(activeSort = sort) }
    }

    fun openItemEditor(item: ListItem) {
        _actionState.update { it.copy(editingItem = item) }
    }

    fun dismissItemEditor() {
        _actionState.update { it.copy(editingItem = null) }
    }

    fun openListSettings() {
        _actionState.update { it.copy(isListSettingsOpen = true) }
    }

    fun dismissListSettings() {
        _actionState.update { it.copy(isListSettingsOpen = false) }
    }

    private fun pushUndoSnapshot(previous: ListItem) {
        if (previous.id.isBlank()) return
        if (undoStack.size >= MAX_UNDO_HISTORY) {
            undoStack.removeFirst()
        }
        undoStack.addLast(TonalUndoSnapshot(itemId = previous.id, previousItem = previous))
        _actionState.update { it.copy(canUndoToolbarEdit = undoStack.isNotEmpty()) }
    }

    fun renameListInline(existing: SharedList, newTitle: String, couple: Couple?) {
        val clean = newTitle.trim().take(100)
        if (clean.isEmpty() || clean == existing.title.trim()) return
        viewModelScope.launch {
            val result = listsRepository.updateListTitle(existing.id, clean)
            if (result.isSuccess) {
                if (!existing.isPrivate) {
                    val effectiveCouple = if (existing.isSoloList()) null else couple
                    val ownerName = resolveOwnerFirstName(existing.ownerUid, effectiveCouple)
                    listsRepository.upsertShareLinkMetadata(
                        list = existing.copy(title = clean),
                        ownerFirstName = ownerName,
                        couple = effectiveCouple,
                        ownerMode = if (existing.isSoloList()) AppMode.SOLO else AppMode.PARTNER,
                    )
                }
            } else {
                _actionState.update {
                    it.copy(snackbarEvent = DetailSnackbarEvent(messageRes = R.string.state_error_title))
                }
            }
        }
    }

    fun addItemInline(
        title: String,
        assignedToUids: List<String>,
        parentId: String? = null,
        insertAfterItemId: String? = null,
        dueDate: Timestamp? = null,
        onCreated: (String) -> Unit = {},
    ) {
        val clean = title.trim().take(200)
        if (clean.isEmpty()) return
        val detail = (detailState.value as? UiState.Success)?.data
        val currentActive = detail?.activeItems.orEmpty()
        val sortOrder = if (insertAfterItemId != null) {
            val idx = currentActive.indexOfFirst { it.id == insertAfterItemId }
            if (idx >= 0) {
                TonalNotesHelpers.computeInsertSortOrder(
                    orderedActiveItems = currentActive,
                    afterIndex = idx,
                    step = ListsRepository.SORT_ORDER_STEP,
                )
            } else {
                (currentActive.maxOfOrNull { it.sortOrder } ?: 0L) + ListsRepository.SORT_ORDER_STEP
            }
        } else {
            (currentActive.maxOfOrNull { it.sortOrder } ?: 0L) + ListsRepository.SORT_ORDER_STEP
        }
        val notes = TonalNotesHelpers.withParentId("", parentId)

        viewModelScope.launch {
            val result = listsRepository.addItem(
                listId = listId,
                title = clean,
                notes = notes,
                dueDate = dueDate,
                hasDueTime = false,
                assignedToUids = assignedToUids,
                sortOrder = sortOrder,
            )
            if (result.isFailure) {
                _actionState.update {
                    it.copy(snackbarEvent = DetailSnackbarEvent(messageRes = R.string.state_error_title))
                }
            } else {
                val createdId = result.getOrNull().orEmpty()
                if (createdId.isNotBlank()) {
                    onCreated(createdId)
                    val list = detail?.list
                    if (list != null && notificationsRepository != null) {
                        notificationsRepository.emitItemActivityNotifications(
                            list = list,
                            item = null,
                            itemId = createdId,
                            itemTitle = clean,
                            type = NotificationType.ITEM_ADDED,
                            actorUid = currentUserId,
                            actorName = actorNameProvider(),
                        )
                    }
                }
            }
        }
    }

    fun addPastedItems(
        titles: List<String>,
        assignedToUids: List<String>,
        parentId: String? = null,
    ) {
        val cleanTitles = titles.mapNotNull { it.trim().take(200).takeIf(String::isNotEmpty) }
        if (cleanTitles.isEmpty()) return
        val detail = (detailState.value as? UiState.Success)?.data
        val currentActive = detail?.activeItems.orEmpty()
        val startSort = (currentActive.maxOfOrNull { it.sortOrder } ?: 0L) + ListsRepository.SORT_ORDER_STEP
        val encodedNotes = TonalNotesHelpers.withParentId("", parentId)

        viewModelScope.launch {
            val result = listsRepository.addItemsBatch(
                listId = listId,
                titles = cleanTitles,
                assignedToUids = assignedToUids,
                notes = encodedNotes,
                startingSortOrder = startSort,
            )
            if (result.isFailure) {
                _actionState.update {
                    it.copy(snackbarEvent = DetailSnackbarEvent(messageRes = R.string.state_error_title))
                }
            }
        }
    }

    fun updateItemInlineTitle(item: ListItem, newTitle: String) {
        val clean = newTitle.trim().take(200)
        if (clean.isEmpty() || clean == item.title.trim()) return
        pushUndoSnapshot(item)
        viewModelScope.launch {
            val result = listsRepository.updateItem(
                listId = listId,
                itemId = item.id,
                title = clean,
                notes = item.notes,
                dueDate = item.dueDate,
                hasDueTime = item.hasDueTime,
                assignedToUids = item.assignedToUids,
                priority = item.resolvedPriority(),
            )
            if (result.isFailure) {
                _actionState.update {
                    it.copy(snackbarEvent = DetailSnackbarEvent(messageRes = R.string.state_error_title))
                }
            }
        }
    }

    fun updateItemAssignee(item: ListItem, assignedToUids: List<String>) {
        if (item.assignedToUids.toSet() == assignedToUids.toSet()) return
        pushUndoSnapshot(item)
        val detail = (detailState.value as? UiState.Success)?.data
        viewModelScope.launch {
            val result = listsRepository.updateItem(
                listId = listId,
                itemId = item.id,
                title = item.title,
                notes = item.notes,
                dueDate = item.dueDate,
                hasDueTime = item.hasDueTime,
                assignedToUids = assignedToUids,
                priority = item.resolvedPriority(),
            )
            if (result.isSuccess && notificationsRepository != null) {
                val list = detail?.list
                if (list != null) {
                    notificationsRepository.emitItemActivityNotifications(
                        list = list,
                        item = item,
                        itemId = item.id,
                        itemTitle = item.title,
                        type = NotificationType.ITEM_REASSIGNED,
                        actorUid = currentUserId,
                        actorName = actorNameProvider(),
                    )
                }
            } else if (result.isFailure) {
                _actionState.update {
                    it.copy(snackbarEvent = DetailSnackbarEvent(messageRes = R.string.state_error_title))
                }
            }
        }
    }

    fun updateItemDueDate(item: ListItem, dueDate: Timestamp?) {
        if (item.dueDate?.seconds == dueDate?.seconds) return
        pushUndoSnapshot(item)
        viewModelScope.launch {
            val result = listsRepository.updateItem(
                listId = listId,
                itemId = item.id,
                title = item.title,
                notes = item.notes,
                dueDate = dueDate,
                hasDueTime = false,
                assignedToUids = item.assignedToUids,
                priority = item.resolvedPriority(),
            )
            if (result.isFailure) {
                _actionState.update {
                    it.copy(snackbarEvent = DetailSnackbarEvent(messageRes = R.string.state_error_title))
                }
            }
        }
    }

    fun setItemParent(item: ListItem, targetParentId: String?) {
        val currentParentId = TonalNotesHelpers.extractParentId(item.notes)
        if (currentParentId == targetParentId) return
        pushUndoSnapshot(item)
        val updatedNotes = TonalNotesHelpers.withParentId(item.notes, targetParentId)
        viewModelScope.launch {
            val result = listsRepository.updateItem(
                listId = listId,
                itemId = item.id,
                title = item.title,
                notes = updatedNotes,
                dueDate = item.dueDate,
                hasDueTime = item.hasDueTime,
                assignedToUids = item.assignedToUids,
                priority = item.resolvedPriority(),
            )
            if (result.isFailure) {
                _actionState.update {
                    it.copy(snackbarEvent = DetailSnackbarEvent(messageRes = R.string.state_error_title))
                }
            }
        }
    }

    fun undoLastToolbarEdit() {
        val snapshot = undoStack.removeLastOrNull() ?: return
        _actionState.update { it.copy(canUndoToolbarEdit = undoStack.isNotEmpty()) }
        val prev = snapshot.previousItem
        viewModelScope.launch {
            val result = listsRepository.updateItem(
                listId = listId,
                itemId = prev.id,
                title = prev.title,
                notes = prev.notes,
                dueDate = prev.dueDate,
                hasDueTime = prev.hasDueTime,
                assignedToUids = prev.assignedToUids,
                priority = prev.resolvedPriority(),
            )
            if (result.isFailure) {
                _actionState.update {
                    it.copy(snackbarEvent = DetailSnackbarEvent(messageRes = R.string.state_error_title))
                }
            }
        }
    }

    fun uncheckAllCompleted() {
        val detail = (detailState.value as? UiState.Success)?.data ?: return
        val ids = detail.completedItems.map { it.id }
        if (ids.isEmpty()) return
        viewModelScope.launch {
            val result = listsRepository.uncheckItemsBatch(listId = listId, itemIds = ids)
            _actionState.update { state ->
                state.copy(
                    snackbarEvent = DetailSnackbarEvent(
                        messageRes = if (result.isSuccess) R.string.tonal_uncheck_all_done else R.string.state_error_title,
                    ),
                )
            }
        }
    }

    fun deleteAllCompleted() {
        val detail = (detailState.value as? UiState.Success)?.data ?: return
        val ids = detail.completedItems.map { it.id }
        if (ids.isEmpty()) return
        viewModelScope.launch {
            val result = listsRepository.deleteItemsBatch(listId = listId, itemIds = ids)
            _actionState.update { state ->
                state.copy(
                    snackbarEvent = DetailSnackbarEvent(
                        messageRes = if (result.isSuccess) R.string.tonal_delete_completed_done else R.string.state_error_title,
                        formatArg = if (result.isSuccess) ids.size else null,
                    ),
                )
            }
        }
    }

    fun quickAddItem(
        title: String,
        assignedToUids: List<String>,
    ) {
        val clean = title.trim()
        if (clean.isEmpty()) return
        val detail = (detailState.value as? UiState.Success)?.data
        val currentActive = detail?.activeItems.orEmpty()
        val nextSortOrder = (currentActive.maxOfOrNull { it.sortOrder } ?: 0L) + ListsRepository.SORT_ORDER_STEP

        viewModelScope.launch {
            val result = listsRepository.addItem(
                listId = listId,
                title = clean,
                assignedToUids = assignedToUids,
                sortOrder = nextSortOrder,
            )
            if (result.isFailure) {
                _actionState.update {
                    it.copy(snackbarEvent = DetailSnackbarEvent(messageRes = R.string.state_error_title))
                }
            } else {
                val createdId = result.getOrNull().orEmpty()
                val list = detail?.list
                if (list != null && createdId.isNotBlank() && notificationsRepository != null) {
                    notificationsRepository.emitItemActivityNotifications(
                        list = list,
                        item = null,
                        itemId = createdId,
                        itemTitle = clean,
                        type = NotificationType.ITEM_ADDED,
                        actorUid = currentUserId,
                        actorName = actorNameProvider(),
                    )
                }
            }
        }
    }

    fun saveItemEdits(
        item: ListItem,
        title: String,
        notes: String,
        dueDate: Timestamp?,
        hasDueTime: Boolean,
        assignedToUids: List<String>,
        priority: ItemPriority,
        notifyOnActivity: Boolean = item.notifyOnActivity,
        activityNotifyUids: List<String> = item.activityNotifyUids,
    ) {
        if (_actionState.value.isSaving) return
        _actionState.update { it.copy(isSaving = true) }
        val detail = (detailState.value as? UiState.Success)?.data
        val assigneesChanged = item.assignedToUids.toSet() != assignedToUids.toSet()
        viewModelScope.launch {
            val result = listsRepository.updateItem(
                listId = listId,
                itemId = item.id,
                title = title,
                notes = notes,
                dueDate = dueDate,
                hasDueTime = hasDueTime,
                assignedToUids = assignedToUids,
                priority = priority,
                notifyOnActivity = notifyOnActivity,
                activityNotifyUids = activityNotifyUids,
            )
            if (result.isSuccess && notificationsRepository != null) {
                val list = detail?.list
                if (list != null) {
                    val updatedItemSnapshot = item.copy(
                        title = title,
                        notifyOnActivity = notifyOnActivity,
                        activityNotifyUids = activityNotifyUids,
                    )
                    notificationsRepository.emitItemActivityNotifications(
                        list = list,
                        item = updatedItemSnapshot,
                        itemId = item.id,
                        itemTitle = title.trim().ifEmpty { item.title },
                        type = if (assigneesChanged) NotificationType.ITEM_REASSIGNED else NotificationType.ITEM_EDITED,
                        actorUid = currentUserId,
                        actorName = actorNameProvider(),
                    )
                }
            }
            _actionState.update { state ->
                state.copy(
                    isSaving = false,
                    editingItem = if (result.isSuccess) null else state.editingItem,
                    snackbarEvent = if (result.isFailure) {
                        DetailSnackbarEvent(messageRes = R.string.state_error_title)
                    } else {
                        state.snackbarEvent
                    },
                )
            }
        }
    }

    fun toggleItemDone(item: ListItem, showSnackbar: Boolean = false) {
        val nextDone = !item.isDone
        val detail = (detailState.value as? UiState.Success)?.data
        viewModelScope.launch {
            val result = listsRepository.toggleItemDone(
                listId = listId,
                itemId = item.id,
                isDone = nextDone,
            )
            if (result.isFailure) {
                _actionState.update {
                    it.copy(snackbarEvent = DetailSnackbarEvent(messageRes = R.string.state_error_title))
                }
            } else {
                if (nextDone && notificationsRepository != null) {
                    val list = detail?.list
                    if (list != null) {
                        notificationsRepository.emitItemActivityNotifications(
                            list = list,
                            item = item,
                            itemId = item.id,
                            itemTitle = item.title,
                            type = NotificationType.ITEM_COMPLETED,
                            actorUid = currentUserId,
                            actorName = actorNameProvider(),
                        )
                    }
                }
                // If a sub-item was just checked off and it was the last active child of its parent,
                // offer a one-tap prompt to mark the parent done as well.
                val parentId = if (nextDone) TonalNotesHelpers.extractParentId(item.notes) else null
                val parentToOffer = if (parentId != null && detail != null) {
                    val parentItem = detail.activeItems.firstOrNull { it.id == parentId && !it.isDone }
                    val remainingActiveSiblings = detail.activeItems.count {
                        it.id != item.id && TonalNotesHelpers.extractParentId(it.notes) == parentId
                    }
                    if (parentItem != null && remainingActiveSiblings == 0) parentItem else null
                } else {
                    null
                }

                if (parentToOffer != null) {
                    _actionState.update {
                        it.copy(
                            snackbarEvent = DetailSnackbarEvent(
                                messageRes = R.string.tonal_all_subitems_done_prompt,
                                parentItemToMarkDone = parentToOffer,
                            ),
                        )
                    }
                } else if (showSnackbar) {
                    _actionState.update {
                        it.copy(
                            snackbarEvent = DetailSnackbarEvent(
                                messageRes = if (nextDone) R.string.item_marked_done_snackbar else R.string.item_marked_undone_snackbar,
                            ),
                        )
                    }
                }
            }
        }
    }

    fun deleteItemWithUndo(item: ListItem) {
        _actionState.update { it.copy(editingItem = if (it.editingItem?.id == item.id) null else it.editingItem) }
        viewModelScope.launch {
            val result = listsRepository.deleteItem(listId = listId, itemId = item.id)
            _actionState.update { state ->
                state.copy(
                    snackbarEvent = if (result.isSuccess) {
                        DetailSnackbarEvent(
                            messageRes = R.string.item_deleted_snackbar,
                            deletedItemToUndo = item,
                        )
                    } else {
                        DetailSnackbarEvent(messageRes = R.string.state_error_title)
                    },
                )
            }
        }
    }

    fun undoDeleteItem(item: ListItem) {
        viewModelScope.launch {
            val result = listsRepository.restoreItem(listId = listId, item = item)
            _actionState.update { state ->
                state.copy(
                    snackbarEvent = DetailSnackbarEvent(
                        messageRes = if (result.isSuccess) R.string.item_restored_snackbar else R.string.state_error_title,
                    ),
                )
            }
        }
    }

    fun commitReorder(reorderedActiveItems: List<ListItem>) {
        viewModelScope.launch {
            val result = listsRepository.reorderItems(listId = listId, orderedItems = reorderedActiveItems)
            if (result.isFailure) {
                _actionState.update {
                    it.copy(snackbarEvent = DetailSnackbarEvent(messageRes = R.string.state_error_title))
                }
            }
        }
    }

    fun updateListSettings(
        existing: SharedList,
        title: String,
        icon: String,
        colorHex: String,
        category: String,
        isPrivate: Boolean,
        couple: Couple?,
        notifyOnActivity: Boolean = existing.notifyOnActivity,
        activityNotifyUids: List<String> = existing.activityNotifyUids,
        appMode: AppMode = AppMode.PARTNER,
    ) {
        if (_actionState.value.isSaving) return
        _actionState.update { it.copy(isSaving = true) }
        val effectiveCouple = if (existing.isSoloList() && appMode == AppMode.SOLO) null else couple
        viewModelScope.launch {
            val result = listsRepository.updateList(
                existingList = existing,
                title = title,
                icon = icon,
                colorHex = colorHex,
                category = category,
                isPrivate = isPrivate,
                couple = effectiveCouple,
                notifyOnActivity = notifyOnActivity,
                activityNotifyUids = activityNotifyUids,
            )
            if (result.isSuccess) {
                val effectivePrivate = if (currentUserId == existing.ownerUid) isPrivate else existing.isPrivate
                if (effectivePrivate) {
                    listsRepository.deleteShareLinkMetadata(existing.id)
                } else {
                    val ownerName = resolveOwnerFirstName(existing.ownerUid, effectiveCouple)
                    val effectiveCoupleId = effectiveCouple?.id?.takeIf { it.isNotBlank() } ?: existing.coupleId
                    listsRepository.upsertShareLinkMetadata(
                        list = existing.copy(
                            title = title,
                            icon = icon,
                            colorHex = colorHex,
                            category = category,
                            isPrivate = false,
                            coupleId = effectiveCoupleId,
                        ),
                        ownerFirstName = ownerName,
                        couple = effectiveCouple,
                        ownerMode = if (effectiveCoupleId == null) AppMode.SOLO else AppMode.PARTNER,
                    )
                }
            }
            _actionState.update { state ->
                state.copy(
                    isSaving = false,
                    isListSettingsOpen = if (result.isSuccess) false else state.isListSettingsOpen,
                    snackbarEvent = DetailSnackbarEvent(
                        messageRes = if (result.isSuccess) R.string.list_updated_snackbar else R.string.state_error_title,
                    ),
                )
            }
        }
    }

    fun ensureShareLinkMetadata(list: SharedList, couple: Couple?) {
        if (list.isPrivate || list.id.isBlank()) return
        val effectiveCouple = if (list.isSoloList()) null else couple
        val ownerName = resolveOwnerFirstName(list.ownerUid, effectiveCouple)
        viewModelScope.launch {
            listsRepository.upsertShareLinkMetadata(
                list = list,
                ownerFirstName = ownerName,
                couple = effectiveCouple,
                ownerMode = if (list.isSoloList()) AppMode.SOLO else AppMode.PARTNER,
            )
        }
    }

    fun requestAccess(shareMeta: ShareLinkMetadata, requester: UserProfile) {
        val repo = approvalsRepository ?: return
        if (_actionState.value.isRequestingAccess) return
        _actionState.update { it.copy(isRequestingAccess = true) }
        viewModelScope.launch {
            val result = repo.submitAccessRequest(shareMeta, requester)
            _actionState.update { state ->
                state.copy(
                    isRequestingAccess = false,
                    snackbarEvent = DetailSnackbarEvent(
                        messageRes = if (result.isSuccess) {
                            R.string.no_access_request_sent_snackbar
                        } else {
                            R.string.state_error_title
                        },
                    ),
                )
            }
        }
    }

    fun joinApprovedList(approval: CollaboratorApproval, joiner: UserProfile) {
        val repo = approvalsRepository ?: return
        if (_actionState.value.isJoiningList) return
        _actionState.update { it.copy(isJoiningList = true) }
        viewModelScope.launch {
            val result = repo.acceptCollaboratorInvitation(approval, joiner)
            _actionState.update { state ->
                state.copy(
                    isJoiningList = false,
                    snackbarEvent = if (result.isFailure) {
                        DetailSnackbarEvent(messageRes = R.string.state_error_title)
                    } else {
                        state.snackbarEvent
                    },
                )
            }
            if (result.isSuccess) {
                // Re-subscribe to /lists/{listId} now that the user is a member
                retryTrigger.update { it + 1 }
            }
        }
    }

    fun cancelAccessRequest(approvalId: String) {
        val repo = approvalsRepository ?: return
        if (_actionState.value.isRequestingAccess) return
        _actionState.update { it.copy(isRequestingAccess = true) }
        viewModelScope.launch {
            val result = repo.cancelRequest(approvalId)
            _actionState.update { state ->
                state.copy(
                    isRequestingAccess = false,
                    snackbarEvent = DetailSnackbarEvent(
                        messageRes = if (result.isSuccess) {
                            R.string.requests_cancelled_snackbar
                        } else {
                            R.string.state_error_title
                        },
                    ),
                )
            }
        }
    }

    private fun resolveOwnerFirstName(ownerUid: String, couple: Couple?): String {
        val fromCouple = couple?.partnerByUid(ownerUid)?.firstName?.takeIf { it.isNotBlank() }
        if (fromCouple != null) return fromCouple
        val actor = actorNameProvider().trim()
        if (ownerUid == currentUserId && actor.isNotBlank()) {
            return actor.substringBefore(" ")
        }
        return "Owner"
    }

    fun togglePin(list: SharedList) {
        viewModelScope.launch {
            listsRepository.setPinned(list.id, !list.pinned)
        }
    }

    fun toggleArchive(list: SharedList) {
        val nextArchived = !list.archived
        viewModelScope.launch {
            val result = listsRepository.setArchived(list.id, nextArchived)
            _actionState.update { state ->
                state.copy(
                    snackbarEvent = DetailSnackbarEvent(
                        messageRes = when {
                            result.isFailure -> R.string.state_error_title
                            nextArchived -> R.string.list_archived_snackbar
                            else -> R.string.list_unarchived_snackbar
                        },
                    ),
                )
            }
        }
    }

    fun duplicateList(list: SharedList, duplicateSuffix: String, couple: Couple?) {
        viewModelScope.launch {
            val result = listsRepository.duplicateList(list, duplicateSuffix, couple)
            _actionState.update { state ->
                state.copy(
                    snackbarEvent = DetailSnackbarEvent(
                        messageRes = if (result.isSuccess) R.string.list_duplicated_snackbar else R.string.state_error_title,
                    ),
                )
            }
        }
    }

    fun deleteCurrentList() {
        viewModelScope.launch {
            val result = listsRepository.deleteList(listId)
            _actionState.update { state ->
                if (result.isSuccess) {
                    state.copy(listDeletedOrClosed = true)
                } else {
                    state.copy(snackbarEvent = DetailSnackbarEvent(messageRes = R.string.state_error_title))
                }
            }
        }
    }

    fun consumeSnackbar() {
        _actionState.update { it.copy(snackbarEvent = null) }
    }

    private companion object {
        const val TAG = "ListDetailVM"
        const val STOP_TIMEOUT_MS = 5_000L
        const val MAX_UNDO_HISTORY = 25
    }
}
