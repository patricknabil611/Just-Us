package com.example.data.importing

import java.util.TimeZone

/**
 * Pure-Kotlin parsers for Plain Text, Markdown, Google Keep Takeout JSON,
 * Google Keep / general HTML, and CSV files.
 * Zero Android SDK dependencies so every format is 100% JVM unit-testable.
 */
internal object ImportTextAndKeepParsers {

    // Checklist prefixes: ☑, ✅, ✓, ✔, [x], [X], - [x], * [x], • [x], 1. [x]
    private val CHECKED_PREFIX_REGEX = Regex(
        """^\s*(?:(?:[-*+•‣◦▪▫–—]|\d+[.)]|[\u0660-\u0669]+[.)])\s+)?(?:[☑✅✓✔]|\[[xX✓✔]\])\s*""",
    )

    // Unchecked prefixes: ☐, □, ○, [ ], [], - [ ], * [ ], • [ ], 1. [ ]
    private val UNCHECKED_PREFIX_REGEX = Regex(
        """^\s*(?:(?:[-*+•‣◦▪▫–—]|\d+[.)]|[\u0660-\u0669]+[.)])\s+)?(?:[☐□○◯]|\[\s*\])\s*""",
    )

    // Bullet / numbered list markers: -, *, •, 1., 2), ١., ٢)
    private val LIST_MARKER_PREFIX_REGEX = Regex(
        """^\s*(?:[-*+•‣◦▪▫–—]|(?:\d+|[\u0660-\u0669]+)[.)])\s+""",
    )

    // Markdown headings (# Title, ## Section)
    private val MD_HEADING_REGEX = Regex("""^\s*#{1,6}\s+(.+?)\s*#*\s*$""")

    // Horizontal note separators (---, ===, ***)
    private val NOTE_SEPARATOR_REGEX = Regex("""^\s*(?:[-=_*]{3,})\s*$""")

    // Standalone markdown image line `![alt](url)` or embedded data:image URI
    private val MARKDOWN_IMAGE_REGEX = Regex("""!\[[^\]\n]*]\([^)\n]+\)""")
    private val DATA_IMAGE_URI_REGEX = Regex("""(?i)data:image/[a-z0-9.+-]+;base64,[a-z0-9+/=\s]+""")

    // -------------------------------------------------------------------------
    // Plain Text & Markdown Parser
    // -------------------------------------------------------------------------
    fun parsePlainTextOrMarkdown(
        rawText: String,
        fallbackTitle: String,
        sourceFormat: ImportSourceFormat,
        sourceFileName: String? = null,
        referenceNowMillis: Long = System.currentTimeMillis(),
        timeZone: TimeZone = TimeZone.getDefault(),
    ): List<ParsedImportList> {
        val cleaned = rawText.replace("\uFEFF", "").replace("\r\n", "\n").replace("\r", "\n")
        if (cleaned.isBlank()) return emptyList()

        val lines = cleaned.split('\n')
        val sections = mutableListOf<Pair<String?, MutableList<ParsedImportItem>>>()
        var currentTitle: String? = null
        var currentItems = mutableListOf<ParsedImportItem>()

        fun flushSection() {
            if (currentItems.isNotEmpty()) {
                sections.add(currentTitle to currentItems)
                currentItems = mutableListOf()
            }
        }

        val hasExplicitHeadings = lines.any { MD_HEADING_REGEX.matches(it) }
        val hasSeparators = lines.any { NOTE_SEPARATOR_REGEX.matches(it) }

        var i = 0
        while (i < lines.size) {
            val rawLine = lines[i]
            val trimmed = rawLine.trim()
            if (trimmed.isEmpty()) {
                i++
                continue
            }

            // Horizontal separator splits multiple pasted notes into multiple lists
            if (hasSeparators && NOTE_SEPARATOR_REGEX.matches(trimmed)) {
                flushSection()
                currentTitle = null
                i++
                continue
            }

            // Markdown heading starts a new list
            val headingMatch = MD_HEADING_REGEX.matchEntire(trimmed)
            if (headingMatch != null) {
                flushSection()
                currentTitle = ImportTextUtils.cleanWhitespace(headingMatch.groupValues[1])
                i++
                continue
            }

            // Setext-style underlined heading (Title\n==== or Title\n----)
            if (i + 1 < lines.size &&
                !isChecklistOrBulletLine(trimmed) &&
                Regex("""^\s*(?:={3,}|-{3,})\s*$""").matches(lines[i + 1])
            ) {
                flushSection()
                currentTitle = ImportTextUtils.cleanWhitespace(trimmed)
                i += 2
                continue
            }

            // Heuristic: a short header line ending with ':' followed immediately by bullet/checklist lines
            if (trimmed.endsWith(":") &&
                trimmed.length in 2..64 &&
                !isChecklistOrBulletLine(trimmed) &&
                nextNonEmptyLine(lines, i + 1)?.let { isChecklistOrBulletLine(it) } == true
            ) {
                flushSection()
                currentTitle = ImportTextUtils.cleanWhitespace(trimmed.removeSuffix(":"))
                i++
                continue
            }

            // First line of a pasted/shared note with no headings: if it's plain text and followed by
            // bulleted/checklist lines, treat it as the list title!
            if (!hasExplicitHeadings &&
                currentTitle == null &&
                currentItems.isEmpty() &&
                trimmed.length <= 72 &&
                !isChecklistOrBulletLine(trimmed) &&
                nextNonEmptyLine(lines, i + 1)?.let { isChecklistOrBulletLine(it) } == true
            ) {
                currentTitle = ImportTextUtils.cleanWhitespace(trimmed)
                i++
                continue
            }

            parseSingleLineToItem(trimmed, referenceNowMillis, timeZone)?.let { item ->
                currentItems.add(item)
            }
            i++
        }
        flushSection()

        if (sections.isEmpty()) return emptyList()

        return sections.mapIndexed { idx, (title, items) ->
            val resolvedTitle = title?.takeIf { it.isNotBlank() }
                ?: if (sections.size == 1) {
                    fallbackTitle
                } else {
                    "$fallbackTitle (${idx + 1})"
                }
            ParsedImportList(
                title = resolvedTitle,
                items = items,
                sourceFormat = sourceFormat,
                sourceFileName = sourceFileName,
                isRtl = ImportTextUtils.isRtlText(resolvedTitle) || items.any { it.isRtl },
            )
        }
    }

