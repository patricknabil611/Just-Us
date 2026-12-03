package com.example.ui.screens.home

import androidx.annotation.StringRes
import androidx.compose.runtime.Immutable
import com.example.R
import com.example.data.model.ListItem
import com.example.data.model.SharedList
import com.example.ui.screens.lists.AssigneeFilter
import com.example.ui.screens.lists.ListScopeFilter
import com.example.ui.screens.lists.ListSortOption
import com.example.ui.theme.listColorHueSortKey
import java.util.Calendar
import java.util.Locale

@Immutable
data class HomeListSummary(
    val list: SharedList,
    val items: List<ListItem>,
    val totalCount: Int,
    val doneCount: Int,
    val previewItems: List<ListItem>,
    val remainingPreviewCount: Int,
    val earliestActiveDueMillis: Long?,
) {
    val progressFraction: Float
        get() = if (totalCount == 0) 0f else doneCount.toFloat() / totalCount.toFloat()
}

enum class TimelineBucket(@StringRes val labelRes: Int) {
    OVERDUE(R.string.timeline_bucket_overdue),
    TODAY(R.string.timeline_bucket_today),
    TOMORROW(R.string.timeline_bucket_tomorrow),
    THIS_WEEK(R.string.timeline_bucket_this_week),
    LATER(R.string.timeline_bucket_later),
    NO_DATE(R.string.timeline_bucket_no_date),
}

@Immutable
data class TimelineItemEntry(
    val list: SharedList,
    val item: ListItem,
    val bucket: TimelineBucket,
    val dueMillis: Long?,
)

@Immutable
data class TimelineSection(
    val bucket: TimelineBucket,
    val entries: List<TimelineItemEntry>,
)

@Immutable
data class SearchItemHit(
    val list: SharedList,
    val item: ListItem,
    val matchedInNotes: Boolean,
)

/**
 * Builds immutable per-list summaries used across List, Grid, and Keep views.
 */
fun buildHomeListSummaries(
    lists: List<SharedList>,
    itemsMap: Map<String, List<ListItem>>,
): List<HomeListSummary> {
    return lists.map { list ->
        val items = itemsMap[list.id].orEmpty()
        val doneCount = items.count { it.isDone }
        val activeItems = items.filter { !it.isDone }
        val completedItems = items.filter { it.isDone }
        // Preview up to 5 items for Keep cards: incomplete items first, then completed
        val orderedForPreview = activeItems + completedItems
        val preview = orderedForPreview.take(KEEP_PREVIEW_LIMIT)
        val remaining = (orderedForPreview.size - preview.size).coerceAtLeast(0)
        val earliestDue = activeItems.mapNotNull { it.dueDate?.toDate()?.time }.minOrNull()

        HomeListSummary(
            list = list,
            items = items,
            totalCount = items.size,
            doneCount = doneCount,
            previewItems = preview,
            remainingPreviewCount = remaining,
            earliestActiveDueMillis = earliestDue,
        )
    }
}

/**
 * Applies scope (All / Shared only / Private only / Archived), multi-select category chips,
 * assignee filter (Me / Partner), search query (list title, item title, item notes),
 * and sorting (Recently updated, Name, Due date, Color) while keeping pinned lists at the top.
 */
