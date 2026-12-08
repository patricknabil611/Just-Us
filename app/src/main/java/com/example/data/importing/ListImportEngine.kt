package com.example.data.importing

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.util.TimeZone

/**
 * Coordinates format detection and on-device parsing for files, shared text, and pasted text.
 */
object ListImportEngine {

    const val MAX_IMPORT_FILE_BYTES: Int = 20 * 1024 * 1024 // 20 MB per file

    private val SUPPORTED_EXTENSIONS = setOf("json", "html", "htm", "docx", "pdf", "txt", "md", "markdown", "csv")

    /**
     * Parses a batch of in-memory files into structured lists plus per-file warnings.
     * Runs purely in Kotlin/JDK so it executes identically on Android and in JVM unit tests.
     */
    fun parseFiles(
        files: List<ImportInputFile>,
        defaultUntitledTitle: String = "Imported list",
        referenceNowMillis: Long = System.currentTimeMillis(),
        timeZone: TimeZone = TimeZone.getDefault(),
        onFileProgress: (processed: Int, total: Int) -> Unit = { _, _ -> },
    ): ImportParseResult {
        val parsedLists = mutableListOf<ParsedImportList>()
        val warnings = mutableListOf<ImportFileWarning>()
        val total = files.size

        files.forEachIndexed { index, file ->
            onFileProgress(index, total)
            if (file.readError != null) {
                warnings.add(ImportFileWarning(file.fileName, file.readError))
                return@forEachIndexed
            }
            if (file.bytes.isEmpty()) {
                warnings.add(ImportFileWarning(file.fileName, ImportErrorReason.EMPTY_CONTENT))
                return@forEachIndexed
            }

            val format = detectFormat(file.fileName, file.mimeType, file.bytes)
            val fallbackTitle = ImportTextUtils.titleFromFileName(file.fileName).ifBlank { defaultUntitledTitle }

            when (format) {
                ImportSourceFormat.UNSUPPORTED -> {
                    warnings.add(ImportFileWarning(file.fileName, ImportErrorReason.UNSUPPORTED_FORMAT))
                }
                ImportSourceFormat.GOOGLE_KEEP_JSON -> {
                    val text = file.bytes.toString(Charsets.UTF_8)
                    val lists = ImportTextAndKeepParsers.parseGoogleKeepJson(
                        rawJson = text,
                        fallbackTitle = fallbackTitle,
                        sourceFileName = file.fileName,
                        referenceNowMillis = referenceNowMillis,
                        timeZone = timeZone,
                    )
                    when {
                        lists == null -> warnings.add(ImportFileWarning(file.fileName, ImportErrorReason.CORRUPTED_FILE))
                        lists.isEmpty() -> warnings.add(ImportFileWarning(file.fileName, ImportErrorReason.EMPTY_CONTENT))
                        else -> parsedLists.addAll(lists)
                    }
                }
                ImportSourceFormat.GOOGLE_KEEP_HTML, ImportSourceFormat.HTML -> {
                    val text = file.bytes.toString(Charsets.UTF_8)
                    val lists = ImportTextAndKeepParsers.parseHtml(
                        rawHtml = text,
                        fallbackTitle = fallbackTitle,
                        sourceFileName = file.fileName,
                        referenceNowMillis = referenceNowMillis,
                        timeZone = timeZone,
                    )
                    if (lists.isEmpty()) {
                        warnings.add(ImportFileWarning(file.fileName, ImportErrorReason.EMPTY_CONTENT))
                    } else {
                        parsedLists.addAll(lists)
                    }
                }
                ImportSourceFormat.DOCX -> {
                    when (val outcome = ImportDocumentParsers.parseDocx(
                        bytes = file.bytes,
                        fallbackTitle = fallbackTitle,
                        sourceFileName = file.fileName,
                        referenceNowMillis = referenceNowMillis,
                        timeZone = timeZone,
                    )) {
                        is ImportDocumentParsers.DocxParseOutcome.Success -> parsedLists.addAll(outcome.lists)
                        is ImportDocumentParsers.DocxParseOutcome.Failure -> {
                            warnings.add(ImportFileWarning(file.fileName, outcome.reason))
                        }
                    }
                }
                ImportSourceFormat.PDF -> {
                    when (val outcome = ImportDocumentParsers.parsePdf(
                        bytes = file.bytes,
                        fallbackTitle = fallbackTitle,
                        sourceFileName = file.fileName,
                        referenceNowMillis = referenceNowMillis,
                        timeZone = timeZone,
                    )) {
                        is ImportDocumentParsers.PdfParseOutcome.Success -> parsedLists.addAll(outcome.lists)
                        is ImportDocumentParsers.PdfParseOutcome.Failure -> {
                            warnings.add(ImportFileWarning(file.fileName, outcome.reason))
                        }
                    }
                }
                ImportSourceFormat.CSV -> {
                    val text = file.bytes.toString(Charsets.UTF_8)
                    val lists = ImportTextAndKeepParsers.parseCsv(
                        rawCsv = text,
                        fallbackTitle = fallbackTitle,
                        sourceFileName = file.fileName,
                        referenceNowMillis = referenceNowMillis,
                        timeZone = timeZone,
                    )
                    if (lists.isEmpty()) {
                        warnings.add(ImportFileWarning(file.fileName, ImportErrorReason.EMPTY_CONTENT))
                    } else {
                        parsedLists.addAll(lists)
                    }
                }
                ImportSourceFormat.MARKDOWN,
                ImportSourceFormat.PLAIN_TEXT,
                ImportSourceFormat.SHARED_TEXT,
                ImportSourceFormat.PASTED_TEXT,
                -> {
                    val text = file.bytes.toString(Charsets.UTF_8)
                    val lists = ImportTextAndKeepParsers.parsePlainTextOrMarkdown(
                        rawText = text,
                        fallbackTitle = fallbackTitle,
                        sourceFormat = format,
                        sourceFileName = file.fileName,
                        referenceNowMillis = referenceNowMillis,
                        timeZone = timeZone,
                    )
                    if (lists.isEmpty()) {
                        warnings.add(ImportFileWarning(file.fileName, ImportErrorReason.EMPTY_CONTENT))
                    } else {
                        parsedLists.addAll(lists)
                    }
                }
            }
            onFileProgress(index + 1, total)
        }

        return ImportParseResult(
            lists = parsedLists,
            warnings = warnings,
            totalSourcesProcessed = total,
        )
    }

