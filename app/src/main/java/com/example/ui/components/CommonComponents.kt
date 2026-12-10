package com.example.ui.components

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.example.data.importexport.BatchExportManager
import com.example.data.local.AppPreferences
import com.example.data.local.ClassGroupEntity
import com.example.ui.theme.AbsentRed
import com.example.ui.theme.BrandHeaderGradient
import com.example.ui.theme.CyanAccent
import com.example.ui.theme.DeepBlue
import com.example.ui.theme.ExcusedYellow
import com.example.ui.theme.LocalIsDarkTheme
import com.example.ui.theme.NavyBlue
import com.example.ui.theme.PresentGreen
import com.example.ui.theme.PureWhite
import com.example.ui.theme.TealAccent
import com.example.ui.theme.WarningOrange
import com.example.ui.viewmodel.ExportUiState
import com.example.util.ExcusedPolicy
import com.example.util.RoundingMode

fun stageArabicName(stage: Int): String = when (stage) {
    1 -> "الأولى"
    2 -> "الثانية"
    3 -> "الثالثة"
    4 -> "الرابعة"
    5 -> "الخامسة"
    6 -> "السادسة"
    else -> stage.toString()
}

@Composable
fun GlassCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    containerColor: Color = MaterialTheme.colorScheme.surface.copy(
        alpha = if (LocalIsDarkTheme.current) 0.92f else 0.96f
    ),
    borderColor: Color = MaterialTheme.colorScheme.outline.copy(alpha = 0.45f),
    contentPadding: PaddingValues = PaddingValues(16.dp),
    content: @Composable ColumnScope.() -> Unit
) {
    val shape = RoundedCornerShape(22.dp)
    val baseModifier = modifier
        .shadow(
            elevation = 4.dp,
            shape = shape,
            ambientColor = NavyBlue.copy(alpha = 0.08f),
            spotColor = DeepBlue.copy(alpha = 0.08f)
        )
        .clip(shape)
        .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)

    Surface(
        modifier = baseModifier,
        shape = shape,
        color = containerColor,
        border = BorderStroke(1.dp, borderColor)
    ) {
        Column(modifier = Modifier.padding(contentPadding), content = content)
    }
}

@Composable
fun BrandHeroHeader(
    title: String,
    subtitle: String,
    modifier: Modifier = Modifier,
    trailing: @Composable (() -> Unit)? = null,
    bottomContent: @Composable (ColumnScope.() -> Unit)? = null
) {
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .shadow(6.dp, RoundedCornerShape(24.dp), spotColor = NavyBlue.copy(alpha = 0.25f)),
        shape = RoundedCornerShape(24.dp),
        color = Color.Transparent
    ) {
        Box(
            modifier = Modifier
                .background(BrandHeaderGradient)
                .padding(horizontal = 18.dp, vertical = 16.dp)
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = title,
                            style = MaterialTheme.typography.titleLarge,
                            color = PureWhite,
                            fontWeight = FontWeight.Bold
                        )
                        if (subtitle.isNotBlank()) {
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = subtitle,
                                style = MaterialTheme.typography.bodySmall,
                                color = PureWhite.copy(alpha = 0.85f),
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    if (trailing != null) {
                        Spacer(modifier = Modifier.width(8.dp))
                        trailing()
                    }
                }
                if (bottomContent != null) {
                    Spacer(modifier = Modifier.height(12.dp))
                    bottomContent()
                }
            }
        }
    }
}

@Composable
fun LocalSavePill(modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier.testTag("local_save_pill"),
        color = PureWhite.copy(alpha = 0.16f),
        border = BorderStroke(1.dp, PureWhite.copy(alpha = 0.28f)),
        shape = RoundedCornerShape(50)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Icon(
                imageVector = Icons.Default.CheckCircle,
                contentDescription = "حفظ محلي",
                tint = Color(0xFF7CF5A4),
                modifier = Modifier.size(16.dp)
            )
            Text(text = "حفظ محلي", style = MaterialTheme.typography.labelSmall, color = PureWhite)
        }
    }
}

