package com.example.ui.screens.importing

import androidx.compose.runtime.Immutable
import com.example.data.importing.ImportDateDetector
import com.example.data.importing.ImportParseResult
import com.example.data.importing.ImportSourceFormat
import com.example.data.importing.ImportTextUtils
import com.example.data.model.ListItem
import java.util.Locale
import java.util.TimeZone
import java.util.concurrent.atomic.AtomicLong

/**
 * Whether an imported draft creates a brand-new list or appends into an existing list.
 */
enum class ImportDestinationMode {
    NEW_LIST,
    EXISTING_LIST,
}

/**
 * User assignment tag applied at the list header or per-item level during import review.
 */
enum class ImportUserTag {
    ME,
    PARTNER,
    BOTH,
    NONE,
    ;

    fun resolveAssignedUids(
        myUid: String,
        partnerUid: String?,
        isPrivate: Boolean,
    ): List<String> {
        val cleanMyUid = myUid.trim()
        val cleanPartnerUid = partnerUid?.trim()?.takeIf { it.isNotBlank() && it != cleanMyUid }
        return when (this) {
            NONE -> emptyList()
            ME -> if (cleanMyUid.isNotEmpty()) listOf(cleanMyUid) else emptyList()
            PARTNER -> when {
                !isPrivate && cleanPartnerUid != null -> listOf(cleanPartnerUid)
                cleanMyUid.isNotEmpty() -> listOf(cleanMyUid)
                else -> emptyList()
            }
            BOTH -> when {
                !isPrivate && cleanMyUid.isNotEmpty() && cleanPartnerUid != null -> listOf(cleanMyUid, cleanPartnerUid)
                cleanMyUid.isNotEmpty() -> listOf(cleanMyUid)
                else -> emptyList()
            }
        }
    }
}

@Immutable
data class ImportReviewItem(
    val id: String,
    val title: String,
    val isIncluded: Boolean = true,
    val isDone: Boolean = false,
    val dueDateMillis: Long? = null,
    val userTag: ImportUserTag = ImportUserTag.ME,
    val isDuplicate: Boolean = false,
    val autoUncheckedAsDuplicate: Boolean = false,
    val isRtl: Boolean = false,
)

@Immutable
data class ImportReviewListDraft(
    val id: String,
    val listName: String,
    val destinationMode: ImportDestinationMode = ImportDestinationMode.NEW_LIST,
    val targetExistingListId: String? = null,
    val isPrivate: Boolean = false,
    val defaultUserTag: ImportUserTag = ImportUserTag.ME,
    val sourceFormat: ImportSourceFormat,
    val sourceFileName: String? = null,
    val isRtl: Boolean = false,
    val items: List<ImportReviewItem>,
) {
    val includedCount: Int
        get() = items.count { it.isIncluded && it.title.isNotBlank() }

    val selectedCount: Int
        get() = items.count { it.isIncluded }

    val totalCount: Int
        get() = items.size

    val duplicateCount: Int
        get() = items.count { it.isDuplicate }

    val hasAnyMultiLineSelected: Boolean
        get() = items.any { it.isIncluded && it.title.contains('\n') }
}

/**
 * Normalizes English & Arabic item titles for reliable duplicate detection against existing lists.
 */
object ImportDuplicateDetector {

    private val ARABIC_DIACRITICS_REGEX = Regex("[\u064B-\u065F\u0670\u0640]")
    private val NON_ALNUM_REGEX = Regex("""[^\p{L}\p{N}\s]""")
    private val MULTI_SPACE_REGEX = Regex("""\s+""")

    fun normalizeTitle(raw: String): String {
        if (raw.isBlank()) return ""
        val digitsNormalized = ImportTextUtils.normalizeDigits(raw)
        val noDiacritics = ARABIC_DIACRITICS_REGEX.replace(digitsNormalized, "")
        val unifiedArabic = buildString(noDiacritics.length) {
            for (ch in noDiacritics) {
                when (ch) {
                    'أ', 'إ', 'آ', 'ٱ' -> append('ا')
                    'ى' -> append('ي')
                    'ة' -> append('ه')
                    else -> append(ch)
                }
            }
        }
        val cleaned = NON_ALNUM_REGEX.replace(unifiedArabic, " ")
        return MULTI_SPACE_REGEX.replace(cleaned.trim(), " ").lowercase(Locale.ROOT)
    }

