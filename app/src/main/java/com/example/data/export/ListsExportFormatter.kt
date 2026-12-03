package com.example.data.export

import com.example.data.model.ListCategory
import com.example.data.model.ListItem
import com.example.data.model.SharedList
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/**
 * Formats visible Just Us lists, items, and categories into portable JSON or RFC-4180 CSV
 * for zero-permission Storage Access Framework export.
 *
 * Uses pure Kotlin serialization so formatting is fast, deterministic, and directly JVM-testable.
 */
object ListsExportFormatter {

    fun suggestedFileName(extension: String, nowMillis: Long = System.currentTimeMillis()): String {
        val stamp = SimpleDateFormat("yyyyMMdd", Locale.US).format(Date(nowMillis))
        val cleanExt = extension.trim().lowercase(Locale.US).removePrefix(".")
        return "just-us-lists-$stamp.$cleanExt"
    }

    fun exportToJson(
        lists: List<SharedList>,
        itemsByListId: Map<String, List<ListItem>>,
        categories: List<ListCategory>,
        appVersion: String,
        exportedAtMillis: Long = System.currentTimeMillis(),
    ): String {
        val root = linkedMapOf<String, Any?>(
            "app" to "Just Us",
            "appVersion" to appVersion,
            "exportedAt" to formatIsoUtc(exportedAtMillis),
            "listCount" to lists.size,
            "categories" to categories.map { cat ->
                linkedMapOf<String, Any?>(
                    "id" to cat.id,
                    "name" to cat.name,
                    "emoji" to cat.emoji,
                    "color" to cat.color,
                )
            },
            "lists" to lists.map { list ->
                val listItems = itemsByListId[list.id].orEmpty()
                linkedMapOf<String, Any?>(
                    "id" to list.id,
                    "title" to list.title,
                    "icon" to list.icon,
                    "colorHex" to list.colorHex,
                    "category" to list.category,
                    "isPrivate" to list.isPrivate,
                    "archived" to list.archived,
                    "pinned" to list.pinned,
                    "itemCount" to listItems.size,
                    "items" to listItems.map { item ->
                        linkedMapOf<String, Any?>(
                            "id" to item.id,
                            "title" to item.title,
                            "notes" to item.notes,
                            "isDone" to item.isDone,
                            "priority" to item.priority,
                            "dueDate" to item.dueDate?.toDate()?.time?.let(::formatIsoUtc),
                            "hasDueTime" to item.hasDueTime,
                            "createdByUid" to item.createdByUid,
                            "assignedToUids" to item.assignedToUids,
                            "sortOrder" to item.sortOrder,
                        )
                    },
                )
            },
        )
        return buildString {
            writeJsonValue(root, indentLevel = 0)
            append('\n')
        }
    }

    fun exportToCsv(
        lists: List<SharedList>,
        itemsByListId: Map<String, List<ListItem>>,
    ): String {
        val sb = StringBuilder()
        sb.appendLine(
            "list_id,list_title,list_icon,category,is_private,archived,pinned,item_id,item_title,item_notes,is_done,priority,due_date,assigned_to_uids",
        )
        lists.forEach { list ->
            val items = itemsByListId[list.id].orEmpty()
            if (items.isEmpty()) {
                sb.appendLine(
                    listOf(
                        list.id,
                        list.title,
                        list.icon,
                        list.category,
                        list.isPrivate.toString(),
                        list.archived.toString(),
                        list.pinned.toString(),
                        "",
                        "",
                        "",
                        "",
                        "",
                        "",
                        "",
                    ).joinToString(",") { escapeCsvCell(it) },
                )
            } else {
                items.forEach { item ->
                    val dueIso = item.dueDate?.toDate()?.time?.let(::formatIsoUtc).orEmpty()
                    sb.appendLine(
                        listOf(
                            list.id,
                            list.title,
                            list.icon,
                            list.category,
                            list.isPrivate.toString(),
                            list.archived.toString(),
                            list.pinned.toString(),
                            item.id,
                            item.title,
                            item.notes,
                            item.isDone.toString(),
                            item.priority,
                            dueIso,
                            item.assignedToUids.joinToString(";"),
                        ).joinToString(",") { escapeCsvCell(it) },
                    )
                }
            }
        }
        return sb.toString()
    }

    internal fun escapeCsvCell(value: String): String {
        val needsQuotes = value.contains(',') || value.contains('"') || value.contains('\n') || value.contains('\r')
        val escaped = value.replace("\"", "\"\"")
        return if (needsQuotes) "\"$escaped\"" else escaped
    }

    private fun StringBuilder.writeJsonValue(value: Any?, indentLevel: Int) {
        when (value) {
            null -> append("null")
            is Boolean, is Number -> append(value.toString())
            is String -> appendQuotedJsonString(value)
            is Map<*, *> -> {
                if (value.isEmpty()) {
                    append("{}")
                    return
                }
                append("{\n")
                val entries = value.entries.toList()
                val childIndent = "  ".repeat(indentLevel + 1)
                entries.forEachIndexed { idx, (k, v) ->
                    append(childIndent)
                    appendQuotedJsonString(k.toString())
                    append(": ")
                    writeJsonValue(v, indentLevel + 1)
                    if (idx < entries.lastIndex) append(',')
                    append('\n')
                }
                append("  ".repeat(indentLevel))
                append('}')
            }
            is List<*> -> {
                if (value.isEmpty()) {
                    append("[]")
                    return
                }
                append("[\n")
                val childIndent = "  ".repeat(indentLevel + 1)
                value.forEachIndexed { idx, item ->
                    append(childIndent)
                    writeJsonValue(item, indentLevel + 1)
                    if (idx < value.lastIndex) append(',')
                    append('\n')
                }
                append("  ".repeat(indentLevel))
                append(']')
            }
            else -> appendQuotedJsonString(value.toString())
        }
    }

    private fun StringBuilder.appendQuotedJsonString(value: String) {
        append('"')
        for (ch in value) {
            when (ch) {
                '"' -> append("\\\"")
                '\\' -> append("\\\\")
                '\b' -> append("\\b")
                '\u000C' -> append("\\f")
                '\n' -> append("\\n")
                '\r' -> append("\\r")
                '\t' -> append("\\t")
                else -> {
                    if (ch.code < 0x20) {
                        append(String.format(Locale.US, "\\u%04x", ch.code))
                    } else {
                        append(ch)
                    }
                }
            }
        }
        append('"')
    }

    private fun formatIsoUtc(millis: Long): String {
        val formatter = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }
        return formatter.format(Date(millis))
    }
}
