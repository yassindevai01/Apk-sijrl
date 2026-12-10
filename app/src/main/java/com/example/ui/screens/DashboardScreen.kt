package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddCircle
import androidx.compose.material.icons.filled.CalendarToday
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.EventBusy
import androidx.compose.material.icons.filled.FactCheck
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.MedicalServices
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.Percent
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.TableChart
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.local.AppPreferences
import com.example.data.local.ClassGroupEntity
import com.example.data.local.ScheduleSlotEntity
import com.example.ui.components.BrandHeroHeader
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.GlassCard
import com.example.ui.components.LocalSavePill
import com.example.ui.components.MetricKpiCard
import com.example.ui.components.stageArabicName
import com.example.ui.theme.AbsentRed
import com.example.ui.theme.DeepBlue
import com.example.ui.theme.ExcusedYellow
import com.example.ui.theme.NavyBlue
import com.example.ui.theme.PresentGreen
import com.example.ui.theme.PureWhite
import com.example.ui.theme.TealAccent
import com.example.ui.viewmodel.DashboardSummary
import com.example.util.AcademicDayOfWeek
import com.example.util.ScheduleTimeFormatter

@Composable
fun DashboardScreen(
    summary: DashboardSummary,
    activeGroup: ClassGroupEntity?,
    preferences: AppPreferences,
    todaySchedule: List<Pair<ScheduleSlotEntity, ClassGroupEntity>>,
    onSelectGroupAndOpenAttendance: (String) -> Unit,
    onStartScheduledLecture: (String) -> Unit,
    onOpenScheduleClick: () -> Unit,
    onCreateGroupClick: () -> Unit,
    onAddLectureClick: () -> Unit,
    onImportExcelClick: () -> Unit,
    onOpenAttendanceClick: () -> Unit,
    onOpenGroupsTab: () -> Unit,
    modifier: Modifier = Modifier
) {
    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .widthIn(max = 900.dp),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            BrandHeroHeader(
                title = "أهلاً ${preferences.teacherName.ifBlank { "أستاذنا الكريم" }}",
                subtitle = buildString {
                    append(preferences.defaultUniversity.ifBlank { "سجل حضور الجامعي" })
                    if (preferences.defaultDepartment.isNotBlank()) append(" • ${preferences.defaultDepartment}")
                },
                trailing = {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        LocalSavePill()
                        Surface(
                            modifier = Modifier.size(40.dp),
                            shape = RoundedCornerShape(12.dp),
                            color = PureWhite
                        ) {
                            Image(
                                painter = painterResource(R.drawable.app_logo),
                                contentDescription = "شعار سجل حضور",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                    }
                },
                bottomContent = {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = activeGroup?.let { "الكروب النشط: ${it.groupName} (${it.subjectName})" }
                                ?: "ابدأ بإنشاء كروب دراسي أو استيراد قائمة Excel",
                            style = MaterialTheme.typography.labelMedium,
                            color = PureWhite.copy(alpha = 0.92f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Spacer(Modifier.width(8.dp))
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = PureWhite.copy(alpha = 0.2f),
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .clickable(onClick = onOpenAttendanceClick)
                        ) {
                            Text(
                                text = "تسجيل الآن",
                                color = PureWhite,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                            )
                        }
                    }
                }
            )
        }

        // Quick Shortcuts (4 requested actions)
        item {
            Text(
                text = "اختصارات سريعة",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
            Spacer(Modifier.height(8.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                QuickShortcutCard(
                    title = "تسجيل حضور",
                    icon = Icons.Default.FactCheck,
                    color = PresentGreen,
                    testTag = "shortcut_attendance",
                    onClick = onOpenAttendanceClick,
                    modifier = Modifier.weight(1f)
                )
                QuickShortcutCard(
                    title = "إضافة محاضرة",
                    icon = Icons.Default.AddCircle,
                    color = DeepBlue,
                    testTag = "shortcut_add_lecture",
                    onClick = onAddLectureClick,
                    modifier = Modifier.weight(1f)
                )
            }
            Spacer(Modifier.height(10.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                QuickShortcutCard(
                    title = "استيراد Excel",
                    icon = Icons.Default.TableChart,
                    color = TealAccent,
                    testTag = "shortcut_import_excel",
                    onClick = onImportExcelClick,
                    modifier = Modifier.weight(1f)
                )
                QuickShortcutCard(
                    title = "إنشاء كروب",
                    icon = Icons.Default.Groups,
                    color = NavyBlue,
                    testTag = "shortcut_create_group",
                    onClick = onCreateGroupClick,
                    modifier = Modifier.weight(1f)
                )
            }
            Spacer(Modifier.height(10.dp))
            QuickShortcutCard(
                title = "الجدول الأسبوعي والتذكير بالمحاضرات",
                icon = Icons.Default.Schedule,
                color = DeepBlue,
                testTag = "shortcut_schedule",
                onClick = onOpenScheduleClick,
                modifier = Modifier.fillMaxWidth()
            )
        }

        // Today's Lectures Schedule Section
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "محاضرات اليوم (${AcademicDayOfWeek.today().arabicName})",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                TextButton(onClick = onOpenScheduleClick) { Text("عرض الجدول") }
            }
            if (todaySchedule.isEmpty()) {
                GlassCard(
                    onClick = onOpenScheduleClick,
                    contentPadding = PaddingValues(14.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(DeepBlue.copy(alpha = 0.12f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Default.Schedule, contentDescription = null, tint = DeepBlue, modifier = Modifier.size(20.dp))
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("لا توجد محاضرات مجدولة اليوم", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                            Text(
                                "أضف جدولك الأسبوعي لتفعيل التذكيرات وفتح التحضير بلمسة واحدة",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    todaySchedule.forEach { (slot, grp) ->
                        val statusText = ScheduleTimeFormatter.statusLabelForToday(slot)
                        val timeRange = ScheduleTimeFormatter.formatSlotRangeArabic(slot)
                        GlassCard(
                            onClick = { onStartScheduledLecture(grp.id) },
                            borderColor = DeepBlue.copy(alpha = 0.35f),
                            contentPadding = PaddingValues(14.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "${grp.subjectName} — ${grp.groupName}",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "$timeRange" + if (slot.roomOrHall.isNotBlank()) " • ${slot.roomOrHall}" else "",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Spacer(Modifier.height(4.dp))
                                    Text(
                                        text = statusText,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = PresentGreen,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                                Spacer(Modifier.width(8.dp))
                                Button(
                                    onClick = { onStartScheduledLecture(grp.id) },
                                    shape = RoundedCornerShape(12.dp),
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                                    modifier = Modifier.testTag("today_slot_rollcall_${slot.id}")
                                ) {
                                    Text("تحضير", style = MaterialTheme.typography.labelMedium)
                                }
                            }
                        }
                    }
                }
            }
        }

        // 7 Dashboard KPI Metrics
        item {
            Text(
                text = "مؤشرات الأداء اليومية والإجمالية",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
            Spacer(Modifier.height(8.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                MetricKpiCard("إجمالي الطلبة", summary.totalStudents.toString(), Icons.Default.Person, NavyBlue, Modifier.weight(1f))
                MetricKpiCard("الكروبات الدراسية", summary.totalGroups.toString(), Icons.Default.FolderOpen, DeepBlue, Modifier.weight(1f))
            }
            Spacer(Modifier.height(10.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                MetricKpiCard("المحاضرات المسجلة", summary.totalLectures.toString(), Icons.Default.MenuBook, TealAccent, Modifier.weight(1f))
                MetricKpiCard("نسبة الحضور العامة", "${summary.overallAttendancePercent}%", Icons.Default.Percent, PresentGreen, Modifier.weight(1f))
            }
            Spacer(Modifier.height(10.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                MetricKpiCard("حاضر اليوم", summary.todayPresent.toString(), Icons.Default.CheckCircle, PresentGreen, Modifier.weight(1f))
                MetricKpiCard("غائب اليوم", summary.todayAbsent.toString(), Icons.Default.EventBusy, AbsentRed, Modifier.weight(1f))
                MetricKpiCard("مجاز اليوم", summary.todayExcused.toString(), Icons.Default.MedicalServices, ExcusedYellow, Modifier.weight(1f))
            }
        }

        // Recent Groups
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("آخر الكروبات المستخدمة", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                TextButton(onClick = onOpenGroupsTab) { Text("كل الكروبات") }
            }
        }

        if (summary.recentGroups.isEmpty()) {
            item {
                EmptyStateCard(
                    icon = Icons.Default.Groups,
                    title = "لا توجد كروبات بعد",
                    subtitle = "أنشئ أول كروب دراسي أو استورد قوائم الطلبة من ملف Excel متعدد الأوراق.",
                    actionLabel = "إنشاء كروب جديد",
                    onAction = onCreateGroupClick
                )
            }
        } else {
            items(summary.recentGroups, key = { it.id }) { grp ->
                GlassCard(
                    onClick = { onSelectGroupAndOpenAttendance(grp.id) },
                    contentPadding = PaddingValues(14.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(42.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(MaterialTheme.colorScheme.primaryContainer),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "${grp.stage}",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(grp.groupName, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                if (grp.isPinned) {
                                    Spacer(Modifier.width(6.dp))
                                    Icon(Icons.Default.PushPin, contentDescription = "مثبت", tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(14.dp))
                                }
                            }
                            Text(
                                text = "${grp.subjectName} • المرحلة ${stageArabicName(grp.stage)} • ${grp.studyType}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Text(
                            text = "فتح",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }

        // Recent Lectures
        if (summary.recentLectures.isNotEmpty()) {
            item {
                Text("آخر المحاضرات المسجلة", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            }
            items(summary.recentLectures, key = { it.first.id }) { (lecture, grp) ->
                GlassCard(
                    onClick = {
                        if (grp != null) onSelectGroupAndOpenAttendance(grp.id) else onOpenAttendanceClick()
                    },
                    contentPadding = PaddingValues(12.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(TealAccent.copy(alpha = 0.15f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Default.CalendarToday, contentDescription = null, tint = TealAccent, modifier = Modifier.size(18.dp))
                        }
                        Spacer(Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "محاضرة ${lecture.lectureNumber}: ${lecture.lectureTitle}",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${grp?.subjectName ?: ""} • ${lecture.lectureDate}" + if (!lecture.isCounted) " (ملغاة من الحساب)" else "",
                                style = MaterialTheme.typography.bodySmall,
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
private fun QuickShortcutCard(
    title: String,
    icon: ImageVector,
    color: Color,
    testTag: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onClick)
            .testTag(testTag),
        shape = RoundedCornerShape(18.dp),
        color = color.copy(alpha = 0.11f),
        border = BorderStroke(1.dp, color.copy(alpha = 0.28f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Icon(icon, contentDescription = title, tint = color, modifier = Modifier.size(22.dp))
            Spacer(Modifier.width(8.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