    fun buildNormalizedTitleSet(existingItems: List<ListItem>): Set<String> {
        if (existingItems.isEmpty()) return emptySet()
        return existingItems
            .map { normalizeTitle(it.title) }
            .filter { it.isNotEmpty() }
            .toHashSet()
    }

    /**
     * Marks items matching [existingNormalizedTitles] as duplicates and unchecks newly detected
     * duplicates by default, while preserving manual user overrides and restoring auto-unchecked
     * items when they are no longer duplicates (e.g. switching destination back to New list).
     */
    fun applyDuplicateDetection(
        items: List<ImportReviewItem>,
        existingNormalizedTitles: Set<String>,
    ): List<ImportReviewItem> {
        if (items.isEmpty()) return items
        return items.map { item ->
            val key = normalizeTitle(item.title)
            val matchesExisting = key.isNotEmpty() && key in existingNormalizedTitles
            when {
                matchesExisting && !item.isDuplicate -> item.copy(
                    isDuplicate = true,
                    isIncluded = false,
                    autoUncheckedAsDuplicate = true,
                )
                !matchesExisting && item.isDuplicate -> item.copy(
                    isDuplicate = false,
                    isIncluded = if (item.autoUncheckedAsDuplicate) true else item.isIncluded,
                    autoUncheckedAsDuplicate = false,
                )
                else -> item
            }
        }
    }
}

/**
 * Pure, deterministic state transformations for the Import Review screen.
 * Isolated here so every bulk operation, reorder, split/merge, and duplicate rule is JVM unit-tested.
 */
object ImportReviewReducer {

    private val idCounter = AtomicLong(1L)

    private fun nextId(prefix: String): String = "${prefix}_${idCounter.getAndIncrement()}"

    fun fromParseResult(
        result: ImportParseResult,
        defaultUserTag: ImportUserTag = ImportUserTag.ME,
        existingLists: List<com.example.data.model.SharedList> = emptyList(),
        existingItemsByListId: Map<String, List<ListItem>> = emptyMap(),
    ): List<ImportReviewListDraft> {
        return result.lists.map { parsedList ->
            val baseDraft = ImportReviewListDraft(
                id = nextId("draft"),
                listName = parsedList.title,
                destinationMode = ImportDestinationMode.NEW_LIST,
                targetExistingListId = null,
                isPrivate = false,
                defaultUserTag = defaultUserTag,
                sourceFormat = parsedList.sourceFormat,
                sourceFileName = parsedList.sourceFileName,
                isRtl = parsedList.isRtl,
                items = parsedList.items.map { parsedItem ->
                    ImportReviewItem(
                        id = nextId("item"),
                        title = parsedItem.title,
                        isIncluded = true,
                        isDone = parsedItem.isChecked,
                        dueDateMillis = parsedItem.suggestedDateMillis,
                        userTag = defaultUserTag,
                        isDuplicate = false,
                        autoUncheckedAsDuplicate = false,
                        isRtl = parsedItem.isRtl,
                    )
                },
            )

            // If the user is re-importing a file whose list name already exists AND has overlapping
            // items, default destination to that existing list so duplicates are immediately flagged
            // and unchecked (user can still switch back to "New list" in 1 tap).
            val normalizedImportedName = ImportDuplicateDetector.normalizeTitle(parsedList.title)
            val matchedExisting = if (normalizedImportedName.isNotEmpty() && existingLists.isNotEmpty()) {
                existingLists.firstOrNull { existing ->
                    ImportDuplicateDetector.normalizeTitle(existing.title) == normalizedImportedName &&
                        hasAnyOverlappingItem(baseDraft.items, existingItemsByListId[existing.id].orEmpty())
                }
            } else {
                null
            }

            if (matchedExisting != null) {
                recomputeDuplicates(
                    draft = baseDraft.copy(
                        destinationMode = ImportDestinationMode.EXISTING_LIST,
                        targetExistingListId = matchedExisting.id,
                    ),
                    existingItemsByListId = existingItemsByListId,
                )
            } else {
                baseDraft
            }
        }
    }

