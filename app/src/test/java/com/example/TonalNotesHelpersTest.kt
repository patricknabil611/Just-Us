package com.example

import com.example.data.model.ListItem
import com.example.ui.screens.lists.TonalAssigneeKind
import com.example.ui.screens.lists.TonalNotesFilter
import com.example.ui.screens.lists.TonalNotesHelpers
import com.example.ui.screens.lists.TonalNotesSort
import com.google.firebase.Timestamp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TonalNotesHelpersTest {

    private val me = "uid_me"
    private val partner = "uid_partner"

    @Test
    fun subItemMarker_encodesDecodesAndPreservesUserNotes() {
        val encodedEmpty = TonalNotesHelpers.withParentId("", "parent_1")
        assertEquals("parent_1", TonalNotesHelpers.extractParentId(encodedEmpty))
        assertEquals("", TonalNotesHelpers.stripParentMarker(encodedEmpty))

        val encodedWithNotes = TonalNotesHelpers.withParentId("Buy organic brand", "parent_1")
        assertEquals("parent_1", TonalNotesHelpers.extractParentId(encodedWithNotes))
        assertEquals("Buy organic brand", TonalNotesHelpers.stripParentMarker(encodedWithNotes))

        val outdented = TonalNotesHelpers.withParentId(encodedWithNotes, null)
        assertNull(TonalNotesHelpers.extractParentId(outdented))
        assertEquals("Buy organic brand", outdented)
    }

    @Test
    fun buildHierarchy_groupsSubItemsAndDetectsAllChildrenDone() {
        val parent = ListItem(id = "p1", title = "Groceries", sortOrder = 1000L)
        val childDone1 = ListItem(
            id = "c1",
            title = "Milk",
            notes = TonalNotesHelpers.withParentId("", "p1"),
            isDone = true,
            sortOrder = 2000L,
        )
        val childDone2 = ListItem(
            id = "c2",
            title = "Eggs",
            notes = TonalNotesHelpers.withParentId("", "p1"),
            isDone = true,
            sortOrder = 3000L,
        )
        val other = ListItem(id = "p2", title = "Pharmacy", sortOrder = 4000L)

        val rows = TonalNotesHelpers.buildHierarchy(
            activeItems = listOf(parent, other),
            allItems = listOf(parent, childDone1, childDone2, other),
            sort = TonalNotesSort.MANUAL,
            currentUserId = me,
            partnerUid = partner,
        )

        assertEquals(2, rows.size)
        assertTrue(rows[0].allChildrenDone)
        assertFalse(rows[1].allChildrenDone)
    }

    @Test
    fun moveUnitInOrder_movesParentAndItsSubItemsTogether() {
        val p1 = ListItem(id = "p1", title = "Pack bags", sortOrder = 1000L)
        val c1 = ListItem(id = "c1", title = "Passports", notes = TonalNotesHelpers.withParentId("", "p1"), sortOrder = 2000L)
        val c2 = ListItem(id = "c2", title = "Chargers", notes = TonalNotesHelpers.withParentId("", "p1"), sortOrder = 3000L)
        val p2 = ListItem(id = "p2", title = "Book taxi", sortOrder = 4000L)

        val initial = listOf(p1, c1, c2, p2)
        val movedDown = TonalNotesHelpers.moveUnitInOrder(initial, draggedItemId = "p1", direction = 1)
        assertEquals(listOf("p2", "p1", "c1", "c2"), movedDown?.map { it.id })

        // Reordering a child stays strictly within its parent's children
        val movedChild = TonalNotesHelpers.moveUnitInOrder(initial, draggedItemId = "c1", direction = 1)
        assertEquals(listOf("p1", "c2", "c1", "p2"), movedChild?.map { it.id })

        // Child cannot escape past parent boundary
        val blockedChildMove = TonalNotesHelpers.moveUnitInOrder(initial, draggedItemId = "c1", direction = -1)
        assertNull(blockedChildMove)
    }

    @Test
    fun splitPastedLines_stripsBulletsCheckboxesAndNumbersIncludingArabic() {
        val raw = """
            - Milk
            * Bread
            • [ ] Eggs
            1. Coffee
            2) Tea
            ١. تمر
            ☐ Sugar
            
        """.trimIndent()

        val result = TonalNotesHelpers.splitPastedLines(raw)
        assertEquals(
            listOf("Milk", "Bread", "Eggs", "Coffee", "Tea", "تمر", "Sugar"),
            result,
        )
        assertTrue(TonalNotesHelpers.splitPastedLines("Single line without breaks").isEmpty())
    }

    @Test
    fun filterAndSort_matchAssigneeTintsAndOrderAccurately() {
        val youItem = ListItem(
            id = "a",
            title = "Pay rent",
            assignedToUids = listOf(me),
            dueDate = Timestamp(2000L, 0),
            sortOrder = 1000L,
        )
        val partnerItem = ListItem(
            id = "b",
            title = "Flowers",
            assignedToUids = listOf(partner),
            dueDate = Timestamp(1000L, 0),
            sortOrder = 2000L,
        )
        val noneItem = ListItem(
            id = "c",
            title = "Batteries",
            assignedToUids = emptyList(),
            dueDate = null,
            sortOrder = 3000L,
        )

        assertEquals(TonalAssigneeKind.YOU, TonalNotesHelpers.resolveAssigneeKind(youItem, me, partner))
        assertEquals(TonalAssigneeKind.PARTNER, TonalNotesHelpers.resolveAssigneeKind(partnerItem, me, partner))
        assertEquals(TonalAssigneeKind.NONE, TonalNotesHelpers.resolveAssigneeKind(noneItem, me, partner))

        val rows = TonalNotesHelpers.buildHierarchy(
            activeItems = listOf(youItem, partnerItem, noneItem),
            allItems = listOf(youItem, partnerItem, noneItem),
            sort = TonalNotesSort.BY_DATE,
            currentUserId = me,
            partnerUid = partner,
        )
        assertEquals(listOf("b", "a", "c"), rows.map { it.item.id })

        val onlyYou = TonalNotesHelpers.filterActiveRows(rows, TonalNotesFilter.YOU, me, partner)
        assertEquals(listOf("a"), onlyYou.map { it.item.id })

        val onlyPartner = TonalNotesHelpers.filterActiveRows(rows, TonalNotesFilter.PARTNER, me, partner)
        assertEquals(listOf("b"), onlyPartner.map { it.item.id })
    }
}
