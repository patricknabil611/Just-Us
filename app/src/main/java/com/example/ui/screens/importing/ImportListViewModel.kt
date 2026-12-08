package com.example.ui.screens.importing

import android.content.Context
import android.net.Uri
import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.importing.ImportErrorReason
import com.example.data.importing.ImportFileReader
import com.example.data.importing.ImportFileWarning
import com.example.data.importing.ImportParseResult
import com.example.data.importing.ImportSourceFormat
import com.example.data.importing.ImportTextUtils
import com.example.data.importing.ListImportEngine
import com.example.data.model.ListItem
import com.example.data.model.SharedList
import com.example.data.repository.AppliedImportReceipt
import com.example.data.repository.ImportCommitTarget
import com.example.data.repository.ImportedItemSpec
import com.example.data.repository.ListsRepository
import com.example.ui.session.SessionData
import com.example.ui.theme.ListColorPresets
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Immutable
sealed interface ImportUiState {
    @Immutable
    data class SourcePicker(
        val pasteText: String = "",
        val pasteTitle: String = "",
    ) : ImportUiState

    @Immutable
    data class Parsing(
        val processedCount: Int = 0,
        val totalCount: Int = 1,
        val isFileBatch: Boolean = false,
    ) : ImportUiState

    @Immutable
    data class Review(
        val drafts: List<ImportReviewListDraft>,
        val activeListIndex: Int = 0,
        val warnings: List<ImportFileWarning> = emptyList(),
        val hasEdits: Boolean = false,
        val isApplying: Boolean = false,
        val applyErrorMessage: String? = null,
    ) : ImportUiState {
        val safeActiveIndex: Int
            get() = activeListIndex.coerceIn(0, (drafts.size - 1).coerceAtLeast(0))

        val activeDraft: ImportReviewListDraft?
            get() = drafts.getOrNull(safeActiveIndex)

        val totalIncludedAcrossAllLists: Int
            get() = drafts.sumOf { it.includedCount }

        val totalItemsAcrossAllLists: Int
            get() = drafts.sumOf { it.totalCount }

        val listsWithIncludedItemsCount: Int
            get() = drafts.count { it.includedCount > 0 }
    }

    @Immutable
    data class Error(
        val primaryReason: ImportErrorReason,
        val warnings: List<ImportFileWarning> = emptyList(),
    ) : ImportUiState
}

/**
 * Coordinates background on-device parsing, full interactive review editing (multi-list tabs,
 * duplicate detection, bulk actions, drag reorder, dirty-edit tracking), and final atomic
 * Firestore persistence when the user taps "Apply import".
 */
class ImportListViewModel : ViewModel() {

    private val _uiState = MutableStateFlow<ImportUiState>(ImportUiState.SourcePicker())
    val uiState: StateFlow<ImportUiState> = _uiState.asStateFlow()

    private var activeParseJob: Job? = null
    private var activeApplyJob: Job? = null

    fun updatePasteText(text: String) {
        val current = _uiState.value as? ImportUiState.SourcePicker ?: ImportUiState.SourcePicker()
        _uiState.value = current.copy(pasteText = text)
    }

    fun updatePasteTitle(title: String) {
        val current = _uiState.value as? ImportUiState.SourcePicker ?: ImportUiState.SourcePicker()
        _uiState.value = current.copy(pasteTitle = title)
    }

    fun parseFiles(
        context: Context,
        uris: List<Uri>,
        defaultUntitledTitle: String,
        existingLists: List<SharedList> = emptyList(),
        existingItemsByListId: Map<String, List<ListItem>> = emptyMap(),
    ) {
        if (uris.isEmpty()) return
        val appContext = context.applicationContext
        activeParseJob?.cancel()
        activeParseJob = viewModelScope.launch {
            _uiState.value = ImportUiState.Parsing(
                processedCount = 0,
                totalCount = uris.size,
                isFileBatch = true,
            )
            val inputFiles = ImportFileReader.readUris(appContext, uris)
            val result = withContext(Dispatchers.Default) {
                ListImportEngine.parseFiles(
                    files = inputFiles,
                    defaultUntitledTitle = defaultUntitledTitle,
                    onFileProgress = { processed, total ->
                        _uiState.value = ImportUiState.Parsing(
                            processedCount = processed,
                            totalCount = total,
                            isFileBatch = true,
                        )
                    },
                )
            }
            emitResult(result, existingLists, existingItemsByListId)
        }
    }

