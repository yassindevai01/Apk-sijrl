package com.example.data.importexport

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import com.example.util.ArabicNormalizer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserFactory
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.charset.Charset
import java.util.zip.ZipInputStream

data class ParsedSheet(
    val sheetName: String,
    val headers: List<String>,
    val rows: List<List<String>>,
    val detectedNameColumnIndex: Int,
    val detectedNumberColumnIndex: Int?,
    val suggestedStage: Int?,
    val suggestedGroupName: String
)

data class ParsedSpreadsheet(
    val fileName: String,
    val fileType: String,
    val sheets: List<ParsedSheet>
)

data class SheetImportCandidate(
    val rowIndex: Int,
    val fullName: String,
    val studentNumber: String?,
    val isDuplicateInFile: Boolean,
    val isAlreadyInGroup: Boolean,
    val isInvalid: Boolean,
    val isSelected: Boolean = !isDuplicateInFile && !isAlreadyInGroup && !isInvalid
)

object SpreadsheetImporter {

    private val NAME_COLUMN_KEYWORDS = listOf(
        "الاسم الرباعي", "الاسم الكامل", "اسم الطالب", "الاسم", "اسم",
        "student name", "full name", "fullname", "name"
    )

    private val NUMBER_COLUMN_KEYWORDS = listOf(
        "الرقم الجامعي", "رقم الطالب", "الرقم", "الكود", "student id", "student no", "id", "code"
    )