    fun parseSingleLineToItem(
        rawLine: String,
        referenceNowMillis: Long = System.currentTimeMillis(),
        timeZone: TimeZone = TimeZone.getDefault(),
    ): ParsedImportItem? {
        var line = rawLine.trim()
        if (line.isEmpty()) return null

        var isChecked = false
        when {
            CHECKED_PREFIX_REGEX.containsMatchIn(line) -> {
                isChecked = true
                line = CHECKED_PREFIX_REGEX.replaceFirst(line, "")
            }
            UNCHECKED_PREFIX_REGEX.containsMatchIn(line) -> {
                isChecked = false
                line = UNCHECKED_PREFIX_REGEX.replaceFirst(line, "")
            }
            LIST_MARKER_PREFIX_REGEX.containsMatchIn(line) -> {
                line = LIST_MARKER_PREFIX_REGEX.replaceFirst(line, "")
            }
        }

        // Strip trailing markdown strikethrough on checked items (e.g. ~~milk~~)
        if (line.startsWith("~~") && line.endsWith("~~") && line.length > 4) {
            isChecked = true
            line = line.substring(2, line.length - 2)
        }

        // Ignore inline markdown image syntax or pasted base64 image URIs
        if (line.contains("![") && line.contains("](")) {
            line = MARKDOWN_IMAGE_REGEX.replace(line, "")
        }
        if (line.contains("data:image/", ignoreCase = true)) {
            line = DATA_IMAGE_URI_REGEX.replace(line, "")
        }

        val cleaned = ImportTextUtils.cleanWhitespace(line)
        if (cleaned.isEmpty()) return null

        val detectedDate = ImportDateDetector.detectDate(cleaned, referenceNowMillis, timeZone)
        return ParsedImportItem(
            title = cleaned,
            isChecked = isChecked,
            suggestedDateMillis = detectedDate?.epochMillis,
            detectedDateText = detectedDate?.matchedText,
            isRtl = ImportTextUtils.isRtlText(cleaned),
        )
    }

    private fun isChecklistOrBulletLine(line: String): Boolean {
        return CHECKED_PREFIX_REGEX.containsMatchIn(line) ||
            UNCHECKED_PREFIX_REGEX.containsMatchIn(line) ||
            LIST_MARKER_PREFIX_REGEX.containsMatchIn(line)
    }

    private fun nextNonEmptyLine(lines: List<String>, startIndex: Int): String? {
        for (j in startIndex until lines.size) {
            val t = lines[j].trim()
            if (t.isNotEmpty()) return t
        }
        return null
    }

    // -------------------------------------------------------------------------
    // Google Keep Takeout JSON Parser (also supports arrays of notes & Just Us JSON exports)
    // -------------------------------------------------------------------------
    fun parseGoogleKeepJson(
        rawJson: String,
        fallbackTitle: String,
        sourceFileName: String? = null,
        referenceNowMillis: Long = System.currentTimeMillis(),
        timeZone: TimeZone = TimeZone.getDefault(),
    ): List<ParsedImportList>? {
        val parsed = runCatching {
            ImportJsonParser(rawJson.removePrefix("\uFEFF")).parseValue()
        }.getOrNull() ?: return null

        return when (parsed) {
            is Map<*, *> -> parseJsonRootObject(parsed, fallbackTitle, sourceFileName, referenceNowMillis, timeZone)
            is List<*> -> {
                val results = mutableListOf<ParsedImportList>()
                parsed.forEachIndexed { idx, entry ->
                    val obj = entry as? Map<*, *> ?: return@forEachIndexed
                    val noteFallback = if (parsed.size == 1) fallbackTitle else "$fallbackTitle (${idx + 1})"
                    parseKeepNoteObject(obj, noteFallback, sourceFileName, referenceNowMillis, timeZone)?.let {
                        results.add(it)
                    }
                }
                results
            }
            else -> null
        }
    }

