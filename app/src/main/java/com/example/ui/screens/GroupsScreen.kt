package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FactCheck
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.TableChart
import androidx.compose.material.icons.filled.Unarchive
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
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
import com.example.data.local.AppPreferences
import com.example.data.local.ClassGroupEntity
import com.example.ui.components.BrandHeroHeader
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.FilledAddChip
import com.example.ui.components.GlassCard
import com.example.ui.components.GroupFormDialog
import com.example.ui.components.stageArabicName
import com.example.ui.theme.AbsentRed
import com.example.ui.theme.DeepBlue
import com.example.ui.theme.PresentGreen
import com.example.ui.theme.PureWhite
import com.example.ui.theme.TealAccent
import com.example.ui.theme.WarningOrange
import com.example.util.ExcusedPolicy

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun GroupsScreen(
    groups: List<ClassGroupEntity>,
    activeGroupId: String?,
    preferences: AppPreferences,
    onSelectGroup: (String) -> Unit,
    onSaveGroup: (
        editing: ClassGroupEntity?,
        university: String,
        college: String,
        department: String,
        groupName: String,
        studyType: String,
        stage: Int,
        section: String,
        subject: String,
        teacher: String,
        year: String,
        semester: String,
        maxGrade: Double,
        plannedLectures: Int,
        excusedPolicy: String,
        roundingMode: String,
        warningThreshold: Double,
        capBonusAtMaxGrade: Boolean
    ) -> Unit,
    onTogglePin: (ClassGroupEntity) -> Unit,
    onToggleArchive: (ClassGroupEntity) -> Unit,
    onDuplicateGroup: (ClassGroupEntity, String, String, String) -> Unit,
    onDeleteGroup: (ClassGroupEntity) -> Unit,
    onOpenStudents: (String) -> Unit,
    onOpenLectures: (String) -> Unit,
    onOpenAttendance: (String) -> Unit,
    onOpenExcelImport: () -> Unit,
    onOpenSchedule: () -> Unit,
    modifier: Modifier = Modifier
) {
    var searchQuery by remember { mutableStateOf("") }
    var showArchived by remember { mutableStateOf(false) }
    var showFormFor by remember { mutableStateOf<ClassGroupEntity?>(null) }
    var createMode by remember { mutableStateOf(false) }
    var duplicatingGroup by remember { mutableStateOf<ClassGroupEntity?>(null) }
    var deletingGroup by remember { mutableStateOf<ClassGroupEntity?>(null) }

    val filteredGroups = remember(groups, searchQuery, showArchived) {
        groups.filter { g ->
            (showArchived || !g.isArchived) && (
                searchQuery.isBlank() ||
                    g.groupName.contains(searchQuery, ignoreCase = true) ||
                    g.subjectName.contains(searchQuery, ignoreCase = true) ||
                    g.departmentName.contains(searchQuery, ignoreCase = true)
                )
        }
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .widthIn(max = 900.dp),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            BrandHeroHeader(
                title = "إدارة الكروبات والشُعب",
                subtitle = "أنشئ كروبات مستقلة لكل مادة ومرحلة مع سياسات الحضور والإجازات",
                trailing = {
                    FilledAddChip(label = "كروب جديد") {
                        showFormFor = null
                        createMode = true
                    }
                }
            )
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text("ابحث عن كروب أو مادة...") },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.weight(1f)
                )
                OutlinedButton(
                    onClick = onOpenExcelImport,
                    shape = RoundedCornerShape(14.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 12.dp)
                ) {
                    Icon(Icons.Default.TableChart, contentDescription = "استيراد Excel", tint = TealAccent)
                }
                OutlinedButton(
                    onClick = onOpenSchedule,
                    shape = RoundedCornerShape(14.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 12.dp),
                    modifier = Modifier.testTag("groups_open_schedule_btn")
                ) {
                    Icon(Icons.Default.Schedule, contentDescription = "الجدول الأسبوعي", tint = DeepBlue)
                }
            }
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = !showArchived,
                    onClick = { showArchived = false },
                    label = { Text("الكروبات الفعالة (${groups.count { !it.isArchived }})") }
                )
                FilterChip(
                    selected = showArchived,
                    onClick = { showArchived = true },
                    label = { Text("شاملة المؤرشفة (${groups.count { it.isArchived }})") }
                )
            }
        }

        if (filteredGroups.isEmpty()) {
            item {
                EmptyStateCard(
                    icon = Icons.Default.Groups,
                    title = "لا توجد كروبات في هذه القائمة",
                    subtitle = "يمكنك إنشاء كروب جديد يدوياً أو استيراد ملف Excel متعدد الأوراق لإنشاء كروبات تلقائياً.",
                    actionLabel = "إنشاء كروب جديد",
                    onAction = {
                        showFormFor = null
                        createMode = true
                    }
                )
            }
        } else {
            items(filteredGroups, key = { it.id }) { group ->
                val isActive = group.id == activeGroupId
                GlassCard(
                    onClick = { onSelectGroup(group.id) },
                    borderColor = if (isActive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = group.groupName,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold
                                )
                                if (isActive) {
                                    Spacer(Modifier.width(8.dp))
                                    Surface(
                                        color = MaterialTheme.colorScheme.primary,
                                        shape = RoundedCornerShape(50)
                                    ) {
                                        Text(
                                            text = "النشط",
                                            color = PureWhite,
                                            style = MaterialTheme.typography.labelSmall,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                        )
                                    }
                                }
                                if (group.isArchived) {
                                    Spacer(Modifier.width(6.dp))
                                    Text("مؤرشف", style = MaterialTheme.typography.labelSmall, color = WarningOrange)
                                }
                            }
                            Text(
                                text = "${group.subjectName} • ${group.teacherName}",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        IconButton(onClick = { onTogglePin(group) }) {
                            Icon(
                                imageVector = if (group.isPinned) Icons.Default.PushPin else Icons.Outlined.PushPin,
                                contentDescription = "تثبيت",
                                tint = if (group.isPinned) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = "${group.universityName} / ${group.collegeName} / ${group.departmentName}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(8.dp))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        InfoBadge("المرحلة ${stageArabicName(group.stage)}")
                        if (group.section.isNotBlank()) InfoBadge("شعبة ${group.section}")
                        InfoBadge(group.studyType)
                        InfoBadge("${group.academicYear} • ${group.semester}")
                        InfoBadge("الدرجة: ${group.maxGrade.toInt()}")
                        InfoBadge("الإجازة: ${ExcusedPolicy.fromKey(group.excusedPolicy).arabicLabel}")
                    }

                    Spacer(Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = { onOpenAttendance(group.id) },
                            modifier = Modifier.weight(1f),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(Icons.Default.FactCheck, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("الحضور", style = MaterialTheme.typography.labelMedium)
                        }
                        OutlinedButton(
                            onClick = { onOpenStudents(group.id) },
                            modifier = Modifier.weight(1f),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(Icons.Default.People, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("الطلبة", style = MaterialTheme.typography.labelMedium)
                        }
                        OutlinedButton(
                            onClick = { onOpenLectures(group.id) },
                            modifier = Modifier.weight(1f),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(Icons.Default.MenuBook, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("المحاضرات", style = MaterialTheme.typography.labelMedium)
                        }
                    }

                    Spacer(Modifier.height(6.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End
                    ) {
                        IconButton(onClick = { duplicatingGroup = group }) {
                            Icon(Icons.Default.ContentCopy, contentDescription = "نسخ الكروب للفصل الجديد", tint = DeepBlue)
                        }
                        IconButton(onClick = {
                            showFormFor = group
                            createMode = true
                        }) {
                            Icon(Icons.Default.Edit, contentDescription = "تعديل")
                        }
                        IconButton(onClick = { onToggleArchive(group) }) {
                            Icon(
                                imageVector = if (group.isArchived) Icons.Default.Unarchive else Icons.Default.Archive,
                                contentDescription = "أرشفة"
                            )
                        }
                        IconButton(onClick = { deletingGroup = group }) {
                            Icon(Icons.Default.Delete, contentDescription = "حذف", tint = AbsentRed)
                        }
                    }
                }
            }
        }
    }

    if (createMode) {
        GroupFormDialog(
            editingGroup = showFormFor,
            preferences = preferences,
            onDismiss = { createMode = false },
            onSave = { univ, col, dept, gName, sType, stg, sec, subj, teach, yr, sem, maxG, plan, pol, rnd, warn, capBonus ->
                onSaveGroup(showFormFor, univ, col, dept, gName, sType, stg, sec, subj, teach, yr, sem, maxG, plan, pol, rnd, warn, capBonus)
            }
        )
    }

    duplicatingGroup?.let { src ->
        var newName by remember(src) { mutableStateOf("${src.groupName} (نسخة)") }
        var newYear by remember(src) { mutableStateOf(src.academicYear) }
        var newSem by remember(src) { mutableStateOf(if (src.semester == "الأول") "الثاني" else src.semester) }
        AlertDialog(
            onDismissRequest = { duplicatingGroup = null },
            title = { Text("نسخ الكروب مع جميع طلبته") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "سيتم إنشاء كروب جديد بنفس الطلبة دون نقل سجلات الغياب السابقة (تبقى المؤرشفة للقراءة فقط).",
                        style = MaterialTheme.typography.bodySmall
                    )
                    OutlinedTextField(value = newName, onValueChange = { newName = it }, label = { Text("اسم الكروب الجديد") }, singleLine = true)
                    OutlinedTextField(value = newYear, onValueChange = { newYear = it }, label = { Text("العام الدراسي") }, singleLine = true)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("الأول", "الثاني", "سنوي").forEach { s ->
                            FilterChip(selected = newSem == s, onClick = { newSem = s }, label = { Text(s) })
                        }
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    onDuplicateGroup(src, newName.ifBlank { src.groupName }, newYear, newSem)
                    duplicatingGroup = null
                }) { Text("نسخ الآن") }
            },
            dismissButton = { TextButton(onClick = { duplicatingGroup = null }) { Text("إلغاء") } }
        )
    }

    deletingGroup?.let { target ->
        AlertDialog(
            onDismissRequest = { deletingGroup = null },
            title = { Text("تأكيد حذف الكروب") },
            text = { Text("هل أنت متأكد من حذف «${target.groupName}»؟ سيتم حذف جميع الطلبة والمحاضرات وسجلات الحضور التابعة له.") },
            confirmButton = {
                Button(
                    onClick = {
                        onDeleteGroup(target)
                        deletingGroup = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = AbsentRed)
                ) { Text("حذف نهائي") }
            },
            dismissButton = { TextButton(onClick = { deletingGroup = null }) { Text("إلغاء") } }
        )
    }
}

@Composable
fun InfoBadge(text: String, accent: androidx.compose.ui.graphics.Color? = null) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = accent?.copy(alpha = 0.13f) ?: MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
        border = accent?.let { BorderStroke(1.dp, it.copy(alpha = 0.35f)) }
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = accent ?: MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
        )
    }
}
