package com.example.data.importing

import org.w3c.dom.Element
import org.w3c.dom.Node
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.text.Normalizer
import java.util.TimeZone
import java.util.zip.Inflater
import java.util.zip.ZipInputStream
import javax.xml.parsers.DocumentBuilderFactory

/**
 * On-device parsers for Word / Google Docs / Samsung Notes `.docx` files
 * (reading `word/document.xml` and `word/styles.xml` inside the ZIP container)
 * and text-only `.pdf` files (decompressing FlateDecode streams, decoding ToUnicode CMaps,
 * and extracting text runs on-device with zero external native/PDF bloat).
 */
internal object ImportDocumentParsers {

    private const val MAX_UNCOMPRESSED_XML_BYTES = 15 * 1024 * 1024 // 15 MB zip-bomb safety cap
    private const val MAX_PDF_STREAM_BYTES = 12 * 1024 * 1024

    // -------------------------------------------------------------------------
    // DOCX Parser (word/document.xml + word/styles.xml)
    // -------------------------------------------------------------------------
    sealed interface DocxParseOutcome {
        data class Success(val lists: List<ParsedImportList>) : DocxParseOutcome
        data class Failure(val reason: ImportErrorReason) : DocxParseOutcome
    }

    fun parseDocx(
        bytes: ByteArray,
        fallbackTitle: String,
        sourceFileName: String? = null,
        referenceNowMillis: Long = System.currentTimeMillis(),
        timeZone: TimeZone = TimeZone.getDefault(),
    ): DocxParseOutcome {
        var documentXmlBytes: ByteArray? = null
        var stylesXmlBytes: ByteArray? = null

        try {
            ZipInputStream(ByteArrayInputStream(bytes)).use { zis ->
                var entry = zis.nextEntry
                while (entry != null) {
                    val normalizedName = entry.name.replace('\\', '/').lowercase()
                    when (normalizedName) {
                        "word/document.xml" -> documentXmlBytes = readBounded(zis, MAX_UNCOMPRESSED_XML_BYTES)
                        "word/styles.xml" -> stylesXmlBytes = readBounded(zis, 4 * 1024 * 1024)
                    }
                    zis.closeEntry()
                    entry = zis.nextEntry
                }
            }
        } catch (_: Exception) {
            return DocxParseOutcome.Failure(ImportErrorReason.CORRUPTED_FILE)
        }

        val docBytes = documentXmlBytes ?: return DocxParseOutcome.Failure(ImportErrorReason.CORRUPTED_FILE)

        val headingStyleIds = mutableSetOf<String>()
        if (stylesXmlBytes != null) {
            runCatching { extractHeadingStyleIds(stylesXmlBytes!!, headingStyleIds) }
        }

        return try {
            val dbf = DocumentBuilderFactory.newInstance().apply {
                isNamespaceAware = true
                // Hardened XML parser against XXE / external entities
                runCatching { setFeature("http://apache.org/xml/features/disallow-doctype-decl", true) }
                runCatching { setFeature("http://xml.org/sax/features/external-general-entities", false) }
                runCatching { setFeature("http://xml.org/sax/features/external-parameter-entities", false) }
            }
            val document = dbf.newDocumentBuilder().parse(ByteArrayInputStream(docBytes))
            val paragraphs = extractDocxParagraphs(document.documentElement, headingStyleIds)
            if (paragraphs.isEmpty()) {
                return DocxParseOutcome.Failure(ImportErrorReason.EMPTY_CONTENT)
            }

            val sections = mutableListOf<Pair<String?, MutableList<ParsedImportItem>>>()
            var currentTitle: String? = null
            var currentItems = mutableListOf<ParsedImportItem>()

            fun flush() {
                if (currentItems.isNotEmpty()) {
                    sections.add(currentTitle to currentItems)
                    currentItems = mutableListOf()
                }
            }

            val hasHeadings = paragraphs.any { it.isHeading }
            for (index in paragraphs.indices) {
                val para = paragraphs[index]
                val cleanText = ImportTextUtils.cleanWhitespace(para.text)
                if (cleanText.isEmpty()) continue

                if (para.isHeading) {
                    flush()
                    currentTitle = cleanText
                    continue
                }

                // If there are no formal Heading styles, a non-list opening paragraph immediately
                // followed by a bulleted/numbered Word list becomes the list title.
                if (!hasHeadings &&
                    !para.isListItem &&
                    currentTitle == null &&
                    currentItems.isEmpty() &&
                    cleanText.length <= 72 &&
                    paragraphs.getOrNull(index + 1)?.isListItem == true
                ) {
                    currentTitle = cleanText
                    continue
                }

                val parsedItem = ImportTextAndKeepParsers.parseSingleLineToItem(
                    rawLine = cleanText,
                    referenceNowMillis = referenceNowMillis,
                    timeZone = timeZone,
                ) ?: continue
                currentItems.add(
                    parsedItem.copy(
                        isChecked = parsedItem.isChecked || para.isChecked,
                    ),
                )
            }
            flush()

            if (sections.isEmpty()) {
                DocxParseOutcome.Failure(ImportErrorReason.EMPTY_CONTENT)
            } else {
                val lists = sections.mapIndexed { idx, (title, items) ->
                    val resolvedTitle = title?.takeIf { it.isNotBlank() }
                        ?: if (sections.size == 1) fallbackTitle else "$fallbackTitle (${idx + 1})"
                    ParsedImportList(
                        title = resolvedTitle,
                        items = items,
                        sourceFormat = ImportSourceFormat.DOCX,
                        sourceFileName = sourceFileName,
                        isRtl = ImportTextUtils.isRtlText(resolvedTitle) || items.any { it.isRtl },
                    )
                }
                DocxParseOutcome.Success(lists)
            }
        } catch (_: Exception) {
            DocxParseOutcome.Failure(ImportErrorReason.CORRUPTED_FILE)
        }
    }