    private fun parseJsonRootObject(
        obj: Map<*, *>,
        fallbackTitle: String,
        sourceFileName: String?,
        referenceNowMillis: Long,
        timeZone: TimeZone,
    ): List<ParsedImportList> {
        // Bonus: Just Us JSON backup format { "lists": [ { "title": ..., "items": [...] } ] }
        val exportedLists = obj["lists"] as? List<*>
        if (exportedLists != null) {
            val results = mutableListOf<ParsedImportList>()
            for (entry in exportedLists) {
                val listObj = entry as? Map<*, *> ?: continue
                val title = (listObj["title"] as? String)?.trim().orEmpty().ifBlank { fallbackTitle }
                val rawItems = listObj["items"] as? List<*> ?: continue
                val items = rawItems.mapNotNull { itemAny ->
                    val itemMap = itemAny as? Map<*, *> ?: return@mapNotNull null
                    val itemTitle = ImportTextUtils.cleanWhitespace((itemMap["title"] as? String).orEmpty())
                    if (itemTitle.isEmpty()) return@mapNotNull null
                    val checked = (itemMap["isDone"] as? Boolean)
                        ?: (itemMap["isChecked"] as? Boolean)
                        ?: false
                    val detectedDate = ImportDateDetector.detectDate(itemTitle, referenceNowMillis, timeZone)
                    ParsedImportItem(
                        title = itemTitle,
                        isChecked = checked,
                        suggestedDateMillis = detectedDate?.epochMillis,
                        detectedDateText = detectedDate?.matchedText,
                        isRtl = ImportTextUtils.isRtlText(itemTitle),
                    )
                }
                if (items.isNotEmpty()) {
                    results.add(
                        ParsedImportList(
                            title = title,
                            items = items,
                            sourceFormat = ImportSourceFormat.GOOGLE_KEEP_JSON,
                            sourceFileName = sourceFileName,
                            isRtl = ImportTextUtils.isRtlText(title) || items.any { it.isRtl },
                        ),
                    )
                }
            }
            if (results.isNotEmpty()) return results
        }

        // Standard Google Keep Takeout single note JSON
        val single = parseKeepNoteObject(obj, fallbackTitle, sourceFileName, referenceNowMillis, timeZone)
        return listOfNotNull(single)
    }

    private fun parseKeepNoteObject(
        obj: Map<*, *>,
        fallbackTitle: String,
        sourceFileName: String?,
        referenceNowMillis: Long,
        timeZone: TimeZone,
    ): ParsedImportList? {
        val rawTitle = ImportTextUtils.cleanWhitespace((obj["title"] as? String).orEmpty())
        val listTitle = rawTitle.ifBlank { fallbackTitle }

        val listContent = obj["listContent"] as? List<*>
        if (!listContent.isNullOrEmpty()) {
            val items = listContent.mapNotNull { entry ->
                val map = entry as? Map<*, *> ?: return@mapNotNull null
                val rawItemText = (map["text"] as? String).orEmpty()
                val cleaned = ImportTextUtils.cleanWhitespace(rawItemText)
                if (cleaned.isEmpty()) return@mapNotNull null
                val isChecked = (map["isChecked"] as? Boolean) ?: false
                val detectedDate = ImportDateDetector.detectDate(cleaned, referenceNowMillis, timeZone)
                ParsedImportItem(
                    title = cleaned,
                    isChecked = isChecked,
                    suggestedDateMillis = detectedDate?.epochMillis,
                    detectedDateText = detectedDate?.matchedText,
                    isRtl = ImportTextUtils.isRtlText(cleaned),
                )
            }
            if (items.isNotEmpty()) {
                return ParsedImportList(
                    title = listTitle,
                    items = items,
                    sourceFormat = ImportSourceFormat.GOOGLE_KEEP_JSON,
                    sourceFileName = sourceFileName,
                    isRtl = ImportTextUtils.isRtlText(listTitle) || items.any { it.isRtl },
                )
            }
        }

        val textContent = (obj["textContent"] as? String).orEmpty()
        if (textContent.isNotBlank()) {
            val lines = textContent.replace("\r\n", "\n").replace("\r", "\n").split('\n')
            val items = lines.mapNotNull { parseSingleLineToItem(it, referenceNowMillis, timeZone) }
            if (items.isNotEmpty()) {
                return ParsedImportList(
                    title = listTitle,
                    items = items,
                    sourceFormat = ImportSourceFormat.GOOGLE_KEEP_JSON,
                    sourceFileName = sourceFileName,
                    isRtl = ImportTextUtils.isRtlText(listTitle) || items.any { it.isRtl },
                )
            }
        }
        return null
    }

