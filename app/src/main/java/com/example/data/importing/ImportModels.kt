package com.example.data.importing

import androidx.compose.runtime.Immutable

/**
 * Detected format of an imported file or text snippet.
 */
enum class ImportSourceFormat {
    GOOGLE_KEEP_JSON,
    GOOGLE_KEEP_HTML,
    DOCX,
    PDF,
    MARKDOWN,
    CSV,
    HTML,
    PLAIN_TEXT,
    SHARED_TEXT,
    PASTED_TEXT,
    UNSUPPORTED,
}

/**
 * Categorized, user-friendly reasons why a file or text payload could not be imported.
 */
enum class ImportErrorReason {
    UNSUPPORTED_FORMAT,
    EMPTY_CONTENT,
    CORRUPTED_FILE,
    PDF_IMAGE_ONLY,
    FILE_TOO_LARGE,
    UNREADABLE_FILE,
}

@Immutable
data class ParsedImportItem(
    val title: String,
    val isChecked: Boolean = false,
    val suggestedDateMillis: Long? = null,
    val detectedDateText: String? = null,
    val isRtl: Boolean = false,
)

@Immutable
data class ParsedImportList(
    val title: String,
    val items: List<ParsedImportItem>,
    val sourceFormat: ImportSourceFormat,
    val sourceFileName: String? = null,
    val isRtl: Boolean = false,
)

@Immutable
data class ImportFileWarning(
    val fileName: String,
    val reason: ImportErrorReason,
)

@Immutable
data class ImportParseResult(
    val lists: List<ParsedImportList>,
    val warnings: List<ImportFileWarning>,
    val totalSourcesProcessed: Int,
) {
    val totalItemCount: Int
        get() = lists.sumOf { it.items.size }
}

/**
 * Raw in-memory file payload read from Android's Storage Access Framework (zero storage permissions).
 */
data class ImportInputFile(
    val fileName: String,
    val mimeType: String? = null,
    val bytes: ByteArray,
    val readError: ImportErrorReason? = null,
)

internal object ImportTextUtils {
    private val ARABIC_OR_RTL_REGEX = Regex(
        "[\u0590-\u05FF\u0600-\u06FF\u0750-\u077F\u08A0-\u08FF\uFB50-\uFDFF\uFE70-\uFEFF]",
    )

    /**
     * Returns true if the first strong directional character (or majority of letters) is RTL
     * such as Arabic or Hebrew, so the UI renders list titles and items cleanly in RTL.
     */
    fun isRtlText(text: String): Boolean {
        if (text.isBlank()) return false
        var rtlCount = 0
        var ltrCount = 0
        for (ch in text) {
            val dir = Character.getDirectionality(ch)
            when (dir) {
                Character.DIRECTIONALITY_RIGHT_TO_LEFT,
                Character.DIRECTIONALITY_RIGHT_TO_LEFT_ARABIC,
                -> {
                    if (rtlCount == 0 && ltrCount == 0) return true
                    rtlCount++
                }
                Character.DIRECTIONALITY_LEFT_TO_RIGHT -> ltrCount++
            }
        }
        return rtlCount > 0 && rtlCount >= ltrCount || ARABIC_OR_RTL_REGEX.containsMatchIn(text) && ltrCount == 0
    }

    /**
     * Returns true if [text] contains any strong left-to-right letter (e.g., Latin/English),
     * used together with [isRtlText] so mixed-language files render English lines LTR even
     * when the app locale is Arabic (RTL).
     */
    fun hasStrongLtrText(text: String): Boolean {
        for (ch in text) {
            if (Character.getDirectionality(ch) == Character.DIRECTIONALITY_LEFT_TO_RIGHT) {
                return true
            }
        }
        return false
    }

    /**
     * Converts Arabic-Indic (`٠١٢٣٤٥٦٧٨٩`) and Eastern Arabic-Indic (`۰۱۲۳۴۵۶۷۸۹`) digits
     * to ASCII digits for reliable date and number parsing.
     */
    fun normalizeDigits(input: String): String {
        val sb = StringBuilder(input.length)
        for (ch in input) {
            when (ch) {
                in '\u0660'..'\u0669' -> sb.append(('0'.code + (ch.code - 0x0660)).toChar())
                in '\u06F0'..'\u06F9' -> sb.append(('0'.code + (ch.code - 0x06F0)).toChar())
                else -> sb.append(ch)
            }
        }
        return sb.toString()
    }

    fun cleanWhitespace(text: String): String {
        return text
            .replace('\u00A0', ' ')
            .replace("\uFEFF", "")
            .replace(Regex("[\\t ]+"), " ")
            .trim()
    }

    fun titleFromFileName(fileName: String?): String {
        if (fileName.isNullOrBlank()) return ""
        val base = fileName.substringAfterLast('/').substringAfterLast('\\')
        val withoutExt = base.substringBeforeLast('.', base)
        return cleanWhitespace(withoutExt.replace('_', ' ').replace('-', ' '))
    }

    fun fileExtension(fileName: String?): String {
        if (fileName.isNullOrBlank()) return ""
        val base = fileName.substringAfterLast('/').substringAfterLast('\\')
        val dot = base.lastIndexOf('.')
        return if (dot in 0 until base.lastIndex) base.substring(dot + 1).lowercase() else ""
    }
}