    fun parsePastedText(
        rawText: String,
        optionalTitle: String?,
        defaultUntitledTitle: String,
        existingLists: List<SharedList> = emptyList(),
        existingItemsByListId: Map<String, List<ListItem>> = emptyMap(),
    ) {
        activeParseJob?.cancel()
        activeParseJob = viewModelScope.launch {
            _uiState.value = ImportUiState.Parsing(
                processedCount = 0,
                totalCount = 1,
                isFileBatch = false,
            )
            val result = withContext(Dispatchers.Default) {
                ListImportEngine.parseRawText(
                    rawText = rawText,
                    sourceFormat = ImportSourceFormat.PASTED_TEXT,
                    subjectOrTitle = optionalTitle,
                    defaultUntitledTitle = defaultUntitledTitle,
                )
            }
            emitResult(result, existingLists, existingItemsByListId)
        }
    }

    fun parseSharedContent(
        context: Context,
        sharedText: String?,
        sharedSubject: String?,
        sharedUris: List<Uri>,
        defaultUntitledTitle: String,
        existingLists: List<SharedList> = emptyList(),
        existingItemsByListId: Map<String, List<ListItem>> = emptyMap(),
    ) {
        if (sharedUris.isNotEmpty()) {
            parseFiles(context, sharedUris, defaultUntitledTitle, existingLists, existingItemsByListId)
            return
        }
        val text = sharedText.orEmpty()
        activeParseJob?.cancel()
        activeParseJob = viewModelScope.launch {
            _uiState.value = ImportUiState.Parsing(
                processedCount = 0,
                totalCount = 1,
                isFileBatch = false,
            )
            val result = withContext(Dispatchers.Default) {
                ListImportEngine.parseRawText(
                    rawText = text,
                    sourceFormat = ImportSourceFormat.SHARED_TEXT,
                    subjectOrTitle = sharedSubject,
                    defaultUntitledTitle = defaultUntitledTitle,
                )
            }
            emitResult(result, existingLists, existingItemsByListId)
        }
    }

    /**
     * Refreshes duplicate badges whenever live Firestore lists/items arrive (for example,
     * when Import opens straight from an Android Share intent before list streams settle).
     * Never sets [ImportUiState.Review.hasEdits].
     */
    fun syncExistingListsForDuplicateDetection(
        editableExistingLists: List<SharedList>,
        existingItemsByListId: Map<String, List<ListItem>>,
    ) {
        val review = _uiState.value as? ImportUiState.Review ?: return
        if (review.isApplying) return

        var changed = false
        val updatedDrafts = review.drafts.map { draft ->
            val next = if (draft.destinationMode == ImportDestinationMode.EXISTING_LIST) {
                ImportReviewReducer.recomputeDuplicates(draft, existingItemsByListId)
            } else if (!review.hasEdits && draft.targetExistingListId == null && editableExistingLists.isNotEmpty()) {
                val normalizedName = ImportDuplicateDetector.normalizeTitle(draft.listName)
                val matchedExisting = if (normalizedName.isNotEmpty()) {
                    editableExistingLists.firstOrNull { existing ->
                        if (ImportDuplicateDetector.normalizeTitle(existing.title) != normalizedName) {
                            false
                        } else {
                            val existingSet = ImportDuplicateDetector.buildNormalizedTitleSet(
                                existingItemsByListId[existing.id].orEmpty(),
                            )
                            draft.items.any { item ->
                                val k = ImportDuplicateDetector.normalizeTitle(item.title)
                                k.isNotEmpty() && k in existingSet
                            }
                        }
                    }
                } else {
                    null
                }
                if (matchedExisting != null) {
                    ImportReviewReducer.recomputeDuplicates(
                        draft = draft.copy(
                            destinationMode = ImportDestinationMode.EXISTING_LIST,
                            targetExistingListId = matchedExisting.id,
                        ),
                        existingItemsByListId = existingItemsByListId,
                    )
                } else {
                    draft
                }
            } else {
                draft
            }
            if (next != draft) changed = true
            next
        }

        if (changed) {
            _uiState.value = review.copy(drafts = updatedDrafts)
        }
    }

    // -------------------------------------------------------------------------
    // Review Screen Editing Actions (Pure In-Memory — Zero Firestore Writes)
    // -------------------------------------------------------------------------

    fun selectListTab(index: Int) {
        val review = _uiState.value as? ImportUiState.Review ?: return
        if (review.isApplying) return
        val safe = index.coerceIn(0, (review.drafts.size - 1).coerceAtLeast(0))
        if (safe != review.activeListIndex) {
            _uiState.value = review.copy(activeListIndex = safe, applyErrorMessage = null)
        }
    }