fun filterAndSortSummaries(
    summaries: List<HomeListSummary>,
    scopeFilter: ListScopeFilter,
    selectedCategories: Set<String>,
    assigneeFilter: AssigneeFilter,
    sortOption: ListSortOption,
    searchQuery: String,
    currentUserId: String,
    partnerUid: String?,
): List<HomeListSummary> {
    val trimmedQuery = searchQuery.trim()
    val hasQuery = trimmedQuery.isNotEmpty()

    val filtered = summaries.filter { summary ->
        val list = summary.list
        val scopeMatch = when (scopeFilter) {
            ListScopeFilter.ALL -> !list.archived
            ListScopeFilter.SHARED -> !list.archived && !list.isPrivate
            ListScopeFilter.PRIVATE -> !list.archived && list.isPrivate
            ListScopeFilter.ARCHIVED -> list.archived
        }
        if (!scopeMatch) return@filter false

        val categoryMatch = selectedCategories.isEmpty() ||
            selectedCategories.any { it.equals(list.category, ignoreCase = true) }
        if (!categoryMatch) return@filter false

        val assigneeMatch = when (assigneeFilter) {
            AssigneeFilter.ANY -> true
            AssigneeFilter.ME -> summary.items.any { item ->
                currentUserId in item.assignedToUids ||
                    (item.assignedToUids.isEmpty() && item.createdByUid == currentUserId)
            }
            AssigneeFilter.PARTNER -> if (partnerUid != null) {
                summary.items.any { item -> partnerUid in item.assignedToUids }
            } else {
                summary.items.any { item ->
                    item.assignedToUids.any { it != currentUserId }
                }
            }
        }
        if (!assigneeMatch) return@filter false

        if (!hasQuery) return@filter true

        list.title.contains(trimmedQuery, ignoreCase = true) ||
            list.category.contains(trimmedQuery, ignoreCase = true) ||
            summary.items.any { item ->
                item.title.contains(trimmedQuery, ignoreCase = true) ||
                    item.notes.contains(trimmedQuery, ignoreCase = true)
            }
    }

    val primaryComparator: Comparator<HomeListSummary> = when (sortOption) {
        ListSortOption.RECENTLY_UPDATED -> compareByDescending<HomeListSummary> {
            it.list.updatedAt?.seconds ?: it.list.createdAt?.seconds ?: 0L
        }
        ListSortOption.NAME -> compareBy<HomeListSummary> {
            it.list.title.lowercase(Locale.getDefault())
        }
        ListSortOption.DUE_DATE -> compareBy<HomeListSummary> {
            it.earliestActiveDueMillis ?: Long.MAX_VALUE
        }.thenByDescending {
            it.list.updatedAt?.seconds ?: 0L
        }
        ListSortOption.COLOR -> compareBy<HomeListSummary> {
            listColorHueSortKey(it.list.colorHex)
        }.thenBy {
            it.list.title.lowercase(Locale.getDefault())
        }
    }

    return filtered.sortedWith(
        compareByDescending<HomeListSummary> { it.list.pinned && !it.list.archived }
            .then(primaryComparator),
    )
}

/**
 * Builds date-grouped Timeline/Agenda sections across all lists matching the active filters.
 */
