package com.example.data.releasenotes

import android.content.Context
import androidx.compose.runtime.Immutable

@Immutable
data class ReleaseNoteEntry(
    val versionName: String,
    val versionCode: Int,
    val date: String,
    val newItems: List<String>,
    val improvedItems: List<String>,
    val fixedItems: List<String>,
) {
    val isEmpty: Boolean
        get() = newItems.isEmpty() && improvedItems.isEmpty() && fixedItems.isEmpty()
}

/**
 * Loads bundled release notes from `assets/release_notes.json` and determines whether
 * the "What's new" modal bottom sheet should appear on first launch after an update.
 */
object ReleaseNotesRepository {

    const val ASSET_FILE_NAME = "release_notes.json"

    fun loadFromAssets(context: Context): List<ReleaseNoteEntry> {
        return runCatching {
            context.assets.open(ASSET_FILE_NAME).bufferedReader(Charsets.UTF_8).use { reader ->
                parseReleaseNotesJson(reader.readText())
            }
        }.getOrDefault(emptyList())
    }

    /**
     * Pure JVM-testable parser for `release_notes.json`.
     * Returns entries sorted newest-first by [ReleaseNoteEntry.versionCode].
     */
    fun parseReleaseNotesJson(rawJson: String): List<ReleaseNoteEntry> {
        if (rawJson.isBlank()) return emptyList()
        val parsed = runCatching { SimpleJsonParser(rawJson).parseValue() }.getOrNull()
        val array = parsed as? List<*> ?: return emptyList()
        val result = ArrayList<ReleaseNoteEntry>(array.size)
        for (element in array) {
            val obj = element as? Map<*, *> ?: continue
            val versionName = (obj["versionName"] as? String)?.trim().orEmpty()
            val versionCode = (obj["versionCode"] as? Number)?.toInt() ?: 0
            val date = (obj["date"] as? String)?.trim().orEmpty()
            if (versionName.isEmpty() || versionCode <= 0) continue

            result.add(
                ReleaseNoteEntry(
                    versionName = versionName,
                    versionCode = versionCode,
                    date = date,
                    newItems = obj["new"].toCleanStringList(),
                    improvedItems = obj["improved"].toCleanStringList(),
                    fixedItems = obj["fixed"].toCleanStringList(),
                ),
            )
        }
        return result.sortedByDescending { it.versionCode }
    }

    /**
     * Returns the release note entry to show in the "What's new" modal bottom sheet when
     * the stored [lastSeenVersionCode] is lower than [currentVersionCode], or null if already seen.
     */
    fun resolveWhatsNewEntry(
        lastSeenVersionCode: Int,
        currentVersionCode: Int,
        entries: List<ReleaseNoteEntry>,
    ): ReleaseNoteEntry? {
        if (lastSeenVersionCode >= currentVersionCode || entries.isEmpty()) return null
        return entries.firstOrNull { it.versionCode == currentVersionCode }
            ?: entries.firstOrNull { it.versionCode > lastSeenVersionCode }
            ?: entries.first()
    }

    private fun Any?.toCleanStringList(): List<String> {
        val raw = this as? List<*> ?: return emptyList()
        return raw.mapNotNull { (it as? String)?.trim()?.takeIf { s -> s.isNotEmpty() } }
    }
}

/**
 * Lightweight, zero-dependency RFC-8259 JSON parser so release notes parsing works identically
 * on Android devices and in plain JVM unit tests without Android SDK `org.json` stubs.
 */
private class SimpleJsonParser(private val input: String) {
    private var index = 0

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
                else -> throw IllegalArgumentException("Expected ',' or '}' at index $index")
            }
        }
        return map
    }

    private fun parseArray(): List<Any?> {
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
                else -> throw IllegalArgumentException("Expected ',' or ']' at index $index")
            }
        }
        return list
    }

    private fun parseString(): String {
        expect('"')
        val sb = StringBuilder()
        while (index < input.length) {
            val ch = input[index++]
            when (ch) {
                '"' -> return sb.toString()
                '\\' -> {
                    if (index >= input.length) throw IllegalArgumentException("Unterminated escape")
                    when (val esc = input[index++]) {
                        '"', '\\', '/' -> sb.append(esc)
                        'b' -> sb.append('\b')
                        'f' -> sb.append('\u000C')
                        'n' -> sb.append('\n')
                        'r' -> sb.append('\r')
                        't' -> sb.append('\t')
                        'u' -> {
                            val hex = input.substring(index, (index + 4).coerceAtMost(input.length))
                            index += 4
                            sb.append(hex.toInt(16).toChar())
                        }
                        else -> sb.append(esc)
                    }
                }
                else -> sb.append(ch)
            }
        }
        throw IllegalArgumentException("Unterminated JSON string")
    }

    private fun parseNumber(): Number {
        val start = index
        if (peek() == '-') index++
        while (index < input.length && input[index] in "0123456789.eE+-") {
            index++
        }
        val token = input.substring(start, index)
        return if (token.contains('.') || token.contains('e', ignoreCase = true)) {
            token.toDouble()
        } else {
            token.toLong()
        }
    }

    private fun <T> consumeLiteral(literal: String, value: T): T {
        if (!input.startsWith(literal, index)) {
            throw IllegalArgumentException("Expected '$literal' at index $index")
        }
        index += literal.length
        return value
    }

    private fun expect(expected: Char) {
        if (index >= input.length || input[index] != expected) {
            throw IllegalArgumentException("Expected '$expected' at index $index")
        }
        index++
    }

    private fun peek(): Char? = if (index < input.length) input[index] else null

    private fun skipWhitespace() {
        while (index < input.length && input[index].isWhitespace()) {
            index++
        }
    }
}
