package com.example

import com.example.data.importexport.SpreadsheetImporter
import com.example.data.local.ScheduleSlotEntity
import com.example.notifications.LectureReminderScheduler
import com.example.util.AcademicDayOfWeek
import com.example.util.ArabicNormalizer
import com.example.util.AttendanceCalculator
import com.example.util.AttendanceStatus
import com.example.util.ExcusedPolicy
import com.example.util.RoundingMode
import com.example.util.ScheduleTimeFormatter
import com.example.util.WarningLevel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar

class AttendanceUnitTests {

    @Test
    fun pdfVerificationExamples_matchAllPoliciesExactly() {
        // 5 present, 5 absent, 0 excused out of 10 with G=20 -> 10.00, 50.0%, 50.0%
        val fiveOfTen = List(5) { AttendanceStatus.PRESENT } + List(5) { AttendanceStatus.ABSENT }
        val r1 = AttendanceCalculator.calculateStudent("s1", fiveOfTen, 20.0, ExcusedPolicy.EXCLUDE, RoundingMode.TWO_DECIMALS, 10.0)
        assertEquals(10.00, r1.roundedGrade, 0.001)
        assertEquals(50.0, r1.attendancePercent, 0.01)
        assertEquals(50.0, r1.absencePercent, 0.01)

        // 10 present out of 10 with G=20 -> 20.00, 100.0%, 0.0%
        val allPresent = List(10) { AttendanceStatus.PRESENT }
        val r2 = AttendanceCalculator.calculateStudent("s2", allPresent, 20.0, ExcusedPolicy.EXCLUDE, RoundingMode.TWO_DECIMALS, 10.0)
        assertEquals(20.00, r2.roundedGrade, 0.001)
        assertEquals(100.0, r2.attendancePercent, 0.01)
        assertEquals(0.0, r2.absencePercent, 0.01)

        // 8 P, 1 A, 1 E out of 10 with G=20 across all 3 policies:
        val mixed = List(8) { AttendanceStatus.PRESENT } + AttendanceStatus.ABSENT + AttendanceStatus.EXCUSED

        // EXCLUDE -> D=9 -> 8/9*20 = 17.78, 88.9% att, 11.1% abs
        val ex = AttendanceCalculator.calculateStudent("s3", mixed, 20.0, ExcusedPolicy.EXCLUDE, RoundingMode.TWO_DECIMALS, 10.0)
        assertEquals(9, ex.denominator)
        assertEquals(17.78, ex.roundedGrade, 0.001)
        assertEquals(88.9, ex.attendancePercent, 0.01)
        assertEquals(11.1, ex.absencePercent, 0.01)
        assertEquals(WarningLevel.EXCEEDED, ex.warningLevel) // 11.1 > 10.0

        // COUNT_AS_PRESENT -> D=10, P_eff=9 -> 18.00, 90.0%, 10.0%
        val pr = AttendanceCalculator.calculateStudent("s3", mixed, 20.0, ExcusedPolicy.COUNT_AS_PRESENT, RoundingMode.TWO_DECIMALS, 10.0)
        assertEquals(10, pr.denominator)
        assertEquals(18.00, pr.roundedGrade, 0.001)
        assertEquals(90.0, pr.attendancePercent, 0.01)
        assertEquals(10.0, pr.absencePercent, 0.01)

        // COUNT_AS_ABSENT -> D=10, A_eff=2 -> 16.00, 80.0%, 20.0%
        val ab = AttendanceCalculator.calculateStudent("s3", mixed, 20.0, ExcusedPolicy.COUNT_AS_ABSENT, RoundingMode.TWO_DECIMALS, 10.0)
        assertEquals(10, ab.denominator)
        assertEquals(16.00, ab.roundedGrade, 0.001)
        assertEquals(80.0, ab.attendancePercent, 0.01)
        assertEquals(20.0, ab.absencePercent, 0.01)
    }