    // -------------------------------------------------------------------------
    // Google Keep HTML Takeout & General HTML Parser
    // -------------------------------------------------------------------------
    fun parseHtml(
        rawHtml: String,
        fallbackTitle: String,
        sourceFileName: String? = null,
        referenceNowMillis: Long = System.currentTimeMillis(),
        timeZone: TimeZone = TimeZone.getDefault(),
    ): List<ParsedImportList> {
        val noBom = rawHtml.removePrefix("\uFEFF")
        val docTitle = extractFirstTagText(noBom, "title")
        // Linear O(N) stripping avoids regex backtracking / StackOverflowError on huge HTML files
        // containing megabytes of inline base64 images or styles.
        val cleaned = stripHtmlNonTextBlocks(noBom)
        if (cleaned.isBlank()) return emptyList()

        // 1. Detect Google Keep Takeout HTML export specifically
        val isKeepHtml = cleaned.contains("class=\"note", ignoreCase = true) ||
            cleaned.contains("class='note", ignoreCase = true) ||
            cleaned.contains("class=\"listitem", ignoreCase = true) ||
            cleaned.contains("class=\"bullet\"", ignoreCase = true)

        if (isKeepHtml) {
            // Strip Keep attachment/image containers and metadata chips BEFORE extracting content,
            // and never fall through to general HTML parsing for image-only Keep notes.
            val keepCleaned = stripKeepNonContentDivs(cleaned)
            val keepLists = parseGoogleKeepHtmlNotes(
                html = keepCleaned,
                fallbackTitle = fallbackTitle,
                sourceFileName = sourceFileName,
                referenceNowMillis = referenceNowMillis,
                timeZone = timeZone,
            )
            return keepLists
        }

        // 2. General HTML (Google Docs HTML export, web notes, multiple headings)
        val sections = mutableListOf<Pair<String?, MutableList<ParsedImportItem>>>()
        var currentTitle: String? = docTitle
        var currentItems = mutableListOf<ParsedImportItem>()

        fun flush() {
            if (currentItems.isNotEmpty()) {
                sections.add(currentTitle to currentItems)
                currentItems = mutableListOf()
            }
        }

        val blockRegex = Regex(
            """(?is)<(h[1-6]|li|p|div|tr)([^>]*)>(.*?)</\1>""",
        )

        // Tokenize top-level headings and list/paragraph blocks in document order
        val tokens = blockRegex.findAll(cleaned).toList()
        for (match in tokens) {
            val tag = match.groupValues[1].lowercase()
            val attrs = match.groupValues[2]
            val innerHtml = match.groupValues[3]
            // Skip container divs/trs that wrap nested block tags we will already visit
            if ((tag == "div" || tag == "tr") &&
                Regex("""(?i)<(h[1-6]|li|p|div)\b""").containsMatchIn(innerHtml)
            ) {
                continue
            }
            val text = decodeHtmlToPlainText(innerHtml)
            if (text.isBlank()) continue

            if (tag.startsWith("h")) {
                flush()
                currentTitle = ImportTextUtils.cleanWhitespace(text)
            } else {
                val hasCheckedInput = Regex("""(?i)<input[^>]*type=["']?checkbox["']?[^>]*checked""").containsMatchIn(innerHtml) ||
                    attrs.contains("checked", ignoreCase = true) ||
                    Regex("""(?i)<(s|del|strike)\b""").containsMatchIn(innerHtml)
                for (subLine in text.split('\n')) {
                    val item = parseSingleLineToItem(subLine, referenceNowMillis, timeZone) ?: continue
                    currentItems.add(if (hasCheckedInput) item.copy(isChecked = true) else item)
                }
            }
        }
        flush()

        if (sections.isNotEmpty()) {
            return sections.mapIndexed { idx, (title, items) ->
                val resolvedTitle = title?.takeIf { it.isNotBlank() }
                    ?: if (sections.size == 1) fallbackTitle else "$fallbackTitle (${idx + 1})"
                ParsedImportList(
                    title = resolvedTitle,
                    items = items,
                    sourceFormat = if (isKeepHtml) ImportSourceFormat.GOOGLE_KEEP_HTML else ImportSourceFormat.HTML,
                    sourceFileName = sourceFileName,
                    isRtl = ImportTextUtils.isRtlText(resolvedTitle) || items.any { it.isRtl },
                )
            }
        }

        // Fallback: strip all HTML tags and parse as plain text
        val stripped = decodeHtmlToPlainText(cleaned)
        return parsePlainTextOrMarkdown(
            rawText = stripped,
            fallbackTitle = currentTitle?.takeIf { it.isNotBlank() } ?: fallbackTitle,
            sourceFormat = ImportSourceFormat.HTML,
            sourceFileName = sourceFileName,
            referenceNowMillis = referenceNowMillis,
            timeZone = timeZone,
        )
    }

    private fun parseGoogleKeepHtmlNotes(
        html: String,
        fallbackTitle: String,
        sourceFileName: String?,
        referenceNowMillis: Long,
        timeZone: TimeZone,
    ): List<ParsedImportList> {
        val noteBlocks = extractAllBalancedDivsByClass(html, "note")
        if (noteBlocks.size > 1) {
            val results = mutableListOf<ParsedImportList>()
            noteBlocks.forEachIndexed { idx, block ->
                val noteFallback = "$fallbackTitle (${idx + 1})"
                parseGoogleKeepHtml(block, noteFallback, sourceFileName, referenceNowMillis, timeZone)?.let {
                    results.add(it)
                }
            }
            return results
        }
        return listOfNotNull(
            parseGoogleKeepHtml(
                html = noteBlocks.firstOrNull() ?: html,
                fallbackTitle = fallbackTitle,
                sourceFileName = sourceFileName,
                referenceNowMillis = referenceNowMillis,
                timeZone = timeZone,
            ),
        )
    }

