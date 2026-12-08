package com.example

import com.example.data.importing.ImportDateDetector
import com.example.data.importing.ImportErrorReason
import com.example.data.importing.ImportInputFile
import com.example.data.importing.ImportSourceFormat
import com.example.data.importing.ListImportEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.util.Calendar
import java.util.TimeZone
import java.util.zip.Deflater
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class ImportParsersTest {

    private val utc: TimeZone = TimeZone.getTimeZone("UTC")

    // Fixed reference date: Sunday 2026-12-06 10:00:00 UTC
    private val refNowMillis: Long = Calendar.getInstance(utc).apply {
        set(2026, Calendar.DECEMBER, 6, 10, 0, 0)
        set(Calendar.MILLISECOND, 0)
    }.timeInMillis

    private fun ymd(epochMillis: Long): Triple<Int, Int, Int> {
        val cal = Calendar.getInstance(utc).apply { timeInMillis = epochMillis }
        return Triple(
            cal.get(Calendar.YEAR),
            cal.get(Calendar.MONTH) + 1,
            cal.get(Calendar.DAY_OF_MONTH),
        )
    }

    @Test
    fun googleKeepJson_checklistAndTextContent_parsedAccurately() {
        val keepChecklistJson = """
            {
              "title": "Weekend Groceries",
              "listContent": [
                { "text": "Fresh milk tomorrow", "isChecked": false },
                { "text": "Sourdough bread", "isChecked": true },
                { "text": "Olive oil 12/12", "isChecked": false }
              ]
            }
        """.trimIndent()

        val checklistFile = ImportInputFile(
            fileName = "Weekend_Groceries.json",
            mimeType = "application/json",
            bytes = keepChecklistJson.toByteArray(Charsets.UTF_8),
        )

        val keepTextNoteJson = """
            {
              "title": "Packing Notes",
              "textContent": "- Passport\n[x] Charger\n• Sunglasses"
            }
        """.trimIndent()

        val noteFile = ImportInputFile(
            fileName = "Packing_Notes.json",
            mimeType = "application/json",
            bytes = keepTextNoteJson.toByteArray(Charsets.UTF_8),
        )

        val result = ListImportEngine.parseFiles(
            files = listOf(checklistFile, noteFile),
            referenceNowMillis = refNowMillis,
            timeZone = utc,
        )

        assertEquals(0, result.warnings.size)
        assertEquals(2, result.lists.size)

        val groceries = result.lists[0]
        assertEquals("Weekend Groceries", groceries.title)
        assertEquals(ImportSourceFormat.GOOGLE_KEEP_JSON, groceries.sourceFormat)
        assertEquals(3, groceries.items.size)
        assertEquals("Fresh milk tomorrow", groceries.items[0].title)
        assertFalse(groceries.items[0].isChecked)
        assertNotNull(groceries.items[0].suggestedDateMillis)
        assertEquals(Triple(2026, 12, 7), ymd(groceries.items[0].suggestedDateMillis!!))
        assertEquals("Sourdough bread", groceries.items[1].title)
        assertTrue(groceries.items[1].isChecked)
        assertEquals(Triple(2026, 12, 12), ymd(groceries.items[2].suggestedDateMillis!!))

        val packing = result.lists[1]
        assertEquals("Packing Notes", packing.title)
        assertEquals(3, packing.items.size)
        assertEquals("Passport", packing.items[0].title)
        assertFalse(packing.items[0].isChecked)
        assertEquals("Charger", packing.items[1].title)
        assertTrue(packing.items[1].isChecked)
        assertEquals("Sunglasses", packing.items[2].title)
    }

    @Test
    fun googleKeepHtml_preservesCheckedStateAndArabicEntities() {
        val html = """
            <!doctype html>
            <html>
              <head><title>Keep Export</title></head>
              <body>
                <div class="note">
                  <div class="title">قائمة السوق</div>
                  <ul class="list">
                    <li class="listitem"><span class="bullet">&#9744;</span><span class="text">حليب غداً</span></li>
                    <li class="listitem checked"><span class="bullet">&#9745;</span><span class="text">خبز بلدي</span></li>
                  </ul>
                </div>
              </body>
            </html>
        """.trimIndent()

        val result = ListImportEngine.parseFiles(
            files = listOf(
                ImportInputFile(
                    fileName = "market.html",
                    mimeType = "text/html",
                    bytes = html.toByteArray(Charsets.UTF_8),
                ),
            ),
            referenceNowMillis = refNowMillis,
            timeZone = utc,
        )

        assertEquals(1, result.lists.size)
        val list = result.lists.first()
        assertEquals("قائمة السوق", list.title)
        assertTrue(list.isRtl)
        assertEquals(2, list.items.size)
        assertEquals("حليب غداً", list.items[0].title)
        assertFalse(list.items[0].isChecked)
        assertTrue(list.items[0].isRtl)
        assertEquals(Triple(2026, 12, 7), ymd(list.items[0].suggestedDateMillis!!))
        assertEquals("خبز بلدي", list.items[1].title)
        assertTrue(list.items[1].isChecked)
    }

    @Test
    fun plainTextAndMarkdown_stripsAllMarkersAndSplitsHeadingsIntoMultipleLists() {
        val markdown = """
            # Errands
            - Call dentist 3 Jan
            * Pick up dry cleaning
            • Buy batteries
            ☐ Water plants
            ☑ Pay rent
            [ ] Book flights
            [x] Renew gym membership
            1. Drop off package
            2) Wash car

            ## مهام المنزل
            ١. تنظيف المطبخ
            ٢) شراء قهوة ١٥ ديسمبر
        """.trimIndent()

        val result = ListImportEngine.parseRawText(
            rawText = markdown,
            sourceFormat = ImportSourceFormat.PASTED_TEXT,
            referenceNowMillis = refNowMillis,
            timeZone = utc,
        )

        assertEquals(2, result.lists.size)

        val errands = result.lists[0]
        assertEquals("Errands", errands.title)
        assertEquals(9, errands.items.size)
        assertEquals("Call dentist 3 Jan", errands.items[0].title)
        assertEquals(Triple(2027, 1, 3), ymd(errands.items[0].suggestedDateMillis!!))
        assertEquals("Pick up dry cleaning", errands.items[1].title)
        assertEquals("Buy batteries", errands.items[2].title)
        assertEquals("Water plants", errands.items[3].title)
        assertFalse(errands.items[3].isChecked)
        assertEquals("Pay rent", errands.items[4].title)
        assertTrue(errands.items[4].isChecked)
        assertEquals("Book flights", errands.items[5].title)
        assertFalse(errands.items[5].isChecked)
        assertEquals("Renew gym membership", errands.items[6].title)
        assertTrue(errands.items[6].isChecked)
        assertEquals("Drop off package", errands.items[7].title)
        assertEquals("Wash car", errands.items[8].title)

        val arabicList = result.lists[1]
        assertEquals("مهام المنزل", arabicList.title)
        assertTrue(arabicList.isRtl)
        assertEquals(2, arabicList.items.size)
        assertEquals("تنظيف المطبخ", arabicList.items[0].title)
        assertEquals("شراء قهوة ١٥ ديسمبر", arabicList.items[1].title)
        assertEquals(Triple(2026, 12, 15), ymd(arabicList.items[1].suggestedDateMillis!!))
    }

    @Test
    fun docx_parsesMultipleHeadingsAndNumberedListParagraphs() {
        val documentXml = """
            <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
            <w:document xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main">
              <w:body>
                <w:p>
                  <w:pPr><w:pStyle w:val="Heading1"/></w:pPr>
                  <w:r><w:t>Kitchen Renovations</w:t></w:r>
                </w:p>
                <w:p>
                  <w:pPr><w:numPr><w:ilvl w:val="0"/><w:numId w:val="1"/></w:numPr></w:pPr>
                  <w:r><w:t>Measure countertop</w:t></w:r>
                </w:p>
                <w:p>
                  <w:pPr><w:numPr><w:ilvl w:val="0"/><w:numId w:val="1"/></w:numPr></w:pPr>
                  <w:r><w:rPr><w:strike/></w:rPr><w:t>Order tiles</w:t></w:r>
                </w:p>
                <w:p>
                  <w:pPr><w:pStyle w:val="Heading2"/></w:pPr>
                  <w:r><w:t>Living Room</w:t></w:r>
                </w:p>
                <w:p>
                  <w:pPr><w:numPr><w:ilvl w:val="0"/><w:numId w:val="2"/></w:numPr></w:pPr>
                  <w:r><w:t>Pick paint color 12/12</w:t></w:r>
                </w:p>
              </w:body>
            </w:document>
        """.trimIndent()

        val docxBytes = buildDocxBytes(documentXml)
        val result = ListImportEngine.parseFiles(
            files = listOf(
                ImportInputFile(
                    fileName = "Home_Plan.docx",
                    mimeType = "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
                    bytes = docxBytes,
                ),
            ),
            referenceNowMillis = refNowMillis,
            timeZone = utc,
        )

        assertEquals(0, result.warnings.size)
        assertEquals(2, result.lists.size)
        assertEquals("Kitchen Renovations", result.lists[0].title)
        assertEquals(ImportSourceFormat.DOCX, result.lists[0].sourceFormat)
        assertEquals(2, result.lists[0].items.size)
        assertEquals("Measure countertop", result.lists[0].items[0].title)
        assertFalse(result.lists[0].items[0].isChecked)
        assertEquals("Order tiles", result.lists[0].items[1].title)
        assertTrue(result.lists[0].items[1].isChecked)

        assertEquals("Living Room", result.lists[1].title)
        assertEquals(1, result.lists[1].items.size)
        assertEquals("Pick paint color 12/12", result.lists[1].items[0].title)
        assertEquals(Triple(2026, 12, 12), ymd(result.lists[1].items[0].suggestedDateMillis!!))
    }

    @Test
    fun pdf_extractsFlateCompressedTextAndRejectsImageOnlyPdf() {
        val textPdfBytes = buildSimpleFlatePdf(
            listOf(
                "- Buy coffee beans",
                "[x] Pay electricity bill",
                "1. Dentist 3 Jan",
            ),
        )

        val textResult = ListImportEngine.parseFiles(
            files = listOf(
                ImportInputFile(
                    fileName = "Samsung_Note.pdf",
                    mimeType = "application/pdf",
                    bytes = textPdfBytes,
                ),
            ),
            referenceNowMillis = refNowMillis,
            timeZone = utc,
        )

        assertEquals(0, textResult.warnings.size)
        assertEquals(1, textResult.lists.size)
        assertEquals("Samsung Note", textResult.lists[0].title)
        assertEquals(ImportSourceFormat.PDF, textResult.lists[0].sourceFormat)
        assertEquals(3, textResult.lists[0].items.size)
        assertEquals("Buy coffee beans", textResult.lists[0].items[0].title)
        assertTrue(textResult.lists[0].items[1].isChecked)
        assertEquals("Dentist 3 Jan", textResult.lists[0].items[2].title)

        val imageOnlyPdf = "%PDF-1.4\n1 0 obj\n<< /Subtype /Image /Width 100 /Height 100 >>\nendobj\n%%EOF"
            .toByteArray(Charsets.ISO_8859_1)

        val imageResult = ListImportEngine.parseFiles(
            files = listOf(
                ImportInputFile(
                    fileName = "Scanned_Receipt.pdf",
                    mimeType = "application/pdf",
                    bytes = imageOnlyPdf,
                ),
            ),
            referenceNowMillis = refNowMillis,
            timeZone = utc,
        )

        assertTrue(imageResult.lists.isEmpty())
        assertEquals(1, imageResult.warnings.size)
        assertEquals(ImportErrorReason.PDF_IMAGE_ONLY, imageResult.warnings[0].reason)
    }

    @Test
    fun csv_groupsByListColumnAndRespectsCheckedColumn() {
        val csv = """
            List,Item,Done
            Groceries,"Apples, green",false
            Groceries,Cheese,true
            Hardware,Lightbulbs,no
        """.trimIndent()

        val result = ListImportEngine.parseFiles(
            files = listOf(
                ImportInputFile(
                    fileName = "export.csv",
                    mimeType = "text/csv",
                    bytes = csv.toByteArray(Charsets.UTF_8),
                ),
            ),
            referenceNowMillis = refNowMillis,
            timeZone = utc,
        )

        assertEquals(2, result.lists.size)
        assertEquals("Groceries", result.lists[0].title)
        assertEquals(2, result.lists[0].items.size)
        assertEquals("Apples, green", result.lists[0].items[0].title)
        assertFalse(result.lists[0].items[0].isChecked)
        assertEquals("Cheese", result.lists[0].items[1].title)
        assertTrue(result.lists[0].items[1].isChecked)
        assertEquals("Hardware", result.lists[1].title)
        assertEquals("Lightbulbs", result.lists[1].items[0].title)
    }

    @Test
    fun dateDetector_recognizesEnglishAndArabicDates() {
        val d1 = ImportDateDetector.detectDate("Dinner 12/12", refNowMillis, utc)
        assertNotNull(d1)
        assertEquals(Triple(2026, 12, 12), ymd(d1!!.epochMillis))

        val d2 = ImportDateDetector.detectDate("Dentist 3 Jan", refNowMillis, utc)
        assertNotNull(d2)
        assertEquals(Triple(2027, 1, 3), ymd(d2!!.epochMillis))

        val d3 = ImportDateDetector.detectDate("Submit report tomorrow", refNowMillis, utc)
        assertNotNull(d3)
        assertEquals(Triple(2026, 12, 7), ymd(d3!!.epochMillis))

        val d4 = ImportDateDetector.detectDate("موعد الطبيب ٣ يناير", refNowMillis, utc)
        assertNotNull(d4)
        assertEquals(Triple(2027, 1, 3), ymd(d4!!.epochMillis))

        val d5 = ImportDateDetector.detectDate("اجتماع بكرة", refNowMillis, utc)
        assertNotNull(d5)
        assertEquals(Triple(2026, 12, 7), ymd(d5!!.epochMillis))

        val d6 = ImportDateDetector.detectDate("رحلة ١٢/١٢", refNowMillis, utc)
        assertNotNull(d6)
        assertEquals(Triple(2026, 12, 12), ymd(d6!!.epochMillis))
    }

    @Test
    fun batchFiles_reportsFriendlyWarningsForUnsupportedAndEmptyFiles() {
        val result = ListImportEngine.parseFiles(
            files = listOf(
                ImportInputFile(
                    fileName = "photo.png",
                    mimeType = "image/png",
                    bytes = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47),
                ),
                ImportInputFile(
                    fileName = "blank.txt",
                    mimeType = "text/plain",
                    bytes = "   \n  ".toByteArray(Charsets.UTF_8),
                ),
                ImportInputFile(
                    fileName = "todo.txt",
                    mimeType = "text/plain",
                    bytes = "- Buy flowers".toByteArray(Charsets.UTF_8),
                ),
            ),
            referenceNowMillis = refNowMillis,
            timeZone = utc,
        )

        assertEquals(1, result.lists.size)
        assertEquals(2, result.warnings.size)
        assertEquals(ImportErrorReason.UNSUPPORTED_FORMAT, result.warnings[0].reason)
        assertEquals(ImportErrorReason.EMPTY_CONTENT, result.warnings[1].reason)
    }

    @Test
    fun keepJsonWithImages_ignoresAttachmentsAndSkipsImageOnlyNotes() {
        val keepWithImages = """
            {
              "attachments": [
                { "filePath": "1701234567.png", "mimetype": "image/png" },
                { "filePath": "receipt.jpg", "mimetype": "image/jpeg" }
              ],
              "title": "Market Run",
              "listContent": [
                { "text": "Fresh mint", "isChecked": false },
                { "text": "Olive oil", "isChecked": true }
              ]
            }
        """.trimIndent()

        val imageOnlyKeep = """
            {
              "attachments": [
                { "filePath": "whiteboard.png", "mimetype": "image/png" }
              ],
              "title": "Whiteboard",
              "textContent": ""
            }
        """.trimIndent()

        val result = ListImportEngine.parseFiles(
            files = listOf(
                ImportInputFile("market.json", "application/json", keepWithImages.toByteArray(Charsets.UTF_8)),
                ImportInputFile("whiteboard.json", "application/json", imageOnlyKeep.toByteArray(Charsets.UTF_8)),
            ),
            referenceNowMillis = refNowMillis,
            timeZone = utc,
        )

        assertEquals(1, result.lists.size)
        assertEquals("Market Run", result.lists[0].title)
        assertEquals(listOf("Fresh mint", "Olive oil"), result.lists[0].items.map { it.title })
        assertEquals(listOf(false, true), result.lists[0].items.map { it.isChecked })
        assertEquals(1, result.warnings.size)
        assertEquals("whiteboard.json", result.warnings[0].fileName)
        assertEquals(ImportErrorReason.EMPTY_CONTENT, result.warnings[0].reason)
    }

    @Test
    fun keepHtmlWithBase64Images_ignoresAttachmentsAndSkipsImageOnlyNote() {
        val hugeFakeBase64 = "A".repeat(120_000)
        val keepHtmlWithImage = """
            <!doctype html>
            <html><head><style>.note { color: red; }</style></head><body>
            <div class="note">
              <div class="heading">Dec 6, 2026, 10:00 AM</div>
              <div class="title">Hardware Store</div>
              <div class="attachments">
                <ul>
                  <li><img alt="receipt.jpg" src="data:image/jpeg;base64,$hugeFakeBase64" /><span>receipt.jpg</span></li>
                </ul>
              </div>
              <div class="content">
                <ul class="list">
                  <li class="listitem"><span class="bullet">&#9744;</span><span class="text">Screws</span></li>
                  <li class="listitem checked"><span class="bullet">&#9745;</span><span class="text">Paint roller</span></li>
                </ul>
              </div>
              <div class="labels"><span class="label">Home</span></div>
            </div>
            </body></html>
        """.trimIndent()

        val imageOnlyKeepHtml = """
            <!doctype html>
            <html><body>
            <div class="note">
              <div class="heading">Dec 6, 2026, 10:05 AM</div>
              <div class="title">Photo Only Note</div>
              <div class="attachments">
                <ul>
                  <li><img src="data:image/png;base64,$hugeFakeBase64" /><span>photo.png</span></li>
                </ul>
              </div>
              <div class="content"></div>
            </div>
            </body></html>
        """.trimIndent()

        val result = ListImportEngine.parseFiles(
            files = listOf(
                ImportInputFile("hardware.html", "text/html", keepHtmlWithImage.toByteArray(Charsets.UTF_8)),
                ImportInputFile("photo_only.html", "text/html", imageOnlyKeepHtml.toByteArray(Charsets.UTF_8)),
            ),
            referenceNowMillis = refNowMillis,
            timeZone = utc,
        )

        assertEquals(1, result.lists.size)
        assertEquals("Hardware Store", result.lists[0].title)
        assertEquals(listOf("Screws", "Paint roller"), result.lists[0].items.map { it.title })
        assertEquals(listOf(false, true), result.lists[0].items.map { it.isChecked })
        assertEquals(1, result.warnings.size)
        assertEquals("photo_only.html", result.warnings[0].fileName)
        assertEquals(ImportErrorReason.EMPTY_CONTENT, result.warnings[0].reason)
    }

    @Test
    fun mixedLanguages_detectsPerLineDirectionAndMixedDates() {
        val mixedText = """
            # Weekend Plan · خطة العطلة
            - Buy milk tomorrow
            - شراء خبز غداً
            [x] Dentist 15 Jan
            - موعد الطبيب ٣ يناير
            - Pay rent ١٢/١٢
        """.trimIndent()

        val result = ListImportEngine.parseRawText(
            rawText = mixedText,
            sourceFormat = ImportSourceFormat.PASTED_TEXT,
            referenceNowMillis = refNowMillis,
            timeZone = utc,
        )

        assertEquals(1, result.lists.size)
        val items = result.lists[0].items
        assertEquals(5, items.size)

        assertFalse(items[0].isRtl)
        assertEquals(Triple(2026, 12, 7), ymd(items[0].suggestedDateMillis!!))

        assertTrue(items[1].isRtl)
        assertEquals(Triple(2026, 12, 7), ymd(items[1].suggestedDateMillis!!))

        assertFalse(items[2].isRtl)
        assertTrue(items[2].isChecked)
        assertEquals(Triple(2027, 1, 15), ymd(items[2].suggestedDateMillis!!))

        assertTrue(items[3].isRtl)
        assertEquals(Triple(2027, 1, 3), ymd(items[3].suggestedDateMillis!!))

        assertFalse(items[4].isRtl)
        assertEquals(Triple(2026, 12, 12), ymd(items[4].suggestedDateMillis!!))
    }

    @Test
    fun veryLargeFile_parses1200ItemsCleanlyWithoutErrors() {
        val sb = StringBuilder(48_000)
        sb.appendLine("# Huge Inventory")
        for (i in 1..1200) {
            val marker = if (i % 4 == 0) "[x]" else "-"
            sb.appendLine("$marker Inventory item #$i")
        }

        val result = ListImportEngine.parseFiles(
            files = listOf(
                ImportInputFile(
                    fileName = "huge_inventory.txt",
                    mimeType = "text/plain",
                    bytes = sb.toString().toByteArray(Charsets.UTF_8),
                ),
            ),
            referenceNowMillis = refNowMillis,
            timeZone = utc,
        )

        assertEquals(0, result.warnings.size)
        assertEquals(1, result.lists.size)
        assertEquals("Huge Inventory", result.lists[0].title)
        assertEquals(1200, result.lists[0].items.size)
        assertEquals(300, result.lists[0].items.count { it.isChecked })
    }

    private fun buildDocxBytes(documentXml: String): ByteArray {
        val baos = ByteArrayOutputStream()
        ZipOutputStream(baos).use { zos ->
            zos.putNextEntry(ZipEntry("word/document.xml"))
            zos.write(documentXml.toByteArray(Charsets.UTF_8))
            zos.closeEntry()
        }
        return baos.toByteArray()
    }

    private fun buildSimpleFlatePdf(lines: List<String>): ByteArray {
        val streamContent = buildString {
            append("BT\n/F1 12 Tf\n")
            lines.forEach { line ->
                val escaped = line.replace("\\", "\\\\").replace("(", "\\(").replace(")", "\\)")
                append("($escaped) Tj T*\n")
            }
            append("ET\n")
        }.toByteArray(Charsets.ISO_8859_1)

        val deflater = Deflater()
        deflater.setInput(streamContent)
        deflater.finish()
        val compressedOut = ByteArrayOutputStream()
        val buf = ByteArray(1024)
        while (!deflater.finished()) {
            val n = deflater.deflate(buf)
            compressedOut.write(buf, 0, n)
        }
        deflater.end()
        val compressed = compressedOut.toByteArray()

        val pdfOut = ByteArrayOutputStream()
        pdfOut.write("%PDF-1.4\n1 0 obj\n<< /Filter /FlateDecode /Length ${compressed.size} >>\nstream\n".toByteArray(Charsets.ISO_8859_1))
        pdfOut.write(compressed)
        pdfOut.write("\nendstream\nendobj\n%%EOF\n".toByteArray(Charsets.ISO_8859_1))
        return pdfOut.toByteArray()
    }
}
