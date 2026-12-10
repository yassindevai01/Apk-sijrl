package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Assessment
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.TableChart
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.local.AttendanceEntity
import com.example.data.local.ClassGroupEntity
import com.example.data.local.LectureEntity
import com.example.data.local.StudentEntity
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.GlassCard
import com.example.ui.components.GroupSwitcherBar
import com.example.ui.components.MetricKpiCard
import com.example.ui.theme.AbsentRed
import com.example.ui.theme.DeepBlue
import com.example.ui.theme.ExcusedYellow
import com.example.ui.theme.NavyBlue
import com.example.ui.theme.PresentGreen
import com.example.ui.theme.TealAccent
import com.example.ui.theme.WarningOrange
import com.example.util.AttendanceCalculator
import com.example.util.AttendanceStatus
import com.example.util.ExcusedPolicy
import com.example.util.RoundingMode
import com.example.util.StudentCalculationResult
import com.example.util.WarningLevel
import java.text.SimpleDateFormat
import java.util.Locale

private fun parseDateMillis(dateStr: String): Long? {
    val clean = dateStr.trim()
    if (clean.isBlank()) return null
    return runCatching {
        SimpleDateFormat("dd/MM/yyyy", Locale.US).apply { isLenient = false }.parse(clean)?.time
    }.getOrNull()
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ReportsScreen(
    activeGroup: ClassGroupEntity?,
    allGroups: List<ClassGroupEntity>,
    students: List<StudentEntity>,
    lectures: List<LectureEntity>,
    attendance: List<AttendanceEntity>,
    onSelectGroup: (String) -> Unit,
    onTogglePinGroup: (ClassGroupEntity) -> Unit,
    onCreateNewGroup: () -> Unit,
    onExportFullMatrixPdf: (Int) -> Unit,
    onExportGradesPdf: (warnedOnly: Boolean) -> Unit,
    onExportGroupStatsPdf: () -> Unit,
    onExportGradesDocx: () -> Unit,
    onExportXlsx: (reportType: String, unrecordedCount: Int) -> Unit,
    onExportSingleStudentPdf: (StudentEntity, StudentCalculationResult) -> Unit,
    modifier: Modifier = Modifier
) {
    var selectedTab by remember { mutableIntStateOf(0) }
    var searchQuery by remember { mutableStateOf("") }
    var fromDateText by remember { mutableStateOf("") }
    var toDateText by remember { mutableStateOf("") }
    var warningFilter by remember { mutableStateOf<WarningLevel?>(null) }

    // Filter lectures by optional date range and compute dynamic 3-level stats
    val filteredLectures = remember(lectures, fromDateText, toDateText) {
        val fromMs = parseDateMillis(fromDateText)
        val toMs = parseDateMillis(toDateText)
        lectures.filter { lec ->
            val lecMs = parseDateMillis(lec.lectureDate)
            val okFrom = fromMs == null || (lecMs != null && lecMs >= fromMs)
            val okTo = toMs == null || (lecMs != null && lecMs <= toMs)
            okFrom && okTo
        }.sortedBy { it.lectureNumber }
    }

    val activeStudents = remember(students) { students.filter { it.isActive } }
    val countedLectures = remember(filteredLectures) { filteredLectures.filter { it.isCounted } }
    val recordMap = remember(attendance) { attendance.associateBy { "${it.lectureId}_${it.studentId}" } }

    val studentCalcs = remember(activeGroup, activeStudents, countedLectures, recordMap) {
        if (activeGroup == null) emptyMap()
        else {
            val policy = ExcusedPolicy.fromKey(activeGroup.excusedPolicy)
            val rounding = RoundingMode.fromKey(activeGroup.roundingMode)
            activeStudents.associate { s ->
                val statuses = countedLectures.map { lec ->
                    AttendanceStatus.fromCode(recordMap["${lec.id}_${s.id}"]?.status)
                }
                s.id to AttendanceCalculator.calculateStudent(
                    studentId = s.id,
                    statusesForCountedLectures = statuses,
                    maxGrade = activeGroup.maxGrade,
                    excusedPolicy = policy,
                    roundingMode = rounding,
                    warningThresholdPercent = activeGroup.warningThreshold,
                    bonusPoints = s.bonusPoints,
                    capBonusAtMaxGrade = activeGroup.capBonusAtMaxGrade
                )
            }
        }
    }

    val lectureCalcs = remember(activeStudents, filteredLectures, recordMap) {
        filteredLectures.map { lec ->
            val statuses = activeStudents.map { s ->
                AttendanceStatus.fromCode(recordMap["${lec.id}_${s.id}"]?.status)
            }
            lec to AttendanceCalculator.calculateLecture(lec.id, statuses)
        }
    }

    val groupCalc = remember(activeGroup, countedLectures, studentCalcs) {
        AttendanceCalculator.calculateGroup(
            studentResults = studentCalcs.values.toList(),
            countedLecturesCount = countedLectures.size,
            excusedPolicy = ExcusedPolicy.fromKey(activeGroup?.excusedPolicy)
        )
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .widthIn(max = 900.dp),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            GroupSwitcherBar(
                activeGroup = activeGroup,
                allGroups = allGroups,
                onSelectGroup = onSelectGroup,
                onTogglePin = onTogglePinGroup,
                onCreateNewGroup = onCreateNewGroup
            )
        }

        if (activeGroup == null) {
            item {
                EmptyStateCard(
                    icon = Icons.Default.Assessment,
                    title = "لا توجد بيانات تقارير",
                    subtitle = "اختر كروباً أو أنشئ كروباً جديداً لعرض الإحصائيات وتصدير ملفات PDF وExcel.",
                    actionLabel = "إنشاء كروب",
                    onAction = onCreateNewGroup
                )
            }
            return@LazyColumn
        }

        // Date Range Filter Card
        item {
            GlassCard(contentPadding = PaddingValues(12.dp)) {
                Text("تصفية حسب الفترة الزمنية (اختياري):", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = fromDateText,
                        onValueChange = { fromDateText = it },
                        label = { Text("من (dd/MM/yyyy)") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = toDateText,
                        onValueChange = { toDateText = it },
                        label = { Text("إلى (dd/MM/yyyy)") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        // Export Quick Hub
        item {
            GlassCard(contentPadding = PaddingValues(14.dp)) {
                Text("مركز التصدير الاحترافي (PDF • Excel • Word)", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                if (groupCalc.totalUnrecordedCells > 0) {
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = "ملاحظة: توجد ${groupCalc.totalUnrecordedCells} خانة غير مسجلة لم تدخل في حساب الدرجة.",
                        style = MaterialTheme.typography.labelSmall,
                        color = WarningOrange
                    )
                }
                Spacer(Modifier.height(10.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    ExportButton("السجل الكامل PDF", Icons.Default.PictureAsPdf, AbsentRed, "export_full_pdf") {
                        onExportFullMatrixPdf(groupCalc.totalUnrecordedCells)
                    }
                    ExportButton("الشامل Excel (4 أوراق)", Icons.Default.TableChart, PresentGreen, "export_all_xlsx") {
                        onExportXlsx("ALL", groupCalc.totalUnrecordedCells)
                    }
                    ExportButton("كشف الدرجات PDF", Icons.Default.PictureAsPdf, DeepBlue, "export_grades_pdf") {
                        onExportGradesPdf(false)
                    }
                    ExportButton("كشف الدرجات Word", Icons.Default.Description, NavyBlue, "export_grades_docx") {
                        onExportGradesDocx()
                    }
                    ExportButton("كشف المنذرين PDF", Icons.Default.Warning, WarningOrange, "export_warned_pdf") {
                        onExportGradesPdf(true)
                    }
                    ExportButton("إحصائية الكروب PDF", Icons.Default.Assessment, TealAccent, "export_stats_pdf") {
                        onExportGroupStatsPdf()
                    }
                    ExportButton("الدرجات Excel", Icons.Default.TableChart, PresentGreen, "export_grades_xlsx") {
                        onExportXlsx("GRADES", 0)
                    }
                    ExportButton("المنذرين Excel", Icons.Default.TableChart, WarningOrange, "export_warned_xlsx") {
                        onExportXlsx("WARNED", 0)
                    }
                }
            }
        }

        // 3-Level Tabs
        item {
            TabRow(selectedTabIndex = selectedTab) {
                Tab(selected = selectedTab == 0, onClick = { selectedTab = 0 }, text = { Text("الكروب والرسوم") })
                Tab(selected = selectedTab == 1, onClick = { selectedTab = 1 }, text = { Text("المحاضرات") })
                Tab(selected = selectedTab == 2, onClick = { selectedTab = 2 }, text = { Text("الطلبة والإنذار") })
            }
        }

        when (selectedTab) {
            0 -> {
                item {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        MetricKpiCard("الطلبة الفعالين", groupCalc.activeStudentsCount.toString(), Icons.Default.Assessment, NavyBlue, Modifier.weight(1f))
                        MetricKpiCard("المحاضرات المحتسبة", groupCalc.countedLecturesCount.toString(), Icons.Default.Assessment, DeepBlue, Modifier.weight(1f))
                    }
                    Spacer(Modifier.height(10.dp))
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        MetricKpiCard("نسبة الحضور الكلية", "${groupCalc.overallAttendancePercent}%", Icons.Default.Assessment, PresentGreen, Modifier.weight(1f))
                        MetricKpiCard("نسبة الغياب الكلية", "${groupCalc.overallAbsencePercent}%", Icons.Default.Assessment, AbsentRed, Modifier.weight(1f))
                    }
                    Spacer(Modifier.height(10.dp))
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        MetricKpiCard("معدل الدرجة", groupCalc.averageGrade.toString(), Icons.Default.Assessment, TealAccent, Modifier.weight(1f))
                        MetricKpiCard("أعلى / أدنى", "${groupCalc.highestGrade}/${groupCalc.lowestGrade}", Icons.Default.Assessment, DeepBlue, Modifier.weight(1f))
                        MetricKpiCard("المنذرين", groupCalc.warnedStudentsCount.toString(), Icons.Default.Warning, WarningOrange, Modifier.weight(1f))
                    }
                }

                // Bar Chart: Attendance % per Lecture
                item {
                    GlassCard {
                        Text("نسبة الحضور في كل محاضرة عبر الزمن", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.height(12.dp))
                        if (lectureCalcs.isEmpty()) {
                            Text("لا توجد محاضرات لعرض المخطط.", style = MaterialTheme.typography.bodySmall)
                        } else {
                            LectureAttendanceBarChart(lectureCalcs = lectureCalcs)
                        }
                    }
                }

                // Donut Chart: P / A / E Distribution
                item {
                    GlassCard {
                        Text("توزيع الحالات (حضور / غياب / مجاز)", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.height(12.dp))
                        StatusDonutChart(
                            present = groupCalc.totalPresentMarks,
                            absent = groupCalc.totalAbsentMarks,
                            excused = groupCalc.totalExcusedMarks
                        )
                    }
                }
            }

            1 -> {
                if (lectureCalcs.isEmpty()) {
                    item { EmptyStateCard(Icons.Default.Assessment, "لا توجد محاضرات ضمن هذه الفترة", "أضف محاضرات أو وسّع نطاق التاريخ.") }
                } else {
                    items(lectureCalcs, key = { it.first.id }) { (lec, calc) ->
                        GlassCard(contentPadding = PaddingValues(14.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("م${lec.lectureNumber}: ${lec.lectureTitle} (${lec.lectureDate})", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                Text("${calc.attendancePercent}%", fontWeight = FontWeight.Bold, color = if (calc.isLowAttendance) AbsentRed else PresentGreen)
                            }
                            Spacer(Modifier.height(6.dp))
                            LinearProgressIndicator(
                                progress = { (calc.attendancePercent / 100.0).toFloat().coerceIn(0f, 1f) },
                                color = if (calc.isLowAttendance) AbsentRed else PresentGreen,
                                modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp))
                            )
                            Spacer(Modifier.height(6.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                Text("حاضر: ${calc.presentCount}", style = MaterialTheme.typography.labelSmall, color = PresentGreen)
                                Text("غائب: ${calc.absentCount}", style = MaterialTheme.typography.labelSmall, color = AbsentRed)
                                Text("مجاز: ${calc.excusedCount}", style = MaterialTheme.typography.labelSmall, color = ExcusedYellow)
                                if (calc.isLowAttendance) {
                                    Text("• حضور منخفض", style = MaterialTheme.typography.labelSmall, color = WarningOrange, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }
            }

            2 -> {
                item {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        placeholder = { Text("ابحث عن طالب...") },
                        leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(8.dp))
                    Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        FilterChip(selected = warningFilter == null, onClick = { warningFilter = null }, label = { Text("الكل") })
                        FilterChip(selected = warningFilter == WarningLevel.EXCEEDED, onClick = { warningFilter = WarningLevel.EXCEEDED }, label = { Text("تجاوز الحد") })
                        FilterChip(selected = warningFilter == WarningLevel.NEAR_LIMIT, onClick = { warningFilter = WarningLevel.NEAR_LIMIT }, label = { Text("قريب من الحد") })
                        FilterChip(selected = warningFilter == WarningLevel.NORMAL, onClick = { warningFilter = WarningLevel.NORMAL }, label = { Text("طبيعي") })
                    }
                }

                val filteredStudents = activeStudents.filter { stu ->
                    val calc = studentCalcs[stu.id]
                    val matchSearch = searchQuery.isBlank() || stu.fullName.contains(searchQuery, ignoreCase = true)
                    val matchWarn = warningFilter == null || calc?.warningLevel == warningFilter
                    matchSearch && matchWarn
                }

                items(filteredStudents, key = { it.id }) { stu ->
                    val calc = studentCalcs[stu.id] ?: return@items
                    val warnColor = when (calc.warningLevel) {
                        WarningLevel.EXCEEDED -> AbsentRed
                        WarningLevel.NEAR_LIMIT -> WarningOrange
                        WarningLevel.NORMAL -> PresentGreen
                    }
                    GlassCard(
                        onClick = { onExportSingleStudentPdf(stu, calc) },
                        contentPadding = PaddingValues(14.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "${stu.sequenceNumber}. ${stu.fullName}",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = if (calc.warningLevel == WarningLevel.NORMAL) MaterialTheme.colorScheme.onSurface else warnColor
                                )
                                Text(
                                    text = "P:${calc.presentCount}  A:${calc.absentCount}  E:${calc.excusedCount}  • حضور ${calc.attendancePercent}% • غياب ${calc.absencePercent}%",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                if (calc.bonusPoints != 0.0 || stu.teacherNote.isNotBlank()) {
                                    val bonusText = if (calc.bonusPoints != 0.0) {
                                        val sign = if (calc.bonusPoints > 0) "+" else ""
                                        "بونص: $sign${calc.bonusPoints}"
                                    } else ""
                                    val noteText = if (stu.teacherNote.isNotBlank()) "ملاحظة: ${stu.teacherNote}" else ""
                                    Text(
                                        text = listOf(bonusText, noteText).filter { it.isNotBlank() }.joinToString(" • "),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = TealAccent
                                    )
                                }
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Icon(Icons.Default.PictureAsPdf, contentDescription = "تصدير تقرير الطالب PDF", tint = DeepBlue, modifier = Modifier.size(16.dp))
                                    Text(
                                        text = "${calc.finalGrade} / ${activeGroup.maxGrade.toInt()}",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = DeepBlue
                                    )
                                }
                                Text(
                                    text = calc.warningLevel.arabicLabel,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = warnColor,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ExportButton(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    tint: Color,
    tag: String,
    onClick: () -> Unit
) {
    OutlinedButton(
        onClick = onClick,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, tint.copy(alpha = 0.45f)),
        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
        modifier = Modifier.testTag(tag)
    ) {
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(16.dp))
        Spacer(Modifier.width(5.dp))
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurface)
    }
}

@Composable
private fun LectureAttendanceBarChart(
    lectureCalcs: List<Pair<LectureEntity, com.example.util.LectureCalculationResult>>
) {
    val shown = lectureCalcs.take(14)
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(150.dp)
        ) {
            val count = shown.size.coerceAtLeast(1)
            val barSlot = size.width / count
            val barWidth = (barSlot * 0.56f).coerceAtMost(36.dp.toPx())
            val maxH = size.height - 20f

            // Baseline
            drawLine(
                color = Color.Gray.copy(alpha = 0.35f),
                start = Offset(0f, maxH),
                end = Offset(size.width, maxH),
                strokeWidth = 2f
            )

            shown.forEachIndexed { idx, (_, calc) ->
                val ratio = (calc.attendancePercent / 100.0).toFloat().coerceIn(0f, 1f)
                val barH = maxH * ratio
                val left = idx * barSlot + (barSlot - barWidth) / 2f
                val color = when {
                    calc.attendancePercent >= 75.0 -> PresentGreen
                    calc.attendancePercent >= 50.0 -> DeepBlue
                    else -> AbsentRed
                }
                drawRect(
                    color = color,
                    topLeft = Offset(left, maxH - barH),
                    size = Size(barWidth, barH.coerceAtLeast(4f))
                )
            }
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
            shown.forEach { (lec, calc) ->
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("م${lec.lectureNumber}", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                    Text("${calc.attendancePercent.toInt()}%", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

@Composable
private fun StatusDonutChart(present: Int, absent: Int, excused: Int) {
    val total = (present + absent + excused).coerceAtLeast(1)
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceEvenly
    ) {
        Canvas(modifier = Modifier.size(130.dp)) {
            val stroke = Stroke(width = 24.dp.toPx(), cap = StrokeCap.Butt)
            val pSweep = 360f * (present.toFloat() / total)
            val aSweep = 360f * (absent.toFloat() / total)
            val eSweep = (360f - pSweep - aSweep).coerceAtLeast(0f)

            var startAngle = -90f
            if (present + absent + excused == 0) {
                drawArc(Color.LightGray.copy(alpha = 0.4f), 0f, 360f, useCenter = false, style = stroke)
            } else {
                if (pSweep > 0f) {
                    drawArc(PresentGreen, startAngle, pSweep, useCenter = false, style = stroke)
                    startAngle += pSweep
                }
                if (aSweep > 0f) {
                    drawArc(AbsentRed, startAngle, aSweep, useCenter = false, style = stroke)
                    startAngle += aSweep
                }
                if (eSweep > 0f) {
                    drawArc(ExcusedYellow, startAngle, eSweep, useCenter = false, style = stroke)
                }
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            LegendItem("حاضر (P)", present, PresentGreen)
            LegendItem("غائب (A)", absent, AbsentRed)
            LegendItem("مجاز (E)", excused, ExcusedYellow)
        }
    }
}

@Composable
private fun LegendItem(label: String, count: Int, color: Color) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(modifier = Modifier.size(12.dp).clip(CircleShape).background(color))
        Spacer(Modifier.width(8.dp))
        Text("$label: $count", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
    }
}
