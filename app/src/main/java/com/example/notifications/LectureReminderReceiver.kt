package com.example.notifications

import android.Manifest
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.data.local.AppDatabase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class LectureReminderReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == Intent.ACTION_BOOT_COMPLETED) {
            val pending = goAsync()
            CoroutineScope(Dispatchers.IO).launch {
                try {
                    LectureReminderScheduler.rescheduleAllEnabled(context)
                } finally {
                    pending.finish()
                }
            }
            return
        }

        val slotId = intent.getStringExtra(LectureReminderScheduler.EXTRA_SLOT_ID).orEmpty()
        val groupId = intent.getStringExtra(LectureReminderScheduler.EXTRA_GROUP_ID).orEmpty()
        val groupName = intent.getStringExtra(LectureReminderScheduler.EXTRA_GROUP_NAME).orEmpty()
        val subjectName = intent.getStringExtra(LectureReminderScheduler.EXTRA_SUBJECT_NAME).orEmpty()
        val room = intent.getStringExtra(LectureReminderScheduler.EXTRA_ROOM).orEmpty()
        val timeLabel = intent.getStringExtra(LectureReminderScheduler.EXTRA_TIME_LABEL).orEmpty()
        val leadMin = intent.getIntExtra(LectureReminderScheduler.EXTRA_LEAD_MIN, 15)

        LectureReminderScheduler.ensureChannel(context)

        val canNotify = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else true

        if (canNotify && subjectName.isNotBlank()) {
            val openIntent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                if (groupId.isNotBlank()) {
                    putExtra(LectureReminderScheduler.EXTRA_OPEN_GROUP_ID, groupId)
                }
            }
            val contentPi = PendingIntent.getActivity(
                context,
                (slotId.ifBlank { groupId }).hashCode(),
                openIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            val title = "تذكير محاضرة: $subjectName"
            val details = buildString {
                if (groupName.isNotBlank()) append(groupName)
                if (timeLabel.isNotBlank()) {
                    if (isNotEmpty()) append(" • ")
                    append(timeLabel)
                }
                if (room.isNotBlank()) {
                    if (isNotEmpty()) append(" • ")
                    append("قاعة $room")
                }
                if (leadMin > 0) {
                    if (isNotEmpty()) append(" • ")
                    append("تبدأ خلال $leadMin د")
                }
            }

            val notification = NotificationCompat.Builder(context, LectureReminderScheduler.CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_lecture_reminder)
                .setContentTitle(title)
                .setContentText(details)
                .setStyle(NotificationCompat.BigTextStyle().bigText(details))
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setAutoCancel(true)
                .setContentIntent(contentPi)
                .build()

            NotificationManagerCompat.from(context).notify(
                (slotId.ifBlank { subjectName }).hashCode(),
                notification
            )
        }

        if (slotId.isNotBlank()) {
            val pending = goAsync()
            CoroutineScope(Dispatchers.IO).launch {
                try {
                    val db = AppDatabase.getInstance(context.applicationContext)
                    val slot = db.scheduleSlotDao().getSlotById(slotId)
                    val group = slot?.let { db.classGroupDao().getGroupById(it.classId) }
                    if (slot != null && slot.reminderEnabled && group != null && !group.isArchived) {
                        LectureReminderScheduler.scheduleSlot(context.applicationContext, slot, group)
                    }
                } finally {
                    pending.finish()
                }
            }
        }
    }
}