@Composable
fun MetricKpiCard(
    title: String,
    value: String,
    icon: ImageVector,
    accentColor: Color,
    modifier: Modifier = Modifier
) {
    GlassCard(
        modifier = modifier,
        contentPadding = PaddingValues(12.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.fillMaxWidth()
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(accentColor.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(icon, contentDescription = title, tint = accentColor, modifier = Modifier.size(20.dp))
            }
            Text(
                text = value,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GroupSwitcherBar(
    activeGroup: ClassGroupEntity?,
    allGroups: List<ClassGroupEntity>,
    onSelectGroup: (String) -> Unit,
    onTogglePin: (ClassGroupEntity) -> Unit,
    onCreateNewGroup: () -> Unit,
    modifier: Modifier = Modifier
) {
    var showSheet by remember { mutableStateOf(false) }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .shadow(3.dp, RoundedCornerShape(18.dp))
            .clip(RoundedCornerShape(18.dp))
            .clickable { showSheet = true }
            .testTag("group_switcher_button"),
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.25f))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(Brush.linearGradient(listOf(NavyBlue, TealAccent))),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = activeGroup?.let { "${it.stage}" } ?: "+",
                    color = PureWhite,
                    fontWeight = FontWeight.Bold,
                    style = MaterialTheme.typography.titleMedium
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = activeGroup?.let { "${it.groupName} — ${it.subjectName}" } ?: "لا يوجد كروب محدد — اضغط للإنشاء",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (activeGroup != null) {
                    Text(
                        text = buildString {
                            append("المرحلة ${stageArabicName(activeGroup.stage)}")
                            if (activeGroup.section.isNotBlank()) append(" • شعبة ${activeGroup.section}")
                            append(" • ${activeGroup.studyType}")
                            append(" • ${activeGroup.academicYear}")
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Icon(
                imageVector = Icons.Default.ArrowDropDown,
                contentDescription = "تبديل الكروب",
                tint = MaterialTheme.colorScheme.primary
            )
        }
    }

    if (showSheet) {
        var searchQuery by remember { mutableStateOf("") }
        var showArchived by remember { mutableStateOf(false) }
        val filtered = remember(allGroups, searchQuery, showArchived) {
            allGroups.filter { grp ->
                (showArchived || !grp.isArchived) && (
                    searchQuery.isBlank() ||
                        grp.groupName.contains(searchQuery, ignoreCase = true) ||
                        grp.subjectName.contains(searchQuery, ignoreCase = true) ||
                        grp.section.contains(searchQuery, ignoreCase = true) ||
                        stageArabicName(grp.stage).contains(searchQuery)
                    )
            }
        }
        ModalBottomSheet(
            onDismissRequest = { showSheet = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .padding(bottom = 24.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "التبديل السريع بين الكروبات",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    FilledAddChip(label = "كروب جديد") {
                        showSheet = false
                        onCreateNewGroup()
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text("بحث باسم الكروب، المادة، الشعبة...") },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = !showArchived,
                        onClick = { showArchived = false },
                        label = { Text("الفعالة فقط") }
                    )
                    FilterChip(
                        selected = showArchived,
                        onClick = { showArchived = true },
                        label = { Text("تضمين المؤرشفة") }
                    )
                }
                Spacer(modifier = Modifier.height(8.dp))
                LazyColumn(
                    modifier = Modifier.heightIn(max = 380.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(filtered, key = { it.id }) { group ->
                        val isSelected = group.id == activeGroup?.id
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(16.dp))
                                .clickable {
                                    onSelectGroup(group.id)
                                    showSheet = false
                                },
                            shape = RoundedCornerShape(16.dp),
                            color = if (isSelected) MaterialTheme.colorScheme.primaryContainer
                            else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                            border = if (isSelected) BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary) else null
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text(
                                            text = group.groupName,
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold
                                        )
                                        if (group.isArchived) {
                                            Spacer(Modifier.width(6.dp))
                                            Text("مؤرشف", style = MaterialTheme.typography.labelSmall, color = WarningOrange)
                                        }
                                    }
                                    Text(
                                        text = "${group.subjectName} • المرحلة ${stageArabicName(group.stage)}" +
                                            (if (group.section.isNotBlank()) " (${group.section})" else "") +
                                            " • ${group.studyType}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                IconButton(onClick = { onTogglePin(group) }) {
                                    Icon(
                                        imageVector = if (group.isPinned) Icons.Default.PushPin else Icons.Outlined.PushPin,
                                        contentDescription = "تثبيت الكروب",
                                        tint = if (group.isPinned) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                    if (filtered.isEmpty()) {
                        item {
                            Text(
                                text = "لا توجد كروبات مطابقة.",
                                modifier = Modifier.padding(16.dp),
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun FilledAddChip(label: String, onClick: () -> Unit) {
    Button(
        onClick = onClick,
        shape = RoundedCornerShape(50),
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)
    ) {
        Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(4.dp))
        Text(label, style = MaterialTheme.typography.labelMedium)
    }
}

@Composable
fun EmptyStateCard(
    icon: ImageVector,
    title: String,
    subtitle: String,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null
) {
    GlassCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center
            ) {
                Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(28.dp))
            }
            Spacer(Modifier.height(12.dp))
            Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(4.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (actionLabel != null && onAction != null) {
                Spacer(Modifier.height(14.dp))
                Button(onClick = onAction, shape = RoundedCornerShape(14.dp)) {
                    Text(actionLabel)
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun GroupFormDialog(
    editingGroup: ClassGroupEntity?,
    preferences: AppPreferences,
    onDismiss: () -> Unit,
    onSave: (
        universityName: String,
        collegeName: String,
        departmentName: String,
        groupName: String,
        studyType: String,
        stage: Int,
        section: String,
        subjectName: String,
        teacherName: String,
        academicYear: String,
        semester: String,
        maxGrade: Double,
        plannedLectures: Int,
        excusedPolicy: String,
        roundingMode: String,
        warningThreshold: Double,
        capBonusAtMaxGrade: Boolean
    ) -> Unit
) {
    var university by remember { mutableStateOf(editingGroup?.universityName ?: preferences.defaultUniversity.ifBlank { "جامعة بغداد" }) }
    var college by remember { mutableStateOf(editingGroup?.collegeName ?: preferences.defaultCollege.ifBlank { "كلية العلوم" }) }
    var department by remember { mutableStateOf(editingGroup?.departmentName ?: preferences.defaultDepartment.ifBlank { "قسم علوم الحاسوب" }) }
    var groupName by remember { mutableStateOf(editingGroup?.groupName ?: "") }
    var studyType by remember { mutableStateOf(editingGroup?.studyType ?: "صباحي") }
    var stage by remember { mutableIntStateOf(editingGroup?.stage ?: 1) }
    var section by remember { mutableStateOf(editingGroup?.section ?: "أ") }
    var subjectName by remember { mutableStateOf(editingGroup?.subjectName ?: "") }
    var teacherName by remember { mutableStateOf(editingGroup?.teacherName ?: preferences.teacherName) }
    var academicYear by remember { mutableStateOf(editingGroup?.academicYear ?: "2026-2027") }
    var semester by remember { mutableStateOf(editingGroup?.semester ?: "الأول") }
    var maxGradeStr by remember { mutableStateOf((editingGroup?.maxGrade ?: preferences.defaultMaxGrade).toString().removeSuffix(".0")) }
    var plannedStr by remember { mutableStateOf((editingGroup?.plannedLectures ?: 30).toString()) }
    var excusedPolicy by remember { mutableStateOf(editingGroup?.excusedPolicy ?: preferences.defaultExcusedPolicy) }
    var roundingMode by remember { mutableStateOf(editingGroup?.roundingMode ?: preferences.defaultRoundingMode) }
    var warningStr by remember { mutableStateOf((editingGroup?.warningThreshold ?: preferences.defaultWarningThreshold).toString().removeSuffix(".0")) }
    var capBonusAtMax by remember { mutableStateOf(editingGroup?.capBonusAtMaxGrade ?: true) }
    var errorText by remember { mutableStateOf<String?>(null) }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 640.dp),
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surface
        ) {
            Column(modifier = Modifier.padding(18.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (editingGroup == null) "إنشاء كروب دراسي جديد" else "تعديل بيانات الكروب",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Default.Close, contentDescription = "إغلاق")
                    }
                }
                HorizontalDivider()
                Column(
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .verticalScroll(rememberScrollState())
                        .padding(vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedTextField(
                        value = subjectName,
                        onValueChange = { subjectName = it },
                        label = { Text("اسم المادة *") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("group_subject_input")
                    )
                    OutlinedTextField(
                        value = groupName,
                        onValueChange = { groupName = it },
                        label = { Text("اسم الكروب (مثال: المرحلة الثانية - أ)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("group_name_input")
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = section,
                            onValueChange = { section = it },
                            label = { Text("الشعبة (اختياري)") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = academicYear,
                            onValueChange = { academicYear = it },
                            label = { Text("العام الدراسي *") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Text("نوع الدراسة:", style = MaterialTheme.typography.labelLarge)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("صباحي", "مسائي").forEach { type ->
                            FilterChip(
                                selected = studyType == type,
                                onClick = { studyType = type },
                                label = { Text(type) }
                            )
                        }
                    }
                    Text("المرحلة الدراسية:", style = MaterialTheme.typography.labelLarge)
                    Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        (1..6).forEach { st ->
                            FilterChip(
                                selected = stage == st,
                                onClick = { stage = st },
                                label = { Text(stageArabicName(st)) }
                            )
                        }
                    }
                    Text("الفصل الدراسي:", style = MaterialTheme.typography.labelLarge)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("الأول", "الثاني", "سنوي").forEach { sem ->
                            FilterChip(
                                selected = semester == sem,
                                onClick = { semester = sem },
                                label = { Text(sem) }
                            )
                        }
                    }
                    OutlinedTextField(
                        value = teacherName,
                        onValueChange = { teacherName = it },
                        label = { Text("اسم التدريسي *") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = university,
                        onValueChange = { university = it },
                        label = { Text("اسم الجامعة *") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = college,
                            onValueChange = { college = it },
                            label = { Text("الكلية *") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = department,
                            onValueChange = { department = it },
                            label = { Text("القسم *") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = maxGradeStr,
                            onValueChange = { maxGradeStr = it },
                            label = { Text("الدرجة الكلية") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = plannedStr,
                            onValueChange = { plannedStr = it },
                            label = { Text("المحاضرات المخططة") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = warningStr,
                            onValueChange = { warningStr = it },
                            label = { Text("حد الإنذار %") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Text("سياسة احتساب الإجازات:", style = MaterialTheme.typography.labelLarge)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        ExcusedPolicy.entries.forEach { policy ->
                            FilterChip(
                                selected = excusedPolicy == policy.key,
                                onClick = { excusedPolicy = policy.key },
                                label = { Text(policy.arabicLabel) }
                            )
                        }
                    }
                    Text("طريقة التقريب:", style = MaterialTheme.typography.labelLarge)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        RoundingMode.entries.forEach { r ->
                            FilterChip(
                                selected = roundingMode == r.key,
                                onClick = { roundingMode = r.key },
                                label = { Text(r.arabicLabel) }
                            )
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("تقييد الدرجة النهائية بالدرجة الكلية", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
                            Text("عند التفعيل لا تتجاوز درجة الحضور + البونص الدرجة الكلية للكروب", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Switch(checked = capBonusAtMax, onCheckedChange = { capBonusAtMax = it })
                    }
                    AnimatedVisibility(visible = errorText != null) {
                        Text(errorText.orEmpty(), color = AbsentRed, style = MaterialTheme.typography.bodySmall)
                    }
                }
                Spacer(Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(onClick = onDismiss, modifier = Modifier.weight(1f)) {
                        Text("إلغاء")
                    }
                    Button(
                        onClick = {
                            if (subjectName.isBlank()) {
                                errorText = "يرجى إدخال اسم المادة"
                                return@Button
                            }
                            val resolvedName = groupName.trim().ifBlank {
                                "المرحلة ${stageArabicName(stage)}" + (if (section.isNotBlank()) " - شعبة $section" else "")
                            }
                            onSave(
                                university,
                                college,
                                department,
                                resolvedName,
                                studyType,
                                stage,
                                section,
                                subjectName,
                                teacherName.ifBlank { "التدريسي" },
                                academicYear.ifBlank { "2026-2027" },
                                semester,
                                maxGradeStr.toDoubleOrNull() ?: 20.0,
                                plannedStr.toIntOrNull() ?: 30,
                                excusedPolicy,
                                roundingMode,
                                warningStr.toDoubleOrNull() ?: 10.0,
                                capBonusAtMax
                            )
                            onDismiss()
                        },
                        modifier = Modifier.weight(1f).testTag("save_group_button")
                    ) {
                        Text(if (editingGroup == null) "إنشاء الكروب" else "حفظ التعديلات")
                    }
                }
            }
        }
    }
}

@Composable
fun ExportHostHandler(
    exportState: ExportUiState,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val readyArtifact = (exportState as? ExportUiState.Ready)?.artifact

    val saveLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("*/*")
    ) { destUri ->
        val artifact = readyArtifact ?: return@rememberLauncherForActivityResult
        if (destUri != null) {
            val ok = BatchExportManager.copyFileToUri(context, artifact.file, destUri)
            Toast.makeText(
                context,
                if (ok) "تم حفظ الملف على الجهاز بنجاح" else "تعذر حفظ الملف",
                Toast.LENGTH_SHORT
            ).show()
        }
    }

    when (exportState) {
        is ExportUiState.Idle -> Unit
        is ExportUiState.Running -> {
            AlertDialog(
                onDismissRequest = {},
                title = { Text("تصدير الملفات") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(exportState.progress.label, style = MaterialTheme.typography.bodyMedium)
                        if (exportState.progress.total > 1) {
                            LinearProgressIndicator(
                                progress = { exportState.progress.current.toFloat() / exportState.progress.total.coerceAtLeast(1) },
                                modifier = Modifier.fillMaxWidth()
                            )
                            Text(
                                "${exportState.progress.current} / ${exportState.progress.total}",
                                style = MaterialTheme.typography.labelSmall
                            )
                        } else {
                            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                        }
                    }
                },
                confirmButton = {}
            )
        }
        is ExportUiState.Error -> {
            AlertDialog(
                onDismissRequest = onDismiss,
                icon = { Icon(Icons.Default.ErrorOutline, contentDescription = null, tint = AbsentRed) },
                title = { Text("تعذر التصدير") },
                text = { Text(exportState.message) },
                confirmButton = { Button(onClick = onDismiss) { Text("حسناً") } }
            )
        }
        is ExportUiState.Ready -> {
            val artifact = exportState.artifact
            AlertDialog(
                onDismissRequest = onDismiss,
                icon = { Icon(Icons.Default.CheckCircle, contentDescription = null, tint = PresentGreen) },
                title = { Text("الملف جاهز") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(artifact.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        if (exportState.unrecordedWarningCount > 0) {
                            Surface(
                                color = WarningOrange.copy(alpha = 0.14f),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Row(
                                    modifier = Modifier.padding(10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(Icons.Default.Warning, contentDescription = null, tint = WarningOrange, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                        text = "تنبيه: توجد ${exportState.unrecordedWarningCount} خانة غير مسجلة لم تدخل في الحساب.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = WarningOrange
                                    )
                                }
                            }
                        }
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            Button(
                                onClick = {
                                    BatchExportManager.shareFile(context, artifact.file, artifact.mimeType)
                                },
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(14.dp)
                            ) {
                                Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("مشاركة / فتح")
                            }
                            OutlinedButton(
                                onClick = { saveLauncher.launch(artifact.title) },
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(14.dp)
                            ) {
                                Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("حفظ في الجهاز")
                            }
                            if (artifact.isPdf) {
                                OutlinedButton(
                                    onClick = {
                                        BatchExportManager.printPdfFile(context, artifact.file, artifact.title)
                                    },
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(14.dp)
                                ) {
                                    Icon(Icons.Default.Print, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("طباعة مباشرة")
                                }
                            }
                        }
                    }
                },
                confirmButton = {
                    TextButton(onClick = onDismiss) { Text("إغلاق") }
                }
            )
        }
    }
}
