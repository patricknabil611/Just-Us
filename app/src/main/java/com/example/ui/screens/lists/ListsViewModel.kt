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
import com.example.data.model.Couple
import com.example.data.model.DefaultCategories
import com.example.data.model.ListCategory
import com.example.data.model.ListItem
import com.example.data.model.NotificationType
import com.example.data.model.SharedList
import com.example.data.repository.CategoriesRepository
import com.example.data.repository.ListsRepository
import com.example.data.repository.NotificationsRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class ListScopeFilter {
    ALL,
    SHARED,
    PRIVATE,
    ARCHIVED,
}

enum class AssigneeFilter {
    ANY,
    ME,
    PARTNER,
}

enum class ListSortOption {
    RECENTLY_UPDATED,
    NAME,
    DUE_DATE,
    COLOR,
}

@Immutable
data class ListsUiEvent(
    val id: Long = System.nanoTime(),
    @StringRes val messageRes: Int,
)

@Immutable
data class ListsActionState(
    val scopeFilter: ListScopeFilter = ListScopeFilter.ALL,
    val selectedCategories: Set<String> = emptySet(),
    val assigneeFilter: AssigneeFilter = AssigneeFilter.ANY,
    val sortOption: ListSortOption = ListSortOption.RECENTLY_UPDATED,
    val searchQuery: String = "",
    val isSearchActive: Boolean = false,
    val selectedListIds: Set<String> = emptySet(),
    val isCreateSheetVisible: Boolean = false,
    val editingList: SharedList? = null,
    val isCategorySheetVisible: Boolean = false,
    val isSaving: Boolean = false,
    val isBulkWorking: Boolean = false,
    val snackbarEvent: ListsUiEvent? = null,
) {
    val isSelectionMode: Boolean
        get() = selectedListIds.isNotEmpty()

    val hasActiveFilters: Boolean
        get() = scopeFilter != ListScopeFilter.ALL ||
            selectedCategories.isNotEmpty() ||
            assigneeFilter != AssigneeFilter.ANY ||
            searchQuery.isNotBlank()
}

