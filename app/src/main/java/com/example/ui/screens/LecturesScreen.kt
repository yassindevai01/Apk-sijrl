package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FactCheck
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.AttendanceRepository
import com.example.data.importexport.BatchFormat
import com.example.data.local.ClassGroupEntity
import com.example.data.local.LectureEntity
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.GlassCard
import com.example.ui.components.GroupSwitcherBar
import com.example.ui.theme.AbsentRed
import com.example.ui.theme.DeepBlue
import com.example.ui.theme.ExcusedYellow
import com.example.ui.theme.PresentGreen
import com.example.ui.theme.TealAccent
import com.example.ui.theme.WarningOrange
import com.example.util.LectureCalculationResult

@Composable
fun LecturesScreen(
    activeGroup: ClassGroupEntity?,
    allGroups: List<ClassGroupEntity>,
    lectures: List<LectureEntity>,
    lectureCalculations: Map<String, LectureCalculationResult>,
    onSelectGroup: (String) -> Unit,
    onTogglePinGroup: (ClassGroupEntity) -> Unit,
    onCreateNewGroup: () -> Unit,
    onCreateLecture: (classId: String, number: Int, title: String, date: String, notes: String, isCounted: Boolean) -> Unit,
    onUpdateLecture: (LectureEntity) -> Unit,
    onDeleteLecture: (LectureEntity) -> Unit,
    onDuplicateLecture: (LectureEntity) -> Unit,
    onOpenLectureAttendance: (String) -> Unit,
    onExportLecturePdf: (LectureEntity) -> Unit,
    onExportLectureDocx: (LectureEntity) -> Unit,
    onExportBatchLectures: (selected: List<LectureEntity>, format: BatchFormat, unifiedPdf: Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    var searchQuery by remember { mutableStateOf("") }
    var showAddDialog by remember { mutableStateOf(false) }
    var editingLecture by remember { mutableStateOf<LectureEntity?>(null) }
    var deletingLecture by remember { mutableStateOf<LectureEntity?>(null) }
    var showBatchExportDialog by remember { mutableStateOf(false) }

    val filteredLectures = remember(lectures, searchQuery) {
        lectures.filter { l ->
            searchQuery.isBlank() ||
                l.lectureTitle.contains(searchQuery, ignoreCase = true) ||
                l.lectureDate.contains(searchQuery, ignoreCase = true) ||
                l.lectureNumber.toString() == searchQuery.trim()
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
                    icon = Icons.Default.MenuBook,
                    title = "اختر كروباً لإدارة المحاضرات",
                    subtitle = "أنشئ كروباً أولاً لتتمكن من إضافة المحاضرات وتسجيل الحضور وتصديرها.",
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
                placeholder = { Text("ابحث برقم المحاضرة، العنوان، أو التاريخ...") },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = { showAddDialog = true },
                    modifier = Modifier.weight(1f).testTag("add_lecture_button"),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("محاضرة جديدة")
                }
                OutlinedButton(
                    onClick = { showBatchExportDialog = true },
                    enabled = lectures.isNotEmpty(),
                    modifier = Modifier.weight(1f).testTag("batch_export_lectures_btn"),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Icon(Icons.Default.Archive, contentDescription = null, tint = TealAccent, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("تحميل جميع المحاضرات")
                }
            }
        }

        if (filteredLectures.isEmpty()) {
            item {
                EmptyStateCard(
                    icon = Icons.Default.MenuBook,
                    title = "لا توجد محاضرات مسجلة",
                    subtitle = "أضف أول محاضرة لتبدأ تسجيل الحضور وحساب الدرجات.",
                    actionLabel = "إضافة محاضرة",
                    onAction = { showAddDialog = true }
                )
            }
        } else {
            items(filteredLectures, key = { it.id }) { lec ->
                val calc = lectureCalculations[lec.id]
                var exportMenuExpanded by remember { mutableStateOf(false) }

                GlassCard(
                    onClick = { onOpenLectureAttendance(lec.id) },
                    contentPadding = PaddingValues(14.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = if (lec.isCounted) MaterialTheme.colorScheme.primaryContainer else WarningOrange.copy(alpha = 0.2f)
                                ) {
                                    Text(
                                        text = "م${lec.lectureNumber}",
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.Bold,
                                        color = if (lec.isCounted) MaterialTheme.colorScheme.primary else WarningOrange,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                    )
                                }
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = lec.lectureTitle,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = "التاريخ: ${lec.lectureDate}" + if (!lec.isCounted) " • ملغاة (غير محتسبة)" else "",
                                style = MaterialTheme.typography.bodySmall,
                                color = if (lec.isCounted) MaterialTheme.colorScheme.onSurfaceVariant else WarningOrange
                            )
                        }

                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("محتسبة", style = MaterialTheme.typography.labelSmall)
                            Spacer(Modifier.width(4.dp))
                            Switch(
                                checked = lec.isCounted,
                                onCheckedChange = { checked -> onUpdateLecture(lec.copy(isCounted = checked)) }
                            )
                        }
                    }

                    if (calc != null) {
                        Spacer(Modifier.height(8.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            InfoBadge("✓ ${calc.presentCount}", PresentGreen)
                            InfoBadge("✗ ${calc.absentCount}", AbsentRed)
                            InfoBadge("مجاز ${calc.excusedCount}", ExcusedYellow)
                            InfoBadge("${calc.attendancePercent}%", DeepBlue)
                            if (calc.isLowAttendance) {
                                InfoBadge("حضور منخفض", WarningOrange)
                            }
                        }
                    }

                    Spacer(Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Button(
                            onClick = { onOpenLectureAttendance(lec.id) },
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                        ) {
                            Icon(Icons.Default.FactCheck, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("تسجيل الحضور", style = MaterialTheme.typography.labelMedium)
                        }

                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box {
                                IconButton(onClick = { exportMenuExpanded = true }) {
                                    Icon(Icons.Default.Download, contentDescription = "تنزيل أو مشاركة المحاضرة", tint = TealAccent)
                                }
                                DropdownMenu(expanded = exportMenuExpanded, onDismissRequest = { exportMenuExpanded = false }) {
                                    DropdownMenuItem(
                                        text = { Text("تصدير PDF") },
                                        leadingIcon = { Icon(Icons.Default.PictureAsPdf, contentDescription = null, tint = AbsentRed) },
                                        onClick = {
                                            exportMenuExpanded = false
                                            onExportLecturePdf(lec)
                                        }
                                    )
                                    DropdownMenuItem(
                                        text = { Text("تصدير Word (.docx)") },
                                        leadingIcon = { Icon(Icons.Default.Description, contentDescription = null, tint = DeepBlue) },
                                        onClick = {
                                            exportMenuExpanded = false
                                            onExportLectureDocx(lec)
                                        }
                                    )
                                }
                            }
                            IconButton(onClick = { onDuplicateLecture(lec) }) {
                                Icon(Icons.Default.ContentCopy, contentDescription = "نسخ المحاضرة")
                            }
                            IconButton(onClick = { editingLecture = lec }) {
                                Icon(Icons.Default.Edit, contentDescription = "تعديل")
                            }
                            IconButton(onClick = { deletingLecture = lec }) {
                                Icon(Icons.Default.Delete, contentDescription = "حذف", tint = AbsentRed)
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAddDialog && activeGroup != null) {
        LectureEditorDialog(
            initial = null,
            nextNumber = (lectures.maxOfOrNull { it.lectureNumber } ?: 0) + 1,
            onDismiss = { showAddDialog = false },
            onSave = { num, title, date, notes, isCounted ->
                onCreateLecture(activeGroup.id, num, title, date, notes, isCounted)
                showAddDialog = false
            }
        )
    }

    editingLecture?.let { lec ->
        LectureEditorDialog(
            initial = lec,
            nextNumber = lec.lectureNumber,
            onDismiss = { editingLecture = null },
            onSave = { num, title, date, notes, isCounted ->
                onUpdateLecture(
                    lec.copy(
                        lectureNumber = num,
                        lectureTitle = title,
                        lectureDate = date,
                        notes = notes,
                        isCounted = isCounted
                    )
                )
                editingLecture = null
            }
        )
    }

    deletingLecture?.let { target ->
        AlertDialog(
            onDismissRequest = { deletingLecture = null },
            title = { Text("تأكيد حذف المحاضرة") },
            text = { Text("سيتم حذف المحاضرة رقم ${target.lectureNumber} («${target.lectureTitle}») مع جميع سجلات الحضور والغياب الخاصة بها.") },
            confirmButton = {
                Button(
                    onClick = {
                        onDeleteLecture(target)
                        deletingLecture = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = AbsentRed)
                ) { Text("حذف المحاضرة") }
            },
            dismissButton = { TextButton(onClick = { deletingLecture = null }) { Text("إلغاء") } }
        )
    }

    if (showBatchExportDialog) {
        BatchLecturesExportDialog(
            lectures = lectures,
            onDismiss = { showBatchExportDialog = false },
            onConfirm = { selected, fmt, unified ->
                showBatchExportDialog = false
                onExportBatchLectures(selected, fmt, unified)
            }
        )
    }
}

@Composable
fun LectureEditorDialog(
    initial: LectureEntity?,
    nextNumber: Int,
    onDismiss: () -> Unit,
    onSave: (number: Int, title: String, date: String, notes: String, isCounted: Boolean) -> Unit
) {
    var numStr by remember { mutableStateOf(nextNumber.toString()) }
    var title by remember { mutableStateOf(initial?.lectureTitle ?: "محاضرة $nextNumber") }
    var date by remember { mutableStateOf(initial?.lectureDate ?: AttendanceRepository.todayFormatted()) }
    var notes by remember { mutableStateOf(initial?.notes.orEmpty()) }
    var isCounted by remember { mutableStateOf(initial?.isCounted ?: true) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial == null) "إضافة محاضرة جديدة" else "تعديل المحاضرة") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = numStr,
                        onValueChange = { numStr = it },
                        label = { Text("الرقم") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(0.35f)
                    )
                    OutlinedTextField(
                        value = date,
                        onValueChange = { date = it },
                        label = { Text("التاريخ (dd/MM/yyyy)") },
                        singleLine = true,
                        modifier = Modifier.weight(0.65f)
                    )
                }
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("عنوان أو موضوع المحاضرة") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("lecture_title_input")
                )
                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text("ملاحظات (اختياري)") },
                    maxLines = 2,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("محتسبة ضمن الدرجة والنسبة", style = MaterialTheme.typography.bodySmall)
                    Switch(checked = isCounted, onCheckedChange = { isCounted = it })
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val num = numStr.toIntOrNull()?.coerceAtLeast(1) ?: nextNumber
                    onSave(num, title.ifBlank { "محاضرة $num" }, date.ifBlank { AttendanceRepository.todayFormatted() }, notes, isCounted)
                },
                modifier = Modifier.testTag("confirm_save_lecture_btn")
            ) { Text("حفظ") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("إلغاء") } }
    )
}

