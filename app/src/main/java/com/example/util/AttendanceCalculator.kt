package com.example.util

import kotlin.math.round

enum class AttendanceStatus(val code: String, val arabicLabel: String, val symbol: String) {
    PRESENT("P", "حاضر", "✓"),
    ABSENT("A", "غائب", "✗"),
    EXCUSED("E", "مجاز", "مجاز");

    companion object {
        fun fromCode(code: String?): AttendanceStatus? =
            entries.firstOrNull { it.code.equals(code, ignoreCase = true) }

        fun nextInCycle(current: AttendanceStatus?): AttendanceStatus? = when (current) {
            null -> PRESENT
            PRESENT -> ABSENT
            ABSENT -> EXCUSED
            EXCUSED -> null
        }
    }
}

enum class ExcusedPolicy(val key: String, val arabicLabel: String, val description: String) {
    EXCLUDE("exclude", "لا تُحتسب (افتراضي)", "الإجازة لا تنفع الطالب ولا تضره (D = N - E)"),
    COUNT_AS_PRESENT("present", "تُحتسب حضوراً", "الإجازة تساوي الحضور (بسط الحضور P + E)"),
    COUNT_AS_ABSENT("absent", "تُحتسب غياباً", "الإجازة تساوي الغياب (بسط الغياب A + E)");

    companion object {
        fun fromKey(key: String?): ExcusedPolicy =
            entries.firstOrNull { it.key.equals(key, ignoreCase = true) } ?: EXCLUDE
    }
}

enum class RoundingMode(val key: String, val arabicLabel: String) {
    TWO_DECIMALS("two_decimals", "منزلتان عشريتان"),
    HALF_POINT("half_point", "أقرب نصف درجة"),
    INTEGER("integer", "أقرب عدد صحيح");

    companion object {
        fun fromKey(key: String?): RoundingMode =
            entries.firstOrNull { it.key.equals(key, ignoreCase = true) } ?: TWO_DECIMALS
    }
}

enum class WarningLevel(val arabicLabel: String) {
    NORMAL("طبيعي"),
    NEAR_LIMIT("قريب من الحد"),
    EXCEEDED("تجاوز الحد")
}

data class StudentCalculationResult(
    val studentId: String,
    val presentCount: Int,
    val absentCount: Int,
    val excusedCount: Int,
    val unrecordedCount: Int,
    val countedLectures: Int,
    val denominator: Int,
    val attendancePercent: Double,
    val absencePercent: Double,
    val rawGrade: Double,
    val roundedGrade: Double,
    val bonusPoints: Double = 0.0,
    val finalGrade: Double = roundedGrade,
    val warningLevel: WarningLevel,
    val needsReviewAllExcused: Boolean
)

data class LectureCalculationResult(
    val lectureId: String,
    val presentCount: Int,
    val absentCount: Int,
    val excusedCount: Int,
    val unrecordedCount: Int,
    val totalActiveStudents: Int,
    val attendancePercent: Double,
    val isLowAttendance: Boolean
)

data class GroupCalculationResult(
    val activeStudentsCount: Int,
    val countedLecturesCount: Int,
    val overallAttendancePercent: Double,
    val overallAbsencePercent: Double,
    val averageGrade: Double,
    val highestGrade: Double,
    val lowestGrade: Double,
    val warnedStudentsCount: Int,
    val nearLimitStudentsCount: Int,
    val totalPresentMarks: Int,
    val totalAbsentMarks: Int,
    val totalExcusedMarks: Int,
    val totalUnrecordedCells: Int
)

object AttendanceCalculator {