/**
 * Per-UID ViewModel for Home's lists feed, live per-list items map (for progress counts,
 * Keep-style item previews, Timeline agenda, search across items/notes, and assignee filters),
 * multi-select bulk actions, list CRUD, and categories CRUD.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class ListsViewModel(
    private val currentUserId: String,
    private val listsRepository: ListsRepository,
    private val categoriesRepository: CategoriesRepository,
    private val notificationsRepository: NotificationsRepository? = null,
    private val actorNameProvider: () -> String = { "" },
) : ViewModel() {

    private val activeModeFlow = MutableStateFlow(AppMode.PARTNER)
    private val activeCoupleFlow = MutableStateFlow<Couple?>(null)
    private val _actionState = MutableStateFlow(ListsActionState())
    val actionState: StateFlow<ListsActionState> = _actionState.asStateFlow()

    val listsState: StateFlow<UiState<List<SharedList>>> = listsRepository
        .observeLists(currentUserId)
        .map<List<SharedList>, UiState<List<SharedList>>> { lists ->
            UiState.Success(lists)
        }
        .catch { error ->
            val firestoreError = error.unwrapFirestoreError()
            if (firestoreError == null && error is CancellationException) throw error
            val root = firestoreError ?: error
            Log.w(TAG, "Error observing lists", root)
            emit(UiState.Error(R.string.state_error_title, root.localizedMessage))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
            initialValue = UiState.Loading,
        )

    /**
     * Realtime map of listId -> ordered items across all lists visible to [currentUserId].
     * Keyed on sorted list IDs with distinctUntilChanged so metadata updates (pin/rename/color)
     * never churn subcollection snapshot listeners.
     */
    val listItemsMapState: StateFlow<Map<String, List<ListItem>>> = listsState
        .map { state ->
            (state as? UiState.Success)?.data
                ?.map { it.id }
                ?.filter { it.isNotBlank() }
                ?.sorted()
                .orEmpty()
        }
        .distinctUntilChanged()
        .flatMapLatest { listIds ->
            if (listIds.isEmpty()) {
                flowOf(emptyMap())
            } else {
                combine(
                    listIds.map { listId ->
                        listsRepository.observeListItems(listId, currentUserId)
                            .map { items -> listId to items }
                            .catch { error ->
                                val firestoreError = error.unwrapFirestoreError()
                                if (firestoreError == null && error is CancellationException) throw error
                                Log.w(TAG, "Error observing items for $listId", firestoreError ?: error)
                                emit(listId to emptyList())
                            }
                    },
                ) { pairs ->
                    pairs.toMap()
                }
            }
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
            initialValue = emptyMap(),
        )

    val categoriesState: StateFlow<List<ListCategory>> = combine(
        activeModeFlow,
        activeCoupleFlow,
    ) { mode, couple ->
        if (mode == AppMode.SOLO) null else couple?.id
    }
        .distinctUntilChanged()
        .flatMapLatest { coupleId ->
            viewModelScope.launch {
                categoriesRepository.ensureDefaultCategoriesSeeded(currentUserId, coupleId)
            }
            categoriesRepository.observeCategories(currentUserId, coupleId)
                .map { categories ->
                    if (categories.isEmpty()) DefaultCategories.fallbackList() else categories
                }
                .catch { error ->
                    val firestoreError = error.unwrapFirestoreError()
                    if (firestoreError == null && error is CancellationException) throw error
                    Log.w(TAG, "Error observing categories; using defaults", firestoreError ?: error)
                    emit(DefaultCategories.fallbackList())
                }
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
            initialValue = DefaultCategories.fallbackList(),
        )

    private fun effectiveCoupleForCurrentMode(): Couple? =
        if (activeModeFlow.value == AppMode.SOLO) null else activeCoupleFlow.value

    /**
     * Keeps the active AppMode and Couple in sync with SessionViewModel.
     * In Partner mode, when a user pairs, automatically attaches coupleId to any existing
     * non-private personal lists. In Solo mode, couple sync is paused and partner-only filters reset.
     */
    fun updateSessionContext(mode: AppMode, couple: Couple?) {
        val previousCoupleId = activeCoupleFlow.value?.id
        val previousMode = activeModeFlow.value
        activeModeFlow.value = mode
        activeCoupleFlow.value = couple

        if (mode == AppMode.SOLO && previousMode != AppMode.SOLO) {
            _actionState.update { state ->
                state.copy(
                    scopeFilter = if (state.scopeFilter == ListScopeFilter.PRIVATE) ListScopeFilter.ALL else state.scopeFilter,
                    assigneeFilter = if (state.assigneeFilter == AssigneeFilter.PARTNER) AssigneeFilter.ANY else state.assigneeFilter,
                )
            }
        }

        if (mode == AppMode.PARTNER && couple != null && couple.id != previousCoupleId) {
            val currentLists = (listsState.value as? UiState.Success)?.data.orEmpty()
            if (currentLists.isNotEmpty()) {
                viewModelScope.launch {
                    listsRepository.syncPersonalSharedListsWithCouple(currentLists, couple)
                }
            }
        }
    }

    fun updateActiveCouple(couple: Couple?) {
        updateSessionContext(activeModeFlow.value, couple)
    }

    // -------------------------------------------------------------------------
    // Filters, Search, Sort & Multi-Select
    // -------------------------------------------------------------------------

    fun setScopeFilter(filter: ListScopeFilter) {
        _actionState.update { state ->
            val next = if (state.scopeFilter == filter && filter != ListScopeFilter.ALL) {
                ListScopeFilter.ALL
            } else {
                filter
            }
            state.copy(scopeFilter = next)
        }
    }

    fun toggleCategoryFilter(categoryName: String) {
        _actionState.update { state ->
            val existingKey = state.selectedCategories.firstOrNull {
                it.equals(categoryName, ignoreCase = true)
            }
            val next = if (existingKey != null) {
                state.selectedCategories - existingKey
            } else {
                state.selectedCategories + categoryName
            }
            state.copy(selectedCategories = next)
        }
    }

    fun clearCategoryFilters() {
        _actionState.update { it.copy(selectedCategories = emptySet()) }
    }

    fun setAssigneeFilter(filter: AssigneeFilter) {
        _actionState.update { state ->
            val next = if (state.assigneeFilter == filter) AssigneeFilter.ANY else filter
            state.copy(assigneeFilter = next)
        }
    }

    fun setSortOption(option: ListSortOption) {
        _actionState.update { it.copy(sortOption = option) }
    }

    fun setSearchQuery(query: String) {
        _actionState.update { it.copy(searchQuery = query) }
    }

    fun setSearchActive(active: Boolean) {
        _actionState.update { it.copy(isSearchActive = active) }
    }

    fun clearAllFilters() {
        _actionState.update {
            it.copy(
                scopeFilter = ListScopeFilter.ALL,
                selectedCategories = emptySet(),
                assigneeFilter = AssigneeFilter.ANY,
                searchQuery = "",
            )
        }
    }

    fun toggleListSelection(listId: String) {
        if (listId.isBlank()) return
        _actionState.update { state ->
            val next = if (listId in state.selectedListIds) {
                state.selectedListIds - listId
            } else {
                state.selectedListIds + listId
            }
            state.copy(selectedListIds = next)
        }
    }

    fun selectAllVisible(listIds: Collection<String>) {
        _actionState.update { state ->
            val clean = listIds.filter { it.isNotBlank() }.toSet()
            if (clean.isEmpty()) state else state.copy(selectedListIds = clean)
        }
    }

    fun clearSelection() {
        _actionState.update { it.copy(selectedListIds = emptySet()) }
    }

    fun bulkArchiveSelected() {
        val ids = _actionState.value.selectedListIds
        if (ids.isEmpty() || _actionState.value.isBulkWorking) return
        val unarchive = _actionState.value.scopeFilter == ListScopeFilter.ARCHIVED
        _actionState.update { it.copy(isBulkWorking = true) }
        viewModelScope.launch {
            val result = listsRepository.bulkArchiveLists(ids, archived = !unarchive)
            _actionState.update { state ->
                state.copy(
                    isBulkWorking = false,
                    selectedListIds = if (result.isSuccess) emptySet() else state.selectedListIds,
                    snackbarEvent = ListsUiEvent(
                        messageRes = when {
                            result.isFailure -> R.string.state_error_title
                            unarchive -> R.string.list_unarchived_snackbar
                            else -> R.string.bulk_archived_snackbar
                        },
                    ),
                )
            }
        }
    }

    fun bulkChangeCategorySelected(categoryName: String) {
        val ids = _actionState.value.selectedListIds
        if (ids.isEmpty() || _actionState.value.isBulkWorking) return
        _actionState.update { it.copy(isBulkWorking = true) }
        viewModelScope.launch {
            val result = listsRepository.bulkChangeCategory(ids, categoryName)
            _actionState.update { state ->
                state.copy(
                    isBulkWorking = false,
                    selectedListIds = if (result.isSuccess) emptySet() else state.selectedListIds,
                    snackbarEvent = ListsUiEvent(
                        messageRes = if (result.isSuccess) {
                            R.string.bulk_category_updated_snackbar
                        } else {
                            R.string.state_error_title
                        },
                    ),
                )
            }
        }
    }

    fun bulkDeleteSelected() {
        val ids = _actionState.value.selectedListIds
        if (ids.isEmpty() || _actionState.value.isBulkWorking) return
        _actionState.update { it.copy(isBulkWorking = true) }
        viewModelScope.launch {
            val result = listsRepository.bulkDeleteLists(ids)
            _actionState.update { state ->
                state.copy(
                    isBulkWorking = false,
                    selectedListIds = if (result.isSuccess) emptySet() else state.selectedListIds,
                    snackbarEvent = ListsUiEvent(
                        messageRes = if (result.isSuccess) {
                            R.string.bulk_deleted_snackbar
                        } else {
                            R.string.state_error_title
                        },
                    ),
                )
            }
        }
    }

    /**
     * Inline item completion toggle used directly from Keep-style preview cards and Timeline rows.
     */
    fun toggleItemDone(listId: String, item: ListItem) {
        if (listId.isBlank() || item.id.isBlank()) return
        val existingList = (listsState.value as? UiState.Success)?.data?.firstOrNull { it.id == listId }
        if (existingList != null && existingList.isViewerForUser(currentUserId, activeCoupleFlow.value)) {
            return
        }
        val nextDone = !item.isDone
        viewModelScope.launch {
            val result = listsRepository.toggleItemDone(
                listId = listId,
                itemId = item.id,
                isDone = nextDone,
            )
            if (result.isFailure) {
                _actionState.update { it.copy(snackbarEvent = ListsUiEvent(messageRes = R.string.state_error_title)) }
            } else if (nextDone && notificationsRepository != null) {
                val list = (listsState.value as? UiState.Success)?.data?.firstOrNull { it.id == listId }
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
        }
    }

    // -------------------------------------------------------------------------
    // Sheets & Single List / Category CRUD
    // -------------------------------------------------------------------------

    fun openCreateListSheet() {
        _actionState.update { it.copy(isCreateSheetVisible = true, editingList = null) }
    }

    fun openEditListSheet(list: SharedList) {
        _actionState.update { it.copy(isCreateSheetVisible = true, editingList = list) }
    }

    fun dismissListSheet() {
        _actionState.update { it.copy(isCreateSheetVisible = false, editingList = null) }
    }

    fun openCategorySheet() {
        _actionState.update { it.copy(isCategorySheetVisible = true) }
    }

    fun dismissCategorySheet() {
        _actionState.update { it.copy(isCategorySheetVisible = false) }
    }

    fun saveList(
        existing: SharedList?,
        title: String,
        icon: String,
        colorHex: String,
        category: String,
        isPrivate: Boolean,
        notifyOnActivity: Boolean = existing?.notifyOnActivity ?: false,
        activityNotifyUids: List<String> = existing?.activityNotifyUids ?: emptyList(),
        onCreated: ((String) -> Unit)? = null,
    ) {
        if (_actionState.value.isSaving) return
        _actionState.update { it.copy(isSaving = true) }
        val mode = activeModeFlow.value
        val couple = effectiveCoupleForCurrentMode()
        viewModelScope.launch {
            if (existing == null) {
                val effectivePrivate = if (mode == AppMode.SOLO) false else isPrivate
                val result = listsRepository.createList(
                    title = title,
                    icon = icon,
                    colorHex = colorHex,
                    category = category,
                    isPrivate = effectivePrivate,
                    couple = couple,
                    notifyOnActivity = notifyOnActivity,
                    activityNotifyUids = activityNotifyUids,
                )
                _actionState.update { state ->
                    state.copy(
                        isSaving = false,
                        isCreateSheetVisible = if (result.isSuccess) false else state.isCreateSheetVisible,
                        editingList = if (result.isSuccess) null else state.editingList,
                        snackbarEvent = ListsUiEvent(
                            messageRes = if (result.isSuccess) R.string.list_created_snackbar else R.string.state_error_title,
                        ),
                    )
                }
                result.getOrNull()?.let { newId ->
                    if (!effectivePrivate) {
                        val ownerName = resolveOwnerFirstName(currentUserId, couple)
                        listsRepository.upsertShareLinkMetadata(
                            list = SharedList(
                                id = newId,
                                title = title,
                                icon = icon,
                                colorHex = colorHex,
                                category = category,
                                isPrivate = false,
                                ownerUid = currentUserId,
                                coupleId = couple?.id,
                            ),
                            ownerFirstName = ownerName,
                            couple = couple,
                            ownerMode = mode,
                        )
                    }
                    onCreated?.invoke(newId)
                }
            } else {
                val effectiveCoupleForEdit = if (existing.isSoloList() && mode == AppMode.SOLO) {
                    null
                } else {
                    activeCoupleFlow.value
                }
                val result = listsRepository.updateList(
                    existingList = existing,
                    title = title,
                    icon = icon,
                    colorHex = colorHex,
                    category = category,
                    isPrivate = isPrivate,
                    couple = effectiveCoupleForEdit,
                    notifyOnActivity = notifyOnActivity,
                    activityNotifyUids = activityNotifyUids,
                )
                if (result.isSuccess) {
                    val effectivePrivate = if (currentUserId == existing.ownerUid) isPrivate else existing.isPrivate
                    if (effectivePrivate) {
                        listsRepository.deleteShareLinkMetadata(existing.id)
                    } else {
                        val ownerName = resolveOwnerFirstName(existing.ownerUid, effectiveCoupleForEdit)
                        val effectiveCoupleId = effectiveCoupleForEdit?.id?.takeIf { it.isNotBlank() } ?: existing.coupleId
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
                            couple = effectiveCoupleForEdit,
                            ownerMode = if (effectiveCoupleId == null) AppMode.SOLO else AppMode.PARTNER,
                        )
                    }
                }
                _actionState.update { state ->
                    state.copy(
                        isSaving = false,
                        isCreateSheetVisible = if (result.isSuccess) false else state.isCreateSheetVisible,
                        editingList = if (result.isSuccess) null else state.editingList,
                        snackbarEvent = ListsUiEvent(
                            messageRes = if (result.isSuccess) R.string.list_updated_snackbar else R.string.state_error_title,
                        ),
                    )
                }
            }
        }
    }

    /**
     * Ensures /shareLinks/{listId} metadata is populated whenever a shared list is shared by link
     * (including lists created before Phase 8). Never runs for private lists.
     */
    fun ensureShareLinkMetadata(list: SharedList) {
        if (list.isPrivate || list.id.isBlank()) return
        val couple = if (list.isSoloList()) null else activeCoupleFlow.value
        val ownerName = resolveOwnerFirstName(list.ownerUid, couple)
        viewModelScope.launch {
            listsRepository.upsertShareLinkMetadata(
                list = list,
                ownerFirstName = ownerName,
                couple = couple,
                ownerMode = if (list.isSoloList()) AppMode.SOLO else AppMode.PARTNER,
            )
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
            val result = listsRepository.setPinned(list.id, !list.pinned)
            if (result.isFailure) {
                _actionState.update { it.copy(snackbarEvent = ListsUiEvent(messageRes = R.string.state_error_title)) }
            }
        }
    }

    fun toggleArchive(list: SharedList) {
        val nextArchived = !list.archived
        viewModelScope.launch {
            val result = listsRepository.setArchived(list.id, nextArchived)
            _actionState.update { state ->
                state.copy(
                    snackbarEvent = ListsUiEvent(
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

    fun duplicateList(list: SharedList, duplicateSuffix: String) {
        val couple = effectiveCoupleForCurrentMode()
        viewModelScope.launch {
            val result = listsRepository.duplicateList(list, duplicateSuffix, couple)
            _actionState.update { state ->
                state.copy(
                    snackbarEvent = ListsUiEvent(
                        messageRes = if (result.isSuccess) R.string.list_duplicated_snackbar else R.string.state_error_title,
                    ),
                )
            }
        }
    }

    fun deleteList(listId: String) {
        viewModelScope.launch {
            val result = listsRepository.deleteList(listId)
            _actionState.update { state ->
                state.copy(
                    selectedListIds = state.selectedListIds - listId,
                    snackbarEvent = ListsUiEvent(
                        messageRes = if (result.isSuccess) R.string.list_deleted_snackbar else R.string.state_error_title,
                    ),
                )
            }
        }
    }

    fun addCategory(name: String, emoji: String, colorHex: String) {
        val coupleId = effectiveCoupleForCurrentMode()?.id
        val nextOrder = (categoriesState.value.maxOfOrNull { it.sortOrder } ?: 0L) + 1L
        viewModelScope.launch {
            val result = categoriesRepository.addCategory(
                coupleId = coupleId,
                name = name,
                emoji = emoji,
                colorHex = colorHex,
                nextSortOrder = nextOrder,
            )
            if (result.isFailure) {
                _actionState.update { it.copy(snackbarEvent = ListsUiEvent(messageRes = R.string.state_error_title)) }
            }
        }
    }

    fun updateCategory(categoryId: String, name: String, emoji: String, colorHex: String) {
        val coupleId = effectiveCoupleForCurrentMode()?.id
        viewModelScope.launch {
            val result = categoriesRepository.updateCategory(
                coupleId = coupleId,
                categoryId = categoryId,
                name = name,
                emoji = emoji,
                colorHex = colorHex,
            )
            if (result.isFailure) {
                _actionState.update { it.copy(snackbarEvent = ListsUiEvent(messageRes = R.string.state_error_title)) }
            }
        }
    }

    fun deleteCategory(categoryId: String) {
        val coupleId = effectiveCoupleForCurrentMode()?.id
        viewModelScope.launch {
            val result = categoriesRepository.deleteCategory(coupleId = coupleId, categoryId = categoryId)
            if (result.isFailure) {
                _actionState.update { it.copy(snackbarEvent = ListsUiEvent(messageRes = R.string.state_error_title)) }
            }
        }
    }

    fun consumeSnackbar() {
        _actionState.update { it.copy(snackbarEvent = null) }
    }

    private companion object {
        const val TAG = "ListsVM"
        const val STOP_TIMEOUT_MS = 5_000L
    }
}