    private data class DocxParagraph(
        val text: String,
        val isHeading: Boolean,
        val isListItem: Boolean,
        val isChecked: Boolean,
    )

    private fun extractHeadingStyleIds(stylesXmlBytes: ByteArray, out: MutableSet<String>) {
        val dbf = DocumentBuilderFactory.newInstance().apply {
            isNamespaceAware = true
            runCatching { setFeature("http://apache.org/xml/features/disallow-doctype-decl", true) }
        }
        val doc = dbf.newDocumentBuilder().parse(ByteArrayInputStream(stylesXmlBytes))
        val styles = doc.getElementsByTagNameNS("*", "style")
        for (i in 0 until styles.length) {
            val el = styles.item(i) as? Element ?: continue
            val styleId = el.getAttributeNS("*", "styleId").ifBlank { el.getAttribute("w:styleId") }
            if (styleId.isBlank()) continue
            var isHeading = isHeadingStyleName(styleId)
            val children = el.childNodes
            for (j in 0 until children.length) {
                val child = children.item(j) as? Element ?: continue
                val local = child.localName ?: child.nodeName.substringAfter(':')
                if (local == "name") {
                    val nameVal = child.getAttributeNS("*", "val").ifBlank { child.getAttribute("w:val") }
                    if (isHeadingStyleName(nameVal)) isHeading = true
                } else if (local == "pPr" && hasDescendantLocalName(child, "outlineLvl")) {
                    isHeading = true
                }
            }
            if (isHeading) out.add(styleId.lowercase())
        }
    }

    private fun extractDocxParagraphs(root: Element, headingStyleIds: Set<String>): List<DocxParagraph> {
        val result = mutableListOf<DocxParagraph>()
        val bodyNodes = root.getElementsByTagNameNS("*", "body")
        val searchRoot = if (bodyNodes.length > 0) bodyNodes.item(0) as Element else root
        collectParagraphsRecursively(searchRoot, headingStyleIds, result)
        return result
    }

    private fun collectParagraphsRecursively(
        node: Node,
        headingStyleIds: Set<String>,
        out: MutableList<DocxParagraph>,
    ) {
        val children = node.childNodes
        for (i in 0 until children.length) {
            val child = children.item(i)
            if (child !is Element) continue
            val local = child.localName ?: child.nodeName.substringAfter(':')
            if (local == "p") {
                parseDocxParagraphElement(child, headingStyleIds)?.let { out.add(it) }
            } else if (local == "sdt" || local == "sdtContent" || local == "tbl" || local == "tr" || local == "tc") {
                // Check for Word content-control checkbox (<w14:checkbox><w14:checked w14:val="1"/></w14:checkbox>)
                val sdtChecked = if (local == "sdt") detectSdtCheckboxChecked(child) else null
                val beforeSize = out.size
                collectParagraphsRecursively(child, headingStyleIds, out)
                if (sdtChecked == true) {
                    for (k in beforeSize until out.size) {
                        out[k] = out[k].copy(isChecked = true, isListItem = true)
                    }
                }
            }
        }
    }

