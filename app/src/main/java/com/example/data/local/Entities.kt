package com.example.data.local

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

object SyncState {
    const val SYNCED = 0
    const val PENDING_UPSERT = 1
    const val PENDING_DELETE = 2
}

@Entity(tableName = "institutions")
data class InstitutionEntity(
    @PrimaryKey val id: String,
    val teacherId: String,
    val universityName: String,
    val collegeName: String,
    val departmentName: String,
    val logoUri: String? = null,
    val logoBase64: String? = null,
    val syncStatus: Int = SyncState.PENDING_UPSERT,
    val createdAtMillis: Long = System.currentTimeMillis(),
    val updatedAtMillis: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "class_groups",
    indices = [Index("teacherId"), Index("institutionId")]
)
data class ClassGroupEntity(
    @PrimaryKey val id: String,
    val teacherId: String,
    val institutionId: String,
    val universityName: String,
    val collegeName: String,
    val departmentName: String,
    val groupName: String,
    val studyType: String, // "صباحي" or "مسائي"
    val stage: Int, // 1..6
    val section: String = "",
    val subjectName: String,
    val teacherName: String,
    val academicYear: String,
    val semester: String, // "الأول", "الثاني", "سنوي"
    val maxGrade: Double = 20.0,
    val plannedLectures: Int = 30,
    val excusedPolicy: String = "exclude", // "exclude", "present", "absent"
    val roundingMode: String = "two_decimals", // "two_decimals", "half_point", "integer"
    val warningThreshold: Double = 10.0,
    val capBonusAtMaxGrade: Boolean = true,
    val isPinned: Boolean = false,
    val isArchived: Boolean = false,
    val lastOpenedMillis: Long = System.currentTimeMillis(),
    val syncStatus: Int = SyncState.PENDING_UPSERT,
    val createdAtMillis: Long = System.currentTimeMillis(),
    val updatedAtMillis: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "students",
    foreignKeys = [
        ForeignKey(
            entity = ClassGroupEntity::class,
            parentColumns = ["id"],
            childColumns = ["classId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("classId"), Index("teacherId")]
)
data class StudentEntity(
    @PrimaryKey val id: String,
    val teacherId: String,
    val classId: String,
    val sequenceNumber: Int,
    val fullName: String,
    val studentNumber: String? = null,
    val isActive: Boolean = true,
    val bonusPoints: Double = 0.0,
    val participationCount: Int = 0,
    val teacherNote: String = "",
    val syncStatus: Int = SyncState.PENDING_UPSERT,
    val createdAtMillis: Long = System.currentTimeMillis(),
    val updatedAtMillis: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "lectures",
    foreignKeys = [
        ForeignKey(
            entity = ClassGroupEntity::class,
            parentColumns = ["id"],
            childColumns = ["classId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("classId"), Index("teacherId")]
)
data class LectureEntity(
    @PrimaryKey val id: String,
    val teacherId: String,
    val classId: String,
    val lectureNumber: Int,
    val lectureTitle: String,
    val lectureDate: String, // dd/MM/yyyy
    val notes: String = "",
    val isCounted: Boolean = true,
    val syncStatus: Int = SyncState.PENDING_UPSERT,
    val createdAtMillis: Long = System.currentTimeMillis(),
    val updatedAtMillis: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "attendance",
    foreignKeys = [
        ForeignKey(
            entity = LectureEntity::class,
            parentColumns = ["id"],
            childColumns = ["lectureId"],
            onDelete = ForeignKey.CASCADE
        ),
        ForeignKey(
            entity = StudentEntity::class,
            parentColumns = ["id"],
            childColumns = ["studentId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index("classId"),
        Index("lectureId"),
        Index("studentId"),
        Index(value = ["lectureId", "studentId"], unique = true)
    ]
)
data class AttendanceEntity(
    @PrimaryKey val id: String, // deterministic "${lectureId}_${studentId}"
    val teacherId: String,
    val classId: String,
    val lectureId: String,
    val studentId: String,
    val status: String, // "P", "A", "E"
    val note: String? = null,
    val syncStatus: Int = SyncState.PENDING_UPSERT,
    val createdAtMillis: Long = System.currentTimeMillis(),
    val updatedAtMillis: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "audit_logs",
    indices = [Index("classId"), Index("teacherId")]
)
data class AuditLogEntity(
    @PrimaryKey val id: String,
    val teacherId: String,
    val classId: String,
    val lectureId: String,
    val studentId: String,
    val studentName: String,
    val previousStatus: String? = null,
    val newStatus: String,
    val changedByEmail: String? = null,
    val syncStatus: Int = SyncState.PENDING_UPSERT,
    val createdAtMillis: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "student_bonus_events",
    foreignKeys = [
        ForeignKey(
            entity = ClassGroupEntity::class,
            parentColumns = ["id"],
            childColumns = ["classId"],
            onDelete = ForeignKey.CASCADE
        ),
        ForeignKey(
            entity = StudentEntity::class,
            parentColumns = ["id"],
            childColumns = ["studentId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("classId"), Index("studentId"), Index("teacherId")]
)
data class StudentBonusEventEntity(
    @PrimaryKey val id: String,
    val teacherId: String,
    val classId: String,
    val studentId: String,
    val pointsDelta: Double,
    val isParticipation: Boolean = true,
    val reason: String = "",
    val lectureId: String? = null,
    val createdAtMillis: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "schedule_slots",
    foreignKeys = [
        ForeignKey(
            entity = ClassGroupEntity::class,
            parentColumns = ["id"],
            childColumns = ["classId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("classId"), Index("teacherId"), Index("dayOfWeek")]
)
data class ScheduleSlotEntity(
    @PrimaryKey val id: String,
    val teacherId: String,
    val classId: String,
    val dayOfWeek: Int, // 1=Saturday .. 7=Friday
    val startHour: Int, // 0..23
    val startMinute: Int, // 0..59
    val durationMinutes: Int = 60,
    val roomOrHall: String = "",
    val reminderEnabled: Boolean = false,
    val reminderMinutesBefore: Int = 15,
    val createdAtMillis: Long = System.currentTimeMillis(),
    val updatedAtMillis: Long = System.currentTimeMillis()
)