    /**
     * Parses raw text from either Android Share (`ACTION_SEND`) or the "Paste text" fallback.
     */
    fun parseRawText(
        rawText: String,
        sourceFormat: ImportSourceFormat,
        subjectOrTitle: String? = null,
        defaultUntitledTitle: String = "Imported list",
        referenceNowMillis: Long = System.currentTimeMillis(),
        timeZone: TimeZone = TimeZone.getDefault(),
    ): ImportParseResult {
        val trimmed = rawText.trim()
        if (trimmed.isEmpty()) {
            return ImportParseResult(
                lists = emptyList(),
                warnings = listOf(ImportFileWarning(subjectOrTitle ?: defaultUntitledTitle, ImportErrorReason.EMPTY_CONTENT)),
                totalSourcesProcessed = 1,
            )
        }

        val fallback = subjectOrTitle?.trim()?.takeIf { it.isNotBlank() } ?: defaultUntitledTitle

        // Auto-detect if user pasted JSON (Keep Takeout) or HTML directly into "Paste text"
        val lists = when {
            trimmed.startsWith("{") || trimmed.startsWith("[") -> {
                ImportTextAndKeepParsers.parseGoogleKeepJson(
                    rawJson = trimmed,
                    fallbackTitle = fallback,
                    referenceNowMillis = referenceNowMillis,
                    timeZone = timeZone,
                ) ?: ImportTextAndKeepParsers.parsePlainTextOrMarkdown(
                    rawText = trimmed,
                    fallbackTitle = fallback,
                    sourceFormat = sourceFormat,
                    referenceNowMillis = referenceNowMillis,
                    timeZone = timeZone,
                )
            }
            trimmed.startsWith("<html", ignoreCase = true) ||
                trimmed.startsWith("<!doctype", ignoreCase = true) ||
                trimmed.contains("<li", ignoreCase = true) -> {
                ImportTextAndKeepParsers.parseHtml(
                    rawHtml = trimmed,
                    fallbackTitle = fallback,
                    referenceNowMillis = referenceNowMillis,
                    timeZone = timeZone,
                )
            }
            else -> {
                ImportTextAndKeepParsers.parsePlainTextOrMarkdown(
                    rawText = trimmed,
                    fallbackTitle = fallback,
                    sourceFormat = sourceFormat,
                    referenceNowMillis = referenceNowMillis,
                    timeZone = timeZone,
                )
            }
        }

        return if (lists.isEmpty()) {
            ImportParseResult(
                lists = emptyList(),
                warnings = listOf(ImportFileWarning(fallback, ImportErrorReason.EMPTY_CONTENT)),
                totalSourcesProcessed = 1,
            )
        } else {
            ImportParseResult(
                lists = lists,
                warnings = emptyList(),
                totalSourcesProcessed = 1,
            )
        }
    }