    private fun parseDocxParagraphElement(pEl: Element, headingStyleIds: Set<String>): DocxParagraph? {
        var isHeading = false
        var isListItem = false
        var isChecked = false
        val textBuilder = StringBuilder()

        val children = pEl.childNodes
        for (i in 0 until children.length) {
            val child = children.item(i) as? Element ?: continue
            val local = child.localName ?: child.nodeName.substringAfter(':')
            when (local) {
                "pPr" -> {
                    val pPrChildren = child.childNodes
                    for (j in 0 until pPrChildren.length) {
                        val prop = pPrChildren.item(j) as? Element ?: continue
                        val pLocal = prop.localName ?: prop.nodeName.substringAfter(':')
                        when (pLocal) {
                            "pStyle" -> {
                                val styleVal = prop.getAttributeNS("*", "val")
                                    .ifBlank { prop.getAttribute("w:val") }
                                if (styleVal.lowercase() in headingStyleIds || isHeadingStyleName(styleVal)) {
                                    isHeading = true
                                }
                            }
                            "outlineLvl" -> isHeading = true
                            "numPr" -> isListItem = true
                        }
                    }
                }
                else -> {
                    extractRunTextAndState(child, textBuilder) { checked ->
                        if (checked) isChecked = true
                    }
                }
            }
        }

        val rawText = textBuilder.toString()
        if (rawText.isBlank()) return null
        return DocxParagraph(
            text = rawText,
            isHeading = isHeading,
            isListItem = isListItem,
            isChecked = isChecked,
        )
    }

    private fun extractRunTextAndState(
        element: Element,
        sb: StringBuilder,
        onCheckedDetected: (Boolean) -> Unit,
    ) {
        val local = element.localName ?: element.nodeName.substringAfter(':')
        when (local) {
            "drawing", "pict", "Fallback", "imagedata", "object", "binData" -> return
            "t" -> sb.append(element.textContent ?: "")
            "tab" -> sb.append(' ')
            "br", "cr" -> sb.append(' ')
            "strike", "dstrike" -> {
                val valAttr = element.getAttributeNS("*", "val").ifBlank { element.getAttribute("w:val") }
                if (valAttr != "0" && valAttr.lowercase() != "false") {
                    onCheckedDetected(true)
                }
            }
            "checkBox" -> {
                val checkedEls = element.getElementsByTagNameNS("*", "checked")
                for (i in 0 until checkedEls.length) {
                    val c = checkedEls.item(i) as? Element ?: continue
                    val v = c.getAttributeNS("*", "val").ifBlank { c.getAttribute("w:val") }
                    if (v.isEmpty() || v == "1" || v.equals("true", ignoreCase = true)) {
                        onCheckedDetected(true)
                    }
                }
            }
            else -> {
                val children = element.childNodes
                for (i in 0 until children.length) {
                    val child = children.item(i) as? Element ?: continue
                    extractRunTextAndState(child, sb, onCheckedDetected)
                }
            }
        }
    }

    private fun detectSdtCheckboxChecked(sdtEl: Element): Boolean? {
        val checkboxes = sdtEl.getElementsByTagNameNS("*", "checkbox")
        if (checkboxes.length == 0) return null
        val cb = checkboxes.item(0) as? Element ?: return null
        val checkedNodes = cb.getElementsByTagNameNS("*", "checked")
        if (checkedNodes.length == 0) return false
        val checkedEl = checkedNodes.item(0) as? Element ?: return false
        val value = checkedEl.getAttributeNS("*", "val").ifBlank { checkedEl.getAttribute("w14:val") }
        return value == "1" || value.equals("true", ignoreCase = true)
    }

    private fun hasDescendantLocalName(el: Element, localName: String): Boolean {
        return el.getElementsByTagNameNS("*", localName).length > 0
    }

    private fun isHeadingStyleName(style: String): Boolean {
        val lower = style.trim().lowercase()
        return lower.startsWith("heading") ||
            lower.startsWith("title") ||
            lower == "subtitle" ||
            lower.startsWith("عنوان")
    }

