package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Checklist
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.filled.FactCheck
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.TableRows
import androidx.compose.material.icons.filled.TextDecrease
import androidx.compose.material.icons.filled.TextIncrease
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.AttendanceEntity
import com.example.data.local.AuditLogEntity
import com.example.data.local.ClassGroupEntity
import com.example.data.local.LectureEntity
import com.example.data.local.StudentEntity
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.GlassCard
import com.example.ui.components.GroupSwitcherBar
import com.example.ui.theme.AbsentRed
import com.example.ui.theme.AbsentRedContainerDark
import com.example.ui.theme.AbsentRedContainerLight
import com.example.ui.theme.DeepBlue
import com.example.ui.theme.ExcusedYellow
import com.example.ui.theme.ExcusedYellowContainerDark
import com.example.ui.theme.ExcusedYellowContainerLight
import com.example.ui.theme.LocalIsDarkTheme
import com.example.ui.theme.NavyBlue
import com.example.ui.theme.PresentGreen
import com.example.ui.theme.PresentGreenContainerDark
import com.example.ui.theme.PresentGreenContainerLight
import com.example.ui.theme.TealAccent
import com.example.ui.theme.UnrecordedDark
import com.example.ui.theme.UnrecordedLight
import com.example.ui.theme.WarningOrange
import com.example.util.AttendanceStatus
import com.example.util.StudentCalculationResult
import com.example.util.WarningLevel
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

private enum class AttendanceViewMode { CARDS, MATRIX }

