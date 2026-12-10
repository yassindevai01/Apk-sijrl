package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.withTransaction

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        InstitutionEntity::class,
        ClassGroupEntity::class,
        StudentEntity::class,
        LectureEntity::class,
        AttendanceEntity::class,
        AuditLogEntity::class,
        StudentBonusEventEntity::class,
        ScheduleSlotEntity::class
    ],
    version = 2,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun institutionDao(): InstitutionDao
    abstract fun classGroupDao(): ClassGroupDao
    abstract fun studentDao(): StudentDao
    abstract fun lectureDao(): LectureDao
    abstract fun attendanceDao(): AttendanceDao
    abstract fun auditLogDao(): AuditLogDao
    abstract fun studentBonusEventDao(): StudentBonusEventDao
    abstract fun scheduleSlotDao(): ScheduleSlotDao

    suspend fun <T> runInTransaction(block: suspend () -> T): T = withTransaction(block)

    companion object {
        @Volatile
        private var INSTANCE: AppDatabase? = null

        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE class_groups ADD COLUMN capBonusAtMaxGrade INTEGER NOT NULL DEFAULT 1")
                db.execSQL("ALTER TABLE students ADD COLUMN bonusPoints REAL NOT NULL DEFAULT 0.0")
                db.execSQL("ALTER TABLE students ADD COLUMN participationCount INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE students ADD COLUMN teacherNote TEXT NOT NULL DEFAULT ''")
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS student_bonus_events (
                        id TEXT NOT NULL PRIMARY KEY,
                        teacherId TEXT NOT NULL,
                        classId TEXT NOT NULL,
                        studentId TEXT NOT NULL,
                        pointsDelta REAL NOT NULL,
                        isParticipation INTEGER NOT NULL,
                        reason TEXT NOT NULL,
                        lectureId TEXT,
                        createdAtMillis INTEGER NOT NULL,
                        FOREIGN KEY(classId) REFERENCES class_groups(id) ON DELETE CASCADE,
                        FOREIGN KEY(studentId) REFERENCES students(id) ON DELETE CASCADE
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS index_student_bonus_events_classId ON student_bonus_events(classId)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_student_bonus_events_studentId ON student_bonus_events(studentId)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_student_bonus_events_teacherId ON student_bonus_events(teacherId)")
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS schedule_slots (
                        id TEXT NOT NULL PRIMARY KEY,
                        teacherId TEXT NOT NULL,
                        classId TEXT NOT NULL,
                        dayOfWeek INTEGER NOT NULL,
                        startHour INTEGER NOT NULL,
                        startMinute INTEGER NOT NULL,
                        durationMinutes INTEGER NOT NULL,
                        roomOrHall TEXT NOT NULL,
                        reminderEnabled INTEGER NOT NULL,
                        reminderMinutesBefore INTEGER NOT NULL,
                        createdAtMillis INTEGER NOT NULL,
                        updatedAtMillis INTEGER NOT NULL,
                        FOREIGN KEY(classId) REFERENCES class_groups(id) ON DELETE CASCADE
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS index_schedule_slots_classId ON schedule_slots(classId)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_schedule_slots_teacherId ON schedule_slots(teacherId)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_schedule_slots_dayOfWeek ON schedule_slots(dayOfWeek)")
            }
        }

        fun getInstance(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "attendance_manager.db"
                )
                    .addMigrations(MIGRATION_1_2)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
