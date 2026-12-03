package com.example.share

import android.content.Context
import android.content.Intent
import android.net.Uri
import com.example.R
import com.example.data.model.SharedList

/**
 * Validated deep-link target parsed from an HTTPS App Link or custom `justus://` URI.
 */
data class ParsedShareTarget(
    val listId: String,
    val itemId: String? = null,
)

/**
 * Builds, validates, parses, and dispatches WhatsApp-ready HTTPS share links for Just Us lists
 * and items.
 *
 * Security & privacy invariants:
 * - Private lists can NEVER be shared by link ([shareListViaSystemSheet] refuses private lists).
 * - Share messages ONLY contain the list emoji, list title, and link — NEVER list items or notes.
 * - Incoming deep-link IDs are strictly validated against [SAFE_ID_REGEX] before reaching
 *   navigation routes or Firestore document paths.
 */
object JustUsShareLinks {

    const val DEFAULT_HOSTING_DOMAIN = "gen-lang-client-0665964650.web.app"
    const val FALLBACK_HOSTING_DOMAIN = "gen-lang-client-0665964650.firebaseapp.com"
    const val CUSTOM_SCHEME = "justus"

    private val ALLOWED_HTTPS_HOSTS = setOf(
        DEFAULT_HOSTING_DOMAIN,
        FALLBACK_HOSTING_DOMAIN,
    )

    private val SAFE_ID_REGEX = Regex("^[a-zA-Z0-9_-]{1,128}$")

    fun isValidId(id: String?): Boolean {
        return !id.isNullOrBlank() && SAFE_ID_REGEX.matches(id)
    }

    /**
     * Builds `https://<hosting-domain>/l/{listId}`.
     */
    fun buildListShareUrl(
        listId: String,
        hostingDomain: String = DEFAULT_HOSTING_DOMAIN,
    ): String {
        require(isValidId(listId)) { "Invalid listId for share link" }
        val cleanDomain = hostingDomain.trim().removePrefix("https://").removePrefix("http://").trimEnd('/')
        return "https://$cleanDomain/l/$listId"
    }

    /**
     * Builds `https://<hosting-domain>/l/{listId}/i/{itemId}`.
     */
    fun buildItemShareUrl(
        listId: String,
        itemId: String,
        hostingDomain: String = DEFAULT_HOSTING_DOMAIN,
    ): String {
        require(isValidId(listId)) { "Invalid listId for share link" }
        require(isValidId(itemId)) { "Invalid itemId for share link" }
        val cleanDomain = hostingDomain.trim().removePrefix("https://").removePrefix("http://").trimEnd('/')
        return "https://$cleanDomain/l/$listId/i/$itemId"
    }

    /**
     * Builds the prefilled WhatsApp / system share sheet text containing strictly the list emoji,
     * list title, and HTTPS link — never exposing any list items or notes.
     */
    fun buildShareMessage(
        listTitle: String,
        listEmoji: String,
        shareUrl: String,
    ): String {
        val cleanEmoji = listEmoji.trim().ifEmpty { "📝" }
        val cleanTitle = listTitle.trim().ifEmpty { "Just Us" }
        return "$cleanEmoji $cleanTitle\n$shareUrl"
    }

    /**
     * Parses an incoming Android [Uri] from either:
     * - HTTPS App Links: `https://<domain>/l/{listId}` or `https://<domain>/l/{listId}/i/{itemId}`
     * - Custom scheme fallback: `justus://list/{listId}`, `justus://list/{listId}/item/{itemId}`,
     *   `justus://l/{listId}`, or `justus://l/{listId}/i/{itemId}`
     */
    fun parseIncomingUri(uri: Uri?): ParsedShareTarget? {
        if (uri == null) return null
        return parseIncomingUrlParts(
            scheme = uri.scheme,
            host = uri.host,
            pathSegments = uri.pathSegments.orEmpty(),
        )
    }

    /**
     * Pure JVM-testable parser for incoming deep-link components.
     */
    fun parseIncomingUrlParts(
        scheme: String?,
        host: String?,
        pathSegments: List<String>,
    ): ParsedShareTarget? {
        val cleanScheme = scheme?.lowercase() ?: return null
        val cleanHost = host?.lowercase() ?: return null

        // 1. HTTPS Android App Links: https://<hosting-domain>/l/{listId}[/i/{itemId}]
        if (cleanScheme == "https" && cleanHost in ALLOWED_HTTPS_HOSTS) {
            if (pathSegments.size >= 2 && pathSegments[0].equals("l", ignoreCase = true)) {
                val listId = pathSegments[1]
                if (!isValidId(listId)) return null
                val itemId = if (pathSegments.size >= 4 && pathSegments[2].equals("i", ignoreCase = true)) {
                    pathSegments[3].takeIf { isValidId(it) } ?: return null
                } else {
                    null
                }
                return ParsedShareTarget(listId = listId, itemId = itemId)
            }
            return null
        }

        // 2. Custom scheme fallback: justus://list/{listId}[/item/{itemId}] or justus://l/{listId}[/i/{itemId}]
        if (cleanScheme == CUSTOM_SCHEME && (cleanHost == "list" || cleanHost == "l")) {
            if (pathSegments.isEmpty()) return null
            val listId = pathSegments[0]
            if (!isValidId(listId)) return null
            val itemId = if (
                pathSegments.size >= 3 &&
                (pathSegments[1].equals("item", ignoreCase = true) || pathSegments[1].equals("i", ignoreCase = true))
            ) {
                pathSegments[2].takeIf { isValidId(it) } ?: return null
            } else {
                null
            }
            return ParsedShareTarget(listId = listId, itemId = itemId)
        }

        return null
    }

    /**
     * Opens the Android system share sheet (with WhatsApp available) for a SHARED list or item.
     * Refuses private lists defensively.
     */
    fun shareListViaSystemSheet(
        context: Context,
        list: SharedList,
        itemId: String? = null,
    ): Boolean {
        if (list.isPrivate || !isValidId(list.id)) return false
        val domain = context.getString(R.string.share_hosting_domain).ifBlank { DEFAULT_HOSTING_DOMAIN }
        val url = if (!itemId.isNullOrBlank() && isValidId(itemId)) {
            buildItemShareUrl(listId = list.id, itemId = itemId, hostingDomain = domain)
        } else {
            buildListShareUrl(listId = list.id, hostingDomain = domain)
        }
        val cleanEmoji = list.icon.trim().ifEmpty { "📝" }
        val cleanTitle = list.title.trim().ifEmpty { context.getString(R.string.app_name) }
        val message = buildShareMessage(
            listTitle = cleanTitle,
            listEmoji = cleanEmoji,
            shareUrl = url,
        )

        val sendIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, "$cleanEmoji $cleanTitle")
            putExtra(Intent.EXTRA_TEXT, message)
        }
        val chooserTitle = context.getString(
            if (itemId.isNullOrBlank()) R.string.share_chooser_list_title else R.string.share_chooser_item_title,
        )
        val chooserIntent = Intent.createChooser(sendIntent, chooserTitle).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return runCatching {
            context.startActivity(chooserIntent)
            true
        }.getOrDefault(false)
    }
}