    private fun parseGoogleKeepHtml(
        html: String,
        fallbackTitle: String,
        sourceFileName: String?,
        referenceNowMillis: Long,
        timeZone: TimeZone,
    ): ParsedImportList? {
        val titleInner = extractAllBalancedDivsByClass(html, "title").firstOrNull()
        val extractedTitle = titleInner?.let { ImportTextUtils.cleanWhitespace(decodeHtmlToPlainText(it)) }
            ?.takeIf { it.isNotBlank() }
            ?: fallbackTitle

        val listItemRegex = Regex("""(?is)<li([^>]*class=["'][^"']*listitem[^"']*["'][^>]*)>(.*?)</li>""")
        val liMatches = listItemRegex.findAll(html).toList()
        if (liMatches.isNotEmpty()) {
            val items = liMatches.mapNotNull { m ->
                val attrs = m.groupValues[1]
                val body = m.groupValues[2]
                val bulletMatch = Regex("""(?is)<span[^>]*class=["'][^"']*bullet[^"']*["'][^>]*>(.*?)</span>""").find(body)
                val bulletText = bulletMatch?.let { decodeHtmlEntities(it.groupValues[1]).trim() }.orEmpty()
                val isChecked = attrs.contains("checked", ignoreCase = true) ||
                    bulletText == "☑" || bulletText == "✓" || bulletText == "✔"
                val textSpan = Regex("""(?is)<span[^>]*class=["'][^"']*text[^"']*["'][^>]*>(.*?)</span>""").find(body)
                val rawText = if (textSpan != null) {
                    decodeHtmlToPlainText(textSpan.groupValues[1])
                } else {
                    decodeHtmlToPlainText(body.replace(bulletMatch?.value.orEmpty(), ""))
                }
                val cleaned = ImportTextUtils.cleanWhitespace(rawText)
                if (cleaned.isEmpty()) return@mapNotNull null
                val detectedDate = ImportDateDetector.detectDate(cleaned, referenceNowMillis, timeZone)
                ParsedImportItem(
                    title = cleaned,
                    isChecked = isChecked,
                    suggestedDateMillis = detectedDate?.epochMillis,
                    detectedDateText = detectedDate?.matchedText,
                    isRtl = ImportTextUtils.isRtlText(cleaned),
                )
            }
            if (items.isNotEmpty()) {
                return ParsedImportList(
                    title = extractedTitle,
                    items = items,
                    sourceFormat = ImportSourceFormat.GOOGLE_KEEP_HTML,
                    sourceFileName = sourceFileName,
                    isRtl = ImportTextUtils.isRtlText(extractedTitle) || items.any { it.isRtl },
                )
            }
        }

        // Plain-text Keep HTML note (<div class="content">...</div>) — balanced-div aware
        val contentInner = extractAllBalancedDivsByClass(html, "content").firstOrNull()
        if (!contentInner.isNullOrBlank()) {
            val contentText = decodeHtmlToPlainText(contentInner)
            val items = contentText.split('\n').mapNotNull { parseSingleLineToItem(it, referenceNowMillis, timeZone) }
            if (items.isNotEmpty()) {
                return ParsedImportList(
                    title = extractedTitle,
                    items = items,
                    sourceFormat = ImportSourceFormat.GOOGLE_KEEP_HTML,
                    sourceFileName = sourceFileName,
                    isRtl = ImportTextUtils.isRtlText(extractedTitle) || items.any { it.isRtl },
                )
            }
        }
        return null
    }

    /**
     * Strips non-text HTML containers (`<script>`, `<style>`, `<head>`, `<svg>`, `<picture>`,
     * `<figure>`, `<audio>`, `<video>`, `<canvas>`, `<noscript>`, `<iframe>`) and all `<img>` tags
     * in linear O(N) time so huge embedded base64 images are ignored safely without regex overflow.
     */
    private fun stripHtmlNonTextBlocks(html: String): String {
        val pairedTags = arrayOf(
            "script", "style", "head", "svg", "noscript", "picture", "figure", "audio", "video", "canvas", "iframe",
        )
        var current = html
        for (tag in pairedTags) {
            current = stripPairedTagLinear(current, tag)
        }
        return stripSingleTagLinear(current, "img")
    }

    private fun stripKeepNonContentDivs(html: String): String {
        val skipClasses = arrayOf("attachments", "chips", "labels", "sharees", "archived", "trashed")
        var current = html
        for (cls in skipClasses) {
            current = stripBalancedDivsByClass(current, cls)
        }
        return current
    }

    private fun stripPairedTagLinear(input: String, tagName: String): String {
        val lower = input.lowercase()
        val openPrefix = "<$tagName"
        val closeToken = "</$tagName>"
        var search = 0
        var firstHit = lower.indexOf(openPrefix, search)
        if (firstHit < 0) return input

        val sb = StringBuilder(input.length)
        while (firstHit >= 0) {
            val afterNameIdx = firstHit + openPrefix.length
            val isBoundary = afterNameIdx >= lower.length ||
                lower[afterNameIdx].isWhitespace() ||
                lower[afterNameIdx] == '>' ||
                lower[afterNameIdx] == '/'
            if (!isBoundary) {
                sb.append(input, search, afterNameIdx)
                search = afterNameIdx
                firstHit = lower.indexOf(openPrefix, search)
                continue
            }
            sb.append(input, search, firstHit)
            val openEnd = lower.indexOf('>', afterNameIdx)
            if (openEnd < 0) return sb.toString()
            // Self-closing tag (e.g. <svg .../>)
            if (openEnd > firstHit && lower[openEnd - 1] == '/') {
                search = openEnd + 1
            } else {
                val closeIdx = lower.indexOf(closeToken, openEnd + 1)
                search = if (closeIdx >= 0) closeIdx + closeToken.length else lower.length
            }
            firstHit = lower.indexOf(openPrefix, search)
        }
        if (search < input.length) sb.append(input, search, input.length)
        return sb.toString()
    }

