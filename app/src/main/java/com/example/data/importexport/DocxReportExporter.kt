package com.example.data.importexport

import com.example.data.local.AttendanceEntity
import com.example.data.local.ClassGroupEntity
import com.example.data.local.LectureEntity
import com.example.data.local.StudentEntity
import com.example.util.AttendanceCalculator
import com.example.util.AttendanceStatus
import com.example.util.StudentCalculationResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * Generates real, Microsoft-Word-editable OOXML (.docx) documents with RTL paragraphs and RTL tables.
 */
object DocxReportExporter {

    suspend fun exportLectureDocx(
        outputFile: File,
        group: ClassGroupEntity,
        lecture: LectureEntity,
        students: List<StudentEntity>,
        attendanceRecords: List<AttendanceEntity>
    ): File = withContext(Dispatchers.IO) {
        val activeStudents = students.filter { it.isActive }.sortedBy { it.sequenceNumber }
        val recordMap = attendanceRecords.filter { it.lectureId == lecture.id }.associateBy { it.studentId }
        val stats = AttendanceCalculator.calculateLecture(
            lecture.id,
            activeStudents.map { AttendanceStatus.fromCode(recordMap[it.id]?.status) }
        )

        val bodyXml = buildString {
            append(buildOfficialHeaderXml(group, "سجل حضور محاضرة رقم (${lecture.lectureNumber}): ${lecture.lectureTitle}", "تاريخ المحاضرة: ${lecture.lectureDate}"))
            append("""<w:p><w:pPr><w:bidi/></w:pPr></w:p>""")
            append("""<w:tbl>""")
            append("""<w:tblPr><w:tblW w:w="9500" w:type="dxa"/><w:bidiVisual/><w:tblBorders><w:top w:val="single" w:sz="6" w:color="D0DCEB"/><w:left w:val="single" w:sz="6" w:color="D0DCEB"/><w:bottom w:val="single" w:sz="6" w:color="D0DCEB"/><w:right w:val="single" w:sz="6" w:color="D0DCEB"/><w:insideH w:val="single" w:sz="4" w:color="D0DCEB"/><w:insideV w:val="single" w:sz="4" w:color="D0DCEB"/></w:tblBorders></w:tblPr>""")
            append(buildHeaderRowXml(listOf("ت" to 800, "اسم الطالب" to 4500, "الحالة" to 1800, "ملاحظات" to 2400)))

            activeStudents.forEachIndexed { idx, student ->
                val rec = recordMap[student.id]
                val status = AttendanceStatus.fromCode(rec?.status)
                val (statusFill, statusTextColor, statusLabel) = when (status) {
                    AttendanceStatus.PRESENT -> Triple("2E9E4F", "FFFFFF", "✓ حاضر")
                    AttendanceStatus.ABSENT -> Triple("D93636", "FFFFFF", "✗ غائب")
                    AttendanceStatus.EXCUSED -> Triple("F2C230", "0F1B33", "مجاز")
                    null -> Triple("F1F4F9", "4E5E7A", "غير مسجل")
                }
                val rowFill = if (idx % 2 == 0) "FFFFFF" else "F4F7FC"
                append("<w:tr>")
                append(buildCellXml((idx + 1).toString(), 800, rowFill, "0F1B33", center = true))
                append(buildCellXml(student.fullName, 4500, rowFill, "0F1B33", center = false))
                append(buildCellXml(statusLabel, 1800, statusFill, statusTextColor, bold = true, center = true))
                append(buildCellXml(rec?.note.orEmpty(), 2400, rowFill, "4E5E7A", center = false))
                append("</w:tr>")
            }
            append("</w:tbl>")

            val attPct = String.format(Locale.US, "%.1f%%", stats.attendancePercent)
            val absPct = if (stats.totalActiveStudents > 0) {
                String.format(Locale.US, "%.1f%%", (stats.absentCount.toDouble() / stats.totalActiveStudents) * 100.0)
            } else "0.0%"
            append(buildParagraphXml("الملخص: الحاضرون (${stats.presentCount}) | الغائبون (${stats.absentCount}) | المجازون (${stats.excusedCount}) | نسبة الحضور: $attPct | نسبة الغياب: $absPct", bold = true, color = "142D72"))
            append(buildSignaturesXml(group.teacherName))
        }

        writeDocxZip(outputFile, bodyXml)
        outputFile
    }

