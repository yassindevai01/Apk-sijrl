package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.GroupAdd
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SortByAlpha
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.TableChart
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.local.AttendanceEntity
import com.example.data.local.ClassGroupEntity
import com.example.data.local.LectureEntity
import com.example.data.local.StudentBonusEventEntity
import com.example.data.local.StudentEntity
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.GlassCard
import com.example.ui.components.GroupSwitcherBar
import com.example.ui.theme.AbsentRed
import com.example.ui.theme.DeepBlue
import com.example.ui.theme.ExcusedYellow
import com.example.ui.theme.PresentGreen
import com.example.ui.theme.TealAccent
import com.example.ui.theme.WarningOrange
import com.example.util.AttendanceStatus
import com.example.util.StudentCalculationResult
import com.example.util.WarningLevel
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun StudentsScreen(
    activeGroup: ClassGroupEntity?,
    allGroups: List<ClassGroupEntity>,
    students: List<StudentEntity>,
    lectures: List<LectureEntity>,
    attendance: List<AttendanceEntity>,
    bonusEvents: List<StudentBonusEventEntity>,
    studentResults: Map<String, StudentCalculationResult>,
    onSelectGroup: (String) -> Unit,
    onTogglePinGroup: (ClassGroupEntity) -> Unit,
    onCreateNewGroup: () -> Unit,
    onAddStudent: (String, String, String?) -> Unit,
    onAddStudentsBatch: (String, String) -> Unit,
    onUpdateStudent: (StudentEntity) -> Unit,
    onDeleteStudent: (StudentEntity) -> Unit,
    onAdjustBonus: (StudentEntity, Double, Boolean, String) -> Unit,
    onUpdateNote: (StudentEntity, String) -> Unit,
    onSortAlphabetically: (String) -> Unit,
    onMoveOrder: (String, String, Boolean) -> Unit,
    onOpenExcelImport: () -> Unit,
    onExportSingleStudentPdf: (StudentEntity, StudentCalculationResult) -> Unit,
    modifier: Modifier = Modifier
) {
    var searchQuery by remember { mutableStateOf("") }
    var includeWithdrawn by remember { mutableStateOf(false) }
    var bonusOrNoteOnly by remember { mutableStateOf(false) }
    var showAddSingle by remember { mutableStateOf(false) }
    var showBatchAdd by remember { mutableStateOf(false) }
    var editingStudent by remember { mutableStateOf<StudentEntity?>(null) }
    var deletingStudent by remember { mutableStateOf<StudentEntity?>(null) }
    var detailStudentId by remember { mutableStateOf<String?>(null) }

    val filtered = remember(students, searchQuery, includeWithdrawn, bonusOrNoteOnly) {
        students.filter { s ->
            val matchesActive = includeWithdrawn || s.isActive
            val matchesSearch = searchQuery.isBlank() ||
                s.fullName.contains(searchQuery, ignoreCase = true) ||
                (s.studentNumber?.contains(searchQuery, ignoreCase = true) == true)
            val matchesBonusOrNote = !bonusOrNoteOnly ||
                s.bonusPoints != 0.0 || s.participationCount > 0 || s.teacherNote.isNotBlank()
            matchesActive && matchesSearch && matchesBonusOrNote
        }
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .widthIn(max = 900.dp),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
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
                    icon = Icons.Default.People,
                    title = "أنشئ أو اختر كروباً أولاً",
                    subtitle = "لإضافة وإدارة الطلبة، يجب اختيار كروب دراسي أو استيراد ملف Excel.",
                    actionLabel = "إنشاء كروب",
                    onAction = onCreateNewGroup
                )
            }
            return@LazyColumn
        }

        item {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text("بحث بالاسم أو الرقم الجامعي...") },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth().testTag("search_students_input")
            )
            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = { showAddSingle = true },
                    modifier = Modifier.weight(1f).testTag("add_single_student_btn"),
                    shape = RoundedCornerShape(14.dp),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 10.dp)
                ) {
                    Icon(Icons.Default.PersonAdd, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("طالب", style = MaterialTheme.typography.labelMedium)
                }
                OutlinedButton(
                    onClick = { showBatchAdd = true },
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(14.dp),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 10.dp)
                ) {
                    Icon(Icons.Default.GroupAdd, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("لصق قائمة", style = MaterialTheme.typography.labelMedium)
                }
                OutlinedButton(
                    onClick = onOpenExcelImport,
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(14.dp),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 10.dp)
                ) {
                    Icon(Icons.Default.TableChart, contentDescription = null, tint = TealAccent, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Excel", style = MaterialTheme.typography.labelMedium)
                }
            }
            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilterChip(
                        selected = !includeWithdrawn,
                        onClick = { includeWithdrawn = false },
                        label = { Text("الفعالين (${students.count { it.isActive }})") }
                    )
                    FilterChip(
                        selected = includeWithdrawn,
                        onClick = { includeWithdrawn = true },
                        label = { Text("مع المنسحبين (${students.size})") }
                    )
                }
                TextButton(onClick = { onSortAlphabetically(activeGroup.id) }) {
                    Icon(Icons.Default.SortByAlpha, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("أبجدي")
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = bonusOrNoteOnly,
                    onClick = { bonusOrNoteOnly = !bonusOrNoteOnly },
                    leadingIcon = { Icon(Icons.Default.Star, contentDescription = null, modifier = Modifier.size(16.dp)) },
                    label = { Text("ذوو البونص والملاحظات") },
                    modifier = Modifier.testTag("filter_bonus_notes_chip")
                )
            }
        }

        if (filtered.isEmpty()) {
            item {
                EmptyStateCard(
                    icon = Icons.Default.People,
                    title = "قائمة الطلبة فارغة",
                    subtitle = "أضف طلبتك يدوياً أو بلصق قائمة أسماء أو عبر استيراد Excel.",
                    actionLabel = "استيراد من Excel",
                    onAction = onOpenExcelImport
                )
            }
        } else {
            items(filtered, key = { it.id }) { student ->
                val calc = studentResults[student.id]
                val nameColor = when {
                    !student.isActive -> MaterialTheme.colorScheme.onSurfaceVariant
                    calc?.warningLevel == WarningLevel.EXCEEDED -> AbsentRed
                    calc?.warningLevel == WarningLevel.NEAR_LIMIT -> WarningOrange
                    else -> MaterialTheme.colorScheme.onSurface
                }

                GlassCard(
                    onClick = { detailStudentId = student.id },
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.primaryContainer
                        ) {
                            Text(
                                text = student.sequenceNumber.toString(),
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        Spacer(Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = student.fullName,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = nameColor
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                if (!student.studentNumber.isNullOrBlank()) {
                                    Text(
                                        text = "#${student.studentNumber}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                if (calc != null && student.isActive) {
                                    val gradeLabel = if (calc.bonusPoints != 0.0) {
                                        "${calc.finalGrade}/${activeGroup.maxGrade.toInt()}"
                                    } else {
                                        "${calc.roundedGrade}/${activeGroup.maxGrade.toInt()}"
                                    }
                                    Text(
                                        text = "حضور: ${calc.attendancePercent}% • درجة: $gradeLabel",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = DeepBlue
                                    )
                                }
                                if (!student.isActive) {
                                    Text("منسحب", style = MaterialTheme.typography.labelSmall, color = AbsentRed)
                                }
                            }
                            if (student.bonusPoints != 0.0 || student.participationCount > 0 || student.teacherNote.isNotBlank()) {
                                Spacer(Modifier.height(4.dp))
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    if (student.bonusPoints != 0.0) {
                                        val sign = if (student.bonusPoints > 0) "+" else ""
                                        InfoBadge(
                                            text = "بونص $sign${student.bonusPoints}",
                                            accent = if (student.bonusPoints > 0) PresentGreen else AbsentRed
                                        )
                                    }
                                    if (student.participationCount > 0) {
                                        InfoBadge(text = "مشاركة: ${student.participationCount}", accent = TealAccent)
                                    }
                                    if (student.teacherNote.isNotBlank()) {
                                        InfoBadge(text = "ملاحظة", accent = DeepBlue)
                                    }
                                }
                            }
                        }
                        IconButton(onClick = { onMoveOrder(activeGroup.id, student.id, true) }) {
                            Icon(Icons.Default.ArrowUpward, contentDescription = "تحريك للأعلى", modifier = Modifier.size(18.dp))
                        }
                        IconButton(onClick = { onMoveOrder(activeGroup.id, student.id, false) }) {
                            Icon(Icons.Default.ArrowDownward, contentDescription = "تحريك للأسفل", modifier = Modifier.size(18.dp))
                        }
                        IconButton(onClick = { editingStudent = student }) {
                            Icon(Icons.Default.Edit, contentDescription = "تعديل", modifier = Modifier.size(18.dp))
                        }
                        IconButton(onClick = { deletingStudent = student }) {
                            Icon(Icons.Default.Delete, contentDescription = "حذف", tint = AbsentRed, modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }
        }
    }

    // Add single student
    if (showAddSingle && activeGroup != null) {
        var name by remember { mutableStateOf("") }
        var number by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showAddSingle = false },
            title = { Text("إضافة طالب جديد") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it },
                        label = { Text("الاسم الرباعي *") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("student_name_input")
                    )
                    OutlinedTextField(
                        value = number,
                        onValueChange = { number = it },
                        label = { Text("الرقم الجامعي (اختياري)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (name.isNotBlank()) {
                            onAddStudent(activeGroup.id, name, number)
                            showAddSingle = false
                        }
                    },
                    modifier = Modifier.testTag("confirm_add_student_btn")
                ) { Text("إضافة") }
            },
            dismissButton = { TextButton(onClick = { showAddSingle = false }) { Text("إلغاء") } }
        )
    }

    // Batch paste names
    if (showBatchAdd && activeGroup != null) {
        var text by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showBatchAdd = false },
            title = { Text("لصق قائمة أسماء الطلبة") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("ضع كل اسم في سطر مستقل. سيتم تجاهل الأسماء المكررة تلقائياً.", style = MaterialTheme.typography.bodySmall)
                    OutlinedTextField(
                        value = text,
                        onValueChange = { text = it },
                        label = { Text("الأسماء (سطر لكل طالب)") },
                        minLines = 5,
                        maxLines = 10,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(onClick = {
                    onAddStudentsBatch(activeGroup.id, text)
                    showBatchAdd = false
                }) { Text("إضافة الكل") }
            },
            dismissButton = { TextButton(onClick = { showBatchAdd = false }) { Text("إلغاء") } }
        )
    }

    // Edit student & Active/Withdrawn switch
    editingStudent?.let { stu ->
        var name by remember(stu) { mutableStateOf(stu.fullName) }
        var num by remember(stu) { mutableStateOf(stu.studentNumber.orEmpty()) }
        var isActive by remember(stu) { mutableStateOf(stu.isActive) }
        AlertDialog(
            onDismissRequest = { editingStudent = null },
            title = { Text("تعديل بيانات الطالب") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("الاسم الكامل") }, singleLine = true)
                    OutlinedTextField(value = num, onValueChange = { num = it }, label = { Text("الرقم الجامعي") }, singleLine = true)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("طالب مستمر بالدوام", fontWeight = FontWeight.SemiBold)
                            Text("عند الإطفاء يتحول لمنسحب مع بقاء سجله", style = MaterialTheme.typography.labelSmall)
                        }
                        Switch(checked = isActive, onCheckedChange = { isActive = it })
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    if (name.isNotBlank()) {
                        onUpdateStudent(stu.copy(fullName = name.trim(), studentNumber = num.trim().takeIf { it.isNotBlank() }, isActive = isActive))
                        editingStudent = null
                    }
                }) { Text("حفظ") }
            },
            dismissButton = { TextButton(onClick = { editingStudent = null }) { Text("إلغاء") } }
        )
    }

    // Delete confirmation
    deletingStudent?.let { stu ->
        AlertDialog(
            onDismissRequest = { deletingStudent = null },
            title = { Text("حذف الطالب") },
            text = { Text("هل تريد حذف الطالب «${stu.fullName}»؟ إذا كان منسدباً يمكنك تعديل حالته إلى منسحب لحفظ سجله التاريخي.") },
            confirmButton = {
                Button(
                    onClick = {
                        onDeleteStudent(stu)
                        deletingStudent = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = AbsentRed)
                ) { Text("حذف") }
            },
            dismissButton = { TextButton(onClick = { deletingStudent = null }) { Text("إلغاء") } }
        )
    }

    // Student Detailed Stats, Participation Bonus & Teacher Notes Modal
    val liveDetailStudent = detailStudentId?.let { id -> students.firstOrNull { it.id == id } }
    liveDetailStudent?.let { stu ->
        val calc = studentResults[stu.id]
        val dateFmt = remember { SimpleDateFormat("dd/MM HH:mm", Locale.US) }
        var bonusReason by remember(stu.id) { mutableStateOf("") }
        var noteInput by remember(stu.id, stu.teacherNote) { mutableStateOf(stu.teacherNote) }

        val stuRecords = remember(stu.id, attendance, lectures) {
            val lecMap = lectures.associateBy { it.id }
            attendance.filter { it.studentId == stu.id && (it.status == "A" || it.status == "E") }
                .mapNotNull { rec ->
                    val lec = lecMap[rec.lectureId] ?: return@mapNotNull null
                    Triple(lec, AttendanceStatus.fromCode(rec.status), rec.note)
                }
                .sortedBy { it.first.lectureNumber }
        }
        val stuBonusHistory = remember(stu.id, bonusEvents) {
            bonusEvents.filter { it.studentId == stu.id }.take(12)
        }

        AlertDialog(
            onDismissRequest = { detailStudentId = null },
            title = { Text(stu.fullName, fontWeight = FontWeight.Bold) },
            text = {
                Column(
                    modifier = Modifier
                        .heightIn(max = 460.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (calc != null) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("حاضر: ${calc.presentCount}", color = PresentGreen, fontWeight = FontWeight.Bold)
                            Text("غائب: ${calc.absentCount}", color = AbsentRed, fontWeight = FontWeight.Bold)
                            Text("مجاز: ${calc.excusedCount}", color = ExcusedYellow, fontWeight = FontWeight.Bold)
                        }
                        Text(
                            text = "نسبة الحضور: ${calc.attendancePercent}% • الغياب: ${calc.absencePercent}%",
                            style = MaterialTheme.typography.bodySmall
                        )
                        Text(
                            text = if (calc.bonusPoints != 0.0) {
                                "الحضور: ${calc.roundedGrade} • البونص: ${if (calc.bonusPoints > 0) "+" else ""}${calc.bonusPoints} ← النهائية: ${calc.finalGrade} / ${activeGroup?.maxGrade?.toInt() ?: 20}"
                            } else {
                                "الدرجة المستحقة: ${calc.finalGrade} / ${activeGroup?.maxGrade?.toInt() ?: 20}"
                            },
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = DeepBlue
                        )
                        val warnColor = when (calc.warningLevel) {
                            WarningLevel.EXCEEDED -> AbsentRed
                            WarningLevel.NEAR_LIMIT -> WarningOrange
                            WarningLevel.NORMAL -> PresentGreen
                        }
                        Surface(
                            color = warnColor.copy(alpha = 0.14f),
                            border = BorderStroke(1.dp, warnColor.copy(alpha = 0.4f)),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Text(
                                text = "حالة الإنذار: ${calc.warningLevel.arabicLabel}",
                                color = warnColor,
                                style = MaterialTheme.typography.labelMedium,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                        if (calc.needsReviewAllExcused) {
                            Text(
                                text = "تنبيه للمراجعة: جميع المحاضرات المحتسبة إجازات (M=0)، مُنحت الدرجة الكاملة.",
                                style = MaterialTheme.typography.labelSmall,
                                color = WarningOrange
                            )
                        }
                    }

                    HorizontalDivider()
                    Text("نقاط المشاركة والبونص (مشاركات: ${stu.participationCount})", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                    OutlinedTextField(
                        value = bonusReason,
                        onValueChange = { bonusReason = it },
                        label = { Text("سبب البونص أو المشاركة (اختياري)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("bonus_reason_input")
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        OutlinedButton(
                            onClick = {
                                onAdjustBonus(stu, -0.5, false, bonusReason.ifBlank { "خصم" })
                                bonusReason = ""
                            },
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                            modifier = Modifier.weight(1f).testTag("bonus_minus_half_btn")
                        ) { Text("-0.5", color = AbsentRed) }
                        OutlinedButton(
                            onClick = {
                                onAdjustBonus(stu, 0.5, true, bonusReason.ifBlank { "مشاركة" })
                                bonusReason = ""
                            },
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                            modifier = Modifier.weight(1f).testTag("bonus_plus_half_btn")
                        ) { Text("+0.5", color = PresentGreen) }
                        Button(
                            onClick = {
                                onAdjustBonus(stu, 1.0, true, bonusReason.ifBlank { "مشاركة فعالة" })
                                bonusReason = ""
                            },
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                            modifier = Modifier.weight(1f).testTag("bonus_plus_one_btn")
                        ) { Text("+1") }
                        Button(
                            onClick = {
                                onAdjustBonus(stu, 2.0, true, bonusReason.ifBlank { "تميز" })
                                bonusReason = ""
                            },
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                            modifier = Modifier.weight(1f).testTag("bonus_plus_two_btn")
                        ) { Text("+2") }
                    }

                    HorizontalDivider()
                    Text("ملاحظة التدريسي الدائمة:", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                    OutlinedTextField(
                        value = noteInput,
                        onValueChange = { noteInput = it },
                        placeholder = { Text("اكتب ملاحظة أكاديمية أو سلوكية للطالب...") },
                        minLines = 2,
                        maxLines = 4,
                        modifier = Modifier.fillMaxWidth().testTag("student_teacher_note_input")
                    )
                    OutlinedButton(
                        onClick = { onUpdateNote(stu, noteInput) },
                        modifier = Modifier.align(Alignment.End).testTag("save_student_note_btn")
                    ) {
                        Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("حفظ الملاحظة")
                    }

                    if (stuBonusHistory.isNotEmpty()) {
                        HorizontalDivider()
                        Text("سجل البونص والمشاركات:", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                        stuBonusHistory.forEach { ev ->
                            val sign = if (ev.pointsDelta >= 0) "+" else ""
                            Text(
                                text = "• $sign${ev.pointsDelta} (${ev.reason.ifBlank { if (ev.isParticipation) "مشاركة" else "تعديل" }}) — ${dateFmt.format(Date(ev.createdAtMillis))}",
                                style = MaterialTheme.typography.bodySmall,
                                color = if (ev.pointsDelta >= 0) PresentGreen else AbsentRed
                            )
                        }
                    }

                    HorizontalDivider()
                    Text("تواريخ الغياب والإجازات:", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                    if (stuRecords.isEmpty()) {
                        Text("لا توجد غيابات أو إجازات مسجلة.", style = MaterialTheme.typography.bodySmall)
                    } else {
                        stuRecords.forEach { (lec, status, note) ->
                            Text(
                                text = "• م${lec.lectureNumber} (${lec.lectureDate}): ${status?.arabicLabel.orEmpty()}" +
                                    if (!note.isNullOrBlank()) " — السبب: $note" else "",
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    }
                }
            },
            confirmButton = {
                if (calc != null) {
                    Button(onClick = {
                        onExportSingleStudentPdf(stu, calc)
                        detailStudentId = null
                    }) {
                        Icon(Icons.Default.PictureAsPdf, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("تصدير PDF للطالب")
                    }
                }
            },
            dismissButton = { TextButton(onClick = { detailStudentId = null }) { Text("إغلاق") } }
        )
    }
}
