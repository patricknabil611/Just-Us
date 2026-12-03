package com.example

import com.example.data.export.ListsExportFormatter
import com.example.data.model.ListCategory
import com.example.data.model.ListItem
import com.example.data.model.SharedList
import com.example.data.releasenotes.ReleaseNotesRepository
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ReleaseNotesAndExportTest {

    @Test
    fun parseReleaseNotesJson_sortsNewestFirstAndParsesCategories() {
        val raw = """
            [
              {
                "versionName": "1.0",
                "versionCode": 1,
                "date": "2026-12-02",
                "new": ["Initial launch"],
                "improved": [],
                "fixed": ["Fixed bug"]
              },
              {
                "versionName": "1.1",
                "versionCode": 2,
                "date": "2026-12-03",
                "new": ["Grouped Settings", "Release notes"],
                "improved": ["Faster animations"],
                "fixed": []
              }
            ]
        """.trimIndent()

        val entries = ReleaseNotesRepository.parseReleaseNotesJson(raw)
        assertEquals(2, entries.size)
        assertEquals("1.1", entries[0].versionName)
        assertEquals(2, entries[0].versionCode)
        assertEquals(2, entries[0].newItems.size)
        assertEquals(1, entries[0].improvedItems.size)
        assertEquals(0, entries[0].fixedItems.size)
        assertEquals("1.0", entries[1].versionName)
    }

    @Test
    fun resolveWhatsNewEntry_showsOnlyWhenLastSeenLowerThanCurrent() {
        val entries = ReleaseNotesRepository.parseReleaseNotesJson(
            """
            [
              {"versionName":"1.1","versionCode":2,"date":"2026-12-03","new":["New settings"],"improved":[],"fixed":[]},
              {"versionName":"1.0","versionCode":1,"date":"2026-12-02","new":["First"],"improved":[],"fixed":[]}
            ]
            """.trimIndent(),
        )

        val firstInstall = ReleaseNotesRepository.resolveWhatsNewEntry(
            lastSeenVersionCode = 0,
            currentVersionCode = 2,
            entries = entries,
        )
        assertNotNull(firstInstall)
        assertEquals("1.1", firstInstall?.versionName)

        val afterUpgrade = ReleaseNotesRepository.resolveWhatsNewEntry(
            lastSeenVersionCode = 1,
            currentVersionCode = 2,
            entries = entries,
        )
        assertEquals("1.1", afterUpgrade?.versionName)

        val alreadySeen = ReleaseNotesRepository.resolveWhatsNewEntry(
            lastSeenVersionCode = 2,
            currentVersionCode = 2,
            entries = entries,
        )
        assertNull(alreadySeen)
    }

    @Test
    fun exportToJsonAndCsv_handlesSpecialCharactersAndEmptyLists() {
        val list1 = SharedList(
            id = "list_1",
            title = "Groceries, \"Weekend\"",
            icon = "🛒",
            category = "Groceries",
            isPrivate = false,
        )
        val list2 = SharedList(
            id = "list_2",
            title = "Private Ideas",
            icon = "🔒",
            category = "Other",
            isPrivate = true,
        )
        val item1 = ListItem(
            id = "item_1",
            title = "Buy milk, eggs",
            notes = "Line 1\nLine 2",
            isDone = false,
            priority = "high",
            assignedToUids = listOf("u1", "u2"),
        )
        val categories = listOf(ListCategory(id = "cat_1", name = "Groceries", emoji = "🛒", color = "#4E7DFF"))

        val json = ListsExportFormatter.exportToJson(
            lists = listOf(list1, list2),
            itemsByListId = mapOf("list_1" to listOf(item1)),
            categories = categories,
            appVersion = "1.1 (2)",
            exportedAtMillis = 1_700_000_000_000L,
        )
        assertTrue(json.contains("\"app\": \"Just Us\""))
        assertTrue(json.contains("Buy milk, eggs"))
        assertTrue(json.contains("Private Ideas"))

        val csv = ListsExportFormatter.exportToCsv(
            lists = listOf(list1, list2),
            itemsByListId = mapOf("list_1" to listOf(item1)),
        )
        assertTrue(csv.startsWith("list_id,list_title,list_icon,category"))
        // RFC 4180 quotes commas, quotes, and newlines properly
        assertTrue(csv.contains("\"Groceries, \"\"Weekend\"\"\""))
        assertTrue(csv.contains("\"Buy milk, eggs\""))
        assertTrue(csv.contains("\"Line 1\nLine 2\""))
        assertTrue(csv.contains("u1;u2"))
        // Empty list still emits a row so empty lists aren't dropped on export
        assertTrue(csv.contains("list_2,Private Ideas"))
    }
}