    fun updateListName(newName: String) {
        mutateActiveDraft(markEdited = true) { draft ->
            draft.copy(
                listName = newName.take(100),
                isRtl = ImportTextUtils.isRtlText(newName),
            )
        }
    }

    fun setDestinationMode(
        mode: ImportDestinationMode,
        editableExistingLists: List<SharedList>,
        existingItemsByListId: Map<String, List<ListItem>>,
    ) {
        mutateActiveDraft(markEdited = true) { draft ->
            val targetId = when (mode) {
                ImportDestinationMode.NEW_LIST -> draft.targetExistingListId
                ImportDestinationMode.EXISTING_LIST -> {
                    draft.targetExistingListId
                        ?.takeIf { id -> editableExistingLists.any { it.id == id } }
                        ?: editableExistingLists.firstOrNull()?.id
                }
            }
            val updated = draft.copy(
                destinationMode = mode,
                targetExistingListId = targetId,
            )
            ImportReviewReducer.recomputeDuplicates(updated, existingItemsByListId)
        }
    }

    fun selectTargetExistingList(
        listId: String,
        existingItemsByListId: Map<String, List<ListItem>>,
    ) {
        mutateActiveDraft(markEdited = true) { draft ->
            val updated = draft.copy(
                destinationMode = ImportDestinationMode.EXISTING_LIST,
                targetExistingListId = listId,
            )
            ImportReviewReducer.recomputeDuplicates(updated, existingItemsByListId)
        }
    }

    fun togglePrivate(isPrivate: Boolean) {
        mutateActiveDraft(markEdited = true) { draft ->
            val adjustedDefaultTag = if (isPrivate && draft.defaultUserTag != ImportUserTag.NONE) {
                ImportUserTag.ME
            } else {
                draft.defaultUserTag
            }
            val adjustedItems = if (isPrivate) {
                draft.items.map { item ->
                    if (item.userTag == ImportUserTag.PARTNER || item.userTag == ImportUserTag.BOTH) {
                        item.copy(userTag = ImportUserTag.ME)
                    } else {
                        item
                    }
                }
            } else {
                draft.items
            }
            draft.copy(
                isPrivate = isPrivate,
                defaultUserTag = adjustedDefaultTag,
                items = adjustedItems,
            )
        }
    }

    fun setDefaultUserTag(tag: ImportUserTag) {
        mutateActiveDraft(markEdited = true) { draft ->
            draft.copy(
                defaultUserTag = tag,
                items = draft.items.map { it.copy(userTag = tag) },
            )
        }
    }

    fun toggleItemIncluded(itemId: String) {
        mutateActiveDraft(markEdited = true) { draft ->
            draft.copy(
                items = draft.items.map { item ->
                    if (item.id == itemId) {
                        item.copy(
                            isIncluded = !item.isIncluded,
                            autoUncheckedAsDuplicate = false,
                        )
                    } else {
                        item
                    }
                },
            )
        }
    }

    fun updateItemTitle(
        itemId: String,
        newTitle: String,
        existingItemsByListId: Map<String, List<ListItem>>,
    ) {
        mutateActiveDraft(markEdited = true) { draft ->
            val updated = draft.copy(
                items = draft.items.map { item ->
                    if (item.id == itemId) {
                        item.copy(
                            title = newTitle.take(200),
                            isRtl = ImportTextUtils.isRtlText(newTitle),
                        )
                    } else {
                        item
                    }
                },
            )
            ImportReviewReducer.recomputeDuplicates(updated, existingItemsByListId)
        }
    }

    fun setItemDate(itemId: String, dueDateMillis: Long?) {
        mutateActiveDraft(markEdited = true) { draft ->
            draft.copy(
                items = draft.items.map { item ->
                    if (item.id == itemId) item.copy(dueDateMillis = dueDateMillis) else item
                },
            )
        }
    }

    fun setItemUserTag(itemId: String, tag: ImportUserTag) {
        mutateActiveDraft(markEdited = true) { draft ->
            draft.copy(
                items = draft.items.map { item ->
                    if (item.id == itemId) item.copy(userTag = tag) else item
                },
            )
        }
    }

    fun toggleItemDone(itemId: String) {
        mutateActiveDraft(markEdited = true) { draft ->
            draft.copy(
                items = draft.items.map { item ->
                    if (item.id == itemId) item.copy(isDone = !item.isDone) else item
                },
            )
        }
    }

    fun deleteItem(itemId: String) {
        mutateActiveDraft(markEdited = true) { draft ->
            draft.copy(items = draft.items.filterNot { it.id == itemId })
        }
    }