    private fun readBounded(zis: ZipInputStream, maxBytes: Int): ByteArray {
        val out = ByteArrayOutputStream()
        val buf = ByteArray(8192)
        var total = 0
        while (true) {
            val read = zis.read(buf)
            if (read <= 0) break
            total += read
            if (total > maxBytes) error("DOCX XML exceeded safety size limit")
            out.write(buf, 0, read)
        }
        return out.toByteArray()
    }

    // -------------------------------------------------------------------------
    // On-Device PDF Text-Only Extractor (FlateDecode + ToUnicode CMap + BT/ET)
    // -------------------------------------------------------------------------
    sealed interface PdfParseOutcome {
        data class Success(val lists: List<ParsedImportList>) : PdfParseOutcome
        data class Failure(val reason: ImportErrorReason) : PdfParseOutcome
    }

    fun parsePdf(
        bytes: ByteArray,
        fallbackTitle: String,
        sourceFileName: String? = null,
        referenceNowMillis: Long = System.currentTimeMillis(),
        timeZone: TimeZone = TimeZone.getDefault(),
    ): PdfParseOutcome {
        val header = bytes.take(16).toByteArray().toString(Charsets.ISO_8859_1)
        if (!header.contains("%PDF-")) {
            return PdfParseOutcome.Failure(ImportErrorReason.CORRUPTED_FILE)
        }

        val extractedText = runCatching { extractPdfText(bytes) }.getOrElse {
            return PdfParseOutcome.Failure(ImportErrorReason.CORRUPTED_FILE)
        }

        if (extractedText.isBlank()) {
            return PdfParseOutcome.Failure(ImportErrorReason.PDF_IMAGE_ONLY)
        }

        val lists = ImportTextAndKeepParsers.parsePlainTextOrMarkdown(
            rawText = extractedText,
            fallbackTitle = fallbackTitle,
            sourceFormat = ImportSourceFormat.PDF,
            sourceFileName = sourceFileName,
            referenceNowMillis = referenceNowMillis,
            timeZone = timeZone,
        )
        return if (lists.isEmpty()) {
            PdfParseOutcome.Failure(ImportErrorReason.PDF_IMAGE_ONLY)
        } else {
            PdfParseOutcome.Success(lists)
        }
    }

    internal fun extractPdfText(pdfBytes: ByteArray): String {
        val rawLatin1 = String(pdfBytes, Charsets.ISO_8859_1)
        val decodedStreams = mutableListOf<String>()
        val toUnicodeMap = LinkedHashMap<Int, String>()

        // Find every `stream ... endstream` block and inspect preceding dictionary for /FlateDecode
        var searchPos = 0
        while (searchPos < rawLatin1.length) {
            val streamIdx = rawLatin1.indexOf("stream", searchPos)
            if (streamIdx < 0) break

            // Ensure `stream` is not `endstream`
            if (streamIdx >= 3 && rawLatin1.substring(streamIdx - 3, streamIdx) == "end") {
                searchPos = streamIdx + 6
                continue
            }

            // Stream data starts right after \r\n or \n following `stream`
            var dataStart = streamIdx + 6
            if (dataStart < rawLatin1.length && rawLatin1[dataStart] == '\r') dataStart++
            if (dataStart < rawLatin1.length && rawLatin1[dataStart] == '\n') {
                dataStart++
            } else {
                searchPos = streamIdx + 6
                continue
            }

            val endStreamIdx = rawLatin1.indexOf("endstream", dataStart)
            if (endStreamIdx < 0) break

            var dataEnd = endStreamIdx
            while (dataEnd > dataStart && (pdfBytes[dataEnd - 1] == '\n'.code.toByte() || pdfBytes[dataEnd - 1] == '\r'.code.toByte())) {
                dataEnd--
            }

            val dictLookbackStart = (streamIdx - 512).coerceAtLeast(0)
            val dictHeader = rawLatin1.substring(dictLookbackStart, streamIdx)
            val isFlate = dictHeader.contains("/FlateDecode")
            val isImage = dictHeader.contains("/Subtype") && dictHeader.contains("/Image")

            if (!isImage && dataEnd > dataStart) {
                val slice = pdfBytes.copyOfRange(dataStart, dataEnd)
                val streamBytes = if (isFlate) inflateZlib(slice) else slice
                if (streamBytes != null && streamBytes.isNotEmpty()) {
                    val streamText = String(streamBytes, Charsets.ISO_8859_1)
                    if (streamText.contains("beginbfchar") || streamText.contains("beginbfrange")) {
                        parseToUnicodeCMap(streamText, toUnicodeMap)
                    } else if (streamText.contains("BT") && (streamText.contains("Tj") || streamText.contains("TJ") || streamText.contains("'"))) {
                        decodedStreams.add(streamText)
                    }
                }
            }
            searchPos = endStreamIdx + 9
        }

        if (decodedStreams.isEmpty()) return ""

        val allLines = StringBuilder()
        for (contentStream in decodedStreams) {
            val pageText = parsePdfContentStream(contentStream, toUnicodeMap)
            if (pageText.isNotBlank()) {
                if (allLines.isNotEmpty()) allLines.append('\n')
                allLines.append(pageText)
            }
        }
        // Normalize Arabic Presentation Forms (FB50-FEFF) to standard Arabic letters
        val normalized = Normalizer.normalize(allLines.toString(), Normalizer.Form.NFKC)
        return normalized
    }