    suspend fun exportFullOrGradesDocx(
        outputFile: File,
        group: ClassGroupEntity,
        students: List<StudentEntity>,
        studentResults: Map<String, StudentCalculationResult>
    ): File = withContext(Dispatchers.IO) {
        val activeStudents = students.filter { it.isActive }.sortedBy { it.sequenceNumber }
        val bodyXml = buildString {
            append(buildOfficialHeaderXml(group, "كشف درجات الحضور — ${group.subjectName}", "${group.groupName} | ${group.studyType} | المرحلة ${group.stage}"))
            append("""<w:p><w:pPr><w:bidi/></w:pPr></w:p>""")
            append("""<w:tbl><w:tblPr><w:tblW w:w="9500" w:type="dxa"/><w:bidiVisual/><w:tblBorders><w:top w:val="single" w:sz="6" w:color="D0DCEB"/><w:left w:val="single" w:sz="6" w:color="D0DCEB"/><w:bottom w:val="single" w:sz="6" w:color="D0DCEB"/><w:right w:val="single" w:sz="6" w:color="D0DCEB"/><w:insideH w:val="single" w:sz="4" w:color="D0DCEB"/><w:insideV w:val="single" w:sz="4" w:color="D0DCEB"/></w:tblBorders></w:tblPr>""")
            append(buildHeaderRowXml(listOf("ت" to 650, "اسم الطالب" to 3350, "حضور" to 850, "غياب" to 850, "مجاز" to 850, "النسبة" to 1050, "بونص" to 750, "النهائية/${group.maxGrade.toInt()}" to 1150)))
            activeStudents.forEachIndexed { idx, s ->
                val calc = studentResults[s.id]
                val rowFill = if (idx % 2 == 0) "FFFFFF" else "F4F7FC"
                val bonus = calc?.bonusPoints ?: 0.0
                val bonusTxt = when {
                    bonus > 0.0 -> String.format(Locale.US, "+%.2f", bonus)
                    bonus < 0.0 -> String.format(Locale.US, "%.2f", bonus)
                    else -> "0"
                }
                append("<w:tr>")
                append(buildCellXml((idx + 1).toString(), 650, rowFill, "0F1B33", center = true))
                append(buildCellXml(s.fullName, 3350, rowFill, "0F1B33", center = false))
                append(buildCellXml((calc?.presentCount ?: 0).toString(), 850, rowFill, "2E9E4F", bold = true, center = true))
                append(buildCellXml((calc?.absentCount ?: 0).toString(), 850, rowFill, "D93636", bold = true, center = true))
                append(buildCellXml((calc?.excusedCount ?: 0).toString(), 850, rowFill, "B58900", bold = true, center = true))
                append(buildCellXml(String.format(Locale.US, "%.1f%%", calc?.attendancePercent ?: 0.0), 1050, rowFill, "0F1B33", center = true))
                append(buildCellXml(bonusTxt, 750, rowFill, "07999B", bold = true, center = true))
                append(buildCellXml(String.format(Locale.US, "%.2f", calc?.finalGrade ?: 0.0), 1150, rowFill, "142D72", bold = true, center = true))
                append("</w:tr>")
            }
            append("</w:tbl>")
            append(buildSignaturesXml(group.teacherName))
        }
        writeDocxZip(outputFile, bodyXml)
        outputFile
    }

    private fun buildOfficialHeaderXml(group: ClassGroupEntity, title: String, subtitle: String): String = buildString {
        append(buildParagraphXml("${group.universityName} - ${group.collegeName} - ${group.departmentName}", bold = true, sizeHalfPt = 24, color = "07518B"))
        append(buildParagraphXml(title, bold = true, sizeHalfPt = 28, color = "142D72"))
        append(buildParagraphXml(subtitle, bold = false, sizeHalfPt = 22, color = "0F1B33"))
        append(buildParagraphXml("المادة: ${group.subjectName} | التدريسي: ${group.teacherName} | المرحلة: ${group.stage} (${group.studyType}) | العام: ${group.academicYear} | الفصل: ${group.semester}", bold = false, sizeHalfPt = 20, color = "4E5E7A"))
    }

