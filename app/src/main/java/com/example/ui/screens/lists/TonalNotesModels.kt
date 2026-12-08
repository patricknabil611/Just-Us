package com.example.ui.screens.lists

import androidx.annotation.StringRes
import androidx.compose.runtime.Immutable
import com.example.R
import com.example.data.model.ListItem

/**
 * Instant filter chips displayed beneath the Tonal Notes header.
 */
enum class TonalNotesFilter(@StringRes val labelRes: Int) {
    ALL(R.string.tonal_filter_all),
    YOU(R.string.tonal_filter_you),
    PARTNER(R.string.tonal_filter_partner),
    DONE(R.string.tonal_filter_done),
}

/**
 * Sort options available in the Tonal Notes overflow menu.
 */
enum class TonalNotesSort(@StringRes val labelRes: Int) {
    MANUAL(R.string.tonal_sort_manual),
    BY_DATE(R.string.tonal_sort_by_date),
    BY_PERSON(R.string.tonal_sort_by_person),
    UNCHECKED_FIRST(R.string.tonal_sort_unchecked_first),
}

/**
 * Assignment bucket used to resolve tonal row tints and filter matching.
 */
enum class TonalAssigneeKind {
    NONE,
    YOU,
    PARTNER,
    BOTH,
}

/**
 * Resolved UI row representation with 1-level parent/child hierarchy derived from
 * existing ListItem fields (zero Firestore schema changes).
 */
@Immutable
data class TonalDisplayItem(
    val item: ListItem,
    val parentId: String?,
    val isSubItem: Boolean,
    val childIds: List<String> = emptyList(),
    val allChildrenDone: Boolean = false,
)

/**
 * Snapshot recorded for the keyboard toolbar Undo button.
 */
@Immutable
data class TonalUndoSnapshot(
    val itemId: String,
    val previousItem: ListItem,
)

/**
 * Pure, deterministic helpers for Tonal Notes:
 * - 1-level sub-item persistence encoded cleanly in `ListItem.notes` with a stripped header tag
 *   (`[[sub:<parentId>]]`) so sub-items sync across devices without altering the data model or rules.
 * - Grouping sub-items with their parent during display and drag-to-reorder.
 * - Detecting when all sub-items of an active parent are done.
 * - Multi-line paste splitting with bullet/checkbox/number stripping.
 * - Instant filtering and sorting.
 */
object TonalNotesHelpers {

    private const val SUB_PREFIX = "[[sub:"
    private const val SUB_SUFFIX = "]]"
    private val SUB_HEADER_REGEX = Regex("""^\[\[sub:([A-Za-z0-9_\-]+)]]\n?""")

    private val PASTE_MARKER_REGEX = Regex(
        """^\s*(?:[-*•●◦▪▫▸▹‣⁃–—]\s+|\[[ xX✓✔]?]\s*|[☐☑✅✓✔□■◻◼]\s*|\(?\d{1,3}[.)]\s+|[٠-٩]{1,3}[.)]\s+)""",
    )

    /**
     * Extracts the parent item ID if [notes] encodes a 1-level sub-item link, or null for top-level items.
     */
    fun extractParentId(notes: String): String? {
        val match = SUB_HEADER_REGEX.find(notes) ?: return null
        return match.groupValues.getOrNull(1)?.takeIf { it.isNotBlank() }
    }

    /**
     * Returns the human-readable notes text with any internal sub-item header stripped.
     */
    fun stripParentMarker(notes: String): String {
        return SUB_HEADER_REGEX.replaceFirst(notes, "")
    }

    /**
     * Encodes [parentId] (or removes it when null) into [existingNotes] while preserving user notes.
     */
    fun withParentId(existingNotes: String, parentId: String?): String {
        val cleanNotes = stripParentMarker(existingNotes).trim()
        if (parentId.isNullOrBlank()) return cleanNotes
        val header = "$SUB_PREFIX$parentId$SUB_SUFFIX"
        return if (cleanNotes.isEmpty()) {
            header
        } else {
            "$header\n$cleanNotes".take(2000)
        }
    }

