package com.example

import com.example.share.JustUsShareLinks
import com.example.share.ParsedShareTarget
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ShareLinksTest {

    @Test
    fun buildListShareUrl_formatsHttpsAppLink() {
        val url = JustUsShareLinks.buildListShareUrl("list_abc-123")
        assertEquals(
            "https://${JustUsShareLinks.DEFAULT_HOSTING_DOMAIN}/l/list_abc-123",
            url,
        )
    }

    @Test
    fun buildItemShareUrl_formatsHttpsAppLinkWithItemId() {
        val url = JustUsShareLinks.buildItemShareUrl(
            listId = "groceries_01",
            itemId = "item_milk_99",
            hostingDomain = "https://custom.web.app/",
        )
        assertEquals(
            "https://custom.web.app/l/groceries_01/i/item_milk_99",
            url,
        )
    }

    @Test
    fun buildShareMessage_includesOnlyEmojiTitleAndLink() {
        val url = JustUsShareLinks.buildListShareUrl("trip_paris")
        val message = JustUsShareLinks.buildShareMessage(
            listTitle = "Paris Weekend",
            listEmoji = "✈️",
            shareUrl = url,
        )
        assertEquals("✈️ Paris Weekend\n$url", message)
        assertEquals(2, message.lines().size)
    }

    @Test
    fun buildShareMessage_handlesBlankEmojiAndTitleGracefully() {
        val url = JustUsShareLinks.buildListShareUrl("abc123")
        val message = JustUsShareLinks.buildShareMessage(
            listTitle = "   ",
            listEmoji = "",
            shareUrl = url,
        )
        assertEquals("📝 Just Us\n$url", message)
    }

    @Test
    fun parseIncomingUrlParts_parsesHttpsListAndItemLinks() {
        val listTarget = JustUsShareLinks.parseIncomingUrlParts(
            scheme = "https",
            host = JustUsShareLinks.DEFAULT_HOSTING_DOMAIN,
            pathSegments = listOf("l", "list_42"),
        )
        assertEquals(ParsedShareTarget(listId = "list_42", itemId = null), listTarget)

        val itemTarget = JustUsShareLinks.parseIncomingUrlParts(
            scheme = "https",
            host = JustUsShareLinks.FALLBACK_HOSTING_DOMAIN,
            pathSegments = listOf("l", "list_42", "i", "item_9"),
        )
        assertEquals(ParsedShareTarget(listId = "list_42", itemId = "item_9"), itemTarget)
    }

    @Test
    fun parseIncomingUrlParts_parsesCustomSchemeFallbacks() {
        assertEquals(
            ParsedShareTarget(listId = "weekend_01", itemId = null),
            JustUsShareLinks.parseIncomingUrlParts(
                scheme = "justus",
                host = "list",
                pathSegments = listOf("weekend_01"),
            ),
        )
        assertEquals(
            ParsedShareTarget(listId = "weekend_01", itemId = "hotel_2"),
            JustUsShareLinks.parseIncomingUrlParts(
                scheme = "justus",
                host = "list",
                pathSegments = listOf("weekend_01", "item", "hotel_2"),
            ),
        )
        assertEquals(
            ParsedShareTarget(listId = "weekend_01", itemId = "hotel_2"),
            JustUsShareLinks.parseIncomingUrlParts(
                scheme = "justus",
                host = "l",
                pathSegments = listOf("weekend_01", "i", "hotel_2"),
            ),
        )
    }

    @Test
    fun parseIncomingUrlParts_rejectsUntrustedHostsHttpAndUnsafeIds() {
        // Untrusted HTTPS host
        assertNull(
            JustUsShareLinks.parseIncomingUrlParts(
                scheme = "https",
                host = "evil.example.com",
                pathSegments = listOf("l", "list_1"),
            ),
        )
        // Non-HTTPS web link
        assertNull(
            JustUsShareLinks.parseIncomingUrlParts(
                scheme = "http",
                host = JustUsShareLinks.DEFAULT_HOSTING_DOMAIN,
                pathSegments = listOf("l", "list_1"),
            ),
        )
        // Path traversal / invalid characters in IDs
        assertFalse(JustUsShareLinks.isValidId("../secret"))
        assertFalse(JustUsShareLinks.isValidId("list/sub"))
        assertTrue(JustUsShareLinks.isValidId("Valid_List-01"))
        assertNull(
            JustUsShareLinks.parseIncomingUrlParts(
                scheme = "https",
                host = JustUsShareLinks.DEFAULT_HOSTING_DOMAIN,
                pathSegments = listOf("l", "../secret"),
            ),
        )
        assertNull(
            JustUsShareLinks.parseIncomingUrlParts(
                scheme = "justus",
                host = "list",
                pathSegments = listOf("list_1", "item", "bad id with spaces"),
            ),
        )
    }
}
