package com.example

import com.example.data.importing.ImportParseResult
import com.example.data.importing.ImportSourceFormat
import com.example.data.importing.ListImportEngine
import com.example.data.importing.ParsedImportItem
import com.example.data.importing.ParsedImportList
import com.example.data.model.ListItem
import com.example.ui.screens.importing.ImportDestinationMode
import com.example.ui.screens.importing.ImportDuplicateDetector
import com.example.ui.screens.importing.ImportReviewReducer
import com.example.ui.screens.importing.ImportUserTag
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar
import java.util.TimeZone

class ImportReviewReducerTest {

    private val utc: TimeZone = TimeZone.getTimeZone("UTC")
    private val refNowMillis: Long = Calendar.getInstance(utc).apply {
        set(2026, Calendar.DECEMBER, 6, 10, 0, 0)
        set(Calendar.MILLISECOND, 0)
    }.timeInMillis

    private fun sampleDraft() = ImportReviewReducer.fromParseResult(
        ImportParseResult(
            lists = listOf(
                ParsedImportList(
                    title = "Groceries",
                    sourceFormat = ImportSourceFormat.GOOGLE_KEEP_JSON,
                    items = listOf(
                        ParsedImportItem(title = "Fresh Milk", isChecked = false),
                        ParsedImportItem(title = "Sourdough Bread", isChecked = true),
                        ParsedImportItem(title = "خبز عربي", isChecked = false, isRtl = true),
                    ),
                ),
            ),
            warnings = emptyList(),
            totalSourcesProcessed = 1,
        ),
    ).first()

    @Test
    fun duplicateDetection_matchesEnglishAndArabicNormalizedAndUnchecksByDefault() {
        val draft = sampleDraft().copy(
            destinationMode = ImportDestinationMode.EXISTING_LIST,
            targetExistingListId = "list_1",
        )
        val existingItems = mapOf(
            "list_1" to listOf(
                ListItem(id = "e1", title = "  fresh   milk! "),
                ListItem(id = "e2", title = "خُبز عربي"),
            ),
        )

        val checked = ImportReviewReducer.recomputeDuplicates(draft, existingItems)
        assertEquals(2, checked.duplicateCount)
        assertEquals(1, checked.includedCount)

        // Fresh Milk -> duplicate & unchecked by default
        assertTrue(checked.items[0].isDuplicate)
        assertFalse(checked.items[0].isIncluded)

        // Sourdough Bread -> not duplicate & included
        assertFalse(checked.items[1].isDuplicate)
        assertTrue(checked.items[1].isIncluded)

        // Arabic with diacritics -> duplicate & unchecked by default
        assertTrue(checked.items[2].isDuplicate)
        assertFalse(checked.items[2].isIncluded)

        // Switching back to NEW_LIST clears duplicate badges and restores auto-unchecked items
        val backToNew = ImportReviewReducer.recomputeDuplicates(
            checked.copy(destinationMode = ImportDestinationMode.NEW_LIST),
            existingItems,
        )
        assertEquals(0, backToNew.duplicateCount)
        assertEquals(3, backToNew.includedCount)
    }

    @Test
    fun selectAllAndNone_updatesIncludedCounts() {
        val draft = sampleDraft()
        val none = ImportReviewReducer.selectNone(draft)
        assertEquals(0, none.includedCount)

        val all = ImportReviewReducer.selectAll(none)
        assertEquals(3, all.includedCount)
    }

    @Test
    fun mergeSelectedAndSplitByLine_roundTripCleanly() {
        val draft = sampleDraft()
        // Uncheck 3rd item so only first 2 merge
        val twoSelected = draft.copy(
            items = draft.items.mapIndexed { i, item ->
                if (i == 2) item.copy(isIncluded = false) else item
            },
        )

        val merged = ImportReviewReducer.mergeSelected(twoSelected)
        assertEquals(2, merged.items.size)
        assertEquals("Fresh Milk\nSourdough Bread", merged.items[0].title)
        assertTrue(merged.items[0].isIncluded)

        // Split selected multi-line items back into individual rows
        val (splitDraft, splitCount) = ImportReviewReducer.splitSelectedByLine(
            draft = merged,
            referenceNowMillis = refNowMillis,
            timeZone = utc,
        )
        assertEquals(1, splitCount)
        assertEquals(3, splitDraft.items.size)
        assertEquals("Fresh Milk", splitDraft.items[0].title)
        assertEquals("Sourdough Bread", splitDraft.items[1].title)
        assertEquals("خبز عربي", splitDraft.items[2].title)
    }

    @Test
    fun splitSingleItemWithMultilineOverride_detectsDatesPerLine() {
        val draft = sampleDraft()
        val firstId = draft.items.first().id

        val split = ImportReviewReducer.splitItemByLine(
            draft = draft,
            itemId = firstId,
            overrideText = "Buy milk tomorrow\nCall bakery 12/12",
            referenceNowMillis = refNowMillis,
            timeZone = utc,
        )
        assertEquals(4, split.items.size)
        assertEquals("Buy milk tomorrow", split.items[0].title)
        assertNotNull(split.items[0].dueDateMillis)
        assertEquals("Call bakery 12/12", split.items[1].title)
        assertNotNull(split.items[1].dueDateMillis)
    }