    suspend fun parseUri(context: Context, uri: Uri): Result<ParsedSpreadsheet> = withContext(Dispatchers.IO) {
        try {
            val fileName = resolveFileName(context, uri)
            val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                ?: return@withContext Result.failure(IllegalStateException("تعذر قراءة الملف المحدد"))
            parseBytes(fileName, bytes)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun parseBytes(fileName: String, bytes: ByteArray): Result<ParsedSpreadsheet> {
        return try {
            val lower = fileName.lowercase()
            val parsed = when {
                lower.endsWith(".xlsx") || isZipHeader(bytes) -> parseXlsx(fileName, bytes)
                lower.endsWith(".xls") || isOle2Header(bytes) -> parseXlsBiff8(fileName, bytes)
                else -> parseCsv(fileName, bytes)
            }
            if (parsed.sheets.isEmpty()) {
                Result.failure(IllegalStateException("الملف فارغ أو لا يحتوي على أوراق عمل صالحة"))
            } else {
                Result.success(parsed)
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun extractCandidatesFromSheet(
        sheet: ParsedSheet,
        nameColIndex: Int,
        numberColIndex: Int?,
        existingStudentNames: List<String>
    ): List<SheetImportCandidate> {
        val existingNormalized = existingStudentNames.map { ArabicNormalizer.normalize(it) }.toSet()
        val seenInFile = mutableSetOf<String>()
        val result = mutableListOf<SheetImportCandidate>()

        sheet.rows.forEachIndexed { idx, row ->
            val rawName = row.getOrNull(nameColIndex)?.trim().orEmpty()
            val rawNumber = numberColIndex?.let { row.getOrNull(it)?.trim() }?.takeIf { it.isNotBlank() }
            val norm = ArabicNormalizer.normalize(rawName)
            val isInvalid = rawName.isBlank() || norm.length < 2 || rawName.all { it.isDigit() }
            val isDupFile = !isInvalid && !seenInFile.add(norm)
            val isDupGroup = !isInvalid && norm in existingNormalized

            if (rawName.isNotBlank() || rawNumber != null) {
                result.add(
                    SheetImportCandidate(
                        rowIndex = idx + 1,
                        fullName = rawName,
                        studentNumber = rawNumber,
                        isDuplicateInFile = isDupFile,
                        isAlreadyInGroup = isDupGroup,
                        isInvalid = isInvalid
                    )
                )
            }
        }
        return result
    }

    fun detectStageFromSheetName(sheetName: String): Int? {
        val lower = sheetName.lowercase()
        return when {
            "الأولى" in sheetName || "الاولى" in sheetName || "اولى" in sheetName ||
                "stage 1" in lower || "year 1" in lower || "1st" in lower || lower.contains("مرحلة 1") -> 1
            "الثانية" in sheetName || "ثانية" in sheetName ||
                "stage 2" in lower || "year 2" in lower || "2nd" in lower || lower.contains("مرحلة 2") -> 2
            "الثالثة" in sheetName || "ثالثة" in sheetName ||
                "stage 3" in lower || "year 3" in lower || "3rd" in lower || lower.contains("مرحلة 3") -> 3
            "الرابعة" in sheetName || "رابعة" in sheetName ||
                "stage 4" in lower || "year 4" in lower || "4th" in lower || lower.contains("مرحلة 4") -> 4
            "الخامسة" in sheetName || "خامسة" in sheetName ||
                "stage 5" in lower || "year 5" in lower || "5th" in lower || lower.contains("مرحلة 5") -> 5
            "السادسة" in sheetName || "سادسة" in sheetName ||
                "stage 6" in lower || "year 6" in lower || "6th" in lower || lower.contains("مرحلة 6") -> 6
            else -> Regex("\\b([1-6])\\b").find(sheetName)?.groupValues?.getOrNull(1)?.toIntOrNull()
        }
    }

    private fun buildParsedSheet(sheetName: String, rawRows: List<List<String>>): ParsedSheet {
        val nonEmptyRows = rawRows.filter { row -> row.any { it.isNotBlank() } }
        if (nonEmptyRows.isEmpty()) {
            return ParsedSheet(
                sheetName = sheetName,
                headers = emptyList(),
                rows = emptyList(),
                detectedNameColumnIndex = 0,
                detectedNumberColumnIndex = null,
                suggestedStage = detectStageFromSheetName(sheetName),
                suggestedGroupName = sheetName
            )
        }

        // Find the most likely header row among the first 5 rows
        var headerRowIndex = 0
        for (i in 0 until minOf(5, nonEmptyRows.size)) {
            val row = nonEmptyRows[i]
            if (row.any { cell ->
                    val lc = cell.trim().lowercase()
                    NAME_COLUMN_KEYWORDS.any { kw -> lc.contains(kw.lowercase()) }
                }
            ) {
                headerRowIndex = i
                break
            }
        }

        val headerCandidate = nonEmptyRows[headerRowIndex]
        val hasHeaderKeyword = headerCandidate.any { cell ->
            val lc = cell.trim().lowercase()
            NAME_COLUMN_KEYWORDS.any { kw -> lc.contains(kw.lowercase()) } ||
                NUMBER_COLUMN_KEYWORDS.any { kw -> lc.contains(kw.lowercase()) } ||
                lc == "ت" || lc == "#" || lc == "no"
        }

        val headers: List<String>
        val dataRows: List<List<String>>
        if (hasHeaderKeyword) {
            headers = headerCandidate.mapIndexed { i, h -> h.ifBlank { "عمود ${i + 1}" } }
            dataRows = nonEmptyRows.drop(headerRowIndex + 1)
        } else {
            val maxCols = nonEmptyRows.maxOf { it.size }
            headers = (0 until maxCols).map { "عمود ${it + 1}" }
            dataRows = nonEmptyRows
        }

        val detectedNameCol = detectNameColumn(headers, dataRows)
        val detectedNumCol = detectNumberColumn(headers, detectedNameCol)

        return ParsedSheet(
            sheetName = sheetName,
            headers = headers,
            rows = dataRows,
            detectedNameColumnIndex = detectedNameCol,
            detectedNumberColumnIndex = detectedNumCol,
            suggestedStage = detectStageFromSheetName(sheetName),
            suggestedGroupName = sheetName.trim().ifBlank { "كروب مستورد" }
        )
    }

    private fun detectNameColumn(headers: List<String>, rows: List<List<String>>): Int {
        for (kw in NAME_COLUMN_KEYWORDS) {
            val idx = headers.indexOfFirst { it.trim().lowercase() == kw.lowercase() }
            if (idx >= 0) return idx
        }
        for (kw in NAME_COLUMN_KEYWORDS) {
            val idx = headers.indexOfFirst { it.trim().lowercase().contains(kw.lowercase()) }
            if (idx >= 0) return idx
        }
        // Fallback: column with longest average text that isn't purely numeric
        val colCount = headers.size.coerceAtLeast(1)
        var bestCol = 0
        var bestScore = -1.0
        for (c in 0 until colCount) {
            val sample = rows.take(20).mapNotNull { it.getOrNull(c)?.trim()?.takeIf { s -> s.isNotEmpty() } }
            if (sample.isEmpty()) continue
            val nonNumericRatio = sample.count { s -> s.any { it.isLetter() } }.toDouble() / sample.size
            val avgLen = sample.map { it.length }.average()
            val score = nonNumericRatio * avgLen
            if (score > bestScore) {
                bestScore = score
                bestCol = c
            }
        }
        return bestCol
    }

    private fun detectNumberColumn(headers: List<String>, nameColIndex: Int): Int? {
        for (kw in NUMBER_COLUMN_KEYWORDS) {
            val idx = headers.indexOfFirst {
                it.trim().lowercase().contains(kw.lowercase())
            }
            if (idx >= 0 && idx != nameColIndex) return idx
        }
        return null
    }

    // --- XLSX OOXML Parser ---
    private fun parseXlsx(fileName: String, bytes: ByteArray): ParsedSpreadsheet {
        val entries = mutableMapOf<String, ByteArray>()
        ZipInputStream(ByteArrayInputStream(bytes)).use { zis ->
            var entry = zis.nextEntry
            while (entry != null) {
                if (!entry.isDirectory) {
                    entries[entry.name] = zis.readBytes()
                }
                entry = zis.nextEntry
            }
        }

        val sharedStrings = entries["xl/sharedStrings.xml"]?.let { parseSharedStrings(it) } ?: emptyList()
        val workbookSheets = parseWorkbookAndRels(
            workbookBytes = entries["xl/workbook.xml"],
            relsBytes = entries["xl/_rels/workbook.xml.rels"]
        )

        val parsedSheets = mutableListOf<ParsedSheet>()
        for ((sheetName, targetPath) in workbookSheets) {
            val normalizedPath = targetPath.removePrefix("/").let {
                if (it.startsWith("xl/")) it else "xl/$it"
            }
            val sheetBytes = entries[normalizedPath] ?: continue
            val rows = parseWorksheetXml(sheetBytes, sharedStrings)
            parsedSheets.add(buildParsedSheet(sheetName, rows))
        }

        // Fallback if workbook.xml wasn't matched cleanly
        if (parsedSheets.isEmpty()) {
            entries.keys.filter { it.startsWith("xl/worksheets/sheet") && it.endsWith(".xml") }
                .sorted()
                .forEachIndexed { idx, path ->
                    val rows = parseWorksheetXml(entries[path]!!, sharedStrings)
                    parsedSheets.add(buildParsedSheet("ورقة ${idx + 1}", rows))
                }
        }

        return ParsedSpreadsheet(fileName, "XLSX", parsedSheets)
    }

    private fun parseSharedStrings(bytes: ByteArray): List<String> {
        val result = mutableListOf<String>()
        val parser = XmlPullParserFactory.newInstance().newPullParser()
        parser.setInput(ByteArrayInputStream(bytes), "UTF-8")
        var event = parser.eventType
        var inSi = false
        var inT = false
        val current = StringBuilder()
        while (event != XmlPullParser.END_DOCUMENT) {
            when (event) {
                XmlPullParser.START_TAG -> {
                    when (parser.name.substringAfter(':')) {
                        "si" -> {
                            inSi = true
                            current.setLength(0)
                        }
                        "t" -> if (inSi) inT = true
                    }
                }
                XmlPullParser.TEXT -> {
                    if (inSi && inT) current.append(parser.text)
                }
                XmlPullParser.END_TAG -> {
                    when (parser.name.substringAfter(':')) {
                        "t" -> inT = false
                        "si" -> {
                            inSi = false
                            result.add(current.toString())
                        }
                    }
                }
            }
            event = parser.next()
        }
        return result
    }

    private fun parseWorkbookAndRels(
        workbookBytes: ByteArray?,
        relsBytes: ByteArray?
    ): List<Pair<String, String>> {
        if (workbookBytes == null) return emptyList()
        val relMap = mutableMapOf<String, String>()
        if (relsBytes != null) {
            val parser = XmlPullParserFactory.newInstance().newPullParser()
            parser.setInput(ByteArrayInputStream(relsBytes), "UTF-8")
            var event = parser.eventType
            while (event != XmlPullParser.END_DOCUMENT) {
                if (event == XmlPullParser.START_TAG && parser.name.substringAfter(':') == "Relationship") {
                    val id = parser.getAttributeValue(null, "Id")
                    val target = parser.getAttributeValue(null, "Target")
                    if (id != null && target != null) relMap[id] = target
                }
                event = parser.next()
            }
        }

        val sheets = mutableListOf<Pair<String, String>>()
        val parser = XmlPullParserFactory.newInstance().newPullParser()
        parser.setInput(ByteArrayInputStream(workbookBytes), "UTF-8")
        var event = parser.eventType
        var sheetIdx = 1
        while (event != XmlPullParser.END_DOCUMENT) {
            if (event == XmlPullParser.START_TAG && parser.name.substringAfter(':') == "sheet") {
                val name = parser.getAttributeValue(null, "name") ?: "Sheet $sheetIdx"
                var rId: String? = null
                for (i in 0 until parser.attributeCount) {
                    if (parser.getAttributeName(i).endsWith("id")) {
                        rId = parser.getAttributeValue(i)
                    }
                }
                val target = rId?.let { relMap[it] } ?: "worksheets/sheet$sheetIdx.xml"
                sheets.add(name to target)
                sheetIdx++
            }
            event = parser.next()
        }
        return sheets
    }

    private fun parseWorksheetXml(bytes: ByteArray, sharedStrings: List<String>): List<List<String>> {
        val rows = mutableListOf<List<String>>()
        val parser = XmlPullParserFactory.newInstance().newPullParser()
        parser.setInput(ByteArrayInputStream(bytes), "UTF-8")

        var currentRow = mutableListOf<String>()
        var cellType: String? = null
        var cellColIdx = -1
        var inValue = false
        var inInlineT = false
        val valueBuilder = StringBuilder()

        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            when (event) {
                XmlPullParser.START_TAG -> {
                    when (parser.name.substringAfter(':')) {
                        "row" -> currentRow = mutableListOf()
                        "c" -> {
                            cellType = parser.getAttributeValue(null, "t")
                            val ref = parser.getAttributeValue(null, "r")
                            cellColIdx = if (ref != null) columnIndexFromRef(ref) else currentRow.size
                            valueBuilder.setLength(0)
                        }
                        "v" -> inValue = true
                        "t" -> if (cellType == "inlineStr") inInlineT = true
                    }
                }
                XmlPullParser.TEXT -> {
                    if (inValue || inInlineT) valueBuilder.append(parser.text)
                }
                XmlPullParser.END_TAG -> {
                    when (parser.name.substringAfter(':')) {
                        "v" -> inValue = false
                        "t" -> inInlineT = false
                        "c" -> {
                            val raw = valueBuilder.toString().trim()
                            val decoded = when (cellType) {
                                "s" -> raw.toIntOrNull()?.let { sharedStrings.getOrNull(it) } ?: ""
                                "b" -> if (raw == "1") "TRUE" else "FALSE"
                                else -> raw
                            }
                            if (cellColIdx >= 0) {
                                while (currentRow.size <= cellColIdx) currentRow.add("")
                                currentRow[cellColIdx] = decoded
                            } else {
                                currentRow.add(decoded)
                            }
                            cellType = null
                        }
                        "row" -> rows.add(currentRow)
                    }
                }
            }
            event = parser.next()
        }
        return rows
    }

    private fun columnIndexFromRef(ref: String): Int {
        var col = 0
        for (ch in ref) {
            if (ch in 'A'..'Z') {
                col = col * 26 + (ch - 'A' + 1)
            } else if (ch in 'a'..'z') {
                col = col * 26 + (ch - 'a' + 1)
            } else {
                break
            }
        }
        return (col - 1).coerceAtLeast(0)
    }

    // --- CSV / TSV Parser ---
    private fun parseCsv(fileName: String, bytes: ByteArray): ParsedSpreadsheet {
        val text = decodeCsvText(bytes)
        val lines = text.lines().filter { it.isNotBlank() }
        val delimiter = detectDelimiter(lines.firstOrNull().orEmpty())
        val rows = lines.map { parseCsvLine(it, delimiter) }
        val sheetName = fileName.substringBeforeLast('.').ifBlank { "ورقة 1" }
        return ParsedSpreadsheet(fileName, "CSV", listOf(buildParsedSheet(sheetName, rows)))
    }

    private fun decodeCsvText(bytes: ByteArray): String {
        if (bytes.size >= 3 && bytes[0] == 0xEF.toByte() && bytes[1] == 0xBB.toByte() && bytes[2] == 0xBF.toByte()) {
            return String(bytes, 3, bytes.size - 3, Charsets.UTF_8)
        }
        if (bytes.size >= 2 && bytes[0] == 0xFF.toByte() && bytes[1] == 0xFE.toByte()) {
            return String(bytes, 2, bytes.size - 2, Charsets.UTF_16LE)
        }
        val utf8 = String(bytes, Charsets.UTF_8)
        return if (utf8.contains('\uFFFD')) {
            runCatching { String(bytes, Charset.forName("windows-1256")) }.getOrDefault(utf8)
        } else {
            utf8
        }
    }

    private fun detectDelimiter(firstLine: String): Char {
        val commas = firstLine.count { it == ',' }
        val semis = firstLine.count { it == ';' }
        val tabs = firstLine.count { it == '\t' }
        return when {
            tabs >= commas && tabs >= semis && tabs > 0 -> '\t'
            semis > commas -> ';'
            else -> ','
        }
    }

    private fun parseCsvLine(line: String, delimiter: Char): List<String> {
        val cells = mutableListOf<String>()
        val sb = StringBuilder()
        var inQuotes = false
        var i = 0
        while (i < line.length) {
            val ch = line[i]
            when {
                ch == '"' -> {
                    if (inQuotes && i + 1 < line.length && line[i + 1] == '"') {
                        sb.append('"')
                        i++
                    } else {
                        inQuotes = !inQuotes
                    }
                }
                ch == delimiter && !inQuotes -> {
                    cells.add(sb.toString().trim())
                    sb.setLength(0)
                }
                else -> sb.append(ch)
            }
            i++
        }
        cells.add(sb.toString().trim())
        return cells
    }

    // --- Legacy XLS (BIFF8 OLE2 & SpreadsheetML 2003) Parser ---
    private fun parseXlsBiff8(fileName: String, bytes: ByteArray): ParsedSpreadsheet {
        // Handle XML Spreadsheet 2003 (.xls saved as XML)
        val prefix = bytes.take(200).toByteArray().toString(Charsets.UTF_8)
        if (prefix.contains("<?xml", ignoreCase = true) || prefix.contains("<Workbook", ignoreCase = true)) {
            return parseXml2003Xls(fileName, bytes)
        }
        val workbookStream = extractOle2WorkbookStream(bytes)
            ?: throw IllegalArgumentException("تنسيق ملف XLS غير مدعوم. يُرجى حفظ الملف بصيغة XLSX أو CSV.")
        val parsedSheets = parseBiff8Stream(workbookStream)
        return ParsedSpreadsheet(fileName, "XLS", parsedSheets)
    }

    private fun parseXml2003Xls(fileName: String, bytes: ByteArray): ParsedSpreadsheet {
        val parser = XmlPullParserFactory.newInstance().newPullParser()
        parser.setInput(ByteArrayInputStream(bytes), "UTF-8")
        val sheets = mutableListOf<ParsedSheet>()
        var currentSheetName = "Sheet 1"
        var rows = mutableListOf<List<String>>()
        var currentRow = mutableListOf<String>()
        var inData = false
        val sb = StringBuilder()
        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            when (event) {
                XmlPullParser.START_TAG -> when (parser.name.substringAfter(':')) {
                    "Worksheet" -> {
                        currentSheetName = parser.getAttributeValue(null, "Name")
                            ?: parser.getAttributeValue("urn:schemas-microsoft-com:office:spreadsheet", "Name")
                            ?: "Sheet ${sheets.size + 1}"
                        rows = mutableListOf()
                    }
                    "Row" -> currentRow = mutableListOf()
                    "Data" -> {
                        inData = true
                        sb.setLength(0)
                    }
                }
                XmlPullParser.TEXT -> if (inData) sb.append(parser.text)
                XmlPullParser.END_TAG -> when (parser.name.substringAfter(':')) {
                    "Data" -> {
                        inData = false
                        currentRow.add(sb.toString().trim())
                    }
                    "Row" -> rows.add(currentRow)
                    "Worksheet" -> sheets.add(buildParsedSheet(currentSheetName, rows))
                }
            }
            event = parser.next()
        }
        return ParsedSpreadsheet(fileName, "XLS", sheets)
    }

    private fun extractOle2WorkbookStream(bytes: ByteArray): ByteArray? {
        if (bytes.size < 512) return null
        val buf = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        val sectorShift = buf.getShort(0x1E).toInt()
        val sectorSize = 1 shl sectorShift
        val firstDirSector = buf.getInt(0x30)

        val fatSectors = mutableListOf<Int>()
        for (i in 0 until 109) {
            val sec = buf.getInt(0x4C + i * 4)
            if (sec >= 0) fatSectors.add(sec)
        }
        val fat = mutableListOf<Int>()
        for (sec in fatSectors) {
            val off = (sec + 1) * sectorSize
            if (off + sectorSize <= bytes.size) {
                for (j in 0 until sectorSize / 4) {
                    fat.add(buf.getInt(off + j * 4))
                }
            }
        }

        fun readChain(startSec: Int): ByteArray {
            val out = ByteArrayOutputStream()
            var cur = startSec
            var guard = 0
            while (cur >= 0 && cur < fat.size && guard++ < 10000) {
                val off = (cur + 1) * sectorSize
                if (off + sectorSize <= bytes.size) {
                    out.write(bytes, off, sectorSize)
                }
                cur = fat[cur]
            }
            return out.toByteArray()
        }

        val dirBytes = readChain(firstDirSector)
        val dirBuf = ByteBuffer.wrap(dirBytes).order(ByteOrder.LITTLE_ENDIAN)
        var entryOff = 0
        while (entryOff + 128 <= dirBytes.size) {
            val nameLen = dirBuf.getShort(entryOff + 0x40).toInt()
            if (nameLen in 2..64) {
                val name = String(dirBytes, entryOff, nameLen - 2, Charsets.UTF_16LE)
                if (name.equals("Workbook", ignoreCase = true) || name.equals("Book", ignoreCase = true)) {
                    val startSec = dirBuf.getInt(entryOff + 0x74)
                    val streamSize = dirBuf.getInt(entryOff + 0x78)
                    val raw = readChain(startSec)
                    return if (streamSize in 1..raw.size) raw.copyOf(streamSize) else raw
                }
            }
            entryOff += 128
        }
        return null
    }

    private fun parseBiff8Stream(stream: ByteArray): List<ParsedSheet> {
        val buf = ByteBuffer.wrap(stream).order(ByteOrder.LITTLE_ENDIAN)
        val sheetMeta = mutableListOf<Pair<String, Int>>() // (name, offset)
        val sst = mutableListOf<String>()

        var pos = 0
        while (pos + 4 <= stream.size) {
            val recId = buf.getShort(pos).toInt() and 0xFFFF
            val recLen = buf.getShort(pos + 2).toInt() and 0xFFFF
            val dataOff = pos + 4
            if (dataOff + recLen > stream.size) break

            when (recId) {
                0x0085 -> { // BOUNDSHEET
                    val bofOffset = buf.getInt(dataOff)
                    val nameLen = stream[dataOff + 6].toInt() and 0xFF
                    val flags = stream[dataOff + 7].toInt() and 0xFF
                    val isUtf16 = (flags and 0x01) != 0
                    val byteLen = if (isUtf16) nameLen * 2 else nameLen
                    if (dataOff + 8 + byteLen <= stream.size) {
                        val name = if (isUtf16) {
                            String(stream, dataOff + 8, byteLen, Charsets.UTF_16LE)
                        } else {
                            String(stream, dataOff + 8, byteLen, Charsets.ISO_8859_1)
                        }
                        sheetMeta.add(name to bofOffset)
                    }
                }
                0x00FC -> { // SST
                    if (recLen >= 8) {
                        val totalStrings = buf.getInt(dataOff + 4)
                        var p = dataOff + 8
                        var i = 0
                        while (i < totalStrings && p + 3 <= dataOff + recLen) {
                            val charCount = buf.getShort(p).toInt() and 0xFFFF
                            val optFlags = stream[p + 2].toInt() and 0xFF
                            p += 3
                            val isHighByte = (optFlags and 0x01) != 0
                            val hasExt = (optFlags and 0x04) != 0
                            val hasRich = (optFlags and 0x08) != 0
                            val richRuns = if (hasRich && p + 2 <= dataOff + recLen) {
                                val r = buf.getShort(p).toInt() and 0xFFFF
                                p += 2
                                r
                            } else 0
                            val extSize = if (hasExt && p + 4 <= dataOff + recLen) {
                                val e = buf.getInt(p)
                                p += 4
                                e
                            } else 0
                            val byteLen = if (isHighByte) charCount * 2 else charCount
                            if (p + byteLen <= dataOff + recLen) {
                                val str = if (isHighByte) {
                                    String(stream, p, byteLen, Charsets.UTF_16LE)
                                } else {
                                    String(stream, p, byteLen, Charsets.ISO_8859_1)
                                }
                                sst.add(str)
                                p += byteLen + richRuns * 4 + extSize
                            } else {
                                break
                            }
                            i++
                        }
                    }
                }
            }
            pos += 4 + recLen
        }

        val parsed = mutableListOf<ParsedSheet>()
        for ((name, startOff) in sheetMeta) {
            val cells = mutableMapOf<Int, MutableMap<Int, String>>()
            var p = startOff
            var started = false
            while (p + 4 <= stream.size) {
                val recId = buf.getShort(p).toInt() and 0xFFFF
                val recLen = buf.getShort(p + 2).toInt() and 0xFFFF
                val dOff = p + 4
                if (dOff + recLen > stream.size) break
                if (recId == 0x0809) started = true
                if (started && recId == 0x000A) break
                when (recId) {
                    0x00FD -> if (recLen >= 10) { // LABELSST
                        val row = buf.getShort(dOff).toInt() and 0xFFFF
                        val col = buf.getShort(dOff + 2).toInt() and 0xFFFF
                        val sstIdx = buf.getInt(dOff + 6)
                        val text = sst.getOrNull(sstIdx) ?: ""
                        cells.getOrPut(row) { mutableMapOf() }[col] = text
                    }
                    0x0204 -> if (recLen >= 8) { // LABEL
                        val row = buf.getShort(dOff).toInt() and 0xFFFF
                        val col = buf.getShort(dOff + 2).toInt() and 0xFFFF
                        val strLen = buf.getShort(dOff + 6).toInt() and 0xFFFF
                        if (dOff + 8 + strLen <= stream.size) {
                            val text = String(stream, dOff + 8, strLen, Charsets.ISO_8859_1)
                            cells.getOrPut(row) { mutableMapOf() }[col] = text
                        }
                    }
                    0x0203 -> if (recLen >= 14) { // NUMBER
                        val row = buf.getShort(dOff).toInt() and 0xFFFF
                        val col = buf.getShort(dOff + 2).toInt() and 0xFFFF
                        val num = buf.getDouble(dOff + 6)
                        val str = if (num % 1.0 == 0.0) num.toLong().toString() else num.toString()
                        cells.getOrPut(row) { mutableMapOf() }[col] = str
                    }
                }
                p += 4 + recLen
            }
            val maxRow = cells.keys.maxOrNull() ?: -1
            val rowList = (0..maxRow).map { r ->
                val rowMap = cells[r] ?: emptyMap()
                val maxCol = rowMap.keys.maxOrNull() ?: -1
                (0..maxCol).map { c -> rowMap[c].orEmpty() }
            }
            parsed.add(buildParsedSheet(name, rowList))
        }
        return parsed
    }

    private fun isZipHeader(bytes: ByteArray): Boolean =
        bytes.size >= 4 && bytes[0] == 0x50.toByte() && bytes[1] == 0x4B.toByte()

    private fun isOle2Header(bytes: ByteArray): Boolean =
        bytes.size >= 8 && bytes[0] == 0xD0.toByte() && bytes[1] == 0xCF.toByte() &&
            bytes[2] == 0x11.toByte() && bytes[3] == 0xE0.toByte()

    private fun resolveFileName(context: Context, uri: Uri): String {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) {
                val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (idx >= 0) return cursor.getString(idx) ?: "import.xlsx"
            }
        }
        return uri.lastPathSegment?.substringAfterLast('/') ?: "import.xlsx"
    }
}
