package com.example.data.importexport

import com.example.data.local.AttendanceEntity
import com.example.data.local.ClassGroupEntity
import com.example.data.local.LectureEntity
import com.example.data.local.StudentEntity
import com.example.util.AttendanceStatus
import com.example.util.ExcusedPolicy
import com.example.util.GroupCalculationResult
import com.example.util.StudentCalculationResult
import com.example.util.WarningLevel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * Generates real OOXML (.xlsx) workbooks with:
 * - Right-to-Left (rightToLeft="1") worksheet direction
 * - Merged official institutional header rows
 * - Frozen table header row and Sequence + Name columns
 * - Screen-matched cell fills (#2E9E4F, #D93636, #F2C230)
 * - Live Excel formulas (COUNTIF, SUM, IF) for counts, percentages, and grades
 */
object XlsxReportExporter {

    private const val STYLE_DEFAULT = 0
    private const val STYLE_TITLE = 1
    private const val STYLE_META = 2
    private const val STYLE_HEADER = 3
    private const val STYLE_PRESENT = 4
    private const val STYLE_ABSENT = 5
    private const val STYLE_EXCUSED = 6
    private const val STYLE_PERCENT = 7
    private const val STYLE_DECIMAL = 8
    private const val STYLE_WARNED = 9

    suspend fun exportFullWorkbook(
        outputFile: File,
        group: ClassGroupEntity,
        students: List<StudentEntity>,
        lectures: List<LectureEntity>,
        attendanceRecords: List<AttendanceEntity>,
        studentResults: Map<String, StudentCalculationResult>,
        groupStats: GroupCalculationResult
    ): File = withContext(Dispatchers.IO) {
        val sheet1 = buildFullAttendanceSheetXml(group, students, lectures, attendanceRecords)
        val sheet2 = buildGradesSheetXml(group, students, studentResults)
        val sheet3 = buildGroupStatsSheetXml(group, groupStats)
        val sheet4 = buildWarnedStudentsSheetXml(group, students, studentResults)

        writeXlsxZip(
            outputFile,
            listOf(
                "سجل الحضور الكامل" to sheet1,
                "كشف درجات الحضور" to sheet2,
                "إحصائية الكروب" to sheet3,
                "كشف المنذرين" to sheet4
            )
        )
        outputFile
    }

    suspend fun exportSingleReportWorkbook(
        outputFile: File,
        sheetTitle: String,
        sheetXml: String
    ): File = withContext(Dispatchers.IO) {
        writeXlsxZip(outputFile, listOf(sheetTitle to sheetXml))
        outputFile
    }

    fun buildFullAttendanceSheetXml(
        group: ClassGroupEntity,
        students: List<StudentEntity>,
        lectures: List<LectureEntity>,
        attendanceRecords: List<AttendanceEntity>
    ): String {
        val activeStudents = students.filter { it.isActive }.sortedBy { it.sequenceNumber }
        val sortedLectures = lectures.sortedBy { it.lectureNumber }
        val recordMap = attendanceRecords.associateBy { "${it.lectureId}_${it.studentId}" }

        val firstLecColIdx = 2 // C (0=A seq, 1=B name)
        val lastLecColIdx = firstLecColIdx + sortedLectures.size - 1
        val presentColIdx = firstLecColIdx + sortedLectures.size
        val absentColIdx = presentColIdx + 1
        val excusedColIdx = presentColIdx + 2
        val attPctColIdx = presentColIdx + 3
        val gradeColIdx = presentColIdx + 4
        val totalCols = gradeColIdx + 1

        val countedCount = sortedLectures.count { it.isCounted }.coerceAtLeast(0)
        val policy = ExcusedPolicy.fromKey(group.excusedPolicy)

        return buildString {
            append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
            append("""<worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">""")
            append("""<sheetViews><sheetView workbookViewId="0" rightToLeft="1">""")
            append("""<pane xSplit="2" ySplit="5" topLeftCell="C6" activePane="bottomRight" state="frozen"/>""")
            append("""</sheetView></sheetViews>""")
            append("""<sheetFormatPr defaultRowHeight="20"/>""")
            append("""<cols>""")
            append("""<col min="1" max="1" width="7" customWidth="1"/>""")
            append("""<col min="2" max="2" width="28" customWidth="1"/>""")
            if (sortedLectures.isNotEmpty()) {
                append("""<col min="3" max="${2 + sortedLectures.size}" width="11" customWidth="1"/>""")
            }
            append("""<col min="${presentColIdx + 1}" max="${gradeColIdx + 1}" width="13" customWidth="1"/>""")
            append("""</cols>""")
            append("""<sheetData>""")

            // Official Header Rows (Rows 1..4)
            append(rowText(1, listOf(0 to "${group.universityName} — ${group.collegeName} — ${group.departmentName}"), STYLE_TITLE))
            append(rowText(2, listOf(0 to "سجل الحضور الكامل — المادة: ${group.subjectName} | التدريسي: ${group.teacherName}"), STYLE_META))
            append(rowText(3, listOf(0 to "الكروب: ${group.groupName} | المرحلة: ${group.stage} (${group.studyType}) | العام: ${group.academicYear} - الفصل ${group.semester}"), STYLE_META))
            append(rowText(4, listOf(0 to "الدرجة الكلية: ${group.maxGrade} | المحاضرات المحتسبة: $countedCount | سياسة الإجازات: ${policy.arabicLabel}"), STYLE_META))

            // Row 5: Table Header
            append("""<row r="5" ht="26" customHeight="1">""")
            append(strCell(colName(0) + "5", "ت", STYLE_HEADER))
            append(strCell(colName(1) + "5", "اسم الطالب", STYLE_HEADER))
            sortedLectures.forEachIndexed { idx, lec ->
                val tag = if (lec.isCounted) "م${lec.lectureNumber} (${lec.lectureDate})" else "م${lec.lectureNumber} [ملغاة]"
                append(strCell(colName(firstLecColIdx + idx) + "5", tag, STYLE_HEADER))
            }
            append(strCell(colName(presentColIdx) + "5", "حضور", STYLE_HEADER))
            append(strCell(colName(absentColIdx) + "5", "غياب", STYLE_HEADER))
            append(strCell(colName(excusedColIdx) + "5", "مجاز", STYLE_HEADER))
            append(strCell(colName(attPctColIdx) + "5", "نسبة الحضور", STYLE_HEADER))
            append(strCell(colName(gradeColIdx) + "5", "الدرجة/${group.maxGrade.toInt()}", STYLE_HEADER))
            append("""</row>""")

            // Data Rows starting at Row 6
            activeStudents.forEachIndexed { idx, student ->
                val rowNum = 6 + idx
                append("""<row r="$rowNum">""")
                append(numCell(colName(0) + rowNum, (idx + 1).toDouble(), STYLE_DEFAULT))
                append(strCell(colName(1) + rowNum, student.fullName, STYLE_DEFAULT))

                sortedLectures.forEachIndexed { lIdx, lec ->
                    val rec = recordMap["${lec.id}_${student.id}"]
                    val st = AttendanceStatus.fromCode(rec?.status)
                    val ref = colName(firstLecColIdx + lIdx) + rowNum
                    when (st) {
                        AttendanceStatus.PRESENT -> append(strCell(ref, "✓", STYLE_PRESENT))
                        AttendanceStatus.ABSENT -> append(strCell(ref, "✗", STYLE_ABSENT))
                        AttendanceStatus.EXCUSED -> append(strCell(ref, "مجاز", STYLE_EXCUSED))
                        null -> append(strCell(ref, "", STYLE_DEFAULT))
                    }
                }

                val pRef = colName(presentColIdx) + rowNum
                val aRef = colName(absentColIdx) + rowNum
                val eRef = colName(excusedColIdx) + rowNum

                if (sortedLectures.isNotEmpty()) {
                    val rangeStart = colName(firstLecColIdx) + rowNum
                    val rangeEnd = colName(lastLecColIdx) + rowNum
                    // Note: COUNTIF over counted lecture cells (if some cancelled, still reflects live sheet edits)
                    append(formulaCell(pRef, "COUNTIF($rangeStart:$rangeEnd,\"✓\")", STYLE_DEFAULT))
                    append(formulaCell(aRef, "COUNTIF($rangeStart:$rangeEnd,\"✗\")", STYLE_DEFAULT))
                    append(formulaCell(eRef, "COUNTIF($rangeStart:$rangeEnd,\"مجاز\")", STYLE_DEFAULT))
                } else {
                    append(numCell(pRef, 0.0, STYLE_DEFAULT))
                    append(numCell(aRef, 0.0, STYLE_DEFAULT))
                    append(numCell(eRef, 0.0, STYLE_DEFAULT))
                }

                val nVal = countedCount.coerceAtLeast(0)
                val gVal = group.maxGrade
                val pctFormula = when {
                    nVal == 0 -> "0"
                    policy == ExcusedPolicy.EXCLUDE -> "IF(($nVal-$eRef)<=0,1,$pRef/($nVal-$eRef))"
                    policy == ExcusedPolicy.COUNT_AS_PRESENT -> "($pRef+$eRef)/$nVal"
                    else -> "$pRef/$nVal"
                }
                val gradeFormula = when {
                    nVal == 0 -> "0"
                    policy == ExcusedPolicy.EXCLUDE -> "IF(($nVal-$eRef)<=0,$gVal,($pRef/($nVal-$eRef))*$gVal)"
                    policy == ExcusedPolicy.COUNT_AS_PRESENT -> "(($pRef+$eRef)/$nVal)*$gVal"
                    else -> "($pRef/$nVal)*$gVal"
                }

                append(formulaCell(colName(attPctColIdx) + rowNum, pctFormula, STYLE_PERCENT))
                append(formulaCell(colName(gradeColIdx) + rowNum, gradeFormula, STYLE_DECIMAL))
                append("""</row>""")
            }

            append("""</sheetData>""")
            val lastColLetter = colName((totalCols - 1).coerceAtLeast(1))
            append("""<mergeCells count="4">""")
            append("""<mergeCell ref="A1:${lastColLetter}1"/>""")
            append("""<mergeCell ref="A2:${lastColLetter}2"/>""")
            append("""<mergeCell ref="A3:${lastColLetter}3"/>""")
            append("""<mergeCell ref="A4:${lastColLetter}4"/>""")
            append("""</mergeCells>""")
            append("""</worksheet>""")
        }
    }

    fun buildGradesSheetXml(
        group: ClassGroupEntity,
        students: List<StudentEntity>,
        studentResults: Map<String, StudentCalculationResult>
    ): String {
        val activeStudents = students.filter { it.isActive }.sortedBy { it.sequenceNumber }
        return buildString {
            append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
            append("""<worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">""")
            append("""<sheetViews><sheetView workbookViewId="0" rightToLeft="1"><pane xSplit="2" ySplit="4" topLeftCell="C5" activePane="bottomRight" state="frozen"/></sheetView></sheetViews>""")
            append("""<cols><col min="1" max="1" width="7" customWidth="1"/><col min="2" max="2" width="28" customWidth="1"/><col min="3" max="9" width="13" customWidth="1"/></cols>""")
            append("""<sheetData>""")
            append(rowText(1, listOf(0 to "${group.universityName} — ${group.collegeName} — ${group.departmentName}"), STYLE_TITLE))
            append(rowText(2, listOf(0 to "كشف درجات الحضور — ${group.subjectName} | ${group.groupName}"), STYLE_META))
            append(rowText(3, listOf(0 to "التدريسي: ${group.teacherName} | العام الدراسي: ${group.academicYear}"), STYLE_META))
            append("""<row r="4" ht="24" customHeight="1">""")
            listOf("ت", "اسم الطالب", "حضور", "غياب", "مجاز", "نسبة الحضور", "نسبة الغياب", "البونص", "النهائية/${group.maxGrade.toInt()}").forEachIndexed { c, h ->
                append(strCell(colName(c) + "4", h, STYLE_HEADER))
            }
            append("""</row>""")
            activeStudents.forEachIndexed { idx, s ->
                val r = 5 + idx
                val calc = studentResults[s.id]
                val nameStyle = if (calc?.warningLevel == WarningLevel.EXCEEDED) STYLE_WARNED else STYLE_DEFAULT
                append("""<row r="$r">""")
                append(numCell("A$r", (idx + 1).toDouble(), STYLE_DEFAULT))
                append(strCell("B$r", s.fullName, nameStyle))
                append(numCell("C$r", (calc?.presentCount ?: 0).toDouble(), STYLE_DEFAULT))
                append(numCell("D$r", (calc?.absentCount ?: 0).toDouble(), STYLE_DEFAULT))
                append(numCell("E$r", (calc?.excusedCount ?: 0).toDouble(), STYLE_DEFAULT))
                append(numCell("F$r", (calc?.attendancePercent ?: 0.0) / 100.0, STYLE_PERCENT))
                append(numCell("G$r", (calc?.absencePercent ?: 0.0) / 100.0, STYLE_PERCENT))
                append(numCell("H$r", calc?.bonusPoints ?: 0.0, STYLE_DECIMAL))
                append(numCell("I$r", calc?.finalGrade ?: 0.0, STYLE_DECIMAL))
                append("""</row>""")
            }
            if (activeStudents.isNotEmpty()) {
                val endRow = 4 + activeStudents.size
                val totalRow = endRow + 1
                append("""<row r="$totalRow">""")
                append(strCell("B$totalRow", "المتوسط العام", STYLE_HEADER))
                append(formulaCell("F$totalRow", "AVERAGE(F5:F$endRow)", STYLE_PERCENT))
                append(formulaCell("I$totalRow", "AVERAGE(I5:I$endRow)", STYLE_DECIMAL))
                append("""</row>""")
            }
            append("""</sheetData>""")
            append("""<mergeCells count="3"><mergeCell ref="A1:I1"/><mergeCell ref="A2:I2"/><mergeCell ref="A3:I3"/></mergeCells>""")
            append("""</worksheet>""")
        }
    }

    fun buildGroupStatsSheetXml(group: ClassGroupEntity, stats: GroupCalculationResult): String = buildString {
        append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
        append("""<worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">""")
        append("""<sheetViews><sheetView workbookViewId="0" rightToLeft="1"/></sheetViews>""")
        append("""<cols><col min="1" max="1" width="28" customWidth="1"/><col min="2" max="2" width="18" customWidth="1"/></cols>""")
        append("""<sheetData>""")
        append(rowText(1, listOf(0 to "إحصائية الشعبة — ${group.subjectName} (${group.groupName})"), STYLE_TITLE))
        append(rowText(2, listOf(0 to "${group.universityName} | ${group.collegeName} | ${group.departmentName}"), STYLE_META))
        val rows = listOf(
            "عدد الطلبة الفعالين" to stats.activeStudentsCount.toString(),
            "عدد المحاضرات المحتسبة" to stats.countedLecturesCount.toString(),
            "نسبة الحضور العامة" to String.format(Locale.US, "%.1f%%", stats.overallAttendancePercent),
            "نسبة الغياب العامة" to String.format(Locale.US, "%.1f%%", stats.overallAbsencePercent),
            "متوسط درجات الحضور" to String.format(Locale.US, "%.2f", stats.averageGrade),
            "أعلى درجة" to String.format(Locale.US, "%.2f", stats.highestGrade),
            "أدنى درجة" to String.format(Locale.US, "%.2f", stats.lowestGrade),
            "عدد الطلبة المنذرين" to stats.warnedStudentsCount.toString()
        )
        rows.forEachIndexed { idx, (label, value) ->
            val r = 4 + idx
            append("""<row r="$r">""")
            append(strCell("A$r", label, STYLE_HEADER))
            append(strCell("B$r", value, STYLE_DEFAULT))
            append("""</row>""")
        }
        append("""</sheetData>""")
        append("""<mergeCells count="2"><mergeCell ref="A1:B1"/><mergeCell ref="A2:B2"/></mergeCells>""")
        append("""</worksheet>""")
    }

    fun buildWarnedStudentsSheetXml(
        group: ClassGroupEntity,
        students: List<StudentEntity>,
        studentResults: Map<String, StudentCalculationResult>
    ): String {
        val warned = students.filter { it.isActive && studentResults[it.id]?.warningLevel == WarningLevel.EXCEEDED }
            .sortedBy { it.sequenceNumber }
        return buildString {
            append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
            append("""<worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">""")
            append("""<sheetViews><sheetView workbookViewId="0" rightToLeft="1"><pane xSplit="2" ySplit="3" topLeftCell="C4" activePane="bottomRight" state="frozen"/></sheetView></sheetViews>""")
            append("""<cols><col min="1" max="1" width="7" customWidth="1"/><col min="2" max="2" width="28" customWidth="1"/><col min="3" max="6" width="14" customWidth="1"/></cols>""")
            append("""<sheetData>""")
            append(rowText(1, listOf(0 to "كشف الطلبة المنذرين (حد الإنذار: ${group.warningThreshold}%) — ${group.subjectName}"), STYLE_TITLE))
            append(rowText(2, listOf(0 to "${group.groupName} | التدريسي: ${group.teacherName}"), STYLE_META))
            append("""<row r="3">""")
            listOf("ت", "اسم الطالب", "عدد الغياب", "نسبة الغياب", "نسبة الحضور", "الحالة").forEachIndexed { c, h ->
                append(strCell(colName(c) + "3", h, STYLE_HEADER))
            }
            append("""</row>""")
            warned.forEachIndexed { idx, s ->
                val r = 4 + idx
                val calc = studentResults[s.id]
                append("""<row r="$r">""")
                append(numCell("A$r", (idx + 1).toDouble(), STYLE_DEFAULT))
                append(strCell("B$r", s.fullName, STYLE_WARNED))
                append(numCell("C$r", (calc?.absentCount ?: 0).toDouble(), STYLE_DEFAULT))
                append(numCell("D$r", (calc?.absencePercent ?: 0.0) / 100.0, STYLE_PERCENT))
                append(numCell("E$r", (calc?.attendancePercent ?: 0.0) / 100.0, STYLE_PERCENT))
                append(strCell("F$r", "تجاوز حد الغياب", STYLE_ABSENT))
                append("""</row>""")
            }
            append("""</sheetData>""")
            append("""<mergeCells count="2"><mergeCell ref="A1:F1"/><mergeCell ref="A2:F2"/></mergeCells>""")
            append("""</worksheet>""")
        }
    }

    private fun writeXlsxZip(outputFile: File, sheets: List<Pair<String, String>>) {
        outputFile.parentFile?.mkdirs()

        val contentTypes = buildString {
            append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
            append("""<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">""")
            append("""<Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>""")
            append("""<Default Extension="xml" ContentType="application/xml"/>""")
            append("""<Override PartName="/xl/workbook.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml"/>""")
            append("""<Override PartName="/xl/styles.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.styles+xml"/>""")
            sheets.indices.forEach { i ->
                append("""<Override PartName="/xl/worksheets/sheet${i + 1}.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/>""")
            }
            append("""</Types>""")
        }

        val rootRels = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="xl/workbook.xml"/>
</Relationships>"""

        val workbookXml = buildString {
            append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
            append("""<workbook xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships"><sheets>""")
            sheets.forEachIndexed { idx, (name, _) ->
                val cleanName = name.take(31).replace(Regex("[\\\\/?*\\[\\]:]"), " ")
                append("""<sheet name="${escapeXml(cleanName)}" sheetId="${idx + 1}" r:id="rId${idx + 1}"/>""")
            }
            append("""</sheets></workbook>""")
        }

        val workbookRels = buildString {
            append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
            append("""<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">""")
            sheets.indices.forEach { idx ->
                append("""<Relationship Id="rId${idx + 1}" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" Target="worksheets/sheet${idx + 1}.xml"/>""")
            }
            append("""<Relationship Id="rId${sheets.size + 1}" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/styles" Target="styles.xml"/>""")
            append("""</Relationships>""")
        }

        val stylesXml = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<styleSheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">
  <fonts count="6">
    <font><sz val="11"/><color rgb="FF0F1B33"/><name val="Cairo"/></font>
    <font><b/><sz val="13"/><color rgb="FF142D72"/><name val="Cairo"/></font>
    <font><sz val="10"/><color rgb="FF4E5E7A"/><name val="Cairo"/></font>
    <font><b/><sz val="11"/><color rgb="FFFFFFFF"/><name val="Cairo"/></font>
    <font><b/><sz val="11"/><color rgb="FF0F1B33"/><name val="Cairo"/></font>
    <font><b/><sz val="11"/><color rgb="FFD93636"/><name val="Cairo"/></font>
  </fonts>
  <fills count="6">
    <fill><patternFill patternType="none"/></fill>
    <fill><patternFill patternType="gray125"/></fill>
    <fill><patternFill patternType="solid"><fgColor rgb="FF142D72"/></patternFill></fill>
    <fill><patternFill patternType="solid"><fgColor rgb="FF2E9E4F"/></patternFill></fill>
    <fill><patternFill patternType="solid"><fgColor rgb="FFD93636"/></patternFill></fill>
    <fill><patternFill patternType="solid"><fgColor rgb="FFF2C230"/></patternFill></fill>
  </fills>
  <borders count="2">
    <border/>
    <border><left style="thin"><color rgb="FFD0DCEB"/></left><right style="thin"><color rgb="FFD0DCEB"/></right><top style="thin"><color rgb="FFD0DCEB"/></top><bottom style="thin"><color rgb="FFD0DCEB"/></bottom></border>
  </borders>
  <cellStyleXfs count="1"><xf numFmtId="0" fontId="0" fillId="0" borderId="0"/></cellStyleXfs>
  <cellXfs count="10">
    <xf numFmtId="0" fontId="0" fillId="0" borderId="1" applyBorder="1" applyAlignment="1"><alignment horizontal="center" vertical="center"/></xf>
    <xf numFmtId="0" fontId="1" fillId="0" borderId="0" applyFont="1" applyAlignment="1"><alignment horizontal="right" vertical="center"/></xf>
    <xf numFmtId="0" fontId="2" fillId="0" borderId="0" applyFont="1" applyAlignment="1"><alignment horizontal="right" vertical="center"/></xf>
    <xf numFmtId="0" fontId="3" fillId="2" borderId="1" applyFont="1" applyFill="1" applyBorder="1" applyAlignment="1"><alignment horizontal="center" vertical="center" wrapText="1"/></xf>
    <xf numFmtId="0" fontId="3" fillId="3" borderId="1" applyFont="1" applyFill="1" applyBorder="1" applyAlignment="1"><alignment horizontal="center" vertical="center"/></xf>
    <xf numFmtId="0" fontId="3" fillId="4" borderId="1" applyFont="1" applyFill="1" applyBorder="1" applyAlignment="1"><alignment horizontal="center" vertical="center"/></xf>
    <xf numFmtId="0" fontId="4" fillId="5" borderId="1" applyFont="1" applyFill="1" applyBorder="1" applyAlignment="1"><alignment horizontal="center" vertical="center"/></xf>
    <xf numFmtId="10" fontId="0" fillId="0" borderId="1" applyNumberFormat="1" applyBorder="1" applyAlignment="1"><alignment horizontal="center" vertical="center"/></xf>
    <xf numFmtId="2" fontId="4" fillId="0" borderId="1" applyNumberFormat="1" applyFont="1" applyBorder="1" applyAlignment="1"><alignment horizontal="center" vertical="center"/></xf>
    <xf numFmtId="0" fontId="5" fillId="0" borderId="1" applyFont="1" applyBorder="1" applyAlignment="1"><alignment horizontal="right" vertical="center"/></xf>
  </cellXfs>
</styleSheet>"""

        ZipOutputStream(FileOutputStream(outputFile)).use { zos ->
            fun put(path: String, content: String) {
                zos.putNextEntry(ZipEntry(path))
                zos.write(content.toByteArray(Charsets.UTF_8))
                zos.closeEntry()
            }
            put("[Content_Types].xml", contentTypes)
            put("_rels/.rels", rootRels)
            put("xl/workbook.xml", workbookXml)
            put("xl/_rels/workbook.xml.rels", workbookRels)
            put("xl/styles.xml", stylesXml)
            sheets.forEachIndexed { idx, (_, xml) ->
                put("xl/worksheets/sheet${idx + 1}.xml", xml)
            }
        }
    }

    private fun rowText(rowNum: Int, cells: List<Pair<Int, String>>, style: Int): String = buildString {
        append("""<row r="$rowNum">""")
        cells.forEach { (col, text) ->
            append(strCell(colName(col) + rowNum, text, style))
        }
        append("""</row>""")
    }

    private fun strCell(ref: String, value: String, style: Int): String =
        """<c r="$ref" s="$style" t="inlineStr"><is><t>${escapeXml(value)}</t></is></c>"""

    private fun numCell(ref: String, value: Double, style: Int): String =
        """<c r="$ref" s="$style"><v>$value</v></c>"""

    private fun formulaCell(ref: String, formula: String, style: Int): String =
        """<c r="$ref" s="$style"><f>${escapeXml(formula)}</f></c>"""

    private fun colName(index: Int): String {
        var n = index + 1
        val sb = StringBuilder()
        while (n > 0) {
            val rem = (n - 1) % 26
            sb.append(('A'.code + rem).toChar())
            n = (n - 1) / 26
        }
        return sb.reverse().toString()
    }

    private fun escapeXml(s: String): String = buildString(s.length) {
        for (c in s) {
            when (c) {
                '&' -> append("&amp;")
                '<' -> append("&lt;")
                '>' -> append("&gt;")
                '"' -> append("&quot;")
                '\'' -> append("&apos;")
                else -> append(c)
            }
        }
    }
}