    @Test
    fun allExcusedDenominatorZero_awardsFullGradeWithReviewAlert() {
        val allExcused = List(4) { AttendanceStatus.EXCUSED }
        val res = AttendanceCalculator.calculateStudent("s4", allExcused, 20.0, ExcusedPolicy.EXCLUDE, RoundingMode.TWO_DECIMALS, 10.0)
        assertEquals(0, res.denominator)
        assertEquals(20.0, res.roundedGrade, 0.001)
        assertTrue(res.needsReviewAllExcused)
    }

    @Test
    fun roundingModes_andGroupTotals_workCorrectly() {
        assertEquals(17.5, AttendanceCalculator.applyRounding(17.74, RoundingMode.HALF_POINT), 0.001)
        assertEquals(18.0, AttendanceCalculator.applyRounding(17.78, RoundingMode.HALF_POINT), 0.001)
        assertEquals(18.0, AttendanceCalculator.applyRounding(17.78, RoundingMode.INTEGER), 0.001)

        val s1 = AttendanceCalculator.calculateStudent(
            "1", List(8) { AttendanceStatus.PRESENT } + List(2) { AttendanceStatus.ABSENT },
            20.0, ExcusedPolicy.EXCLUDE, RoundingMode.TWO_DECIMALS, 15.0
        )
        val s2 = AttendanceCalculator.calculateStudent(
            "2", List(6) { AttendanceStatus.PRESENT } + List(4) { AttendanceStatus.ABSENT },
            20.0, ExcusedPolicy.EXCLUDE, RoundingMode.TWO_DECIMALS, 15.0
        )
        val group = AttendanceCalculator.calculateGroup(listOf(s1, s2), 10, ExcusedPolicy.EXCLUDE)
        // Total P=14, Total D=20 => 70.0% att, 30.0% abs, Avg grade (16+12)/2 = 14.0
        assertEquals(70.0, group.overallAttendancePercent, 0.01)
        assertEquals(30.0, group.overallAbsencePercent, 0.01)
        assertEquals(14.0, group.averageGrade, 0.01)
        assertEquals(2, group.warnedStudentsCount)
    }

    @Test
    fun arabicNormalizer_matchesVariantsAndSwappedTokens() {
        val students = listOf(
            "1" to "أحمد محمّد علي حسين",
            "2" to "فاطمة الزهراء كريم",
            "3" to "علي حسن عبد الله"
        )
        val m1 = ArabicNormalizer.findBestStudentMatch("احمد محمد علي حسين", students)
        assertEquals("1", m1.studentId)
        assertEquals(98, m1.confidence)
        assertTrue(m1.isExact)

        val m2 = ArabicNormalizer.findBestStudentMatch("فاطمه الزهرا كريم", students)
        assertEquals("2", m2.studentId)
        assertTrue(m2.confidence >= 80)
    }

    @Test
    fun spreadsheetImporter_parsesCsvDetectsDuplicatesAndStages() {
        val csv = """
            ت,الاسم الرباعي,الرقم الجامعي
            1,أحمد محمد علي,1001
            2,فاطمة كريم حسن,1002
            3,احمد محمد علي,1003
        """.trimIndent().toByteArray(Charsets.UTF_8)

        val parsed = SpreadsheetImporter.parseBytes("المرحلة الثانية.csv", csv).getOrThrow()
        assertEquals(1, parsed.sheets.size)
        val sheet = parsed.sheets.first()
        assertEquals(1, sheet.detectedNameColumnIndex)
        assertEquals(2, sheet.detectedNumberColumnIndex)
        assertEquals(2, sheet.suggestedStage)

        val candidates = SpreadsheetImporter.extractCandidatesFromSheet(
            sheet = sheet,
            nameColIndex = sheet.detectedNameColumnIndex,
            numberColIndex = sheet.detectedNumberColumnIndex,
            existingStudentNames = emptyList()
        )
        assertEquals(3, candidates.size)
        assertFalse(candidates[0].isDuplicateInFile)
        assertTrue(candidates[2].isDuplicateInFile)
        assertFalse(candidates[2].isSelected)
    }