    private fun inflateZlib(compressed: ByteArray): ByteArray? {
        fun attempt(nowrap: Boolean): ByteArray? {
            val inflater = Inflater(nowrap)
            return try {
                inflater.setInput(compressed)
                val out = ByteArrayOutputStream()
                val buf = ByteArray(8192)
                var total = 0
                while (!inflater.finished()) {
                    val count = inflater.inflate(buf)
                    if (count == 0) {
                        if (inflater.needsInput() || inflater.needsDictionary()) break
                    }
                    total += count
                    if (total > MAX_PDF_STREAM_BYTES) break
                    out.write(buf, 0, count)
                }
                if (out.size() > 0) out.toByteArray() else null
            } catch (_: Exception) {
                null
            } finally {
                inflater.end()
            }
        }
        return attempt(false) ?: attempt(true)
    }

    private fun parseToUnicodeCMap(cmap: String, out: MutableMap<Int, String>) {
        // Parse `beginbfchar ... endbfchar`: <0041> <0627>
        val bfCharBlock = Regex("""(?s)beginbfchar(.*?)endbfchar""")
        val pairRegex = Regex("""<([0-9A-Fa-f]+)>\s*<([0-9A-Fa-f]+)>""")
        for (block in bfCharBlock.findAll(cmap)) {
            for (m in pairRegex.findAll(block.groupValues[1])) {
                val src = m.groupValues[1].toIntOrNull(16) ?: continue
                val dst = decodeUtf16Hex(m.groupValues[2])
                if (dst.isNotEmpty()) out[src] = dst
            }
        }
        // Parse `beginbfrange ... endbfrange`: <0001> <0005> <0627>
        val bfRangeBlock = Regex("""(?s)beginbfrange(.*?)endbfrange""")
        val rangeRegex = Regex("""<([0-9A-Fa-f]+)>\s*<([0-9A-Fa-f]+)>\s*<([0-9A-Fa-f]+)>""")
        for (block in bfRangeBlock.findAll(cmap)) {
            for (m in rangeRegex.findAll(block.groupValues[1])) {
                val start = m.groupValues[1].toIntOrNull(16) ?: continue
                val end = m.groupValues[2].toIntOrNull(16) ?: continue
                var dstCode = m.groupValues[3].toIntOrNull(16) ?: continue
                if (end < start || end - start > 512) continue
                for (code in start..end) {
                    if (Character.isValidCodePoint(dstCode)) {
                        out[code] = String(Character.toChars(dstCode))
                    }
                    dstCode++
                }
            }
        }
    }