    fun calculateStudent(
        studentId: String,
        statusesForCountedLectures: List<AttendanceStatus?>,
        maxGrade: Double,
        excusedPolicy: ExcusedPolicy,
        roundingMode: RoundingMode,
        warningThresholdPercent: Double,
        bonusPoints: Double = 0.0,
        capBonusAtMaxGrade: Boolean = true
    ): StudentCalculationResult {
        val n = statusesForCountedLectures.size
        val p = statusesForCountedLectures.count { it == AttendanceStatus.PRESENT }
        val a = statusesForCountedLectures.count { it == AttendanceStatus.ABSENT }
        val e = statusesForCountedLectures.count { it == AttendanceStatus.EXCUSED }
        val unrecorded = statusesForCountedLectures.count { it == null }

        if (n == 0) {
            val cleanBonus = roundTwoDecimals(bonusPoints)
            val baseWithBonus = if (capBonusAtMaxGrade) {
                cleanBonus.coerceIn(0.0, maxGrade)
            } else {
                cleanBonus.coerceAtLeast(0.0)
            }
            return StudentCalculationResult(
                studentId = studentId,
                presentCount = 0,
                absentCount = 0,
                excusedCount = 0,
                unrecordedCount = 0,
                countedLectures = 0,
                denominator = 0,
                attendancePercent = 0.0,
                absencePercent = 0.0,
                rawGrade = 0.0,
                roundedGrade = 0.0,
                bonusPoints = cleanBonus,
                finalGrade = applyRounding(baseWithBonus, roundingMode),
                warningLevel = WarningLevel.NORMAL,
                needsReviewAllExcused = false
            )
        }

        val denominator: Int
        val effectivePresent: Int
        val effectiveAbsent: Int

        when (excusedPolicy) {
            ExcusedPolicy.EXCLUDE -> {
                denominator = n - e
                effectivePresent = p
                effectiveAbsent = a
            }
            ExcusedPolicy.COUNT_AS_PRESENT -> {
                denominator = n
                effectivePresent = p + e
                effectiveAbsent = a
            }
            ExcusedPolicy.COUNT_AS_ABSENT -> {
                denominator = n
                effectivePresent = p
                effectiveAbsent = a + e
            }
        }

        val needsReviewAllExcused = denominator <= 0 && n > 0
        val rawGrade: Double
        val attendancePct: Double
        val absencePct: Double

        if (denominator <= 0) {
            // PDF rule: If D = 0 (all lectures excused), show full grade with review alert
            rawGrade = maxGrade
            attendancePct = 100.0
            absencePct = 0.0
        } else {
            rawGrade = (effectivePresent.toDouble() / denominator.toDouble()) * maxGrade
            attendancePct = (effectivePresent.toDouble() / denominator.toDouble()) * 100.0
            absencePct = (effectiveAbsent.toDouble() / denominator.toDouble()) * 100.0
        }

        val roundedGrade = applyRounding(rawGrade, roundingMode)
        val cleanBonus = roundTwoDecimals(bonusPoints)
        val combinedGrade = if (capBonusAtMaxGrade) {
            (roundedGrade + cleanBonus).coerceIn(0.0, maxGrade)
        } else {
            (roundedGrade + cleanBonus).coerceAtLeast(0.0)
        }
        val finalGrade = if (cleanBonus == 0.0) roundedGrade else applyRounding(combinedGrade, roundingMode)
        val roundedAttPct = roundOneDecimal(attendancePct)
        val roundedAbsPct = roundOneDecimal(absencePct)

        val warningLevel = when {
            warningThresholdPercent <= 0.0 -> WarningLevel.NORMAL
            roundedAbsPct > warningThresholdPercent -> WarningLevel.EXCEEDED
            roundedAbsPct >= warningThresholdPercent * 0.75 -> WarningLevel.NEAR_LIMIT
            else -> WarningLevel.NORMAL
        }

        return StudentCalculationResult(
            studentId = studentId,
            presentCount = p,
            absentCount = a,
            excusedCount = e,
            unrecordedCount = unrecorded,
            countedLectures = n,
            denominator = denominator.coerceAtLeast(0),
            attendancePercent = roundedAttPct,
            absencePercent = roundedAbsPct,
            rawGrade = rawGrade,
            roundedGrade = roundedGrade,
            bonusPoints = cleanBonus,
            finalGrade = finalGrade,
            warningLevel = warningLevel,
            needsReviewAllExcused = needsReviewAllExcused
        )
    }