    private fun buildSignaturesXml(teacherName: String): String = buildString {
        val date = SimpleDateFormat("dd/MM/yyyy", Locale.US).format(Date())
        append(buildParagraphXml("تاريخ الإنشاء: $date", bold = false, sizeHalfPt = 18, color = "4E5E7A"))
        append(buildParagraphXml("توقيع التدريسي ($teacherName): __________________          توقيع رئيس القسم: __________________", bold = true, sizeHalfPt = 22, color = "0F1B33"))
    }

    private fun buildParagraphXml(text: String, bold: Boolean = false, sizeHalfPt: Int = 22, color: String = "0F1B33"): String {
        val escaped = escapeXml(text)
        val bTag = if (bold) "<w:b/><w:bCs/>" else ""
        return """<w:p><w:pPr><w:bidi/></w:pPr><w:r><w:rPr><w:rFonts w:ascii="Cairo" w:hAnsi="Cairo" w:cs="Cairo"/><w:rtl/>$bTag<w:color w:val="$color"/><w:sz w:val="$sizeHalfPt"/><w:szCs w:val="$sizeHalfPt"/></w:rPr><w:t xml:space="preserve">$escaped</w:t></w:r></w:p>"""
    }

    private fun buildHeaderRowXml(cols: List<Pair<String, Int>>): String = buildString {
        append("<w:tr><w:trPr><w:tblHeader/></w:trPr>")
        cols.forEach { (text, width) ->
            append(buildCellXml(text, width, "142D72", "FFFFFF", bold = true, center = true))
        }
        append("</w:tr>")
    }

    private fun buildCellXml(
        text: String,
        widthDxa: Int,
        fillHex: String,
        textColorHex: String,
        bold: Boolean = false,
        center: Boolean = false
    ): String {
        val escaped = escapeXml(text)
        val jc = if (center) "<w:jc w:val=\"center\"/>" else "<w:jc w:val=\"right\"/>"
        val bTag = if (bold) "<w:b/><w:bCs/>" else ""
        return """<w:tc><w:tcPr><w:tcW w:w="$widthDxa" w:type="dxa"/><w:shd w:val="clear" w:color="auto" w:fill="$fillHex"/></w:tcPr><w:p><w:pPr><w:bidi/>$jc</w:pPr><w:r><w:rPr><w:rFonts w:ascii="Cairo" w:hAnsi="Cairo" w:cs="Cairo"/><w:rtl/>$bTag<w:color w:val="$textColorHex"/><w:sz w:val="20"/><w:szCs w:val="20"/></w:rPr><w:t xml:space="preserve">$escaped</w:t></w:r></w:p></w:tc>"""
    }

    private fun writeDocxZip(outputFile: File, bodyXml: String) {
        outputFile.parentFile?.mkdirs()
        val contentTypes = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">
  <Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>
  <Default Extension="xml" ContentType="application/xml"/>
  <Override PartName="/word/document.xml" ContentType="application/vnd.openxmlformats-officedocument.wordprocessingml.document.main+xml"/>
</Types>"""

        val rels = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="word/document.xml"/>
</Relationships>"""

        val documentXml = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<w:document xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main">
  <w:body>
    $bodyXml
    <w:sectPr>
      <w:pgSz w:w="11906" w:h="16838"/>
      <w:pgMar w:top="720" w:right="720" w:bottom="720" w:left="720"/>
      <w:bidi/>
    </w:sectPr>
  </w:body>
</w:document>"""

        ZipOutputStream(FileOutputStream(outputFile)).use { zos ->
            zos.putNextEntry(ZipEntry("[Content_Types].xml"))
            zos.write(contentTypes.toByteArray(Charsets.UTF_8))
            zos.closeEntry()

            zos.putNextEntry(ZipEntry("_rels/.rels"))
            zos.write(rels.toByteArray(Charsets.UTF_8))
            zos.closeEntry()

            zos.putNextEntry(ZipEntry("word/document.xml"))
            zos.write(documentXml.toByteArray(Charsets.UTF_8))
            zos.closeEntry()
        }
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