    @Test
    fun addItem_bulkDateAndTag_andDragReorder_behaveAccurately() {
        val draft = sampleDraft().copy(defaultUserTag = ImportUserTag.PARTNER)
        val withAdded = ImportReviewReducer.addItem(
            draft = draft,
            rawTitle = "Olive oil",
            referenceNowMillis = refNowMillis,
            timeZone = utc,
        )
        assertEquals(4, withAdded.items.size)
        assertEquals("Olive oil", withAdded.items.last().title)
        assertEquals(ImportUserTag.PARTNER, withAdded.items.last().userTag)

        // Uncheck last item, then bulk-set date & tag only on selected items
        val selective = withAdded.copy(
            items = withAdded.items.mapIndexed { idx, item ->
                if (idx == 3) item.copy(isIncluded = false) else item
            },
        )
        val dated = ImportReviewReducer.setDateOnSelected(selective, refNowMillis)
        assertEquals(refNowMillis, dated.items[0].dueDateMillis)
        assertNull(dated.items[3].dueDateMillis)

        val tagged = ImportReviewReducer.setTagOnSelected(dated, ImportUserTag.BOTH)
        assertEquals(ImportUserTag.BOTH, tagged.items[0].userTag)
        assertEquals(ImportUserTag.PARTNER, tagged.items[3].userTag)

        // Drag reorder index 0 -> 2
        val moved = ImportReviewReducer.moveItem(tagged, 0, 2)
        assertEquals("Sourdough Bread", moved.items[0].title)
        assertEquals("خبز عربي", moved.items[1].title)
        assertEquals("Fresh Milk", moved.items[2].title)
    }

    @Test
    fun userTagResolution_enforcesPrivatePrivacyRules() {
        assertEquals(
            listOf("u1"),
            ImportUserTag.ME.resolveAssignedUids("u1", "u2", isPrivate = false),
        )
        assertEquals(
            listOf("u2"),
            ImportUserTag.PARTNER.resolveAssignedUids("u1", "u2", isPrivate = false),
        )
        assertEquals(
            listOf("u1", "u2"),
            ImportUserTag.BOTH.resolveAssignedUids("u1", "u2", isPrivate = false),
        )
        assertEquals(
            emptyList<String>(),
            ImportUserTag.NONE.resolveAssignedUids("u1", "u2", isPrivate = false),
        )
        // On a private list, PARTNER / BOTH safely fall back to owner only
        assertEquals(
            listOf("u1"),
            ImportUserTag.PARTNER.resolveAssignedUids("u1", "u2", isPrivate = true),
        )
        assertEquals(
            listOf("u1"),
            ImportUserTag.BOTH.resolveAssignedUids("u1", "u2", isPrivate = true),
        )
    }

    @Test
    fun normalizeTitle_handlesArabicVariantsAndDigits() {
        assertEquals(
            ImportDuplicateDetector.normalizeTitle("أحمد ١٢"),
            ImportDuplicateDetector.normalizeTitle("احمد 12"),
        )
    }

    @Test
    fun importingSameFileTwice_autoTargetsExistingListAndUnchecksAllDuplicates() {
        val parsed = ListImportEngine.parseRawText(
            rawText = "# Groceries\n- Milk\n- Bread\n- Eggs",
            sourceFormat = ImportSourceFormat.PASTED_TEXT,
        )

        val existingList = com.example.data.model.SharedList(
            id = "list_groceries",
            title = "Groceries",
            ownerUid = "u1",
            memberUids = listOf("u1"),
        )
        val existingItems = mapOf(
            "list_groceries" to listOf(
                ListItem(id = "i1", title = "Milk"),
                ListItem(id = "i2", title = "Bread"),
                ListItem(id = "i3", title = "Eggs"),
            ),
        )

        val drafts = ImportReviewReducer.fromParseResult(
            result = parsed,
            existingLists = listOf(existingList),
            existingItemsByListId = existingItems,
        )

        assertEquals(1, drafts.size)
        val draft = drafts.first()
        assertEquals(ImportDestinationMode.EXISTING_LIST, draft.destinationMode)
        assertEquals("list_groceries", draft.targetExistingListId)
        assertEquals(3, draft.duplicateCount)
        assertEquals(0, draft.includedCount)
        assertTrue(draft.items.all { it.isDuplicate && !it.isIncluded })

        // Switching back to New list restores all auto-unchecked items automatically
        val asNew = ImportReviewReducer.recomputeDuplicates(
            draft.copy(destinationMode = ImportDestinationMode.NEW_LIST),
            existingItems,
        )
        assertEquals(0, asNew.duplicateCount)
        assertEquals(3, asNew.includedCount)
        assertTrue(asNew.items.all { !it.isDuplicate && it.isIncluded })
    }
}