    private fun parsePdfContentStream(stream: String, cmap: Map<Int, String>): String {
        val output = StringBuilder()
        var inTextObject = false
        val operands = mutableListOf<PdfOperand>()
        var i = 0
        val n = stream.length
        var lastTmY: Double? = null

        while (i < n) {
            val c = stream[i]
            when {
                c.isWhitespace() -> i++
                c == '%' -> {
                    while (i < n && stream[i] != '\n' && stream[i] != '\r') i++
                }
                c == '(' -> {
                    val (str, nextIdx) = readPdfLiteralString(stream, i)
                    operands.add(PdfOperand.Literal(str))
                    i = nextIdx
                }
                c == '<' && i + 1 < n && stream[i + 1] != '<' -> {
                    val end = stream.indexOf('>', i + 1)
                    if (end < 0) break
                    val hex = stream.substring(i + 1, end).filter { !it.isWhitespace() }
                    operands.add(PdfOperand.Hex(hex))
                    i = end + 1
                }
                c == '[' -> {
                    val (arr, nextIdx) = readPdfArray(stream, i)
                    operands.add(PdfOperand.Array(arr))
                    i = nextIdx
                }
                c == '/' -> {
                    val start = i
                    i++
                    while (i < n && !isPdfDelimiter(stream[i])) i++
                    operands.add(PdfOperand.Token(stream.substring(start, i)))
                }
                else -> {
                    val start = i
                    while (i < n && !isPdfDelimiter(stream[i])) i++
                    val token = stream.substring(start, i)
                    if (token.isEmpty()) {
                        i++
                        continue
                    }
                    when (token) {
                        "BT" -> {
                            inTextObject = true
                            lastTmY = null
                            operands.clear()
                        }
                        "ET" -> {
                            if (inTextObject && output.isNotEmpty() && output.last() != '\n') {
                                output.append('\n')
                            }
                            inTextObject = false
                            operands.clear()
                        }
                        "T*" -> {
                            if (inTextObject) output.append('\n')
                            operands.clear()
                        }
                        "Td", "TD" -> {
                            if (inTextObject && operands.size >= 2) {
                                val ty = (operands[operands.size - 1] as? PdfOperand.Token)?.value?.toDoubleOrNull() ?: 0.0
                                if (kotlin.math.abs(ty) > 1.0 && output.isNotEmpty() && output.last() != '\n') {
                                    output.append('\n')
                                }
                            }
                            operands.clear()
                        }
                        "Tm" -> {
                            if (inTextObject && operands.size >= 6) {
                                val ty = (operands[operands.size - 1] as? PdfOperand.Token)?.value?.toDoubleOrNull()
                                if (ty != null && lastTmY != null && kotlin.math.abs(ty - lastTmY!!) > 2.0) {
                                    if (output.isNotEmpty() && output.last() != '\n') output.append('\n')
                                }
                                if (ty != null) lastTmY = ty
                            }
                            operands.clear()
                        }
                        "Tj" -> {
                            if (inTextObject && operands.isNotEmpty()) {
                                output.append(decodePdfTextOperand(operands.last(), cmap))
                            }
                            operands.clear()
                        }
                        "'", "\"" -> {
                            if (inTextObject && operands.isNotEmpty()) {
                                if (output.isNotEmpty() && output.last() != '\n') output.append('\n')
                                output.append(decodePdfTextOperand(operands.last(), cmap))
                            }
                            operands.clear()
                        }
                        "TJ" -> {
                            if (inTextObject && operands.isNotEmpty()) {
                                val arr = operands.last() as? PdfOperand.Array
                                if (arr != null) {
                                    for (elem in arr.items) {
                                        when (elem) {
                                            is PdfOperand.Literal, is PdfOperand.Hex -> {
                                                output.append(decodePdfTextOperand(elem, cmap))
                                            }
                                            is PdfOperand.Token -> {
                                                val kern = elem.value.toDoubleOrNull()
                                                if (kern != null && kern < -180.0 && output.isNotEmpty() && output.last() != ' ') {
                                                    output.append(' ')
                                                }
                                            }
                                            else -> {}
                                        }
                                    }
                                }
                            }
                            operands.clear()
                        }
                        else -> {
                            // Number or non-text operator
                            if (token[0].isDigit() || token[0] == '-' || token[0] == '+' || token[0] == '.') {
                                operands.add(PdfOperand.Token(token))
                            } else {
                                operands.clear()
                            }
                        }
                    }
                }
            }
        }
        return output.toString()
    }

    private sealed interface PdfOperand {
        data class Literal(val raw: String) : PdfOperand
        data class Hex(val hex: String) : PdfOperand
        data class Token(val value: String) : PdfOperand
        data class Array(val items: List<PdfOperand>) : PdfOperand
    }