    fun moveItem(fromIndex: Int, toIndex: Int) {
        if (fromIndex == toIndex) return
        mutateActiveDraft(markEdited = true) { draft ->
            ImportReviewReducer.moveItem(draft, fromIndex, toIndex)
        }
    }

    // -------------------------------------------------------------------------
    // Bulk Actions
    // -------------------------------------------------------------------------

    fun selectAllItems() {
        mutateActiveDraft(markEdited = true) { draft ->
            ImportReviewReducer.selectAll(draft)
        }
    }

    fun selectNoneItems() {
        mutateActiveDraft(markEdited = true) { draft ->
            ImportReviewReducer.selectNone(draft)
        }
    }

    fun mergeSelectedItems(existingItemsByListId: Map<String, List<ListItem>>) {
        mutateActiveDraft(markEdited = true) { draft ->
            ImportReviewReducer.mergeSelected(draft, existingItemsByListId)
        }
    }

    /**
     * Immediately splits any selected multi-line items. Returns true if at least one item was split;
     * returns false if none of the selected items contain `\n` so the UI can open the Split dialog.
     */
    fun splitSelectedItemsByLine(existingItemsByListId: Map<String, List<ListItem>>): Boolean {
        val review = _uiState.value as? ImportUiState.Review ?: return false
        if (review.isApplying) return false
        val active = review.activeDraft ?: return false
        val (updatedDraft, splitCount) = ImportReviewReducer.splitSelectedByLine(
            draft = active,
            existingItemsByListId = existingItemsByListId,
        )
        if (splitCount == 0) return false
        val updatedDrafts = review.drafts.toMutableList().apply {
            this[review.safeActiveIndex] = updatedDraft
        }
        _uiState.value = review.copy(
            drafts = updatedDrafts,
            hasEdits = true,
            applyErrorMessage = null,
        )
        return true
    }

    fun splitItemWithMultilineText(
        itemId: String,
        multilineText: String,
        existingItemsByListId: Map<String, List<ListItem>>,
    ) {
        mutateActiveDraft(markEdited = true) { draft ->
            ImportReviewReducer.splitItemByLine(
                draft = draft,
                itemId = itemId,
                overrideText = multilineText,
                existingItemsByListId = existingItemsByListId,
            )
        }
    }

    fun addNewItem(
        title: String,
        existingItemsByListId: Map<String, List<ListItem>>,
    ) {
        if (title.isBlank()) return
        mutateActiveDraft(markEdited = true) { draft ->
            ImportReviewReducer.addItem(draft, title, existingItemsByListId)
        }
    }

    fun setDateOnSelectedItems(dueDateMillis: Long?) {
        mutateActiveDraft(markEdited = true) { draft ->
            ImportReviewReducer.setDateOnSelected(draft, dueDateMillis)
        }
    }

    fun setTagOnSelectedItems(tag: ImportUserTag) {
        mutateActiveDraft(markEdited = true) { draft ->
            ImportReviewReducer.setTagOnSelected(draft, tag)
        }
    }

    fun clearApplyError() {
        val review = _uiState.value as? ImportUiState.Review ?: return
        _uiState.value = review.copy(applyErrorMessage = null)
    }

    // -------------------------------------------------------------------------
    // Final Commit ("Apply import") — The ONLY Path That Persists to Firestore
    // -------------------------------------------------------------------------