    private fun stripSingleTagLinear(input: String, tagName: String): String {
        val lower = input.lowercase()
        val openPrefix = "<$tagName"
        var search = 0
        var firstHit = lower.indexOf(openPrefix, search)
        if (firstHit < 0) return input

        val sb = StringBuilder(input.length)
        while (firstHit >= 0) {
            val afterNameIdx = firstHit + openPrefix.length
            val isBoundary = afterNameIdx >= lower.length ||
                lower[afterNameIdx].isWhitespace() ||
                lower[afterNameIdx] == '>' ||
                lower[afterNameIdx] == '/'
            if (!isBoundary) {
                sb.append(input, search, afterNameIdx)
                search = afterNameIdx
                firstHit = lower.indexOf(openPrefix, search)
                continue
            }
            sb.append(input, search, firstHit)
            val tagEnd = findHtmlTagClose(input, afterNameIdx)
            search = if (tagEnd >= 0) tagEnd + 1 else input.length
            firstHit = lower.indexOf(openPrefix, search)
        }
        if (search < input.length) sb.append(input, search, input.length)
        return sb.toString()
    }

    private fun findHtmlTagClose(input: String, startIndex: Int): Int {
        var inSingle = false
        var inDouble = false
        var i = startIndex
        while (i < input.length) {
            when (input[i]) {
                '\'' -> if (!inDouble) inSingle = !inSingle
                '"' -> if (!inSingle) inDouble = !inDouble
                '>' -> if (!inSingle && !inDouble) return i
            }
            i++
        }
        return -1
    }

    private fun stripBalancedDivsByClass(html: String, className: String): String {
        val ranges = findBalancedDivRangesByClass(html, className)
        if (ranges.isEmpty()) return html
        val sb = StringBuilder(html.length)
        var cursor = 0
        for (range in ranges) {
            if (range.outerStart > cursor) {
                sb.append(html, cursor, range.outerStart)
            }
            cursor = range.outerEnd.coerceAtLeast(cursor)
        }
        if (cursor < html.length) sb.append(html, cursor, html.length)
        return sb.toString()
    }

    private fun extractAllBalancedDivsByClass(html: String, className: String): List<String> {
        return findBalancedDivRangesByClass(html, className).map { range ->
            html.substring(range.innerStart, range.innerEnd)
        }
    }

    private data class DivRange(
        val outerStart: Int,
        val innerStart: Int,
        val innerEnd: Int,
        val outerEnd: Int,
    )

    private fun findBalancedDivRangesByClass(html: String, targetClass: String): List<DivRange> {
        val lower = html.lowercase()
        val classLower = targetClass.lowercase()
        val results = mutableListOf<DivRange>()
        var search = 0
        val n = lower.length

        while (search < n) {
            val openIdx = lower.indexOf("<div", search)
            if (openIdx < 0) break
            val afterTag = openIdx + 4
            if (afterTag < n && !lower[afterTag].isWhitespace() && lower[afterTag] != '>') {
                search = afterTag
                continue
            }
            val openEnd = findHtmlTagClose(html, afterTag)
            if (openEnd < 0) break
            val attrs = html.substring(afterTag, openEnd)
            if (!hasCssClass(attrs, classLower)) {
                search = openEnd + 1
                continue
            }

            // Walk forward counting nested <div> / </div>
            var depth = 1
            var pos = openEnd + 1
            var closeStart = -1
            var closeEnd = -1
            while (pos < n && depth > 0) {
                val nextOpen = lower.indexOf("<div", pos)
                val nextClose = lower.indexOf("</div", pos)
                if (nextClose < 0) break
                if (nextOpen in 0 until nextClose) {
                    val afterNested = nextOpen + 4
                    val validNested = afterNested >= n || lower[afterNested].isWhitespace() || lower[afterNested] == '>'
                    if (validNested) {
                        depth++
                        val nestedEnd = findHtmlTagClose(html, afterNested)
                        pos = if (nestedEnd >= 0) nestedEnd + 1 else n
                    } else {
                        pos = afterNested
                    }
                } else {
                    val afterClose = nextClose + 5
                    val closeGt = lower.indexOf('>', afterClose)
                    depth--
                    if (depth == 0) {
                        closeStart = nextClose
                        closeEnd = if (closeGt >= 0) closeGt + 1 else n
                    }
                    pos = if (closeGt >= 0) closeGt + 1 else n
                }
            }
            if (closeStart >= 0 && closeEnd >= 0) {
                results.add(DivRange(openIdx, openEnd + 1, closeStart, closeEnd))
                search = closeEnd
            } else {
                search = openEnd + 1
            }
        }
        return results
    }

    private fun hasCssClass(attrs: String, targetClassLower: String): Boolean {
        val m = Regex("""(?i)\bclass\s*=\s*(?:"([^"]*)"|'([^']*)')""").find(attrs) ?: return false
        val value = (m.groupValues[1].ifEmpty { m.groupValues[2] }).lowercase()
        return value.split(Regex("""\s+""")).any { it == targetClassLower }
    }

    private fun extractFirstTagText(html: String, tagName: String): String? {
        val m = Regex("""(?is)<$tagName[^>]*>(.*?)</$tagName>""").find(html) ?: return null
        return ImportTextUtils.cleanWhitespace(decodeHtmlToPlainText(m.groupValues[1])).takeIf { it.isNotBlank() }
    }

