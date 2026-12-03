package com.example

import com.example.data.model.ListItem
import com.example.data.model.SharedList
import com.example.ui.screens.home.TimelineBucket
import com.example.ui.screens.home.buildHomeListSummaries
import com.example.ui.screens.home.buildTimelineSections
import com.example.ui.screens.home.filterAndSortSummaries
import com.example.ui.screens.lists.AssigneeFilter
import com.example.ui.screens.lists.ListScopeFilter
import com.example.ui.screens.lists.ListSortOption
import com.google.firebase.Timestamp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar
import java.util.Date

class HomeModelsTest {

    private val meUid = "uid_me"
    private val partnerUid = "uid_partner"

    private fun tsAt(year: Int, month: Int, day: Int, hour: Int = 10, minute: Int = 0): Timestamp {
        val cal = Calendar.getInstance().apply {
            set(year, month, day, hour, minute, 0)
            set(Calendar.MILLISECOND, 0)
        }
        return Timestamp(Date(cal.timeInMillis))
    }

    @Test
    fun keepPreviewShowsFirstFiveItemsActiveFirstAndTracksRemaining() {
        val list = SharedList(id = "l1", title = "Groceries", category = "Groceries")
        val items = (1..7).map { i ->
            ListItem(
                id = "i$i",
                title = "Item $i",
                isDone = i <= 2,
                sortOrder = i * 1000L,
            )
        }

        val summaries = buildHomeListSummaries(listOf(list), mapOf("l1" to items))
        val summary = summaries.single()

        assertEquals(7, summary.totalCount)
        assertEquals(2, summary.doneCount)
        assertEquals(5, summary.previewItems.size)
        assertEquals(2, summary.remainingPreviewCount)
        assertTrue(summary.previewItems.all { !it.isDone })
    }

    @Test
    fun multiSelectCategoriesExtraFiltersSearchAndSortWorkTogether() {
        val listA = SharedList(
            id = "a",
            title = "Weekend Trip",
            category = "Travel",
            colorHex = "#2F5BEA",
            isPrivate = false,
            pinned = false,
            updatedAt = Timestamp(100, 0),
        )
        val listB = SharedList(
            id = "b",
            title = "Surprise Gift",
            category = "Gifts",
            colorHex = "#FF6FA5",
            isPrivate = true,
            pinned = true,
            updatedAt = Timestamp(50, 0),
        )
        val listC = SharedList(
            id = "c",
            title = "Alpha Pantry",
            category = "Groceries",
            colorHex = "#1E9E6B",
            isPrivate = false,
            pinned = false,
            updatedAt = Timestamp(200, 0),
        )

        val itemsMap = mapOf(
            "a" to listOf(
                ListItem(id = "i1", title = "Book hotel", notes = "Check balcony view", assignedToUids = listOf(partnerUid)),
            ),
            "b" to listOf(
                ListItem(id = "i2", title = "Order watch", notes = "Wrap nicely", assignedToUids = listOf(meUid)),
            ),
            "c" to listOf(
                ListItem(id = "i3", title = "Oat milk", notes = "", assignedToUids = listOf(meUid, partnerUid)),
            ),
        )

        val summaries = buildHomeListSummaries(listOf(listA, listB, listC), itemsMap)

        // Multi-select categories: Travel + Gifts
        val multiCat = filterAndSortSummaries(
            summaries = summaries,
            scopeFilter = ListScopeFilter.ALL,
            selectedCategories = setOf("Travel", "Gifts"),
            assigneeFilter = AssigneeFilter.ANY,
            sortOption = ListSortOption.NAME,
            searchQuery = "",
            currentUserId = meUid,
            partnerUid = partnerUid,
        )
        // Pinned list stays on top even when sorted by Name
        assertEquals(listOf("b", "a"), multiCat.map { it.list.id })

        // Private only
        val privateOnly = filterAndSortSummaries(
            summaries = summaries,
            scopeFilter = ListScopeFilter.PRIVATE,
            selectedCategories = emptySet(),
            assigneeFilter = AssigneeFilter.ANY,
            sortOption = ListSortOption.RECENTLY_UPDATED,
            searchQuery = "",
            currentUserId = meUid,
            partnerUid = partnerUid,
        )
        assertEquals(listOf("b"), privateOnly.map { it.list.id })

        // Assigned to partner
        val partnerAssigned = filterAndSortSummaries(
            summaries = summaries,
            scopeFilter = ListScopeFilter.ALL,
            selectedCategories = emptySet(),
            assigneeFilter = AssigneeFilter.PARTNER,
            sortOption = ListSortOption.NAME,
            searchQuery = "",
            currentUserId = meUid,
            partnerUid = partnerUid,
        )
        assertEquals(listOf("c", "a"), partnerAssigned.map { it.list.id })

        // Search inside item notes
        val noteSearch = filterAndSortSummaries(
            summaries = summaries,
            scopeFilter = ListScopeFilter.ALL,
            selectedCategories = emptySet(),
            assigneeFilter = AssigneeFilter.ANY,
            sortOption = ListSortOption.RECENTLY_UPDATED,
            searchQuery = "balcony",
            currentUserId = meUid,
            partnerUid = partnerUid,
        )
        assertEquals(listOf("a"), noteSearch.map { it.list.id })
    }

    @Test
    fun timelineGroupsItemsIntoAllSixBuckets() {
        // Anchor "now" at 2026-06-10 12:00
        val nowMillis = tsAt(2026, Calendar.JUNE, 10, 12, 0).toDate().time
        val list = SharedList(id = "l1", title = "Home", category = "Home")
        val items = listOf(
            ListItem(id = "overdue", title = "Pay bill", dueDate = tsAt(2026, Calendar.JUNE, 9, 9, 0), hasDueTime = true),
            ListItem(id = "today", title = "Call dentist", dueDate = tsAt(2026, Calendar.JUNE, 10, 15, 0), hasDueTime = true),
            ListItem(id = "tomorrow", title = "Pick up dry cleaning", dueDate = tsAt(2026, Calendar.JUNE, 11, 10, 0), hasDueTime = false),
            ListItem(id = "week", title = "Date night", dueDate = tsAt(2026, Calendar.JUNE, 14, 19, 0), hasDueTime = true),
            ListItem(id = "later", title = "Renew passport", dueDate = tsAt(2026, Calendar.JULY, 5, 10, 0), hasDueTime = false),
            ListItem(id = "nodate", title = "Organize closet", dueDate = null, hasDueTime = false),
        )

        val summaries = buildHomeListSummaries(listOf(list), mapOf("l1" to items))
        val sections = buildTimelineSections(
            summaries = summaries,
            scopeFilter = ListScopeFilter.ALL,
            selectedCategories = emptySet(),
            assigneeFilter = AssigneeFilter.ANY,
            searchQuery = "",
            currentUserId = meUid,
            partnerUid = partnerUid,
            nowMillis = nowMillis,
        )

        assertEquals(
            listOf(
                TimelineBucket.OVERDUE,
                TimelineBucket.TODAY,
                TimelineBucket.TOMORROW,
                TimelineBucket.THIS_WEEK,
                TimelineBucket.LATER,
                TimelineBucket.NO_DATE,
            ),
            sections.map { it.bucket },
        )
        assertEquals("overdue", sections[0].entries.single().item.id)
        assertEquals("today", sections[1].entries.single().item.id)
        assertEquals("tomorrow", sections[2].entries.single().item.id)
        assertEquals("week", sections[3].entries.single().item.id)
        assertEquals("later", sections[4].entries.single().item.id)
        assertEquals("nodate", sections[5].entries.single().item.id)
    }
}