    internal fun detectFormat(fileName: String, mimeType: String?, bytes: ByteArray): ImportSourceFormat {
        val ext = ImportTextUtils.fileExtension(fileName)
        val mime = mimeType?.lowercase().orEmpty()

        // 1. Explicit unsupported extensions (images, audio, video, apk, exe, etc.)
        if (ext.isNotEmpty() && ext !in SUPPORTED_EXTENSIONS) {
            return ImportSourceFormat.UNSUPPORTED
        }

        // 2. Magic byte verification for binary containers
        val isPdfMagic = bytes.size >= 5 &&
            bytes[0] == '%'.code.toByte() &&
            bytes[1] == 'P'.code.toByte() &&
            bytes[2] == 'D'.code.toByte() &&
            bytes[3] == 'F'.code.toByte() &&
            bytes[4] == '-'.code.toByte()

        val isZipMagic = bytes.size >= 4 &&
            bytes[0] == 'P'.code.toByte() &&
            bytes[1] == 'K'.code.toByte() &&
            bytes[2] == 3.toByte() &&
            bytes[3] == 4.toByte()

        if (ext == "pdf" || mime == "application/pdf" || isPdfMagic) {
            return ImportSourceFormat.PDF
        }
        if (ext == "docx" ||
            mime == "application/vnd.openxmlformats-officedocument.wordprocessingml.document" ||
            (isZipMagic && ext.isEmpty())
        ) {
            return ImportSourceFormat.DOCX
        }
        if (ext == "json" || mime == "application/json") {
            return ImportSourceFormat.GOOGLE_KEEP_JSON
        }
        if (ext == "html" || ext == "htm" || mime == "text/html") {
            return ImportSourceFormat.HTML
        }
        if (ext == "csv" || mime == "text/csv" || mime == "text/comma-separated-values") {
            return ImportSourceFormat.CSV
        }
        if (ext == "md" || ext == "markdown" || mime == "text/markdown") {
            return ImportSourceFormat.MARKDOWN
        }
        if (ext == "txt" || mime.startsWith("text/plain")) {
            return ImportSourceFormat.PLAIN_TEXT
        }

        // Content sniffing when both extension and MIME are generic (e.g. Share content URI)
        val head = bytes.take(256).toByteArray().toString(Charsets.UTF_8).trimStart()
        return when {
            head.startsWith("{") || head.startsWith("[") -> ImportSourceFormat.GOOGLE_KEEP_JSON
            head.startsWith("<html", ignoreCase = true) || head.startsWith("<!doctype", ignoreCase = true) -> {
                ImportSourceFormat.HTML
            }
            looksLikePlainText(bytes) -> ImportSourceFormat.PLAIN_TEXT
            else -> ImportSourceFormat.UNSUPPORTED
        }
    }

    private fun looksLikePlainText(bytes: ByteArray): Boolean {
        val sampleSize = bytes.size.coerceAtMost(512)
        if (sampleSize == 0) return false
        var controlBytes = 0
        for (i in 0 until sampleSize) {
            val b = bytes[i].toInt() and 0xFF
            if (b == 0) return false
            if (b < 0x09 || (b in 0x0E..0x1F)) controlBytes++
        }
        return controlBytes < sampleSize / 10
    }
}

/**
 * Reads selected URIs from Android's Storage Access Framework (`OpenMultipleDocuments`) or
 * Share intents (`ACTION_SEND` / `ACTION_SEND_MULTIPLE`) on [Dispatchers.IO] without requiring
 * any storage permissions.
 */
object ImportFileReader {

    suspend fun readUris(
        context: Context,
        uris: List<Uri>,
    ): List<ImportInputFile> = withContext(Dispatchers.IO) {
        uris.distinct().mapIndexed { index, uri ->
            val fileName = resolveDisplayName(context, uri) ?: "document_${index + 1}"
            val mimeType = runCatching { context.contentResolver.getType(uri) }.getOrNull()
            readSingleUri(context, uri, fileName, mimeType)
        }
    }

    private fun readSingleUri(
        context: Context,
        uri: Uri,
        fileName: String,
        mimeType: String?,
    ): ImportInputFile {
        return try {
            val stream = context.contentResolver.openInputStream(uri)
                ?: return ImportInputFile(fileName, mimeType, ByteArray(0), ImportErrorReason.UNREADABLE_FILE)
            stream.use { input ->
                val out = ByteArrayOutputStream()
                val buf = ByteArray(16 * 1024)
                var total = 0
                while (true) {
                    val read = input.read(buf)
                    if (read <= 0) break
                    total += read
                    if (total > ListImportEngine.MAX_IMPORT_FILE_BYTES) {
                        return ImportInputFile(fileName, mimeType, ByteArray(0), ImportErrorReason.FILE_TOO_LARGE)
                    }
                    out.write(buf, 0, read)
                }
                ImportInputFile(fileName = fileName, mimeType = mimeType, bytes = out.toByteArray())
            }
        } catch (_: Exception) {
            ImportInputFile(fileName, mimeType, ByteArray(0), ImportErrorReason.UNREADABLE_FILE)
        }
    }

    private fun resolveDisplayName(context: Context, uri: Uri): String? {
        runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val col = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (col >= 0) {
                        val name = cursor.getString(col)
                        if (!name.isNullOrBlank()) return name
                    }
                }
            }
        }
        return uri.lastPathSegment?.substringAfterLast('/')
    }
}