    fun applyImport(
        listsRepository: ListsRepository,
        sessionData: SessionData,
        existingLists: List<SharedList>,
        existingItemsByListId: Map<String, List<ListItem>>,
        defaultUntitledTitle: String,
        onSuccess: (AppliedImportReceipt) -> Unit,
    ) {
        val review = _uiState.value as? ImportUiState.Review ?: return
        if (review.isApplying) return

        val draftsToApply = review.drafts.filter { it.includedCount > 0 }
        if (draftsToApply.isEmpty()) return

        activeApplyJob?.cancel()
        activeApplyJob = viewModelScope.launch {
            _uiState.value = review.copy(isApplying = true, applyErrorMessage = null)
            try {
                val myUid = sessionData.profile.uid
                val isSoloMode = sessionData.profile.isSoloMode()
                val activeCouple = if (isSoloMode) null else sessionData.couple
                val partnerUid = activeCouple?.otherPartner(myUid)?.uid
                val ownerFirstName = sessionData.profile.firstName
                    .ifBlank { sessionData.profile.displayName.substringBefore(" ") }
                    .ifBlank { "Owner" }

                val commitTargets = mutableListOf<ImportCommitTarget>()

                for (draft in draftsToApply) {
                    val includedItems = draft.items.filter { it.isIncluded && it.title.isNotBlank() }
                    if (includedItems.isEmpty()) continue

                    if (draft.destinationMode == ImportDestinationMode.EXISTING_LIST) {
                        val existing = existingLists.firstOrNull { it.id == draft.targetExistingListId }
                            ?: throw IllegalStateException("Selected target list is no longer available.")
                        val effectiveIsPrivate = existing.isPrivate
                        val startingSort = existingItemsByListId[existing.id]?.maxOfOrNull { it.sortOrder } ?: 0L
                        val specs = includedItems.map { item ->
                            ImportedItemSpec(
                                title = item.title.trim().take(200),
                                isDone = item.isDone,
                                dueDateMillis = item.dueDateMillis,
                                assignedToUids = item.userTag.resolveAssignedUids(
                                    myUid = myUid,
                                    partnerUid = partnerUid,
                                    isPrivate = effectiveIsPrivate,
                                ),
                            )
                        }
                        commitTargets.add(
                            ImportCommitTarget.ExistingList(
                                listId = existing.id,
                                items = specs,
                                startingSortOrder = startingSort,
                            ),
                        )
                    } else {
                        val cleanTitle = draft.listName.trim().ifEmpty { defaultUntitledTitle }.take(100)
                        val effectiveIsPrivate = if (isSoloMode) false else draft.isPrivate
                        val specs = includedItems.map { item ->
                            ImportedItemSpec(
                                title = item.title.trim().take(200),
                                isDone = item.isDone,
                                dueDateMillis = item.dueDateMillis,
                                assignedToUids = item.userTag.resolveAssignedUids(
                                    myUid = myUid,
                                    partnerUid = partnerUid,
                                    isPrivate = effectiveIsPrivate,
                                ),
                            )
                        }
                        commitTargets.add(
                            ImportCommitTarget.NewList(
                                title = cleanTitle,
                                icon = "📥",
                                colorHex = ListColorPresets.DEFAULT_HEX,
                                category = "Other",
                                isPrivate = effectiveIsPrivate,
                                items = specs,
                                startingSortOrder = 0L,
                            ),
                        )
                    }
                }

                val receipt = listsRepository.applyImportTransaction(
                    targets = commitTargets,
                    couple = activeCouple,
                    ownerFirstName = ownerFirstName,
                    ownerMode = sessionData.profile.resolvedMode(),
                ).getOrThrow()

                _uiState.value = ImportUiState.SourcePicker()
                onSuccess(receipt)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val latest = _uiState.value as? ImportUiState.Review ?: review
                _uiState.value = latest.copy(
                    isApplying = false,
                    applyErrorMessage = e.localizedMessage?.takeIf { it.isNotBlank() }
                        ?: "Couldn't apply import. Please try again.",
                )
            }
        }
    }

    fun returnToSourcePicker() {
        activeParseJob?.cancel()
        activeApplyJob?.cancel()
        _uiState.value = ImportUiState.SourcePicker()
    }

    fun cancelAndReset() {
        activeParseJob?.cancel()
        activeApplyJob?.cancel()
        _uiState.value = ImportUiState.SourcePicker()
    }

    private fun emitResult(
        result: ImportParseResult,
        existingLists: List<SharedList> = emptyList(),
        existingItemsByListId: Map<String, List<ListItem>> = emptyMap(),
    ) {
        if (result.lists.isNotEmpty()) {
            val drafts = ImportReviewReducer.fromParseResult(
                result = result,
                existingLists = existingLists,
                existingItemsByListId = existingItemsByListId,
            )
            _uiState.value = ImportUiState.Review(
                drafts = drafts,
                activeListIndex = 0,
                warnings = result.warnings,
                hasEdits = false,
                isApplying = false,
                applyErrorMessage = null,
            )
        } else {
            val primaryReason = result.warnings.firstOrNull()?.reason ?: ImportErrorReason.EMPTY_CONTENT
            _uiState.value = ImportUiState.Error(
                primaryReason = primaryReason,
                warnings = result.warnings,
            )
        }
    }

    private inline fun mutateActiveDraft(
        markEdited: Boolean,
        transform: (ImportReviewListDraft) -> ImportReviewListDraft,
    ) {
        val review = _uiState.value as? ImportUiState.Review ?: return
        if (review.isApplying) return
        val idx = review.safeActiveIndex
        val current = review.drafts.getOrNull(idx) ?: return
        val updated = transform(current)
        if (updated == current) return
        val nextDrafts = review.drafts.toMutableList().apply {
            this[idx] = updated
        }
        _uiState.value = review.copy(
            drafts = nextDrafts,
            hasEdits = review.hasEdits || markEdited,
            applyErrorMessage = null,
        )
    }
}