    /**
     * Resolves the tonal assignment tint category for [item].
     */
    fun resolveAssigneeKind(
        item: ListItem,
        currentUserId: String,
        partnerUid: String?,
    ): TonalAssigneeKind {
        val assigned = item.assignedToUids
        if (assigned.isEmpty()) return TonalAssigneeKind.NONE
        val hasYou = currentUserId.isNotBlank() && currentUserId in assigned
        val hasPartner = if (!partnerUid.isNullOrBlank()) {
            partnerUid in assigned
        } else {
            assigned.any { it != currentUserId }
        }
        return when {
            hasYou && hasPartner -> TonalAssigneeKind.BOTH
            hasYou -> TonalAssigneeKind.YOU
            hasPartner -> TonalAssigneeKind.PARTNER
            else -> TonalAssigneeKind.NONE
        }
    }

    /**
     * Builds the ordered, 1-level hierarchical display list for active items.
     * Sub-items are attached immediately beneath their parent (if their parent is present in
     * [activeItems]); orphan sub-items whose parent was completed/deleted gracefully render top-level.
     */
    fun buildHierarchy(
        activeItems: List<ListItem>,
        allItems: List<ListItem>,
        sort: TonalNotesSort,
        currentUserId: String,
        partnerUid: String?,
    ): List<TonalDisplayItem> {
        val activeById = activeItems.associateBy { it.id }
        val allChildrenByParent = mutableMapOf<String, MutableList<ListItem>>()
        for (item in allItems) {
            val pid = extractParentId(item.notes)
            if (pid != null && pid != item.id && pid in activeById) {
                // Enforce strict 1-level: parent cannot itself be a sub-item of an active item
                val parentItem = activeById[pid]
                if (parentItem != null && extractParentId(parentItem.notes) == null) {
                    allChildrenByParent.getOrPut(pid) { mutableListOf() }.add(item)
                }
            }
        }

        val activeChildrenByParent = mutableMapOf<String, MutableList<ListItem>>()
        val topLevel = mutableListOf<ListItem>()
        for (item in activeItems) {
            val pid = extractParentId(item.notes)
            val parentItem = if (pid != null && pid != item.id) activeById[pid] else null
            val validParent = parentItem != null && extractParentId(parentItem.notes) == null
            if (validParent && pid != null) {
                activeChildrenByParent.getOrPut(pid) { mutableListOf() }.add(item)
            } else {
                topLevel.add(item)
            }
        }

        val sortedTop = sortItems(topLevel, sort, currentUserId, partnerUid)
        val result = mutableListOf<TonalDisplayItem>()
        for (parent in sortedTop) {
            val activeKids = sortItems(
                activeChildrenByParent[parent.id].orEmpty(),
                sort,
                currentUserId,
                partnerUid,
            )
            val allKids = allChildrenByParent[parent.id].orEmpty()
            val allKidsDone = allKids.isNotEmpty() && allKids.all { it.isDone } && !parent.isDone
            result.add(
                TonalDisplayItem(
                    item = parent,
                    parentId = null,
                    isSubItem = false,
                    childIds = activeKids.map { it.id },
                    allChildrenDone = allKidsDone,
                ),
            )
            for (kid in activeKids) {
                result.add(
                    TonalDisplayItem(
                        item = kid,
                        parentId = parent.id,
                        isSubItem = true,
                    ),
                )
            }
        }
        return result
    }