    internal fun decodeHtmlToPlainText(html: String): String {
        val withBreaks = html
            .replace(Regex("""(?i)<br\s*/?>"""), "\n")
            .replace(Regex("""(?i)</(p|div|li|tr|h[1-6])>"""), "\n")
            .replace(Regex("""(?s)<[^>]+>"""), "")
        return decodeHtmlEntities(withBreaks)
            .split('\n')
            .map { ImportTextUtils.cleanWhitespace(it) }
            .filter { it.isNotEmpty() }
            .joinToString("\n")
    }

    internal fun decodeHtmlEntities(input: String): String {
        var result = input
            .replace("&nbsp;", " ")
            .replace("&amp;", "&")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&quot;", "\"")
            .replace("&#39;", "'")
            .replace("&apos;", "'")
            .replace("&ndash;", "–")
            .replace("&mdash;", "—")
            .replace("&bull;", "•")

        // Hex numeric entities: &#x0627; &#x2611;
        result = Regex("""&#[xX]([0-9a-fA-F]{1,6});""").replace(result) { m ->
            val code = m.groupValues[1].toIntOrNull(16)
            if (code != null && Character.isValidCodePoint(code)) String(Character.toChars(code)) else m.value
        }
        // Decimal numeric entities: &#1575; &#9745;
        result = Regex("""&#(\d{1,7});""").replace(result) { m ->
            val code = m.groupValues[1].toIntOrNull()
            if (code != null && Character.isValidCodePoint(code)) String(Character.toChars(code)) else m.value
        }
        return result
    }

    // -------------------------------------------------------------------------
    // RFC-4180 CSV Parser
    // -------------------------------------------------------------------------
    fun parseCsv(
        rawCsv: String,
        fallbackTitle: String,
        sourceFileName: String? = null,
        referenceNowMillis: Long = System.currentTimeMillis(),
        timeZone: TimeZone = TimeZone.getDefault(),
    ): List<ParsedImportList> {
        val text = rawCsv.removePrefix("\uFEFF")
        if (text.isBlank()) return emptyList()

        val rows = parseCsvRows(text).filter { row -> row.any { it.isNotBlank() } }
        if (rows.isEmpty()) return emptyList()

        val firstRowLower = rows.first().map { it.trim().lowercase() }
        val itemColHeader = firstRowLower.indexOfFirst {
            it in setOf("item", "item title", "item_title", "title", "task", "name", "text", "content", "todo")
        }
        val listColHeader = firstRowLower.indexOfFirst {
            it in setOf("list", "list title", "list_title", "listname", "group", "category", "section")
        }
        val checkedColHeader = firstRowLower.indexOfFirst {
            it in setOf("checked", "done", "completed", "ischecked", "is_checked", "isdone", "is_done", "status")
        }
        val dateColHeader = firstRowLower.indexOfFirst {
            it in setOf("date", "due", "due date", "due_date", "duedate", "reminder")
        }

        val hasHeaderRow = itemColHeader >= 0 || listColHeader >= 0 || checkedColHeader >= 0
        val dataRows = if (hasHeaderRow) rows.drop(1) else rows
        if (dataRows.isEmpty()) return emptyList()

        val itemCol = if (itemColHeader >= 0) itemColHeader else 0
        val grouped = LinkedHashMap<String, MutableList<ParsedImportItem>>()

        for (row in dataRows) {
            val rawItem = row.getOrNull(itemCol)?.trim().orEmpty()
            if (rawItem.isBlank()) continue
            val groupName = if (listColHeader >= 0) {
                row.getOrNull(listColHeader)?.trim().orEmpty().ifBlank { fallbackTitle }
            } else {
                fallbackTitle
            }
            val parsedBase = parseSingleLineToItem(rawItem, referenceNowMillis, timeZone) ?: continue
            val checkedFromCol = if (checkedColHeader >= 0) {
                val rawFlag = row.getOrNull(checkedColHeader)?.trim()?.lowercase().orEmpty()
                rawFlag in setOf("true", "yes", "1", "done", "checked", "completed", "x", "✓", "☑")
            } else {
                false
            }
            val dateFromCol = if (dateColHeader >= 0) {
                val rawDate = row.getOrNull(dateColHeader)?.trim().orEmpty()
                if (rawDate.isNotBlank()) ImportDateDetector.detectDate(rawDate, referenceNowMillis, timeZone) else null
            } else {
                null
            }
            val finalItem = parsedBase.copy(
                isChecked = parsedBase.isChecked || checkedFromCol,
                suggestedDateMillis = dateFromCol?.epochMillis ?: parsedBase.suggestedDateMillis,
                detectedDateText = dateFromCol?.matchedText ?: parsedBase.detectedDateText,
            )
            grouped.getOrPut(groupName) { mutableListOf() }.add(finalItem)
        }

        return grouped.entries.mapNotNull { (title, items) ->
            if (items.isEmpty()) return@mapNotNull null
            ParsedImportList(
                title = title,
                items = items,
                sourceFormat = ImportSourceFormat.CSV,
                sourceFileName = sourceFileName,
                isRtl = ImportTextUtils.isRtlText(title) || items.any { it.isRtl },
            )
        }
    }

    private fun parseCsvRows(input: String): List<List<String>> {
        val rows = mutableListOf<List<String>>()
        var currentRow = mutableListOf<String>()
        val field = StringBuilder()
        var inQuotes = false
        var i = 0
        val len = input.length

        while (i < len) {
            val c = input[i]
            if (inQuotes) {
                if (c == '"') {
                    if (i + 1 < len && input[i + 1] == '"') {
                        field.append('"')
                        i += 2
                        continue
                    } else {
                        inQuotes = false
                    }
                } else {
                    field.append(c)
                }
            } else {
                when (c) {
                    '"' -> inQuotes = true
                    ',' -> {
                        currentRow.add(field.toString())
                        field.clear()
                    }
                    '\r' -> {
                        if (i + 1 < len && input[i + 1] == '\n') i++
                        currentRow.add(field.toString())
                        field.clear()
                        rows.add(currentRow)
                        currentRow = mutableListOf()
                    }
                    '\n' -> {
                        currentRow.add(field.toString())
                        field.clear()
                        rows.add(currentRow)
                        currentRow = mutableListOf()
                    }
                    else -> field.append(c)
                }
            }
            i++
        }
        if (field.isNotEmpty() || currentRow.isNotEmpty()) {
            currentRow.add(field.toString())
            rows.add(currentRow)
        }
        return rows
    }
}