    private fun readPdfLiteralString(stream: String, startIndex: Int): Pair<String, Int> {
        val sb = StringBuilder()
        var i = startIndex + 1
        var depth = 1
        val n = stream.length
        while (i < n && depth > 0) {
            val c = stream[i++]
            when (c) {
                '(' -> {
                    depth++
                    sb.append('(')
                }
                ')' -> {
                    depth--
                    if (depth > 0) sb.append(')')
                }
                '\\' -> {
                    if (i >= n) break
                    val esc = stream[i++]
                    when (esc) {
                        'n' -> sb.append('\n')
                        'r' -> sb.append('\r')
                        't' -> sb.append('\t')
                        'b' -> sb.append('\b')
                        'f' -> sb.append('\u000C')
                        '(', ')', '\\' -> sb.append(esc)
                        '\r' -> if (i < n && stream[i] == '\n') i++
                        '\n' -> {}
                        in '0'..'7' -> {
                            val oct = StringBuilder().append(esc)
                            repeat(2) {
                                if (i < n && stream[i] in '0'..'7') oct.append(stream[i++])
                            }
                            sb.append(oct.toString().toInt(8).toChar())
                        }
                        else -> sb.append(esc)
                    }
                }
                else -> sb.append(c)
            }
        }
        return sb.toString() to i
    }

    private fun readPdfArray(stream: String, startIndex: Int): Pair<List<PdfOperand>, Int> {
        val items = mutableListOf<PdfOperand>()
        var i = startIndex + 1
        val n = stream.length
        while (i < n) {
            val c = stream[i]
            when {
                c.isWhitespace() -> i++
                c == ']' -> return items to (i + 1)
                c == '(' -> {
                    val (s, next) = readPdfLiteralString(stream, i)
                    items.add(PdfOperand.Literal(s))
                    i = next
                }
                c == '<' && i + 1 < n && stream[i + 1] != '<' -> {
                    val end = stream.indexOf('>', i + 1)
                    if (end < 0) return items to n
                    items.add(PdfOperand.Hex(stream.substring(i + 1, end).filter { !it.isWhitespace() }))
                    i = end + 1
                }
                else -> {
                    val start = i
                    while (i < n && !isPdfDelimiter(stream[i])) i++
                    if (i > start) items.add(PdfOperand.Token(stream.substring(start, i))) else i++
                }
            }
        }
        return items to n
    }

    private fun decodePdfTextOperand(op: PdfOperand, cmap: Map<Int, String>): String {
        return when (op) {
            is PdfOperand.Literal -> {
                if (op.raw.length >= 2 && op.raw[0].code == 0xFE && op.raw[1].code == 0xFF) {
                    val bytes = op.raw.substring(2).toByteArray(Charsets.ISO_8859_1)
                    String(bytes, Charsets.UTF_16BE)
                } else if (cmap.isNotEmpty()) {
                    val sb = StringBuilder()
                    for (ch in op.raw) {
                        sb.append(cmap[ch.code] ?: ch)
                    }
                    sb.toString()
                } else {
                    op.raw
                }
            }
            is PdfOperand.Hex -> decodePdfHexString(op.hex, cmap)
            else -> ""
        }
    }

    private fun decodePdfHexString(hex: String, cmap: Map<Int, String>): String {
        if (hex.isEmpty()) return ""
        val padded = if (hex.length % 2 == 1) "${hex}0" else hex
        // UTF-16BE BOM
        if (padded.startsWith("FEFF", ignoreCase = true)) {
            return decodeUtf16Hex(padded.substring(4))
        }
        // Try 2-byte glyph codes via ToUnicode CMap first
        if (cmap.isNotEmpty() && padded.length % 4 == 0) {
            val sb = StringBuilder()
            var matched = 0
            for (i in padded.indices step 4) {
                val code = padded.substring(i, i + 4).toIntOrNull(16) ?: continue
                val mapped = cmap[code]
                if (mapped != null) {
                    sb.append(mapped)
                    matched++
                }
            }
            if (matched > 0) return sb.toString()
        }
        // Try 1-byte glyph codes via ToUnicode CMap or Latin-1
        val sb = StringBuilder()
        for (i in padded.indices step 2) {
            val code = padded.substring(i, i + 2).toIntOrNull(16) ?: continue
            sb.append(cmap[code] ?: code.toChar())
        }
        return sb.toString()
    }

    private fun decodeUtf16Hex(hex: String): String {
        val bytes = ByteArray(hex.length / 2)
        for (i in bytes.indices) {
            bytes[i] = hex.substring(i * 2, i * 2 + 2).toInt(16).toByte()
        }
        return String(bytes, Charsets.UTF_16BE)
    }

    private fun isPdfDelimiter(c: Char): Boolean {
        return c.isWhitespace() || c in "()<>[]{}/%"
    }
}