    /**
     * Accurate filter matching with explicit [currentUserId] and [partnerUid].
     */
    fun filterActiveRows(
        rows: List<TonalDisplayItem>,
        filter: TonalNotesFilter,
        currentUserId: String,
        partnerUid: String?,
    ): List<TonalDisplayItem> {
        return when (filter) {
            TonalNotesFilter.ALL -> rows
            TonalNotesFilter.DONE -> emptyList()
            TonalNotesFilter.YOU, TonalNotesFilter.PARTNER -> {
                val directMatches = rows.filter { row ->
                    val kind = resolveAssigneeKind(row.item, currentUserId, partnerUid)
                    if (filter == TonalNotesFilter.YOU) {
                        kind == TonalAssigneeKind.YOU || kind == TonalAssigneeKind.BOTH
                    } else {
                        kind == TonalAssigneeKind.PARTNER || kind == TonalAssigneeKind.BOTH
                    }
                }.map { it.item.id }.toSet()

                val neededParentIds = rows
                    .filter { it.item.id in directMatches && it.parentId != null }
                    .mapNotNull { it.parentId }
                    .toSet()

                rows.filter { row ->
                    row.item.id in directMatches || row.item.id in neededParentIds
                }
            }
        }
    }

    /**
     * Filters completed items according to the active chip.
     */
    fun filterCompletedItems(
        completedItems: List<ListItem>,
        filter: TonalNotesFilter,
        currentUserId: String,
        partnerUid: String?,
    ): List<ListItem> {
        return when (filter) {
            TonalNotesFilter.ALL, TonalNotesFilter.DONE -> completedItems
            TonalNotesFilter.YOU -> completedItems.filter { item ->
                val kind = resolveAssigneeKind(item, currentUserId, partnerUid)
                kind == TonalAssigneeKind.YOU || kind == TonalAssigneeKind.BOTH
            }
            TonalNotesFilter.PARTNER -> completedItems.filter { item ->
                val kind = resolveAssigneeKind(item, currentUserId, partnerUid)
                kind == TonalAssigneeKind.PARTNER || kind == TonalAssigneeKind.BOTH
            }
        }
    }

    /**
     * Sorts a flat list of items using [sort].
     */
    fun sortItems(
        items: List<ListItem>,
        sort: TonalNotesSort,
        currentUserId: String,
        partnerUid: String?,
    ): List<ListItem> {
        return when (sort) {
            TonalNotesSort.MANUAL -> items
            TonalNotesSort.UNCHECKED_FIRST -> items.sortedWith(
                compareBy<ListItem> { it.isDone }
                    .thenBy { it.sortOrder },
            )
            TonalNotesSort.BY_DATE -> items.sortedWith(
                compareBy<ListItem> { it.dueDate == null }
                    .thenBy { it.dueDate?.seconds ?: Long.MAX_VALUE }
                    .thenBy { it.sortOrder },
            )
            TonalNotesSort.BY_PERSON -> items.sortedWith(
                compareBy<ListItem> { item ->
                    when (resolveAssigneeKind(item, currentUserId, partnerUid)) {
                        TonalAssigneeKind.YOU -> 0
                        TonalAssigneeKind.BOTH -> 1
                        TonalAssigneeKind.PARTNER -> 2
                        TonalAssigneeKind.NONE -> 3
                    }
                }.thenBy { it.sortOrder },
            )
        }
    }

    /**
     * Finds the nearest preceding top-level parent item ID that [targetItemId] can indent under.
     * Returns null if [targetItemId] is already a sub-item, already has children of its own,
     * or has no preceding top-level item.
     */
    fun findIndentParentId(
        displayRows: List<TonalDisplayItem>,
        targetItemId: String,
    ): String? {
        val index = displayRows.indexOfFirst { it.item.id == targetItemId }
        if (index <= 0) return null
        val target = displayRows[index]
        if (target.isSubItem) return null
        if (target.childIds.isNotEmpty()) return null
        for (i in (index - 1) downTo 0) {
            val candidate = displayRows[i]
            if (!candidate.isSubItem) {
                return candidate.item.id
            }
        }
        return null
    }

