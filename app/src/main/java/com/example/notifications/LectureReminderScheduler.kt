package com.example.notifications

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat
import com.example.data.local.AppDatabase
import com.example.data.local.ClassGroupEntity
import com.example.data.local.ScheduleSlotEntity
import com.example.util.AcademicDayOfWeek
import com.example.util.ScheduleTimeFormatter
import java.util.Calendar

object LectureReminderScheduler {

    const val CHANNEL_ID = "lecture_reminders"
    const val CHANNEL_NAME = "تذكير المحاضرات"
    const val CHANNEL_DESC = "إشعارات التذكير قبل موعد المحاضرة الأسبوعية"

    const val EXTRA_SLOT_ID = "extra_slot_id"
    const val EXTRA_GROUP_ID = "extra_group_id"
    const val EXTRA_GROUP_NAME = "extra_group_name"
    const val EXTRA_SUBJECT_NAME = "extra_subject_name"
    const val EXTRA_ROOM = "extra_room"
    const val EXTRA_TIME_LABEL = "extra_time_label"
    const val EXTRA_LEAD_MIN = "extra_lead_min"
    const val EXTRA_OPEN_GROUP_ID = "extra_open_group_id"

    fun hasNotificationPermission(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
            val existing = nm.getNotificationChannel(CHANNEL_ID)
            if (existing == null) {
                val channel = NotificationChannel(
                    CHANNEL_ID,
                    CHANNEL_NAME,
                    NotificationManager.IMPORTANCE_HIGH
                ).apply {
                    description = CHANNEL_DESC
                    enableVibration(true)
                }
                nm.createNotificationChannel(channel)
            }
        }
    }

    fun computeNextTriggerMillis(
        slot: ScheduleSlotEntity,
        now: Calendar = Calendar.getInstance()
    ): Long {
        val targetCalDay = AcademicDayOfWeek.fromCode(slot.dayOfWeek).calendarConstant
        val diffDays = (targetCalDay - now.get(Calendar.DAY_OF_WEEK) + 7) % 7
        val cal = (now.clone() as Calendar).apply {
            add(Calendar.DAY_OF_YEAR, diffDays)
            set(Calendar.HOUR_OF_DAY, slot.startHour.coerceIn(0, 23))
            set(Calendar.MINUTE, slot.startMinute.coerceIn(0, 59))
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
            add(Calendar.MINUTE, -slot.reminderMinutesBefore.coerceAtLeast(0))
        }
        if (cal.timeInMillis <= now.timeInMillis + 5_000L) {
            cal.add(Calendar.DAY_OF_YEAR, 7)
        }
        return cal.timeInMillis
    }

    fun scheduleSlot(
        context: Context,
        slot: ScheduleSlotEntity,
        group: ClassGroupEntity?
    ) {
        if (!slot.reminderEnabled) {
            cancelSlot(context, slot.id)
            return
        }
        ensureChannel(context)
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val intent = Intent(context, LectureReminderReceiver::class.java).apply {
            putExtra(EXTRA_SLOT_ID, slot.id)
            putExtra(EXTRA_GROUP_ID, slot.classId)
            putExtra(EXTRA_GROUP_NAME, group?.groupName.orEmpty())
            putExtra(EXTRA_SUBJECT_NAME, group?.subjectName.orEmpty())
            putExtra(EXTRA_ROOM, slot.roomOrHall)
            putExtra(EXTRA_TIME_LABEL, ScheduleTimeFormatter.formatSlotRangeArabic(slot))
            putExtra(EXTRA_LEAD_MIN, slot.reminderMinutesBefore)
        }
        val pi = PendingIntent.getBroadcast(
            context,
            slot.id.hashCode(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val triggerAtMillis = computeNextTriggerMillis(slot)
        runCatching {
            alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, pi)
        }
    }

    fun cancelSlot(context: Context, slotId: String) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val intent = Intent(context, LectureReminderReceiver::class.java)
        val existing = PendingIntent.getBroadcast(
            context,
            slotId.hashCode(),
            intent,
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
        )
        if (existing != null) {
            alarmManager.cancel(existing)
            existing.cancel()
        }
    }

    suspend fun rescheduleAllEnabled(context: Context) {
        val appCtx = context.applicationContext
        val db = AppDatabase.getInstance(appCtx)
        val slots = db.scheduleSlotDao().getReminderEnabledSlots()
        for (slot in slots) {
            val group = db.classGroupDao().getGroupById(slot.classId)
            if (group != null && !group.isArchived) {
                scheduleSlot(appCtx, slot, group)
            } else {
                cancelSlot(appCtx, slot.id)
            }
        }
    }
}