    private fun hasAnyOverlappingItem(
        importedItems: List<ImportReviewItem>,
        existingItems: List<ListItem>,
    ): Boolean {
        if (importedItems.isEmpty() || existingItems.isEmpty()) return false
        val existingSet = ImportDuplicateDetector.buildNormalizedTitleSet(existingItems)
        if (existingSet.isEmpty()) return false
        return importedItems.any { item ->
            val key = ImportDuplicateDetector.normalizeTitle(item.title)
            key.isNotEmpty() && key in existingSet
        }
    }

    fun recomputeDuplicates(
        draft: ImportReviewListDraft,
        existingItemsByListId: Map<String, List<ListItem>>,
    ): ImportReviewListDraft {
        val targetTitles = if (
            draft.destinationMode == ImportDestinationMode.EXISTING_LIST &&
            !draft.targetExistingListId.isNullOrBlank()
        ) {
            ImportDuplicateDetector.buildNormalizedTitleSet(
                existingItemsByListId[draft.targetExistingListId].orEmpty(),
            )
        } else {
            emptySet()
        }
        return draft.copy(
            items = ImportDuplicateDetector.applyDuplicateDetection(draft.items, targetTitles),
        )
    }

    fun selectAll(draft: ImportReviewListDraft): ImportReviewListDraft {
        return draft.copy(
            items = draft.items.map { item ->
                item.copy(isIncluded = true, autoUncheckedAsDuplicate = false)
            },
        )
    }

    fun selectNone(draft: ImportReviewListDraft): ImportReviewListDraft {
        return draft.copy(
            items = draft.items.map { item ->
                item.copy(isIncluded = false, autoUncheckedAsDuplicate = false)
            },
        )
    }

    /**
     * Merges all currently included items (>= 2) into one combined item at the first selected
     * position, joining non-blank lines with `\n` so the merged item can also be split back later.
     */
    fun mergeSelected(
        draft: ImportReviewListDraft,
        existingItemsByListId: Map<String, List<ListItem>> = emptyMap(),
    ): ImportReviewListDraft {
        val selected = draft.items.filter { it.isIncluded }
        if (selected.size < 2) return draft

        val firstIndex = draft.items.indexOfFirst { it.isIncluded }
        val mergedTitle = selected
            .map { it.title.trim() }
            .filter { it.isNotEmpty() }
            .joinToString(separator = "\n")
        if (mergedTitle.isEmpty()) return draft

        val mergedItem = ImportReviewItem(
            id = selected.first().id,
            title = mergedTitle,
            isIncluded = true,
            isDone = selected.all { it.isDone },
            dueDateMillis = selected.firstNotNullOfOrNull { it.dueDateMillis },
            userTag = selected.first().userTag,
            isDuplicate = false,
            autoUncheckedAsDuplicate = false,
            isRtl = ImportTextUtils.isRtlText(mergedTitle),
        )

        val remaining = mutableListOf<ImportReviewItem>()
        var inserted = false
        draft.items.forEachIndexed { idx, item ->
            if (idx == firstIndex) {
                remaining.add(mergedItem)
                inserted = true
            } else if (!item.isIncluded) {
                remaining.add(item)
            }
        }
        if (!inserted) remaining.add(mergedItem)

        return recomputeDuplicates(draft.copy(items = remaining), existingItemsByListId)
    }

    /**
     * Splits a single item (using [overrideText] if edited in the split dialog) into one item per
     * non-blank line, preserving tag/done state and re-running date & RTL detection per line.
     */
    fun splitItemByLine(
        draft: ImportReviewListDraft,
        itemId: String,
        overrideText: String? = null,
        existingItemsByListId: Map<String, List<ListItem>> = emptyMap(),
        referenceNowMillis: Long = System.currentTimeMillis(),
        timeZone: TimeZone = TimeZone.getDefault(),
    ): ImportReviewListDraft {
        val index = draft.items.indexOfFirst { it.id == itemId }
        if (index == -1) return draft
        val source = draft.items[index]
        val rawText = overrideText ?: source.title
        val lines = rawText
            .replace("\r\n", "\n")
            .replace('\r', '\n')
            .split('\n')
            .map { it.trim() }
            .filter { it.isNotEmpty() }
        if (lines.size < 2) return draft

        val replacements = lines.mapIndexed { lineIdx, line ->
            val detected = ImportDateDetector.detectDate(line, referenceNowMillis, timeZone)
            ImportReviewItem(
                id = if (lineIdx == 0) source.id else nextId("item"),
                title = line,
                isIncluded = source.isIncluded,
                isDone = source.isDone,
                dueDateMillis = detected?.epochMillis ?: source.dueDateMillis,
                userTag = source.userTag,
                isDuplicate = false,
                autoUncheckedAsDuplicate = false,
                isRtl = ImportTextUtils.isRtlText(line),
            )
        }

        val updated = draft.items.toMutableList()
        updated.removeAt(index)
        updated.addAll(index, replacements)
        return recomputeDuplicates(draft.copy(items = updated), existingItemsByListId)
    }