    /**
     * Moves a dragged item (and, if it is a parent, ALL of its contiguous sub-items as one unit)
     * up or down by one logical sibling block in [orderedItems].
     *
     * Returns the updated flat list of [ListItem]s, or null if no move is possible in [direction].
     * [direction] > 0 moves down; [direction] < 0 moves up.
     */
    fun moveUnitInOrder(
        orderedItems: List<ListItem>,
        draggedItemId: String,
        direction: Int,
    ): List<ListItem>? {
        if (direction == 0 || orderedItems.size < 2) return null
        val activeIds = orderedItems.map { it.id }.toSet()
        val isTopLevel: (ListItem) -> Boolean = { item ->
            val pid = extractParentId(item.notes)
            pid == null || pid !in activeIds || pid == item.id
        }

        val draggedIdx = orderedItems.indexOfFirst { it.id == draggedItemId }
        if (draggedIdx == -1) return null
        val dragged = orderedItems[draggedIdx]

        if (!isTopLevel(dragged)) {
            // Sub-item: reorder only within its parent's contiguous child range
            val pid = extractParentId(dragged.notes) ?: return null
            val targetIdx = draggedIdx + if (direction > 0) 1 else -1
            if (targetIdx !in orderedItems.indices) return null
            val neighbor = orderedItems[targetIdx]
            if (extractParentId(neighbor.notes) != pid) return null
            val mutable = orderedItems.toMutableList()
            mutable.removeAt(draggedIdx)
            mutable.add(targetIdx, dragged)
            return mutable
        }

        // Top-level item: group every contiguous block (parent + its sub-items)
        val blocks = mutableListOf<List<ListItem>>()
        var i = 0
        while (i < orderedItems.size) {
            val head = orderedItems[i]
            val block = mutableListOf(head)
            var j = i + 1
            while (j < orderedItems.size && extractParentId(orderedItems[j].notes) == head.id) {
                block.add(orderedItems[j])
                j++
            }
            blocks.add(block)
            i = j
        }

        val blockIndex = blocks.indexOfFirst { it.first().id == draggedItemId }
        if (blockIndex == -1) return null
        val targetBlockIndex = blockIndex + if (direction > 0) 1 else -1
        if (targetBlockIndex !in blocks.indices) return null

        val movedBlock = blocks.removeAt(blockIndex)
        blocks.add(targetBlockIndex, movedBlock)
        return blocks.flatten()
    }

    /**
     * Splits pasted multi-line text into clean item titles, stripping bullets, checkboxes,
     * and list numbering (Latin & Arabic-Indic digits). Returns empty list if single-line.
     */
    fun splitPastedLines(rawText: String): List<String> {
        if (!rawText.contains('\n') && !rawText.contains('\r')) return emptyList()
        return rawText
            .replace("\r\n", "\n")
            .replace('\r', '\n')
            .split('\n')
            .mapNotNull { line ->
                var cleaned = line.trim()
                // Strip up to two leading markers (e.g. "- [ ] Milk")
                repeat(2) {
                    cleaned = PASTE_MARKER_REGEX.replaceFirst(cleaned, "").trim()
                }
                cleaned.take(200).takeIf { it.isNotEmpty() }
            }
    }

    /**
     * Computes a fractional/midpoint sortOrder to insert a new item immediately after [afterIndex]
     * in [orderedActiveItems], or appends at the end if [afterIndex] is out of bounds.
     */
    fun computeInsertSortOrder(
        orderedActiveItems: List<ListItem>,
        afterIndex: Int,
        step: Long = 1000L,
    ): Long {
        if (orderedActiveItems.isEmpty()) return step
        if (afterIndex < 0) return (orderedActiveItems.first().sortOrder - step).coerceAtLeast(1L)
        if (afterIndex >= orderedActiveItems.lastIndex) {
            return (orderedActiveItems.maxOf { it.sortOrder }) + step
        }
        val prev = orderedActiveItems[afterIndex].sortOrder
        val next = orderedActiveItems[afterIndex + 1].sortOrder
        return if (next - prev > 1L) {
            prev + (next - prev) / 2L
        } else {
            prev + 1L
        }
    }
}