/**
 * Lightweight RFC-8259 JSON parser (zero Android SDK dependency, handles Unicode escapes & Arabic).
 */
internal class ImportJsonParser(private val input: String) {
    private var index = 0
    private var depth = 0

    fun parseValue(): Any? {
        skipWhitespace()
        if (index >= input.length) return null
        return when (input[index]) {
            '{' -> parseObject()
            '[' -> parseArray()
            '"' -> parseString()
            't' -> consumeLiteral("true", true)
            'f' -> consumeLiteral("false", false)
            'n' -> consumeLiteral("null", null)
            else -> parseNumber()
        }
    }

    private fun parseObject(): Map<String, Any?> {
        if (++depth > MAX_DEPTH) error("JSON nesting depth exceeded")
        try {
            expect('{')
            val map = LinkedHashMap<String, Any?>()
            skipWhitespace()
            if (peek() == '}') {
                index++
                return map
            }
            while (index < input.length) {
                skipWhitespace()
                val key = parseString()
                skipWhitespace()
                expect(':')
                val value = parseValue()
                map[key] = value
                skipWhitespace()
                when (peek()) {
                    ',' -> index++
                    '}' -> {
                        index++
                        return map
                    }
                    else -> error("Expected ',' or '}' at index $index")
                }
            }
            error("Unterminated JSON object")
        } finally {
            depth--
        }
    }

    private fun parseArray(): List<Any?> {
        if (++depth > MAX_DEPTH) error("JSON nesting depth exceeded")
        try {
            expect('[')
            val list = ArrayList<Any?>()
            skipWhitespace()
            if (peek() == ']') {
                index++
                return list
            }
            while (index < input.length) {
                list.add(parseValue())
                skipWhitespace()
                when (peek()) {
                    ',' -> index++
                    ']' -> {
                        index++
                        return list
                    }
                    else -> error("Expected ',' or ']' at index $index")
                }
            }
            error("Unterminated JSON array")
        } finally {
            depth--
        }
    }

    companion object {
        private const val MAX_DEPTH = 64
    }

    private fun parseString(): String {
        expect('"')
        val sb = StringBuilder()
        while (index < input.length) {
            val c = input[index++]
            when (c) {
                '"' -> return sb.toString()
                '\\' -> {
                    if (index >= input.length) error("Unterminated escape")
                    when (val esc = input[index++]) {
                        '"' -> sb.append('"')
                        '\\' -> sb.append('\\')
                        '/' -> sb.append('/')
                        'b' -> sb.append('\b')
                        'f' -> sb.append('\u000C')
                        'n' -> sb.append('\n')
                        'r' -> sb.append('\r')
                        't' -> sb.append('\t')
                        'u' -> {
                            val hex = input.substring(index, (index + 4).coerceAtMost(input.length))
                            sb.append(hex.toInt(16).toChar())
                            index += 4
                        }
                        else -> sb.append(esc)
                    }
                }
                else -> sb.append(c)
            }
        }
        error("Unterminated string")
    }

    private fun parseNumber(): Number {
        val start = index
        if (peek() == '-') index++
        while (index < input.length && input[index] in '0'..'9') index++
        var isFloat = false
        if (peek() == '.') {
            isFloat = true
            index++
            while (index < input.length && input[index] in '0'..'9') index++
        }
        if (peek() == 'e' || peek() == 'E') {
            isFloat = true
            index++
            if (peek() == '+' || peek() == '-') index++
            while (index < input.length && input[index] in '0'..'9') index++
        }
        val token = input.substring(start, index)
        if (token.isEmpty()) error("Invalid number at $start")
        return if (isFloat) token.toDouble() else token.toLong()
    }

    private fun consumeLiteral(literal: String, value: Any?): Any? {
        if (input.regionMatches(index, literal, 0, literal.length)) {
            index += literal.length
            return value
        }
        error("Unexpected token at $index")
    }

    private fun expect(expected: Char) {
        if (index >= input.length || input[index] != expected) {
            error("Expected '$expected' at index $index")
        }
        index++
    }

    private fun peek(): Char? = if (index < input.length) input[index] else null

    private fun skipWhitespace() {
        while (index < input.length && input[index].isWhitespace()) index++
    }
}
