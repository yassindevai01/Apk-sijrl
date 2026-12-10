package com.example.ui.screens

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FactCheck
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.NotificationsOff
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Room
import androidx.compose.material.icons.filled.Schedule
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
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.example.data.local.ClassGroupEntity
import com.example.data.local.ScheduleSlotEntity
import com.example.notifications.LectureReminderScheduler
import com.example.ui.components.BrandHeroHeader
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.FilledAddChip
import com.example.ui.components.GlassCard
import com.example.ui.components.stageArabicName
import com.example.ui.theme.AbsentRed
import com.example.ui.theme.DeepBlue
import com.example.ui.theme.PresentGreen
import com.example.ui.theme.PureWhite
import com.example.ui.theme.TealAccent
import com.example.util.AcademicDayOfWeek
import com.example.util.ScheduleTimeFormatter
import java.util.Locale

@Composable
fun ScheduleScreen(
    slots: List<ScheduleSlotEntity>,
    groups: List<ClassGroupEntity>,
    activeGroupId: String?,
    onSaveSlot: (
        editingSlot: ScheduleSlotEntity?,
        classId: String,
        dayOfWeek: Int,
        startHour: Int,
        startMinute: Int,
        durationMinutes: Int,
        roomOrHall: String,
        reminderEnabled: Boolean,
        reminderMinutesBefore: Int
    ) -> Unit,
    onToggleReminder: (ScheduleSlotEntity, Boolean) -> Unit,
    onDeleteSlot: (ScheduleSlotEntity) -> Unit,
    onStartRollCall: (String) -> Unit,
    onBack: () -> Unit,
    onNotifyPermissionDenied: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val activeGroups = remember(groups) { groups.filter { !it.isArchived } }
    val groupMap = remember(groups) { groups.associateBy { it.id } }
    val todayDay = remember { AcademicDayOfWeek.today() }

    var selectedDayCode by remember { mutableStateOf<Int?>(null) }
    var editingSlot by remember { mutableStateOf<ScheduleSlotEntity?>(null) }
    var showEditor by remember { mutableStateOf(false) }
    var deletingSlot by remember { mutableStateOf<ScheduleSlotEntity?>(null) }
    var pendingPermissionAction by remember { mutableStateOf<(() -> Unit)?>(null) }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            pendingPermissionAction?.invoke()
        } else {
            onNotifyPermissionDenied()
        }
        pendingPermissionAction = null
    }

    fun requestNotificationThen(action: () -> Unit) {
        if (LectureReminderScheduler.hasNotificationPermission(context)) {
            action()
        } else {
            pendingPermissionAction = action
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU) {
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            } else {
                action()
            }
        }
    }

    val filteredSlots = remember(slots, selectedDayCode, groupMap) {
        slots
            .filter { slot ->
                val g = groupMap[slot.classId]
                g != null && !g.isArchived && (selectedDayCode == null || slot.dayOfWeek == selectedDayCode)
            }
            .sortedWith(compareBy<ScheduleSlotEntity> { it.dayOfWeek }.thenBy { it.startHour * 60 + it.startMinute })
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
                title = "الجدول الأسبوعي للمحاضرات",
                subtitle = "اليوم: ${todayDay.arabicName} • ${slots.size} حصة مجدولة",
                trailing = {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        IconButton(onClick = onBack, modifier = Modifier.testTag("schedule_back_btn")) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "رجوع", tint = PureWhite)
                        }
                        if (activeGroups.isNotEmpty()) {
                            FilledAddChip(label = "إضافة حصة") {
                                editingSlot = null
                                showEditor = true
                            }
                        }
                    }
                }
            )
        }

        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                FilterChip(
                    selected = selectedDayCode == null,
                    onClick = { selectedDayCode = null },
                    label = { Text("كل الأسبوع (${slots.size})") },
                    modifier = Modifier.testTag("schedule_filter_all")
                )
                AcademicDayOfWeek.entries.forEach { day ->
                    val count = slots.count { it.dayOfWeek == day.code }
                    val label = if (day == todayDay) "${day.arabicName} (اليوم)" else day.arabicName
                    FilterChip(
                        selected = selectedDayCode == day.code,
                        onClick = { selectedDayCode = day.code },
                        label = { Text(if (count > 0) "$label ($count)" else label) },
                        modifier = Modifier.testTag("schedule_filter_day_${day.code}")
                    )
                }
            }
        }

        if (activeGroups.isEmpty()) {
            item {
                EmptyStateCard(
                    icon = Icons.Default.CalendarMonth,
                    title = "لا توجد كروبات فعالة",
                    subtitle = "أنشئ كروباً دراسياً أولاً لتتمكن من إضافته للجدول الأسبوعي وتفعيل التذكيرات."
                )
            }
        } else if (filteredSlots.isEmpty()) {
            item {
                EmptyStateCard(
                    icon = Icons.Default.Schedule,
                    title = "لا توجد محاضرات مجدولة",
                    subtitle = "أضف أوقات محاضراتك الأسبوعية ليظهر جدول اليوم في الرئيسية مع تنبيه قبل بدء المحاضرة.",
                    actionLabel = "إضافة موعد محاضرة",
                    onAction = {
                        editingSlot = null
                        showEditor = true
                    }
                )
            }
        } else {
            items(filteredSlots, key = { it.id }) { slot ->
                val group = groupMap[slot.classId] ?: return@items
                val day = AcademicDayOfWeek.fromCode(slot.dayOfWeek)
                val isToday = day == todayDay
                val timeRange = ScheduleTimeFormatter.formatSlotRangeArabic(slot)
                val statusLabel = if (isToday) ScheduleTimeFormatter.statusLabelForToday(slot) else null

                GlassCard(
                    borderColor = if (isToday) MaterialTheme.colorScheme.primary.copy(alpha = 0.65f)
                    else MaterialTheme.colorScheme.outline.copy(alpha = 0.4f),
                    contentPadding = PaddingValues(14.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = if (isToday) MaterialTheme.colorScheme.primary else TealAccent.copy(alpha = 0.16f)
                            ) {
                                Text(
                                    text = if (isToday) "${day.arabicName} • اليوم" else day.arabicName,
                                    color = if (isToday) PureWhite else TealAccent,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                )
                            }
                            if (statusLabel != null) {
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = PresentGreen.copy(alpha = 0.14f)
                                ) {
                                    Text(
                                        text = statusLabel,
                                        color = PresentGreen,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                    )
                                }
                            }
                        }

                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = if (slot.reminderEnabled) Icons.Default.NotificationsActive else Icons.Default.NotificationsOff,
                                contentDescription = "التذكير",
                                tint = if (slot.reminderEnabled) TealAccent else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(4.dp))
                            Switch(
                                checked = slot.reminderEnabled,
                                onCheckedChange = { enable ->
                                    if (enable) {
                                        requestNotificationThen { onToggleReminder(slot, true) }
                                    } else {
                                        onToggleReminder(slot, false)
                                    }
                                },
                                modifier = Modifier.testTag("schedule_reminder_switch_${slot.id}")
                            )
                        }
                    }

                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = "${group.subjectName} — ${group.groupName}",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "المرحلة ${stageArabicName(group.stage)} • ${group.studyType}" +
                            if (slot.reminderEnabled) " • تذكير قبل ${slot.reminderMinutesBefore} د" else "",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    Spacer(Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            Icon(Icons.Default.Schedule, contentDescription = null, tint = DeepBlue, modifier = Modifier.size(16.dp))
                            Text(timeRange, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold, color = DeepBlue)
                        }
                        if (slot.roomOrHall.isNotBlank()) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                Icon(Icons.Default.Room, contentDescription = null, tint = TealAccent, modifier = Modifier.size(16.dp))
                                Text(slot.roomOrHall, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurface)
                            }
                        }
                    }

                    Spacer(Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Button(
                            onClick = { onStartRollCall(group.id) },
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                            modifier = Modifier.testTag("schedule_start_rollcall_${slot.id}")
                        ) {
                            Icon(Icons.Default.FactCheck, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("بدء التحضير", style = MaterialTheme.typography.labelMedium)
                        }

                        Row {
                            IconButton(onClick = {
                                editingSlot = slot
                                showEditor = true
                            }) {
                                Icon(Icons.Default.Edit, contentDescription = "تعديل الموعد")
                            }
                            IconButton(onClick = { deletingSlot = slot }) {
                                Icon(Icons.Default.Delete, contentDescription = "حذف الموعد", tint = AbsentRed)
                            }
                        }
                    }
                }
            }
        }
    }

    if (showEditor && activeGroups.isNotEmpty()) {
        ScheduleSlotEditorDialog(
            editingSlot = editingSlot,
            groups = activeGroups,
            defaultGroupId = activeGroupId ?: activeGroups.first().id,
            onDismiss = { showEditor = false },
            onSave = { classId, dayCode, hour, minute, duration, room, reminderOn, leadMin ->
                val doSave = {
                    onSaveSlot(editingSlot, classId, dayCode, hour, minute, duration, room, reminderOn, leadMin)
                    showEditor = false
                }
                if (reminderOn) {
                    requestNotificationThen(doSave)
                } else {
                    doSave()
                }
            }
        )
    }

    deletingSlot?.let { target ->
        AlertDialog(
            onDismissRequest = { deletingSlot = null },
            title = { Text("حذف الموعد من الجدول") },
            text = { Text("هل تريد إزالة هذا الموعد الأسبوعي وإلغاء التذكير المرتبط به؟") },
            confirmButton = {
                Button(
                    onClick = {
                        onDeleteSlot(target)
                        deletingSlot = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = AbsentRed)
                ) { Text("حذف") }
            },
            dismissButton = { TextButton(onClick = { deletingSlot = null }) { Text("إلغاء") } }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ScheduleSlotEditorDialog(
    editingSlot: ScheduleSlotEntity?,
    groups: List<ClassGroupEntity>,
    defaultGroupId: String,
    onDismiss: () -> Unit,
    onSave: (
        classId: String,
        dayOfWeek: Int,
        startHour: Int,
        startMinute: Int,
        durationMinutes: Int,
        roomOrHall: String,
        reminderEnabled: Boolean,
        reminderMinutesBefore: Int
    ) -> Unit
) {
    var selectedClassId by remember(editingSlot) { mutableStateOf(editingSlot?.classId ?: defaultGroupId) }
    var dayCode by remember(editingSlot) { mutableIntStateOf(editingSlot?.dayOfWeek ?: AcademicDayOfWeek.today().code) }
    var startHour by remember(editingSlot) { mutableIntStateOf(editingSlot?.startHour ?: 8) }
    var startMinute by remember(editingSlot) { mutableIntStateOf(editingSlot?.startMinute ?: 30) }
    var durationMinutes by remember(editingSlot) { mutableIntStateOf(editingSlot?.durationMinutes ?: 60) }
    var roomOrHall by remember(editingSlot) { mutableStateOf(editingSlot?.roomOrHall ?: "") }
    var reminderEnabled by remember(editingSlot) { mutableStateOf(editingSlot?.reminderEnabled ?: true) }
    var reminderLeadMin by remember(editingSlot) { mutableIntStateOf(editingSlot?.reminderMinutesBefore ?: 15) }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 650.dp),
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
                        text = if (editingSlot == null) "إضافة حصة إلى الجدول" else "تعديل موعد الحصة",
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
                    Text("الكروب والمادة:", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        groups.forEach { grp ->
                            val selected = grp.id == selectedClassId
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                                border = if (selected) BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary) else null,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable { selectedClassId = grp.id }
                            ) {
                                Text(
                                    text = "${grp.subjectName} — ${grp.groupName} (${grp.studyType})",
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                                )
                            }
                        }
                    }

                    Text("اليوم:", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        AcademicDayOfWeek.entries.forEach { day ->
                            FilterChip(
                                selected = dayCode == day.code,
                                onClick = { dayCode = day.code },
                                label = { Text(day.arabicName) }
                            )
                        }
                    }

                    Text(
                        text = "وقت البدء: ${ScheduleTimeFormatter.formatTimeArabic(startHour, startMinute)}",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        TimeStepperBox(
                            label = "الساعة",
                            valueText = String.format(Locale.US, "%02d", startHour),
                            onMinus = { startHour = if (startHour <= 6) 22 else startHour - 1 },
                            onPlus = { startHour = if (startHour >= 22) 6 else startHour + 1 },
                            modifier = Modifier.weight(1f)
                        )
                        TimeStepperBox(
                            label = "الدقيقة",
                            valueText = String.format(Locale.US, "%02d", startMinute),
                            onMinus = { startMinute = (startMinute - 15 + 60) % 60 },
                            onPlus = { startMinute = (startMinute + 15) % 60 },
                            modifier = Modifier.weight(1f)
                        )
                    }

                    Text("مدة المحاضرة:", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(45 to "45 د", 60 to "ساعة", 90 to "ساعة ونصف", 120 to "ساعتان").forEach { (mins, label) ->
                            FilterChip(
                                selected = durationMinutes == mins,
                                onClick = { durationMinutes = mins },
                                label = { Text(label) }
                            )
                        }
                    }

                    OutlinedTextField(
                        value = roomOrHall,
                        onValueChange = { roomOrHall = it },
                        label = { Text("القاعة أو المختبر (اختياري)") },
                        placeholder = { Text("مثال: قاعة 204 / مختبر H1") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("schedule_room_input")
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("تفعيل التذكير الأسبوعي", fontWeight = FontWeight.SemiBold)
                            Text("إرسال إشعار قبل بدء المحاضرة", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Switch(checked = reminderEnabled, onCheckedChange = { reminderEnabled = it })
                    }

                    if (reminderEnabled) {
                        Text("التنبيه قبل البدء بـ:", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf(10, 15, 30, 60).forEach { mins ->
                                FilterChip(
                                    selected = reminderLeadMin == mins,
                                    onClick = { reminderLeadMin = mins },
                                    label = { Text("$mins دقيقة") }
                                )
                            }
                        }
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
                            onSave(
                                selectedClassId,
                                dayCode,
                                startHour,
                                startMinute,
                                durationMinutes,
                                roomOrHall,
                                reminderEnabled,
                                reminderLeadMin
                            )
                        },
                        modifier = Modifier.weight(1f).testTag("save_schedule_slot_btn")
                    ) {
                        Text("حفظ الموعد")
                    }
                }
            }
        }
    }
}

@Composable
private fun TimeStepperBox(
    label: String,
    valueText: String,
    onMinus: () -> Unit,
    onPlus: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
    ) {
        Column(
            modifier = Modifier.padding(8.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceEvenly,
                modifier = Modifier.fillMaxWidth()
            ) {
                IconButton(onClick = onMinus) {
                    Icon(Icons.Default.Remove, contentDescription = "إنقاص")
                }
                Text(valueText, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                IconButton(onClick = onPlus) {
                    Icon(Icons.Default.Add, contentDescription = "زيادة")
                }
            }
        }
    }
}