    @Test
    fun bonusPoints_cappedUncappedAndGroupAverage_workCorrectly() {
        val nineOfTen = List(9) { AttendanceStatus.PRESENT } + AttendanceStatus.ABSENT // 18.0 base
        val capped = AttendanceCalculator.calculateStudent(
            studentId = "s_cap",
            statusesForCountedLectures = nineOfTen,
            maxGrade = 20.0,
            excusedPolicy = ExcusedPolicy.EXCLUDE,
            roundingMode = RoundingMode.TWO_DECIMALS,
            warningThresholdPercent = 10.0,
            bonusPoints = 3.5,
            capBonusAtMaxGrade = true
        )
        assertEquals(18.0, capped.roundedGrade, 0.001)
        assertEquals(3.5, capped.bonusPoints, 0.001)
        assertEquals(20.0, capped.finalGrade, 0.001)

        val uncapped = AttendanceCalculator.calculateStudent(
            studentId = "s_uncap",
            statusesForCountedLectures = nineOfTen,
            maxGrade = 20.0,
            excusedPolicy = ExcusedPolicy.EXCLUDE,
            roundingMode = RoundingMode.TWO_DECIMALS,
            warningThresholdPercent = 10.0,
            bonusPoints = 3.5,
            capBonusAtMaxGrade = false
        )
        assertEquals(21.5, uncapped.finalGrade, 0.001)

        val negativeFloor = AttendanceCalculator.calculateStudent(
            studentId = "s_neg",
            statusesForCountedLectures = List(10) { AttendanceStatus.ABSENT },
            maxGrade = 20.0,
            excusedPolicy = ExcusedPolicy.EXCLUDE,
            roundingMode = RoundingMode.TWO_DECIMALS,
            warningThresholdPercent = 10.0,
            bonusPoints = -2.0,
            capBonusAtMaxGrade = true
        )
        assertEquals(0.0, negativeFloor.finalGrade, 0.001)

        val zeroLecturesWithBonus = AttendanceCalculator.calculateStudent(
            studentId = "s_zero",
            statusesForCountedLectures = emptyList(),
            maxGrade = 20.0,
            excusedPolicy = ExcusedPolicy.EXCLUDE,
            roundingMode = RoundingMode.TWO_DECIMALS,
            warningThresholdPercent = 10.0,
            bonusPoints = 2.0,
            capBonusAtMaxGrade = true
        )
        assertEquals(2.0, zeroLecturesWithBonus.finalGrade, 0.001)

        val group = AttendanceCalculator.calculateGroup(listOf(capped, uncapped), 10, ExcusedPolicy.EXCLUDE)
        assertEquals(20.75, group.averageGrade, 0.001)
        assertEquals(21.5, group.highestGrade, 0.001)
    }

    @Test
    fun scheduleHelpers_andReminderTriggerComputation_workCorrectly() {
        val slot = ScheduleSlotEntity(
            id = "sch_1",
            teacherId = "local_teacher",
            classId = "grp_1",
            dayOfWeek = AcademicDayOfWeek.MONDAY.code,
            startHour = 10,
            startMinute = 30,
            durationMinutes = 90,
            roomOrHall = "قاعة 102",
            reminderEnabled = true,
            reminderMinutesBefore = 15
        )
        assertEquals("10:30 ص - 12:00 م", ScheduleTimeFormatter.formatSlotRangeArabic(slot))

        val beforeStart = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 10)
            set(Calendar.MINUTE, 0)
        }
        assertEquals("بعد 30 دقيقة", ScheduleTimeFormatter.statusLabelForToday(slot, beforeStart))

        val duringClass = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 11)
            set(Calendar.MINUTE, 0)
        }
        assertEquals("جارية الآن", ScheduleTimeFormatter.statusLabelForToday(slot, duringClass))

        val mondayMorning = Calendar.getInstance().apply {
            set(Calendar.YEAR, 2026)
            set(Calendar.MONTH, Calendar.DECEMBER)
            set(Calendar.DAY_OF_MONTH, 7) // Monday
            set(Calendar.HOUR_OF_DAY, 9)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val triggerMs = LectureReminderScheduler.computeNextTriggerMillis(slot, mondayMorning)
        val expectedCal = (mondayMorning.clone() as Calendar).apply {
            set(Calendar.HOUR_OF_DAY, 10)
            set(Calendar.MINUTE, 15)
        }
        assertEquals(expectedCal.timeInMillis, triggerMs)
    }
}
