package com.example.data.importexport

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.text.Layout
import android.text.StaticLayout
import android.text.TextDirectionHeuristics
import android.text.TextPaint
import androidx.core.content.res.ResourcesCompat
import com.example.R
import com.example.data.local.AttendanceEntity
import com.example.data.local.ClassGroupEntity
import com.example.data.local.LectureEntity
import com.example.data.local.StudentEntity
import com.example.util.AttendanceCalculator
import com.example.util.AttendanceStatus
import com.example.util.ExcusedPolicy
import com.example.util.GroupCalculationResult
import com.example.util.LectureCalculationResult
import com.example.util.RoundingMode
import com.example.util.StudentCalculationResult
import com.example.util.WarningLevel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class PdfReportExporter(private val context: Context) {

    private val cairoTypeface: Typeface by lazy {
        ResourcesCompat.getFont(context, R.font.cairo) ?: Typeface.DEFAULT
    }

    private val bodyTypeface: Typeface by lazy {
        ResourcesCompat.getFont(context, R.font.ibm_plex_sans_arabic) ?: cairoTypeface
    }

    private val navyColor = Color.parseColor("#142D72")
    private val deepBlueColor = Color.parseColor("#07518B")
    private val tealColor = Color.parseColor("#07999B")
    private val presentColor = Color.parseColor("#2E9E4F")
    private val absentColor = Color.parseColor("#D93636")
    private val excusedColor = Color.parseColor("#F2C230")
    private val lightGrayBg = Color.parseColor("#F4F7FC")
    private val borderColor = Color.parseColor("#D0DCEB")
    private val textDark = Color.parseColor("#0F1B33")
    private val textMuted = Color.parseColor("#4E5E7A")

    private fun loadLogoBitmap(customLogoUri: String?): Bitmap? {
        if (!customLogoUri.isNullOrBlank()) {
            runCatching {
                val uri = android.net.Uri.parse(customLogoUri)
                context.contentResolver.openInputStream(uri)?.use { stream ->
                    BitmapFactory.decodeStream(stream)?.let { return it }
                }
            }
        }
        return runCatching {
            BitmapFactory.decodeResource(context.resources, R.drawable.app_logo)
        }.getOrNull()
    }

    suspend fun exportLecturePdf(
        outputFile: File,
        group: ClassGroupEntity,
        lecture: LectureEntity,
        students: List<StudentEntity>,
        attendanceRecords: List<AttendanceEntity>,
        includeLogo: Boolean = true,
        customLogoUri: String? = null
    ): File = withContext(Dispatchers.IO) {
        val doc = PdfDocument()
        val pageWidth = 595
        val pageHeight = 842
        val margin = 28f
        val contentWidth = pageWidth - margin * 2

        val activeStudents = students.filter { it.isActive }.sortedBy { it.sequenceNumber }
        val recordMap = attendanceRecords.filter { it.lectureId == lecture.id }.associateBy { it.studentId }
        val lectureStats = AttendanceCalculator.calculateLecture(
            lecture.id,
            activeStudents.map { AttendanceStatus.fromCode(recordMap[it.id]?.status) }
        )

        val colWidths = floatArrayOf(38f, 220f, 95f, contentWidth - 38f - 220f - 95f) // RTL: seq on right, then name, status, notes
        val rowHeight = 24f
        val headerTableHeight = 28f
        val logo = if (includeLogo) loadLogoBitmap(customLogoUri) else null

        var pageNumber = 1
        val pagesMeta = mutableListOf<PdfDocument.Page>()

        fun startNewPage(): Pair<PdfDocument.Page, Canvas> {
            val info = PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNumber).create()
            val page = doc.startPage(info)
            return page to page.canvas
        }

        var (currentPage, canvas) = startNewPage()
        var y = drawOfficialHeader(
            canvas = canvas,
            margin = margin,
            width = contentWidth,
            title = "تقرير سجل حضور محاضرة رقم (${lecture.lectureNumber})",
            subtitle = "${lecture.lectureTitle} — بتاريخ ${lecture.lectureDate}",
            group = group,
            logo = logo
        )
        y = drawLectureTableHeader(canvas, margin, y, colWidths, headerTableHeight)

        if (activeStudents.isEmpty()) {
            drawRtlText(canvas, "لا يوجد طلبة مسجلين في هذا الكروب.", margin, y + 12f, contentWidth, 12f, textMuted, false)
            y += 32f
        } else {
            for ((idx, student) in activeStudents.withIndex()) {
                if (y + rowHeight > pageHeight - 100f) {
                    drawFooter(canvas, pageWidth, pageHeight, margin, pageNumber)
                    doc.finishPage(currentPage)
                    pageNumber++
                    val next = startNewPage()
                    currentPage = next.first
                    canvas = next.second
                    y = margin
                    y = drawLectureTableHeader(canvas, margin, y, colWidths, headerTableHeight)
                }

                val rec = recordMap[student.id]
                val status = AttendanceStatus.fromCode(rec?.status)
                val bg = if (idx % 2 == 0) Color.WHITE else lightGrayBg
                drawLectureRow(
                    canvas = canvas,
                    margin = margin,
                    y = y,
                    colWidths = colWidths,
                    height = rowHeight,
                    rowBg = bg,
                    seq = (idx + 1).toString(),
                    studentName = student.fullName,
                    status = status,
                    note = rec?.note.orEmpty()
                )
                y += rowHeight
            }
        }

        // Summary + Legend + Signatures
        if (y + 135f > pageHeight - 40f) {
            drawFooter(canvas, pageWidth, pageHeight, margin, pageNumber)
            doc.finishPage(currentPage)
            pageNumber++
            val next = startNewPage()
            currentPage = next.first
            canvas = next.second
            y = margin
        }

        y += 10f
        y = drawColorLegend(canvas, margin, y, contentWidth)
        y += 8f
        val attPct = String.format(Locale.US, "%.1f%%", lectureStats.attendancePercent)
        val absPct = if (lectureStats.totalActiveStudents > 0) {
            String.format(Locale.US, "%.1f%%", (lectureStats.absentCount.toDouble() / lectureStats.totalActiveStudents) * 100.0)
        } else "0.0%"
        y = drawSummaryBox(
            canvas,
            margin,
            y,
            contentWidth,
            listOf(
                "الحاضرون: ${lectureStats.presentCount}",
                "الغائبون: ${lectureStats.absentCount}",
                "المجازون: ${lectureStats.excusedCount}",
                "نسبة الحضور: $attPct",
                "نسبة الغياب: $absPct"
            )
        )
        y += 14f
        drawSignatures(canvas, margin, y, contentWidth, group.teacherName)
        drawFooter(canvas, pageWidth, pageHeight, margin, pageNumber)
        doc.finishPage(currentPage)

        outputFile.parentFile?.mkdirs()
        FileOutputStream(outputFile).use { doc.writeTo(it) }
        doc.close()
        outputFile
    }

    suspend fun exportUnifiedLecturesPdf(
        outputFile: File,
        group: ClassGroupEntity,
        lectures: List<LectureEntity>,
        students: List<StudentEntity>,
        attendanceRecords: List<AttendanceEntity>,
        includeLogo: Boolean = true,
        customLogoUri: String? = null
    ): File = withContext(Dispatchers.IO) {
        val doc = PdfDocument()
        val pageWidth = 595
        val pageHeight = 842
        val margin = 28f
        val contentWidth = pageWidth - margin * 2
        val activeStudents = students.filter { it.isActive }.sortedBy { it.sequenceNumber }
        val colWidths = floatArrayOf(38f, 220f, 95f, contentWidth - 38f - 220f - 95f)
        val rowHeight = 22f
        val headerTableHeight = 26f
        val logo = if (includeLogo) loadLogoBitmap(customLogoUri) else null
        var pageNumber = 1

        for (lecture in lectures.sortedBy { it.lectureNumber }) {
            val recordMap = attendanceRecords.filter { it.lectureId == lecture.id }.associateBy { it.studentId }
            val stats = AttendanceCalculator.calculateLecture(
                lecture.id,
                activeStudents.map { AttendanceStatus.fromCode(recordMap[it.id]?.status) }
            )
            var currentPage = doc.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNumber).create())
            var canvas = currentPage.canvas
            var y = drawOfficialHeader(
                canvas, margin, contentWidth,
                title = "تقرير محاضرة (${lecture.lectureNumber}) — ${lecture.lectureTitle}",
                subtitle = "التاريخ: ${lecture.lectureDate}",
                group = group,
                logo = logo
            )
            y = drawLectureTableHeader(canvas, margin, y, colWidths, headerTableHeight)
            for ((idx, student) in activeStudents.withIndex()) {
                if (y + rowHeight > pageHeight - 95f) {
                    drawFooter(canvas, pageWidth, pageHeight, margin, pageNumber)
                    doc.finishPage(currentPage)
                    pageNumber++
                    currentPage = doc.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNumber).create())
                    canvas = currentPage.canvas
                    y = margin
                    y = drawLectureTableHeader(canvas, margin, y, colWidths, headerTableHeight)
                }
                val rec = recordMap[student.id]
                drawLectureRow(
                    canvas, margin, y, colWidths, rowHeight,
                    if (idx % 2 == 0) Color.WHITE else lightGrayBg,
                    (idx + 1).toString(), student.fullName,
                    AttendanceStatus.fromCode(rec?.status), rec?.note.orEmpty()
                )
                y += rowHeight
            }
            if (y + 90f > pageHeight - 40f) {
                drawFooter(canvas, pageWidth, pageHeight, margin, pageNumber)
                doc.finishPage(currentPage)
                pageNumber++
                currentPage = doc.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNumber).create())
                canvas = currentPage.canvas
                y = margin
            }
            y += 8f
            y = drawSummaryBox(
                canvas, margin, y, contentWidth,
                listOf(
                    "الحاضرون: ${stats.presentCount}",
                    "الغائبون: ${stats.absentCount}",
                    "المجازون: ${stats.excusedCount}",
                    "نسبة الحضور: ${String.format(Locale.US, "%.1f%%", stats.attendancePercent)}"
                )
            )
            drawSignatures(canvas, margin, y + 10f, contentWidth, group.teacherName)
            drawFooter(canvas, pageWidth, pageHeight, margin, pageNumber)
            doc.finishPage(currentPage)
            pageNumber++
        }

        outputFile.parentFile?.mkdirs()
        FileOutputStream(outputFile).use { doc.writeTo(it) }
        doc.close()
        outputFile
    }

    suspend fun exportFullMatrixPdf(
        outputFile: File,
        group: ClassGroupEntity,
        students: List<StudentEntity>,
        lectures: List<LectureEntity>,
        attendanceRecords: List<AttendanceEntity>,
        studentResults: Map<String, StudentCalculationResult>,
        includeLogo: Boolean = true,
        customLogoUri: String? = null
    ): File = withContext(Dispatchers.IO) {
        val doc = PdfDocument()
        val pageWidth = 842 // A4 Landscape
        val pageHeight = 595
        val margin = 24f
        val contentWidth = pageWidth - margin * 2
        val activeStudents = students.filter { it.isActive }.sortedBy { it.sequenceNumber }
        val sortedLectures = lectures.sortedBy { it.lectureNumber }
        val recordMap = attendanceRecords.associateBy { "${it.lectureId}_${it.studentId}" }
        val logo = if (includeLogo) loadLogoBitmap(customLogoUri) else null

        // Chunk lectures up to 14 per landscape page set so cells stay readable
        val lectureChunks = if (sortedLectures.isEmpty()) listOf(emptyList()) else sortedLectures.chunked(14)
        var pageNumber = 1

        for (lecChunk in lectureChunks) {
            val seqW = 28f
            val nameW = 145f
            val statColsW = 220f // P, A, E, %, Grade
            val lecZoneW = contentWidth - seqW - nameW - statColsW
            val lecColW = if (lecChunk.isNotEmpty()) (lecZoneW / lecChunk.size).coerceAtMost(42f) else 0f
            val actualNameW = contentWidth - seqW - statColsW - (lecColW * lecChunk.size)
            val statW = statColsW / 5f
            val rowH = 20f

            var page = doc.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNumber).create())
            var canvas = page.canvas
            var y = drawOfficialHeader(
                canvas, margin, contentWidth,
                title = "سجل الحضور الكامل — ${group.subjectName}",
                subtitle = "${group.groupName} | ${group.studyType} | المرحلة ${group.stage}",
                group = group,
                logo = logo
            )

            fun drawMatrixHeader(startY: Float): Float {
                val paint = Paint().apply { color = navyColor; style = Paint.Style.FILL }
                val h = 28f
                canvas.drawRect(margin, startY, margin + contentWidth, startY + h, paint)
                var xRight = margin + contentWidth
                // RTL order: seq, name, lectures..., P, A, E, %, Grade
                drawHeaderCell(canvas, xRight - seqW, startY, seqW, h, "ت")
                xRight -= seqW
                drawHeaderCell(canvas, xRight - actualNameW, startY, actualNameW, h, "اسم الطالب")
                xRight -= actualNameW
                for (lec in lecChunk) {
                    drawHeaderCell(canvas, xRight - lecColW, startY, lecColW, h, "م${lec.lectureNumber}\n${lec.lectureDate.take(5)}", 7.5f)
                    xRight -= lecColW
                }
                listOf("حاضر", "غائب", "مجاز", "النسبة", "الدرجة/${group.maxGrade.toInt()}").forEach { label ->
                    drawHeaderCell(canvas, xRight - statW, startY, statW, h, label, 8f)
                    xRight -= statW
                }
                return startY + h
            }

            y = drawMatrixHeader(y)

            for ((idx, student) in activeStudents.withIndex()) {
                if (y + rowH > pageHeight - 75f) {
                    drawFooter(canvas, pageWidth, pageHeight, margin, pageNumber)
                    doc.finishPage(page)
                    pageNumber++
                    page = doc.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNumber).create())
                    canvas = page.canvas
                    y = drawMatrixHeader(margin)
                }

                val bg = if (idx % 2 == 0) Color.WHITE else lightGrayBg
                val bgPaint = Paint().apply { color = bg }
                val strokePaint = Paint().apply { color = borderColor; style = Paint.Style.STROKE; strokeWidth = 0.6f }
                canvas.drawRect(margin, y, margin + contentWidth, y + rowH, bgPaint)

                var xRight = margin + contentWidth
                drawCellText(canvas, xRight - seqW, y, seqW, rowH, (idx + 1).toString(), textDark, 8.5f, strokePaint)
                xRight -= seqW

                val calc = studentResults[student.id]
                val nameColor = when (calc?.warningLevel) {
                    WarningLevel.EXCEEDED -> absentColor
                    WarningLevel.NEAR_LIMIT -> Color.parseColor("#E67E22")
                    else -> textDark
                }
                drawCellText(canvas, xRight - actualNameW, y, actualNameW, rowH, student.fullName, nameColor, 8.5f, strokePaint, alignCenter = false)
                xRight -= actualNameW

                for (lec in lecChunk) {
                    val rec = recordMap["${lec.id}_${student.id}"]
                    val st = AttendanceStatus.fromCode(rec?.status)
                    val cellBg = when (st) {
                        AttendanceStatus.PRESENT -> presentColor
                        AttendanceStatus.ABSENT -> absentColor
                        AttendanceStatus.EXCUSED -> excusedColor
                        null -> bg
                    }
                    val cellTxtColor = when (st) {
                        AttendanceStatus.PRESENT, AttendanceStatus.ABSENT -> Color.WHITE
                        AttendanceStatus.EXCUSED -> textDark
                        null -> textMuted
                    }
                    canvas.drawRect(xRight - lecColW, y, xRight, y + rowH, Paint().apply { color = cellBg })
                    drawCellText(canvas, xRight - lecColW, y, lecColW, rowH, st?.symbol ?: "", cellTxtColor, 8.5f, strokePaint)
                    xRight -= lecColW
                }

                val attPctStr = calc?.let { String.format(Locale.US, "%.1f%%", it.attendancePercent) } ?: "0%"
                val gradeStr = calc?.let {
                    val mark = String.format(Locale.US, "%.2f", it.finalGrade)
                    if (it.needsReviewAllExcused) "$mark *" else mark
                } ?: "0.00"

                listOf(
                    (calc?.presentCount ?: 0).toString(),
                    (calc?.absentCount ?: 0).toString(),
                    (calc?.excusedCount ?: 0).toString(),
                    attPctStr,
                    gradeStr
                ).forEach { valStr ->
                    drawCellText(canvas, xRight - statW, y, statW, rowH, valStr, textDark, 8.5f, strokePaint)
                    xRight -= statW
                }

                y += rowH
            }

            if (y + 60f > pageHeight - 35f) {
                drawFooter(canvas, pageWidth, pageHeight, margin, pageNumber)
                doc.finishPage(page)
                pageNumber++
                page = doc.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNumber).create())
                canvas = page.canvas
                y = margin
            }
            y += 8f
            y = drawColorLegend(canvas, margin, y, contentWidth)
            drawSignatures(canvas, margin, y + 8f, contentWidth, group.teacherName)
            drawFooter(canvas, pageWidth, pageHeight, margin, pageNumber)
            doc.finishPage(page)
            pageNumber++
        }

        outputFile.parentFile?.mkdirs()
        FileOutputStream(outputFile).use { doc.writeTo(it) }
        doc.close()
        outputFile
    }

    suspend fun exportGradesOrWarnedPdf(
        outputFile: File,
        group: ClassGroupEntity,
        students: List<StudentEntity>,
        studentResults: Map<String, StudentCalculationResult>,
        warnedOnly: Boolean,
        includeLogo: Boolean = true,
        customLogoUri: String? = null
    ): File = withContext(Dispatchers.IO) {
        val doc = PdfDocument()
        val pageWidth = 595
        val pageHeight = 842
        val margin = 28f
        val contentWidth = pageWidth - margin * 2
        val logo = if (includeLogo) loadLogoBitmap(customLogoUri) else null

        val filtered = students.filter { it.isActive }.sortedBy { it.sequenceNumber }.filter {
            if (!warnedOnly) true else studentResults[it.id]?.warningLevel == WarningLevel.EXCEEDED
        }

        val colWidths = floatArrayOf(30f, 165f, 44f, 44f, 44f, 62f, 52f, contentWidth - 30f - 165f - 44f * 3 - 62f - 52f)
        val rowH = 23f
        var pageNumber = 1
        var page = doc.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNumber).create())
        var canvas = page.canvas

        var y = drawOfficialHeader(
            canvas, margin, contentWidth,
            title = if (warnedOnly) "كشف الطلبة المنذرين بتجاوز حد الغياب (${group.warningThreshold}%)" else "كشف درجات الحضور",
            subtitle = "${group.subjectName} — ${group.groupName}",
            group = group,
            logo = logo
        )

        fun drawHeader(startY: Float): Float {
            val h = 26f
            canvas.drawRect(margin, startY, margin + contentWidth, startY + h, Paint().apply { color = navyColor })
            var xRight = margin + contentWidth
            val labels = listOf("ت", "اسم الطالب", "حضور", "غياب", "مجاز", "النسبة", "بونص", "النهائية/${group.maxGrade.toInt()}")
            labels.forEachIndexed { idx, label ->
                drawHeaderCell(canvas, xRight - colWidths[idx], startY, colWidths[idx], h, label, 8.5f)
                xRight -= colWidths[idx]
            }
            return startY + h
        }

        y = drawHeader(y)
        val strokePaint = Paint().apply { color = borderColor; style = Paint.Style.STROKE; strokeWidth = 0.6f }

        if (filtered.isEmpty()) {
            drawRtlText(canvas, if (warnedOnly) "لا يوجد طلبة متجاوزون لحد الإنذار." else "لا يوجد طلبة.", margin, y + 10f, contentWidth, 12f, textMuted, false)
            y += 30f
        } else {
            for ((idx, student) in filtered.withIndex()) {
                if (y + rowH > pageHeight - 95f) {
                    drawFooter(canvas, pageWidth, pageHeight, margin, pageNumber)
                    doc.finishPage(page)
                    pageNumber++
                    page = doc.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNumber).create())
                    canvas = page.canvas
                    y = drawHeader(margin)
                }
                val calc = studentResults[student.id]
                val bg = if (idx % 2 == 0) Color.WHITE else lightGrayBg
                canvas.drawRect(margin, y, margin + contentWidth, y + rowH, Paint().apply { color = bg })
                var xRight = margin + contentWidth

                val nameColor = when (calc?.warningLevel) {
                    WarningLevel.EXCEEDED -> absentColor
                    WarningLevel.NEAR_LIMIT -> Color.parseColor("#E67E22")
                    else -> textDark
                }

                val bonusVal = calc?.bonusPoints ?: 0.0
                val bonusFormatted = when {
                    bonusVal > 0.0 -> String.format(Locale.US, "+%.2f", bonusVal)
                    bonusVal < 0.0 -> String.format(Locale.US, "%.2f", bonusVal)
                    else -> "0"
                }

                val values = listOf(
                    (idx + 1).toString(),
                    student.fullName,
                    (calc?.presentCount ?: 0).toString(),
                    (calc?.absentCount ?: 0).toString(),
                    (calc?.excusedCount ?: 0).toString(),
                    String.format(Locale.US, "%.1f%%", calc?.attendancePercent ?: 0.0),
                    bonusFormatted,
                    String.format(Locale.US, "%.2f", calc?.finalGrade ?: 0.0)
                )
                values.forEachIndexed { cIdx, v ->
                    drawCellText(
                        canvas, xRight - colWidths[cIdx], y, colWidths[cIdx], rowH, v,
                        if (cIdx == 1) nameColor else textDark,
                        9.5f, strokePaint,
                        alignCenter = cIdx != 1
                    )
                    xRight -= colWidths[cIdx]
                }
                y += rowH
            }
        }

        drawSignatures(canvas, margin, y + 16f, contentWidth, group.teacherName)
        drawFooter(canvas, pageWidth, pageHeight, margin, pageNumber)
        doc.finishPage(page)

        outputFile.parentFile?.mkdirs()
        FileOutputStream(outputFile).use { doc.writeTo(it) }
        doc.close()
        outputFile
    }

    suspend fun exportGroupStatisticsPdf(
        outputFile: File,
        group: ClassGroupEntity,
        groupStats: GroupCalculationResult,
        lectureStats: List<Pair<LectureEntity, LectureCalculationResult>>,
        includeLogo: Boolean = true,
        customLogoUri: String? = null
    ): File = withContext(Dispatchers.IO) {
        val doc = PdfDocument()
        val pageWidth = 595
        val pageHeight = 842
        val margin = 28f
        val contentWidth = pageWidth - margin * 2
        val logo = if (includeLogo) loadLogoBitmap(customLogoUri) else null

        val page = doc.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, 1).create())
        val canvas = page.canvas
        var y = drawOfficialHeader(
            canvas, margin, contentWidth,
            title = "إحصائية الشعبة والرسوم البيانية",
            subtitle = "${group.subjectName} — ${group.groupName}",
            group = group,
            logo = logo
        )

        y = drawSummaryBox(
            canvas, margin, y, contentWidth,
            listOf(
                "الطلبة الفعالون: ${groupStats.activeStudentsCount}",
                "المحاضرات المحتسبة: ${groupStats.countedLecturesCount}",
                "نسبة الحضور العامة: ${String.format(Locale.US, "%.1f%%", groupStats.overallAttendancePercent)}",
                "نسبة الغياب العامة: ${String.format(Locale.US, "%.1f%%", groupStats.overallAbsencePercent)}",
                "متوسط الدرجة: ${String.format(Locale.US, "%.2f", groupStats.averageGrade)}",
                "أعلى / أدنى درجة: ${String.format(Locale.US, "%.2f", groupStats.highestGrade)} / ${String.format(Locale.US, "%.2f", groupStats.lowestGrade)}",
                "الطلبة المنذرون: ${groupStats.warnedStudentsCount}"
            )
        )

        y += 18f
        // Bar Chart: Attendance % per lecture
        drawRtlText(canvas, "نسبة الحضور في كل محاضرة", margin, y, contentWidth, 12f, navyColor, true)
        y += 20f
        val chartBox = RectF(margin, y, margin + contentWidth, y + 170f)
        canvas.drawRoundRect(chartBox, 12f, 12f, Paint().apply { color = lightGrayBg })
        val items = lectureStats.takeLast(14)
        if (items.isNotEmpty()) {
            val barSpacing = (contentWidth - 32f) / items.size
            val barW = (barSpacing * 0.58f).coerceAtMost(28f)
            val barPaint = Paint().apply { color = deepBlueColor }
            items.forEachIndexed { idx, (lec, stat) ->
                val cx = margin + 16f + idx * barSpacing + barSpacing / 2f
                val maxBarH = 120f
                val barH = ((stat.attendancePercent / 100.0) * maxBarH).toFloat().coerceIn(2f, maxBarH)
                val top = chartBox.bottom - 26f - barH
                canvas.drawRoundRect(RectF(cx - barW / 2f, top, cx + barW / 2f, chartBox.bottom - 26f), 4f, 4f, barPaint)
                drawCenteredSmall(canvas, "م${lec.lectureNumber}", cx, chartBox.bottom - 10f, textMuted, 7.5f)
                drawCenteredSmall(canvas, "${stat.attendancePercent.toInt()}%", cx, top - 4f, textDark, 7.5f)
            }
        }
        y = chartBox.bottom + 20f

        // Donut Chart: Present / Absent / Excused Distribution
        drawRtlText(canvas, "توزيع حالات الحضور على مستوى الشعبة", margin, y, contentWidth, 12f, navyColor, true)
        y += 20f
        val donutBox = RectF(margin, y, margin + contentWidth, y + 145f)
        canvas.drawRoundRect(donutBox, 12f, 12f, Paint().apply { color = lightGrayBg })
        val totalMarks = (groupStats.totalPresentMarks + groupStats.totalAbsentMarks + groupStats.totalExcusedMarks).coerceAtLeast(1)
        val oval = RectF(margin + 36f, y + 18f, margin + 144f, y + 126f)
        val arcPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 22f }
        var startAngle = -90f
        val slices = listOf(
            Triple(groupStats.totalPresentMarks, presentColor, "حاضر: ${groupStats.totalPresentMarks}"),
            Triple(groupStats.totalAbsentMarks, absentColor, "غائب: ${groupStats.totalAbsentMarks}"),
            Triple(groupStats.totalExcusedMarks, excusedColor, "مجاز: ${groupStats.totalExcusedMarks}")
        )
        slices.forEach { (count, col, _) ->
            val sweep = (count.toFloat() / totalMarks.toFloat()) * 360f
            if (sweep > 0f) {
                arcPaint.color = col
                canvas.drawArc(oval, startAngle, sweep, false, arcPaint)
                startAngle += sweep
            }
        }
        var legendY = y + 36f
        slices.forEach { (_, col, label) ->
            canvas.drawCircle(margin + contentWidth - 40f, legendY + 5f, 6f, Paint().apply { color = col })
            drawRtlText(canvas, label, margin + 180f, legendY - 2f, contentWidth - 235f, 11f, textDark, true)
            legendY += 28f
        }

        drawSignatures(canvas, margin, donutBox.bottom + 24f, contentWidth, group.teacherName)
        drawFooter(canvas, pageWidth, pageHeight, margin, 1)
        doc.finishPage(page)

        outputFile.parentFile?.mkdirs()
        FileOutputStream(outputFile).use { doc.writeTo(it) }
        doc.close()
        outputFile
    }

    suspend fun exportSingleStudentPdf(
        outputFile: File,
        group: ClassGroupEntity,
        student: StudentEntity,
        calc: StudentCalculationResult,
        lectures: List<LectureEntity>,
        attendanceRecords: List<AttendanceEntity>,
        includeLogo: Boolean = true,
        customLogoUri: String? = null
    ): File = withContext(Dispatchers.IO) {
        val doc = PdfDocument()
        val pageWidth = 595
        val pageHeight = 842
        val margin = 28f
        val contentWidth = pageWidth - margin * 2
        val logo = if (includeLogo) loadLogoBitmap(customLogoUri) else null
        val recMap = attendanceRecords.filter { it.studentId == student.id }.associateBy { it.lectureId }

        var pageNumber = 1
        var page = doc.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNumber).create())
        var canvas = page.canvas

        var y = drawOfficialHeader(
            canvas, margin, contentWidth,
            title = "تقرير طالب منفرد: ${student.fullName}",
            subtitle = "التسلسل: ${student.sequenceNumber}" + (student.studentNumber?.let { " | الرقم الجامعي: $it" } ?: ""),
            group = group,
            logo = logo
        )

        y = drawSummaryBox(
            canvas, margin, y, contentWidth,
            listOfNotNull(
                "الحضور: ${calc.presentCount}",
                "الغياب: ${calc.absentCount}",
                "الإجازات: ${calc.excusedCount}",
                "نسبة الحضور: ${String.format(Locale.US, "%.1f%%", calc.attendancePercent)}",
                if (calc.bonusPoints != 0.0) "البونص: ${if (calc.bonusPoints > 0) "+" else ""}${String.format(Locale.US, "%.2f", calc.bonusPoints)}" else null,
                "النهائية: ${String.format(Locale.US, "%.2f", calc.finalGrade)} / ${group.maxGrade.toInt()}",
                "حالة الإنذار: ${calc.warningLevel.arabicLabel}"
            )
        )
        if (student.teacherNote.isNotBlank()) {
            y += 6f
            drawRtlText(canvas, "ملاحظة التدريسي: ${student.teacherNote}", margin, y, contentWidth, 9.5f, deepBlueColor, true)
            y += 14f
        }
        y += 14f

        val colW = floatArrayOf(50f, 165f, 90f, 80f, contentWidth - 385f)
        val rowH = 22f
        val strokePaint = Paint().apply { color = borderColor; style = Paint.Style.STROKE; strokeWidth = 0.6f }

        fun drawHeader(startY: Float): Float {
            val h = 26f
            canvas.drawRect(margin, startY, margin + contentWidth, startY + h, Paint().apply { color = navyColor })
            var xR = margin + contentWidth
            listOf("المحاضرة", "العنوان", "التاريخ", "الحالة", "ملاحظات").forEachIndexed { i, t ->
                drawHeaderCell(canvas, xR - colW[i], startY, colW[i], h, t, 9f)
                xR -= colW[i]
            }
            return startY + h
        }

        y = drawHeader(y)
        for ((idx, lec) in lectures.sortedBy { it.lectureNumber }.withIndex()) {
            if (y + rowH > pageHeight - 90f) {
                drawFooter(canvas, pageWidth, pageHeight, margin, pageNumber)
                doc.finishPage(page)
                pageNumber++
                page = doc.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNumber).create())
                canvas = page.canvas
                y = drawHeader(margin)
            }
            val rec = recMap[lec.id]
            val st = AttendanceStatus.fromCode(rec?.status)
            val bg = if (idx % 2 == 0) Color.WHITE else lightGrayBg
            canvas.drawRect(margin, y, margin + contentWidth, y + rowH, Paint().apply { color = bg })
            var xR = margin + contentWidth
            drawCellText(canvas, xR - colW[0], y, colW[0], rowH, "م${lec.lectureNumber}", textDark, 9f, strokePaint)
            xR -= colW[0]
            drawCellText(canvas, xR - colW[1], y, colW[1], rowH, lec.lectureTitle, textDark, 9f, strokePaint, alignCenter = false)
            xR -= colW[1]
            drawCellText(canvas, xR - colW[2], y, colW[2], rowH, lec.lectureDate, textDark, 9f, strokePaint)
            xR -= colW[2]
            val stBg = when (st) {
                AttendanceStatus.PRESENT -> presentColor
                AttendanceStatus.ABSENT -> absentColor
                AttendanceStatus.EXCUSED -> excusedColor
                null -> bg
            }
            val stTxt = when (st) {
                AttendanceStatus.PRESENT, AttendanceStatus.ABSENT -> Color.WHITE
                else -> textDark
            }
            canvas.drawRect(xR - colW[3], y, xR, y + rowH, Paint().apply { color = stBg })
            drawCellText(canvas, xR - colW[3], y, colW[3], rowH, st?.let { "${it.symbol} ${it.arabicLabel}" } ?: "غير مسجل", stTxt, 8.5f, strokePaint)
            xR -= colW[3]
            drawCellText(canvas, xR - colW[4], y, colW[4], rowH, rec?.note.orEmpty(), textMuted, 8.5f, strokePaint, alignCenter = false)
            y += rowH
        }

        drawSignatures(canvas, margin, y + 16f, contentWidth, group.teacherName)
        drawFooter(canvas, pageWidth, pageHeight, margin, pageNumber)
        doc.finishPage(page)

        outputFile.parentFile?.mkdirs()
        FileOutputStream(outputFile).use { doc.writeTo(it) }
        doc.close()
        outputFile
    }

    private fun drawOfficialHeader(
        canvas: Canvas,
        margin: Float,
        width: Float,
        title: String,
        subtitle: String,
        group: ClassGroupEntity,
        logo: Bitmap?
    ): Float {
        val headerRect = RectF(margin, margin, margin + width, margin + 88f)
        canvas.drawRoundRect(headerRect, 10f, 10f, Paint().apply { color = lightGrayBg })
        canvas.drawRoundRect(headerRect, 10f, 10f, Paint().apply { color = deepBlueColor; style = Paint.Style.STROKE; strokeWidth = 1.2f })

        if (logo != null) {
            val dest = RectF(margin + 10f, margin + 12f, margin + 68f, margin + 70f)
            canvas.drawBitmap(logo, null, dest, Paint(Paint.FILTER_BITMAP_FLAG))
        }

        val textAreaLeft = margin + if (logo != null) 76f else 12f
        val textAreaWidth = width - (if (logo != null) 88f else 24f)

        val institutionLine = "${group.universityName}  |  ${group.collegeName}  |  ${group.departmentName}"
        drawRtlText(canvas, institutionLine, textAreaLeft, margin + 10f, textAreaWidth, 10f, deepBlueColor, true)
        drawRtlText(canvas, title, textAreaLeft, margin + 28f, textAreaWidth, 13.5f, navyColor, true)
        drawRtlText(canvas, subtitle, textAreaLeft, margin + 49f, textAreaWidth, 10f, textDark, false)
        val metaLine = "المادة: ${group.subjectName} | التدريسي: ${group.teacherName} | المرحلة: ${group.stage} (${group.studyType}) | العام: ${group.academicYear} - الفصل ${group.semester}"
        drawRtlText(canvas, metaLine, textAreaLeft, margin + 67f, textAreaWidth, 9f, textMuted, false)

        return headerRect.bottom + 12f
    }

    private fun drawLectureTableHeader(
        canvas: Canvas,
        margin: Float,
        y: Float,
        colWidths: FloatArray,
        height: Float
    ): Float {
        val totalW = colWidths.sum()
        canvas.drawRect(margin, y, margin + totalW, y + height, Paint().apply { color = navyColor })
        var xRight = margin + totalW
        listOf("ت", "اسم الطالب", "الحالة", "ملاحظات").forEachIndexed { idx, label ->
            drawHeaderCell(canvas, xRight - colWidths[idx], y, colWidths[idx], height, label, 10f)
            xRight -= colWidths[idx]
        }
        return y + height
    }

    private fun drawLectureRow(
        canvas: Canvas,
        margin: Float,
        y: Float,
        colWidths: FloatArray,
        height: Float,
        rowBg: Int,
        seq: String,
        studentName: String,
        status: AttendanceStatus?,
        note: String
    ) {
        val totalW = colWidths.sum()
        val strokePaint = Paint().apply { color = borderColor; style = Paint.Style.STROKE; strokeWidth = 0.6f }
        canvas.drawRect(margin, y, margin + totalW, y + height, Paint().apply { color = rowBg })

        var xRight = margin + totalW
        drawCellText(canvas, xRight - colWidths[0], y, colWidths[0], height, seq, textDark, 9.5f, strokePaint)
        xRight -= colWidths[0]
        drawCellText(canvas, xRight - colWidths[1], y, colWidths[1], height, studentName, textDark, 9.5f, strokePaint, alignCenter = false)
        xRight -= colWidths[1]

        val stBg = when (status) {
            AttendanceStatus.PRESENT -> presentColor
            AttendanceStatus.ABSENT -> absentColor
            AttendanceStatus.EXCUSED -> excusedColor
            null -> rowBg
        }
        val stTxtColor = when (status) {
            AttendanceStatus.PRESENT, AttendanceStatus.ABSENT -> Color.WHITE
            AttendanceStatus.EXCUSED -> textDark
            null -> textMuted
        }
        canvas.drawRect(xRight - colWidths[2], y, xRight, y + height, Paint().apply { color = stBg })
        val stText = status?.let { "${it.symbol}  ${it.arabicLabel}" } ?: "غير مسجل"
        drawCellText(canvas, xRight - colWidths[2], y, colWidths[2], height, stText, stTxtColor, 9f, strokePaint)
        xRight -= colWidths[2]
        drawCellText(canvas, xRLeft(xRight, colWidths[3]), y, colWidths[3], height, note, textMuted, 9f, strokePaint, alignCenter = false)
    }

    private fun xRLeft(xRight: Float, width: Float) = xRight - width

    private fun drawColorLegend(canvas: Canvas, margin: Float, y: Float, width: Float): Float {
        val items = listOf(
            Triple(presentColor, "✓ حاضر", Color.WHITE),
            Triple(absentColor, "✗ غائب", Color.WHITE),
            Triple(excusedColor, "مجاز", textDark)
        )
        var xRight = margin + width
        items.forEach { (bg, label, fg) ->
            val pillW = 74f
            val rect = RectF(xRight - pillW, y, xRight, y + 18f)
            canvas.drawRoundRect(rect, 6f, 6f, Paint().apply { color = bg })
            drawCenteredSmall(canvas, label, rect.centerX(), rect.centerY() + 3f, fg, 8.5f)
            xRight -= (pillW + 8f)
        }
        return y + 24f
    }

    private fun drawSummaryBox(canvas: Canvas, margin: Float, y: Float, width: Float, items: List<String>): Float {
        val lineText = items.joinToString("   |   ")
        val boxH = 34f
        val rect = RectF(margin, y, margin + width, y + boxH)
        canvas.drawRoundRect(rect, 8f, 8f, Paint().apply { color = lightGrayBg })
        canvas.drawRoundRect(rect, 8f, 8f, Paint().apply { color = tealColor; style = Paint.Style.STROKE; strokeWidth = 1f })
        drawRtlText(canvas, lineText, margin + 8f, y + 9f, width - 16f, 9.5f, navyColor, true)
        return rect.bottom
    }

    private fun drawSignatures(canvas: Canvas, margin: Float, y: Float, width: Float, teacherName: String) {
        drawRtlText(canvas, "توقيع التدريسي ($teacherName): __________________", margin + width / 2f, y, width / 2f - 8f, 9.5f, textDark, true)
        drawRtlText(canvas, "توقيع رئيس القسم: __________________", margin, y, width / 2f - 8f, 9.5f, textDark, true)
    }

    private fun drawFooter(canvas: Canvas, pageWidth: Int, pageHeight: Int, margin: Float, pageNum: Int) {
        val dateStr = SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.US).format(Date())
        drawRtlText(canvas, "تاريخ الطباعة: $dateStr", margin, pageHeight - 24f, (pageWidth - margin * 2) / 2f, 8.5f, textMuted, false)
        drawCenteredSmall(canvas, "صفحة $pageNum", pageWidth / 2f, pageHeight - 14f, textMuted, 8.5f)
    }

    private fun drawHeaderCell(canvas: Canvas, x: Float, y: Float, w: Float, h: Float, text: String, textSize: Float = 9.5f) {
        val stroke = Paint().apply { color = Color.parseColor("#3B5998"); style = Paint.Style.STROKE; strokeWidth = 0.6f }
        canvas.drawRect(x, y, x + w, y + h, stroke)
        val tp = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            this.textSize = textSize
            typeface = cairoTypeface
            isFakeBoldText = true
        }
        val layout = StaticLayout.Builder.obtain(text, 0, text.length, tp, (w - 4f).toInt().coerceAtLeast(8))
            .setAlignment(Layout.Alignment.ALIGN_CENTER)
            .setTextDirection(TextDirectionHeuristics.RTL)
            .setMaxLines(2)
            .build()
        canvas.save()
        canvas.translate(x + 2f, y + ((h - layout.height) / 2f).coerceAtLeast(1f))
        layout.draw(canvas)
        canvas.restore()
    }

    private fun drawCellText(
        canvas: Canvas,
        x: Float,
        y: Float,
        w: Float,
        h: Float,
        text: String,
        textColor: Int,
        textSize: Float,
        strokePaint: Paint,
        alignCenter: Boolean = true
    ) {
        canvas.drawRect(x, y, x + w, y + h, strokePaint)
        if (text.isEmpty()) return
        val tp = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = textColor
            this.textSize = textSize
            typeface = bodyTypeface
        }
        val layout = StaticLayout.Builder.obtain(text, 0, text.length, tp, (w - 6f).toInt().coerceAtLeast(8))
            .setAlignment(if (alignCenter) Layout.Alignment.ALIGN_CENTER else Layout.Alignment.ALIGN_NORMAL)
            .setTextDirection(TextDirectionHeuristics.RTL)
            .setMaxLines(1)
            .build()
        canvas.save()
        canvas.translate(x + 3f, y + ((h - layout.height) / 2f).coerceAtLeast(1f))
        layout.draw(canvas)
        canvas.restore()
    }

    private fun drawRtlText(
        canvas: Canvas,
        text: String,
        x: Float,
        y: Float,
        width: Float,
        textSize: Float,
        color: Int,
        bold: Boolean
    ) {
        val tp = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            this.color = color
            this.textSize = textSize
            typeface = if (bold) cairoTypeface else bodyTypeface
            isFakeBoldText = bold
        }
        val layout = StaticLayout.Builder.obtain(text, 0, text.length, tp, width.toInt().coerceAtLeast(10))
            .setAlignment(Layout.Alignment.ALIGN_NORMAL)
            .setTextDirection(TextDirectionHeuristics.RTL)
            .setMaxLines(2)
            .build()
        canvas.save()
        canvas.translate(x, y)
        layout.draw(canvas)
        canvas.restore()
    }

    private fun drawCenteredSmall(canvas: Canvas, text: String, cx: Float, baselineY: Float, color: Int, size: Float) {
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.color = color
            this.textSize = size
            typeface = bodyTypeface
            textAlign = Paint.Align.CENTER
        }
        canvas.drawText(text, cx, baselineY, p)
    }

    companion object {
        fun buildSuggestedFileName(group: ClassGroupEntity, ext: String, suffix: String = ""): String {
            val date = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
            val raw = "حضور_${group.subjectName}_المرحلة${group.stage}_${group.studyType}${if (suffix.isNotBlank()) "_$suffix" else ""}_$date.$ext"
            return raw.replace(Regex("[\\\\/:*?\"<>|\\s]+"), "_")
        }
    }
}