private data class CellMenuTarget(
    val lecture: LectureEntity,
    val student: StudentEntity,
    val currentStatus: AttendanceStatus?,
    val currentNote: String?
)

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun AttendanceScreen(
    activeGroup: ClassGroupEntity?,
    allGroups: List<ClassGroupEntity>,
    students: List<StudentEntity>,
    lectures: List<LectureEntity>,
    attendance: List<AttendanceEntity>,
    auditLogs: List<AuditLogEntity>,
    studentResults: Map<String, StudentCalculationResult>,
    selectedLectureId: String?,
    savedIndicatorVisible: Boolean,
    canUndo: Boolean,
    textScale: Float,
    onUpdateTextScale: (Float) -> Unit,
    onSelectGroup: (String) -> Unit,
    onTogglePinGroup: (ClassGroupEntity) -> Unit,
    onCreateNewGroup: () -> Unit,
    onSelectLecture: (String?) -> Unit,
    onCreateLecture: (classId: String, number: Int, title: String, date: String, notes: String, isCounted: Boolean) -> Unit,
    onCycleCell: (classId: String, lectureId: String, student: StudentEntity, current: AttendanceStatus?) -> Unit,
    onSetCellStatus: (classId: String, lectureId: String, student: StudentEntity, status: AttendanceStatus?, note: String?) -> Unit,
    onMarkBatch: (classId: String, lectureId: String, targetStudents: List<StudentEntity>, status: AttendanceStatus?, note: String?) -> Unit,
    onMarkRemainingPresent: (classId: String, lectureId: String, candidateStudents: List<StudentEntity>) -> Unit,
    onQuickParticipationBonus: (classId: String, lectureId: String, student: StudentEntity) -> Unit,
    onUndo: (classId: String) -> Unit,
    onOpenAiVision: (lectureId: String) -> Unit,
    modifier: Modifier = Modifier
) {
    val activeStudents = remember(students) { students.filter { it.isActive } }
    val sortedLectures = remember(lectures) { lectures.sortedBy { it.lectureNumber } }
    val currentLecture = remember(sortedLectures, selectedLectureId) {
        sortedLectures.firstOrNull { it.id == selectedLectureId } ?: sortedLectures.lastOrNull()
    }
    val recordMap = remember(attendance) {
        attendance.associateBy { "${it.lectureId}_${it.studentId}" }
    }

    var viewMode by remember { mutableStateOf(AttendanceViewMode.CARDS) }
    var searchQuery by remember { mutableStateOf("") }
    var unrecordedOnly by remember { mutableStateOf(false) }
    var multiSelectMode by remember { mutableStateOf(false) }
    var selectedStudentIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var showAddLectureDialog by remember { mutableStateOf(false) }
    var showAuditLogDialog by remember { mutableStateOf(false) }
    var menuTarget by remember { mutableStateOf<CellMenuTarget?>(null) }
    var lectureInfoTarget by remember { mutableStateOf<LectureEntity?>(null) }

    val filteredStudents = remember(activeStudents, searchQuery, unrecordedOnly, currentLecture, recordMap) {
        activeStudents.filter { stu ->
            val matchesSearch = searchQuery.isBlank() ||
                stu.fullName.contains(searchQuery, ignoreCase = true) ||
                (stu.studentNumber?.contains(searchQuery, ignoreCase = true) == true)
            val matchesUnrecorded = !unrecordedOnly || currentLecture == null ||
                recordMap["${currentLecture.id}_${stu.id}"] == null
            matchesSearch && matchesUnrecorded
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        GroupSwitcherBar(
            activeGroup = activeGroup,
            allGroups = allGroups,
            onSelectGroup = onSelectGroup,
            onTogglePin = onTogglePinGroup,
            onCreateNewGroup = onCreateNewGroup
        )

        if (activeGroup == null) {
            EmptyStateCard(
                icon = Icons.Default.FactCheck,
                title = "اختر أو أنشئ كروباً أولاً",
                subtitle = "ابدأ بإنشاء كروب دراسي وإضافة الطلبة والمحاضرات لتسجيل الحضور.",
                actionLabel = "إنشاء كروب",
                onAction = onCreateNewGroup
            )
            return
        }

        // Top toolbar: View Switcher + Saved Pill + Quick Text Zoom + Audit + Undo
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            FilterChip(
                selected = viewMode == AttendanceViewMode.CARDS,
                onClick = { viewMode = AttendanceViewMode.CARDS },
                leadingIcon = { Icon(Icons.Default.TableRows, contentDescription = null, modifier = Modifier.size(16.dp)) },
                label = { Text("بطاقات سريعة") }
            )
            FilterChip(
                selected = viewMode == AttendanceViewMode.MATRIX,
                onClick = { viewMode = AttendanceViewMode.MATRIX },
                leadingIcon = { Icon(Icons.Default.GridView, contentDescription = null, modifier = Modifier.size(16.dp)) },
                label = { Text("الجدول الكامل") },
                modifier = Modifier.testTag("matrix_mode_chip")
            )
            AnimatedVisibility(
                visible = savedIndicatorVisible,
                enter = fadeIn(),
                exit = fadeOut()
            ) {
                Surface(
                    color = PresentGreen.copy(alpha = 0.16f),
                    shape = RoundedCornerShape(50),
                    border = BorderStroke(1.dp, PresentGreen.copy(alpha = 0.4f))
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Default.CheckCircle, contentDescription = null, tint = PresentGreen, modifier = Modifier.size(14.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("تم الحفظ", style = MaterialTheme.typography.labelSmall, color = PresentGreen, fontWeight = FontWeight.Bold)
                    }
                }
            }
            OutlinedButton(
                onClick = { onUndo(activeGroup.id) },
                enabled = canUndo,
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                shape = RoundedCornerShape(12.dp)
            ) {
                Icon(Icons.AutoMirrored.Filled.Undo, contentDescription = "تراجع", modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("تراجع", style = MaterialTheme.typography.labelSmall)
            }
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = {
                            val next = ((textScale - 0.1f).coerceIn(0.85f, 1.45f) * 20).roundToInt() / 20f
                            onUpdateTextScale(next)
                        },
                        enabled = textScale > 0.85f,
                        modifier = Modifier.size(36.dp).testTag("attendance_zoom_out_btn")
                    ) {
                        Icon(Icons.Default.TextDecrease, contentDescription = "تصغير النص", modifier = Modifier.size(16.dp))
                    }
                    Text(
                        text = "${(textScale * 100).roundToInt()}%",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold
                    )
                    IconButton(
                        onClick = {
                            val next = ((textScale + 0.1f).coerceIn(0.85f, 1.45f) * 20).roundToInt() / 20f
                            onUpdateTextScale(next)
                        },
                        enabled = textScale < 1.45f,
                        modifier = Modifier.size(36.dp).testTag("attendance_zoom_in_btn")
                    ) {
                        Icon(Icons.Default.TextIncrease, contentDescription = "تكبير النص", modifier = Modifier.size(16.dp))
                    }
                }
            }
            OutlinedButton(
                onClick = { showAuditLogDialog = true },
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.testTag("audit_log_btn")
            ) {
                Icon(Icons.Default.History, contentDescription = "سجل التدقيق", modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("السجل", style = MaterialTheme.typography.labelSmall)
            }
        }

        if (activeStudents.isEmpty()) {
            EmptyStateCard(
                icon = Icons.Default.FactCheck,
                title = "لا يوجد طلبة في هذا الكروب",
                subtitle = "أضف الطلبة أو استورد ملف Excel من شاشة الطلبة أولاً."
            )
            return
        }

        if (sortedLectures.isEmpty()) {
            EmptyStateCard(
                icon = Icons.Default.Add,
                title = "لا توجد محاضرات مسجلة بعد",
                subtitle = "أضف أول محاضرة لتسجيل الحضور والغياب.",
                actionLabel = "إضافة محاضرة الآن",
                onAction = { showAddLectureDialog = true }
            )
        } else {
            // Lecture Selector + AI Vision trigger
            val lectureRowState = rememberLazyListState()
            LaunchedEffect(currentLecture?.id, sortedLectures.size) {
                val targetIdx = sortedLectures.indexOfFirst { it.id == currentLecture?.id }
                if (targetIdx >= 0) {
                    lectureRowState.animateScrollToItem(targetIdx)
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                LazyRow(
                    state = lectureRowState,
                    modifier = Modifier.weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    items(sortedLectures, key = { it.id }) { lec ->
                        val selected = currentLecture?.id == lec.id
                        FilterChip(
                            selected = selected,
                            onClick = { onSelectLecture(lec.id) },
                            label = {
                                Text(
                                    text = "م${lec.lectureNumber} (${lec.lectureDate.take(5)})" +
                                        if (!lec.isCounted) " ✕" else ""
                                )
                            }
                        )
                    }
                    item {
                        FilterChip(
                            selected = false,
                            onClick = { showAddLectureDialog = true },
                            leadingIcon = { Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp)) },
                            label = { Text("محاضرة") }
                        )
                    }
                }

                if (currentLecture != null) {
                    Button(
                        onClick = { onOpenAiVision(currentLecture.id) },
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = TealAccent),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                        modifier = Modifier.testTag("ai_vision_import_btn")
                    ) {
                        Icon(Icons.Default.CameraAlt, contentDescription = "استيراد من صورة", modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("من صورة", style = MaterialTheme.typography.labelMedium)
                    }
                }
            }

            // Search + Unrecorded Filter + Batch Actions
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text("ابحث عن طالب...") },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, modifier = Modifier.size(18.dp)) },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.weight(1f)
                )
                FilterChip(
                    selected = unrecordedOnly,
                    onClick = { unrecordedOnly = !unrecordedOnly },
                    label = { Text("غير مسجل") }
                )
            }

            if (currentLecture != null && viewMode == AttendanceViewMode.CARDS) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedButton(
                        onClick = {
                            onMarkRemainingPresent(activeGroup.id, currentLecture.id, filteredStudents)
                        },
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                        modifier = Modifier.testTag("mark_remaining_present_btn")
                    ) {
                        Icon(Icons.Default.CheckCircle, contentDescription = null, tint = TealAccent, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("إكمال البقية حاضراً", color = TealAccent, style = MaterialTheme.typography.labelMedium)
                    }
                    OutlinedButton(
                        onClick = {
                            onMarkBatch(activeGroup.id, currentLecture.id, filteredStudents, AttendanceStatus.PRESENT, null)
                        },
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                        modifier = Modifier.testTag("mark_all_present_btn")
                    ) {
                        Icon(Icons.Default.DoneAll, contentDescription = null, tint = PresentGreen, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("الكل حاضر", color = PresentGreen, style = MaterialTheme.typography.labelMedium)
                    }
                    OutlinedButton(
                        onClick = {
                            onMarkBatch(activeGroup.id, currentLecture.id, filteredStudents, AttendanceStatus.ABSENT, null)
                        },
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                    ) {
                        Icon(Icons.Default.Close, contentDescription = null, tint = AbsentRed, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("الكل غائب", color = AbsentRed, style = MaterialTheme.typography.labelMedium)
                    }
                    FilterChip(
                        selected = multiSelectMode,
                        onClick = {
                            multiSelectMode = !multiSelectMode
                            selectedStudentIds = emptySet()
                        },
                        leadingIcon = { Icon(Icons.Default.Checklist, contentDescription = null, modifier = Modifier.size(16.dp)) },
                        label = { Text(if (multiSelectMode) "إنهاء التحديد (${selectedStudentIds.size})" else "تحديد متعدد") }
                    )
                }

                if (multiSelectMode && selectedStudentIds.isNotEmpty()) {
                    val chosenStudents = activeStudents.filter { it.id in selectedStudentIds }
                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            horizontalArrangement = Arrangement.SpaceEvenly,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("${chosenStudents.size} محدد:", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                            TextButton(onClick = {
                                onMarkBatch(activeGroup.id, currentLecture.id, chosenStudents, AttendanceStatus.PRESENT, null)
                                selectedStudentIds = emptySet()
                            }) { Text("حاضر", color = PresentGreen) }
                            TextButton(onClick = {
                                onMarkBatch(activeGroup.id, currentLecture.id, chosenStudents, AttendanceStatus.ABSENT, null)
                                selectedStudentIds = emptySet()
                            }) { Text("غائب", color = AbsentRed) }
                            TextButton(onClick = {
                                onMarkBatch(activeGroup.id, currentLecture.id, chosenStudents, AttendanceStatus.EXCUSED, null)
                                selectedStudentIds = emptySet()
                            }) { Text("مجاز", color = ExcusedYellow) }
                        }
                    }
                }
            }

            // Content Area: Fast Cards OR Full Sticky Matrix
            if (viewMode == AttendanceViewMode.CARDS && currentLecture != null) {
                LazyColumn(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    contentPadding = PaddingValues(bottom = 16.dp)
                ) {
                    items(filteredStudents, key = { it.id }) { stu ->
                        val rec = recordMap["${currentLecture.id}_${stu.id}"]
                        val status = AttendanceStatus.fromCode(rec?.status)
                        val calc = studentResults[stu.id]
                        val nameColor = when (calc?.warningLevel) {
                            WarningLevel.EXCEEDED -> AbsentRed
                            WarningLevel.NEAR_LIMIT -> WarningOrange
                            else -> MaterialTheme.colorScheme.onSurface
                        }

                        GlassCard(contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                if (multiSelectMode) {
                                    Checkbox(
                                        checked = stu.id in selectedStudentIds,
                                        onCheckedChange = { checked ->
                                            selectedStudentIds = if (checked) selectedStudentIds + stu.id else selectedStudentIds - stu.id
                                        }
                                    )
                                } else {
                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = MaterialTheme.colorScheme.surfaceVariant
                                    ) {
                                        Text(
                                            text = stu.sequenceNumber.toString(),
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.Bold,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)
                                        )
                                    }
                                    Spacer(Modifier.width(8.dp))
                                }

                                Column(modifier = Modifier.weight(1f)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text(
                                            text = stu.fullName,
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = nameColor,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f, fill = false)
                                        )
                                        if (calc?.needsReviewAllExcused == true) {
                                            Spacer(Modifier.width(4.dp))
                                            Icon(Icons.Default.Warning, contentDescription = "كل المحاضرات إجازة", tint = WarningOrange, modifier = Modifier.size(15.dp))
                                        }
                                    }
                                    if (calc != null) {
                                        val bonusTxt = if (calc.bonusPoints != 0.0) {
                                            val sign = if (calc.bonusPoints > 0) "+" else ""
                                            " ($sign${calc.bonusPoints})"
                                        } else ""
                                        Text(
                                            text = "P:${calc.presentCount} A:${calc.absentCount} E:${calc.excusedCount} • ${calc.attendancePercent}% • درجة ${calc.finalGrade}$bonusTxt",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    if (!rec?.note.isNullOrBlank()) {
                                        Text(
                                            text = "سبب الإجازة: ${rec?.note}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = ExcusedYellow
                                        )
                                    }
                                }

                                Spacer(Modifier.width(6.dp))
                                OutlinedButton(
                                    onClick = {
                                        onQuickParticipationBonus(activeGroup.id, currentLecture.id, stu)
                                    },
                                    shape = RoundedCornerShape(10.dp),
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                                    modifier = Modifier
                                        .size(width = 48.dp, height = 44.dp)
                                        .testTag("quick_bonus_${stu.id}")
                                ) {
                                    Text("+1", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, color = TealAccent)
                                }
                                Spacer(Modifier.width(6.dp))
                                AttendanceStatusCell(
                                    status = status,
                                    modifier = Modifier
                                        .size(width = 74.dp, height = 48.dp)
                                        .testTag("cell_${currentLecture.id}_${stu.id}"),
                                    onTap = {
                                        onCycleCell(activeGroup.id, currentLecture.id, stu, status)
                                    },
                                    onLongPress = {
                                        menuTarget = CellMenuTarget(currentLecture, stu, status, rec?.note)
                                    }
                                )
                            }
                        }
                    }
                }
            } else {
                // Full Matrix Table Mode with sticky Seq + Name columns & sticky Lecture Header row
                FullAttendanceMatrix(
                    students = filteredStudents,
                    lectures = sortedLectures,
                    recordMap = recordMap,
                    studentResults = studentResults,
                    maxGrade = activeGroup.maxGrade,
                    onLectureHeaderTap = { lec -> lectureInfoTarget = lec },
                    onCellTap = { lec, stu, st -> onCycleCell(activeGroup.id, lec.id, stu, st) },
                    onCellLongPress = { lec, stu, st, note ->
                        menuTarget = CellMenuTarget(lec, stu, st, note)
                    },
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }

    if (showAddLectureDialog && activeGroup != null) {
        LectureEditorDialog(
            initial = null,
            nextNumber = (lectures.maxOfOrNull { it.lectureNumber } ?: 0) + 1,
            onDismiss = { showAddLectureDialog = false },
            onSave = { num, title, date, notes, isCounted ->
                onCreateLecture(activeGroup.id, num, title, date, notes, isCounted)
                showAddLectureDialog = false
            }
        )
    }

    // Long-press 4-option cell menu + excuse note
    menuTarget?.let { target ->
        val groupId = activeGroup?.id
        var noteText by remember(target) { mutableStateOf(target.currentNote.orEmpty()) }
        AlertDialog(
            onDismissRequest = { menuTarget = null },
            title = { Text("${target.student.fullName} — م${target.lecture.lectureNumber}", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = noteText,
                        onValueChange = { noteText = it },
                        label = { Text("سبب الإجازة أو ملاحظة (اختياري)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Button(
                        onClick = {
                            if (groupId != null) {
                                onSetCellStatus(groupId, target.lecture.id, target.student, AttendanceStatus.PRESENT, null)
                            }
                            menuTarget = null
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = PresentGreen),
                        modifier = Modifier.fillMaxWidth()
                    ) { Text("✓ حاضر") }
                    Button(
                        onClick = {
                            if (groupId != null) {
                                onSetCellStatus(groupId, target.lecture.id, target.student, AttendanceStatus.ABSENT, null)
                            }
                            menuTarget = null
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = AbsentRed),
                        modifier = Modifier.fillMaxWidth()
                    ) { Text("✗ غائب") }
                    Button(
                        onClick = {
                            if (groupId != null) {
                                onSetCellStatus(groupId, target.lecture.id, target.student, AttendanceStatus.EXCUSED, noteText)
                            }
                            menuTarget = null
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = ExcusedYellow, contentColor = NavyBlue),
                        modifier = Modifier.fillMaxWidth()
                    ) { Text("مجاز (مع السبب)") }
                    OutlinedButton(
                        onClick = {
                            if (groupId != null) {
                                onSetCellStatus(groupId, target.lecture.id, target.student, null, null)
                            }
                            menuTarget = null
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) { Text("مسح الخانة (غير مسجل)") }
                }
            },
            confirmButton = {},
            dismissButton = { TextButton(onClick = { menuTarget = null }) { Text("إغلاق") } }
        )
    }

    // Lecture Header Tap Info + Quick "الكل حاضر"
    lectureInfoTarget?.let { lec ->
        val groupId = activeGroup?.id
        AlertDialog(
            onDismissRequest = { lectureInfoTarget = null },
            title = { Text("محاضرة ${lec.lectureNumber}: ${lec.lectureTitle}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("التاريخ: ${lec.lectureDate}")
                    Text("الحالة: ${if (lec.isCounted) "محتسبة في الدرجة" else "ملغاة من الحساب"}")
                    if (lec.notes.isNotBlank()) Text("ملاحظات: ${lec.notes}")
                }
            },
            confirmButton = {
                Button(onClick = {
                    if (groupId != null) {
                        onMarkBatch(groupId, lec.id, activeStudents, AttendanceStatus.PRESENT, null)
                    }
                    lectureInfoTarget = null
                }) { Text("الكل حاضر لهذه المحاضرة") }
            },
            dismissButton = { TextButton(onClick = { lectureInfoTarget = null }) { Text("إغلاق") } }
        )
    }

    if (showAuditLogDialog) {
        val dateFormatter = remember { SimpleDateFormat("dd/MM HH:mm", Locale.US) }
        AlertDialog(
            onDismissRequest = { showAuditLogDialog = false },
            title = { Text("سجل التدقيق والتعديلات", fontWeight = FontWeight.Bold) },
            text = {
                if (auditLogs.isEmpty()) {
                    Text("لم تُسجل تعديلات حضور في هذا الكروب بعد.", style = MaterialTheme.typography.bodySmall)
                } else {
                    LazyColumn(
                        modifier = Modifier.heightIn(max = 340.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        items(auditLogs.take(60), key = { it.id }) { log ->
                            val prevLabel = AttendanceStatus.fromCode(log.previousStatus)?.arabicLabel ?: "غير مسجل"
                            val newLabel = AttendanceStatus.fromCode(log.newStatus)?.arabicLabel ?: "غير مسجل"
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(8.dp)) {
                                    Text(log.studentName, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                                    Text(
                                        text = "$prevLabel ← $newLabel • ${dateFormatter.format(Date(log.createdAtMillis))}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showAuditLogDialog = false }) { Text("إغلاق") } }
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun FullAttendanceMatrix(
    students: List<StudentEntity>,
    lectures: List<LectureEntity>,
    recordMap: Map<String, AttendanceEntity>,
    studentResults: Map<String, StudentCalculationResult>,
    maxGrade: Double,
    onLectureHeaderTap: (LectureEntity) -> Unit,
    onCellTap: (LectureEntity, StudentEntity, AttendanceStatus?) -> Unit,
    onCellLongPress: (LectureEntity, StudentEntity, AttendanceStatus?, String?) -> Unit,
    modifier: Modifier = Modifier
) {
    val horizScroll = rememberScrollState()
    val headerBg = MaterialTheme.colorScheme.primaryContainer
    val borderColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)
    val fontScaleFactor = LocalDensity.current.fontScale.coerceIn(0.9f, 1.45f)
    val headerHeight = (48f * fontScaleFactor).dp
    val rowHeight = (52f * fontScaleFactor).dp
    val seqWidth = (36f * fontScaleFactor.coerceAtMost(1.25f)).toInt()
    val nameWidth = (148f * fontScaleFactor.coerceAtMost(1.3f)).dp
    val lecColWidth = (66f * fontScaleFactor.coerceAtMost(1.25f)).dp

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, borderColor),
        color = MaterialTheme.colorScheme.surface
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Sticky Header Row (Seq + Student Name frozen, Lectures + Calculated Totals scrollable)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(headerBg)
            ) {
                MatrixHeaderCell("ت", widthDp = seqWidth, heightDp = headerHeight.value)
                MatrixHeaderCell("اسم الطالب", widthDp = nameWidth.value.toInt(), heightDp = headerHeight.value)
                Row(modifier = Modifier.horizontalScroll(horizScroll)) {
                    lectures.forEach { lec ->
                        Box(
                            modifier = Modifier
                                .width(lecColWidth)
                                .height(headerHeight)
                                .border(0.5.dp, borderColor)
                                .clickable { onLectureHeaderTap(lec) }
                                .padding(2.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(
                                    text = "م${lec.lectureNumber}",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = if (lec.isCounted) MaterialTheme.colorScheme.onPrimaryContainer else WarningOrange
                                )
                                Text(
                                    text = lec.lectureDate.take(5),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f)
                                )
                            }
                        }
                    }
                    MatrixHeaderCell("ح", 44, headerHeight.value)
                    MatrixHeaderCell("غ", 44, headerHeight.value)
                    MatrixHeaderCell("إ", 44, headerHeight.value)
                    MatrixHeaderCell("النسبة", 62, headerHeight.value)
                    MatrixHeaderCell("/${maxGrade.toInt()}", 62, headerHeight.value)
                }
            }
            HorizontalDivider(color = borderColor)

            // Scrollable Student Rows
            LazyColumn(modifier = Modifier.fillMaxSize()) {
                items(students, key = { it.id }) { stu ->
                    val calc = studentResults[stu.id]
                    val nameColor = when (calc?.warningLevel) {
                        WarningLevel.EXCEEDED -> AbsentRed
                        WarningLevel.NEAR_LIMIT -> WarningOrange
                        else -> MaterialTheme.colorScheme.onSurface
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(rowHeight),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .width(seqWidth.dp)
                                .height(rowHeight)
                                .border(0.5.dp, borderColor),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(stu.sequenceNumber.toString(), style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                        }
                        Box(
                            modifier = Modifier
                                .width(nameWidth)
                                .height(rowHeight)
                                .border(0.5.dp, borderColor)
                                .padding(horizontal = 6.dp),
                            contentAlignment = Alignment.CenterStart
                        ) {
                            Text(
                                text = stu.fullName,
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.SemiBold,
                                color = nameColor,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        Row(modifier = Modifier.horizontalScroll(horizScroll)) {
                            lectures.forEach { lec ->
                                val rec = recordMap["${lec.id}_${stu.id}"]
                                val st = AttendanceStatus.fromCode(rec?.status)
                                AttendanceStatusCell(
                                    status = st,
                                    modifier = Modifier
                                        .width(lecColWidth)
                                        .height(rowHeight),
                                    onTap = { onCellTap(lec, stu, st) },
                                    onLongPress = { onCellLongPress(lec, stu, st, rec?.note) }
                                )
                            }
                            MatrixStatCell(calc?.presentCount?.toString() ?: "0", 44, rowHeight.value, PresentGreen)
                            MatrixStatCell(calc?.absentCount?.toString() ?: "0", 44, rowHeight.value, AbsentRed)
                            MatrixStatCell(calc?.excusedCount?.toString() ?: "0", 44, rowHeight.value, ExcusedYellow)
                            MatrixStatCell("${calc?.attendancePercent ?: 0.0}%", 62, rowHeight.value, DeepBlue)
                            MatrixStatCell(
                                text = (calc?.finalGrade?.toString() ?: "0") + if (calc?.needsReviewAllExcused == true) "!" else "",
                                widthDp = 62,
                                heightDp = rowHeight.value,
                                color = if (calc?.needsReviewAllExcused == true) WarningOrange else MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MatrixHeaderCell(text: String, widthDp: Int, heightDp: Float = 48f) {
    Box(
        modifier = Modifier
            .width(widthDp.dp)
            .height(heightDp.dp)
            .border(0.5.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)),
        contentAlignment = Alignment.Center
    ) {
        Text(text, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
    }
}

@Composable
private fun MatrixStatCell(text: String, widthDp: Int, heightDp: Float, color: Color) {
    Box(
        modifier = Modifier
            .width(widthDp.dp)
            .height(heightDp.dp)
            .border(0.5.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.3f)),
        contentAlignment = Alignment.Center
    ) {
        Text(text, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = color)
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun AttendanceStatusCell(
    status: AttendanceStatus?,
    modifier: Modifier = Modifier,
    onTap: () -> Unit,
    onLongPress: () -> Unit
) {
    val isDark = LocalIsDarkTheme.current
    val (bg, fg, label) = when (status) {
        AttendanceStatus.PRESENT -> Triple(
            if (isDark) PresentGreenContainerDark else PresentGreenContainerLight,
            PresentGreen,
            "✓"
        )
        AttendanceStatus.ABSENT -> Triple(
            if (isDark) AbsentRedContainerDark else AbsentRedContainerLight,
            AbsentRed,
            "✗"
        )
        AttendanceStatus.EXCUSED -> Triple(
            if (isDark) ExcusedYellowContainerDark else ExcusedYellowContainerLight,
            if (isDark) ExcusedYellow else Color(0xFF9C7600),
            "مجاز"
        )
        null -> Triple(
            if (isDark) UnrecordedDark else UnrecordedLight,
            MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f),
            "—"
        )
    }

    Box(
        modifier = modifier
            .padding(2.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(bg)
            .border(1.dp, fg.copy(alpha = if (status == null) 0.2f else 0.55f), RoundedCornerShape(12.dp))
            .combinedClickable(
                onClick = onTap,
                onLongClick = onLongPress
            ),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = fg,
            fontWeight = FontWeight.Bold,
            style = MaterialTheme.typography.labelLarge
        )
    }
}
