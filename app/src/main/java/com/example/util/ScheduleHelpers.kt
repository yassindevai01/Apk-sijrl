package com.example.util

import com.example.data.local.ScheduleSlotEntity
import java.util.Calendar
import java.util.Locale

enum class AcademicDayOfWeek(
    val code: Int,
    val calendarConstant: Int,
    val arabicName: String
) {
    SATURDAY(1, Calendar.SATURDAY, "السبت"),
    SUNDAY(2, Calendar.SUNDAY, "الأحد"),
    MONDAY(3, Calendar.MONDAY, "الإثنين"),
    TUESDAY(4, Calendar.TUESDAY, "الثلاثاء"),
    WEDNESDAY(5, Calendar.WEDNESDAY, "الأربعاء"),
    THURSDAY(6, Calendar.THURSDAY, "الخميس"),
    FRIDAY(7, Calendar.FRIDAY, "الجمعة");

    companion object {
        fun fromCode(code: Int): AcademicDayOfWeek =
            entries.firstOrNull { it.code == code } ?: SATURDAY

        fun fromCalendarDay(calendarDay: Int): AcademicDayOfWeek =
            entries.firstOrNull { it.calendarConstant == calendarDay } ?: SATURDAY

        fun today(): AcademicDayOfWeek =
            fromCalendarDay(Calendar.getInstance().get(Calendar.DAY_OF_WEEK))
    }
}

object ScheduleTimeFormatter {

    fun formatTimeArabic(hour24: Int, minute: Int): String {
        val period = if (hour24 < 12) "ص" else "م"
        val h12 = when {
            hour24 == 0 -> 12
            hour24 > 12 -> hour24 - 12
            else -> hour24
        }
        return String.format(Locale.US, "%02d:%02d %s", h12, minute, period)
    }

    fun formatSlotRangeArabic(slot: ScheduleSlotEntity): String {
        val start = formatTimeArabic(slot.startHour, slot.startMinute)
        val totalEndMins = (slot.startHour * 60 + slot.startMinute + slot.durationMinutes) % (24 * 60)
        val end = formatTimeArabic(totalEndMins / 60, totalEndMins % 60)
        return "$start - $end"
    }

    fun statusLabelForToday(slot: ScheduleSlotEntity, now: Calendar = Calendar.getInstance()): String {
        val currentMins = now.get(Calendar.HOUR_OF_DAY) * 60 + now.get(Calendar.MINUTE)
        val startMins = slot.startHour * 60 + slot.startMinute
        val endMins = startMins + slot.durationMinutes
        return when {
            currentMins in startMins..endMins -> "جارية الآن"
            currentMins < startMins -> {
                val diff = startMins - currentMins
                if (diff >= 60) {
                    val hrs = diff / 60
                    val rem = diff % 60
                    if (rem == 0) "بعد $hrs س" else "بعد $hrs س و$rem د"
                } else {
                    "بعد $diff دقيقة"
                }
            }
            else -> "انتهت اليوم"
        }
    }
}