fun buildTimelineSections(
    summaries: List<HomeListSummary>,
    scopeFilter: ListScopeFilter,
    selectedCategories: Set<String>,
    assigneeFilter: AssigneeFilter,
    searchQuery: String,
    currentUserId: String,
    partnerUid: String?,
    nowMillis: Long = System.currentTimeMillis(),
): List<TimelineSection> {
    val trimmedQuery = searchQuery.trim()
    val hasQuery = trimmedQuery.isNotEmpty()
    val boundaries = computeDayBoundaries(nowMillis)

    val entries = mutableListOf<TimelineItemEntry>()

    for (summary in summaries) {
        val list = summary.list
        val scopeMatch = when (scopeFilter) {
            ListScopeFilter.ALL -> !list.archived
            ListScopeFilter.SHARED -> !list.archived && !list.isPrivate
            ListScopeFilter.PRIVATE -> !list.archived && list.isPrivate
            ListScopeFilter.ARCHIVED -> list.archived
        }
        if (!scopeMatch) continue

        val categoryMatch = selectedCategories.isEmpty() ||
            selectedCategories.any { it.equals(list.category, ignoreCase = true) }
        if (!categoryMatch) continue

        val listTitleMatches = hasQuery && list.title.contains(trimmedQuery, ignoreCase = true)

        for (item in summary.items) {
            val assigneeMatch = when (assigneeFilter) {
                AssigneeFilter.ANY -> true
                AssigneeFilter.ME -> currentUserId in item.assignedToUids ||
                    (item.assignedToUids.isEmpty() && item.createdByUid == currentUserId)
                AssigneeFilter.PARTNER -> if (partnerUid != null) {
                    partnerUid in item.assignedToUids
                } else {
                    item.assignedToUids.any { it != currentUserId }
                }
            }
            if (!assigneeMatch) continue

            if (hasQuery && !listTitleMatches) {
                val itemMatches = item.title.contains(trimmedQuery, ignoreCase = true) ||
                    item.notes.contains(trimmedQuery, ignoreCase = true)
                if (!itemMatches) continue
            }

            val dueMillis = item.dueDate?.toDate()?.time
            val bucket = classifyTimelineBucket(
                dueMillis = dueMillis,
                hasDueTime = item.hasDueTime,
                isDone = item.isDone,
                nowMillis = nowMillis,
                boundaries = boundaries,
            )
            entries.add(
                TimelineItemEntry(
                    list = list,
                    item = item,
                    bucket = bucket,
                    dueMillis = dueMillis,
                ),
            )
        }
    }

    val grouped = entries.groupBy { it.bucket }
    return TimelineBucket.entries.mapNotNull { bucket ->
        val bucketEntries = grouped[bucket].orEmpty()
        if (bucketEntries.isEmpty()) {
            null
        } else {
            val sorted = bucketEntries.sortedWith(
                compareBy<TimelineItemEntry> { it.item.isDone }
                    .thenBy { it.dueMillis ?: Long.MAX_VALUE }
                    .thenBy { it.item.sortOrder },
            )
            TimelineSection(bucket = bucket, entries = sorted)
        }
    }
}

private data class DayBoundaries(
    val startOfToday: Long,
    val startOfTomorrow: Long,
    val startOfDayAfterTomorrow: Long,
    val endOfThisWeek: Long,
)

private fun computeDayBoundaries(nowMillis: Long): DayBoundaries {
    val cal = Calendar.getInstance().apply {
        timeInMillis = nowMillis
        set(Calendar.HOUR_OF_DAY, 0)
        set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
    }
    val startOfToday = cal.timeInMillis
    cal.add(Calendar.DAY_OF_YEAR, 1)
    val startOfTomorrow = cal.timeInMillis
    cal.add(Calendar.DAY_OF_YEAR, 1)
    val startOfDayAfterTomorrow = cal.timeInMillis
    cal.timeInMillis = startOfToday
    cal.add(Calendar.DAY_OF_YEAR, 7)
    val endOfThisWeek = cal.timeInMillis
    return DayBoundaries(
        startOfToday = startOfToday,
        startOfTomorrow = startOfTomorrow,
        startOfDayAfterTomorrow = startOfDayAfterTomorrow,
        endOfThisWeek = endOfThisWeek,
    )
}

private fun classifyTimelineBucket(
    dueMillis: Long?,
    hasDueTime: Boolean,
    isDone: Boolean,
    nowMillis: Long,
    boundaries: DayBoundaries,
): TimelineBucket {
    if (dueMillis == null) return TimelineBucket.NO_DATE
    val isPastDue = if (hasDueTime) {
        dueMillis < nowMillis
    } else {
        dueMillis < boundaries.startOfToday
    }
    return when {
        !isDone && isPastDue -> TimelineBucket.OVERDUE
        dueMillis < boundaries.startOfTomorrow -> TimelineBucket.TODAY
        dueMillis < boundaries.startOfDayAfterTomorrow -> TimelineBucket.TOMORROW
        dueMillis < boundaries.endOfThisWeek -> TimelineBucket.THIS_WEEK
        else -> TimelineBucket.LATER
    }
}

private const val KEEP_PREVIEW_LIMIT = 5