@Composable
private fun BatchLecturesExportDialog(
    lectures: List<LectureEntity>,
    onDismiss: () -> Unit,
    onConfirm: (List<LectureEntity>, BatchFormat, Boolean) -> Unit
) {
    val sorted = remember(lectures) { lectures.sortedBy { it.lectureNumber } }
    var selectedIds by remember(sorted) { mutableStateOf(sorted.map { it.id }.toSet()) }
    var format by remember { mutableStateOf(BatchFormat.PDF) }
    var unifiedPdf by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("تحميل جميع المحاضرات", fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("اختر الصيغة:", style = MaterialTheme.typography.labelLarge)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilterChip(
                        selected = !unifiedPdf && format == BatchFormat.PDF,
                        onClick = { unifiedPdf = false; format = BatchFormat.PDF },
                        label = { Text("ZIP (PDF)") }
                    )
                    FilterChip(
                        selected = !unifiedPdf && format == BatchFormat.DOCX,
                        onClick = { unifiedPdf = false; format = BatchFormat.DOCX },
                        label = { Text("ZIP (Word)") }
                    )
                    FilterChip(
                        selected = !unifiedPdf && format == BatchFormat.BOTH,
                        onClick = { unifiedPdf = false; format = BatchFormat.BOTH },
                        label = { Text("كلاهما ZIP") }
                    )
                }
                FilterChip(
                    selected = unifiedPdf,
                    onClick = { unifiedPdf = true },
                    label = { Text("PDF موحد لكل المحاضرات بملف واحد") }
                )
                HorizontalDivider()
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("المحاضرات المحددة (${selectedIds.size}/${sorted.size})", style = MaterialTheme.typography.labelMedium)
                    TextButton(onClick = {
                        selectedIds = if (selectedIds.size == sorted.size) emptySet() else sorted.map { it.id }.toSet()
                    }) {
                        Text(if (selectedIds.size == sorted.size) "إلغاء الكل" else "تحديد الكل")
                    }
                }
                LazyColumn(modifier = Modifier.heightIn(max = 200.dp)) {
                    items(sorted, key = { it.id }) { lec ->
                        val checked = lec.id in selectedIds
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    selectedIds = if (checked) selectedIds - lec.id else selectedIds + lec.id
                                }
                                .padding(vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Checkbox(checked = checked, onCheckedChange = {
                                selectedIds = if (checked) selectedIds - lec.id else selectedIds + lec.id
                            })
                            Text("م${lec.lectureNumber}: ${lec.lectureTitle} (${lec.lectureDate})", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                enabled = selectedIds.isNotEmpty(),
                onClick = {
                    val chosen = sorted.filter { it.id in selectedIds }
                    onConfirm(chosen, format, unifiedPdf)
                }
            ) { Text("بدء التصدير") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("إلغاء") } }
    )
}