    /**
     * Splits every currently included item that already contains line breaks (`\n`).
     * Returns the updated draft and the count of items that were split.
     */
    fun splitSelectedByLine(
        draft: ImportReviewListDraft,
        existingItemsByListId: Map<String, List<ListItem>> = emptyMap(),
        referenceNowMillis: Long = System.currentTimeMillis(),
        timeZone: TimeZone = TimeZone.getDefault(),
    ): Pair<ImportReviewListDraft, Int> {
        var splitCount = 0
        val out = mutableListOf<ImportReviewItem>()
        for (item in draft.items) {
            if (item.isIncluded && item.title.contains('\n')) {
                val lines = item.title
                    .replace("\r\n", "\n")
                    .replace('\r', '\n')
                    .split('\n')
                    .map { it.trim() }
                    .filter { it.isNotEmpty() }
                if (lines.size >= 2) {
                    splitCount += 1
                    lines.forEachIndexed { lineIdx, line ->
                        val detected = ImportDateDetector.detectDate(line, referenceNowMillis, timeZone)
                        out.add(
                            ImportReviewItem(
                                id = if (lineIdx == 0) item.id else nextId("item"),
                                title = line,
                                isIncluded = item.isIncluded,
                                isDone = item.isDone,
                                dueDateMillis = detected?.epochMillis ?: item.dueDateMillis,
                                userTag = item.userTag,
                                isDuplicate = false,
                                autoUncheckedAsDuplicate = false,
                                isRtl = ImportTextUtils.isRtlText(line),
                            ),
                        )
                    }
                    continue
                }
            }
            out.add(item)
        }
        if (splitCount == 0) return draft to 0
        return recomputeDuplicates(draft.copy(items = out), existingItemsByListId) to splitCount
    }

    fun addItem(
        draft: ImportReviewListDraft,
        rawTitle: String,
        existingItemsByListId: Map<String, List<ListItem>> = emptyMap(),
        referenceNowMillis: Long = System.currentTimeMillis(),
        timeZone: TimeZone = TimeZone.getDefault(),
    ): ImportReviewListDraft {
        val clean = rawTitle.trim()
        if (clean.isEmpty()) return draft
        val detected = ImportDateDetector.detectDate(clean, referenceNowMillis, timeZone)
        val newItem = ImportReviewItem(
            id = nextId("item"),
            title = clean,
            isIncluded = true,
            isDone = false,
            dueDateMillis = detected?.epochMillis,
            userTag = draft.defaultUserTag,
            isDuplicate = false,
            autoUncheckedAsDuplicate = false,
            isRtl = ImportTextUtils.isRtlText(clean),
        )
        return recomputeDuplicates(draft.copy(items = draft.items + newItem), existingItemsByListId)
    }

    fun setDateOnSelected(
        draft: ImportReviewListDraft,
        dueDateMillis: Long?,
    ): ImportReviewListDraft {
        return draft.copy(
            items = draft.items.map { item ->
                if (item.isIncluded) item.copy(dueDateMillis = dueDateMillis) else item
            },
        )
    }

    fun setTagOnSelected(
        draft: ImportReviewListDraft,
        tag: ImportUserTag,
    ): ImportReviewListDraft {
        return draft.copy(
            items = draft.items.map { item ->
                if (item.isIncluded) item.copy(userTag = tag) else item
            },
        )
    }

    fun moveItem(
        draft: ImportReviewListDraft,
        fromIndex: Int,
        toIndex: Int,
    ): ImportReviewListDraft {
        if (fromIndex == toIndex) return draft
        if (fromIndex !in draft.items.indices || toIndex !in draft.items.indices) return draft
        val mutable = draft.items.toMutableList()
        val moved = mutable.removeAt(fromIndex)
        mutable.add(toIndex, moved)
        return draft.copy(items = mutable)
    }
}