    fun calculateLecture(
        lectureId: String,
        statusesForActiveStudents: List<AttendanceStatus?>,
        lowAttendanceThresholdPercent: Double = 60.0
    ): LectureCalculationResult {
        val total = statusesForActiveStudents.size
        val p = statusesForActiveStudents.count { it == AttendanceStatus.PRESENT }
        val a = statusesForActiveStudents.count { it == AttendanceStatus.ABSENT }
        val e = statusesForActiveStudents.count { it == AttendanceStatus.EXCUSED }
        val unrecorded = statusesForActiveStudents.count { it == null }
        val attPct = if (total > 0) roundOneDecimal((p.toDouble() / total.toDouble()) * 100.0) else 0.0
        return LectureCalculationResult(
            lectureId = lectureId,
            presentCount = p,
            absentCount = a,
            excusedCount = e,
            unrecordedCount = unrecorded,
            totalActiveStudents = total,
            attendancePercent = attPct,
            isLowAttendance = total > 0 && (p + a + e > 0) && attPct < lowAttendanceThresholdPercent
        )
    }

    fun calculateGroup(
        studentResults: List<StudentCalculationResult>,
        countedLecturesCount: Int,
        excusedPolicy: ExcusedPolicy
    ): GroupCalculationResult {
        if (studentResults.isEmpty()) {
            return GroupCalculationResult(
                activeStudentsCount = 0,
                countedLecturesCount = countedLecturesCount,
                overallAttendancePercent = 0.0,
                overallAbsencePercent = 0.0,
                averageGrade = 0.0,
                highestGrade = 0.0,
                lowestGrade = 0.0,
                warnedStudentsCount = 0,
                nearLimitStudentsCount = 0,
                totalPresentMarks = 0,
                totalAbsentMarks = 0,
                totalExcusedMarks = 0,
                totalUnrecordedCells = 0
            )
        }

        val totalP = studentResults.sumOf { it.presentCount }
        val totalA = studentResults.sumOf { it.absentCount }
        val totalE = studentResults.sumOf { it.excusedCount }
        val totalUnrecorded = studentResults.sumOf { it.unrecordedCount }

        val sumEffectiveP = studentResults.sumOf {
            when (excusedPolicy) {
                ExcusedPolicy.COUNT_AS_PRESENT -> it.presentCount + it.excusedCount
                else -> it.presentCount
            }
        }
        val sumEffectiveA = studentResults.sumOf {
            when (excusedPolicy) {
                ExcusedPolicy.COUNT_AS_ABSENT -> it.absentCount + it.excusedCount
                else -> it.absentCount
            }
        }
        val sumD = studentResults.sumOf { it.denominator }

        val overallAttPct = if (sumD > 0) roundOneDecimal((sumEffectiveP.toDouble() / sumD) * 100.0) else 0.0
        val overallAbsPct = if (sumD > 0) roundOneDecimal((sumEffectiveA.toDouble() / sumD) * 100.0) else 0.0

        val grades = studentResults.map { it.finalGrade }
        val avgGrade = roundTwoDecimals(grades.average())
        val highest = grades.maxOrNull() ?: 0.0
        val lowest = grades.minOrNull() ?: 0.0
        val warnedCount = studentResults.count { it.warningLevel == WarningLevel.EXCEEDED }
        val nearCount = studentResults.count { it.warningLevel == WarningLevel.NEAR_LIMIT }

        return GroupCalculationResult(
            activeStudentsCount = studentResults.size,
            countedLecturesCount = countedLecturesCount,
            overallAttendancePercent = overallAttPct,
            overallAbsencePercent = overallAbsPct,
            averageGrade = avgGrade,
            highestGrade = highest,
            lowestGrade = lowest,
            warnedStudentsCount = warnedCount,
            nearLimitStudentsCount = nearCount,
            totalPresentMarks = totalP,
            totalAbsentMarks = totalA,
            totalExcusedMarks = totalE,
            totalUnrecordedCells = totalUnrecorded
        )
    }

    fun applyRounding(value: Double, mode: RoundingMode): Double = when (mode) {
        RoundingMode.TWO_DECIMALS -> roundTwoDecimals(value)
        RoundingMode.HALF_POINT -> round(value * 2.0) / 2.0
        RoundingMode.INTEGER -> round(value)
    }

    fun roundTwoDecimals(value: Double): Double = round(value * 100.0) / 100.0

    fun roundOneDecimal(value: Double): Double = round(value * 10.0) / 10.0
}
