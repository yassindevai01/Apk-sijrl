package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface InstitutionDao {
    @Query("SELECT * FROM institutions WHERE teacherId = :teacherId AND syncStatus != 2 ORDER BY updatedAtMillis DESC")
    fun observeInstitutions(teacherId: String): Flow<List<InstitutionEntity>>

    @Query("SELECT * FROM institutions WHERE teacherId = :teacherId AND syncStatus != 2")
    suspend fun getInstitutions(teacherId: String): List<InstitutionEntity>

    @Query("SELECT * FROM institutions WHERE teacherId = :teacherId AND syncStatus != 0")
    suspend fun getPendingSync(teacherId: String): List<InstitutionEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(item: InstitutionEntity)

    @Query("UPDATE institutions SET syncStatus = :status WHERE id = :id")
    suspend fun updateSyncStatus(id: String, status: Int)

    @Query("UPDATE institutions SET teacherId = :newTeacherId, syncStatus = 1 WHERE teacherId = :oldTeacherId")
    suspend fun migrateTeacherId(oldTeacherId: String, newTeacherId: String)
}

@Dao
interface ClassGroupDao {
    @Query("SELECT * FROM class_groups WHERE teacherId = :teacherId AND syncStatus != 2 ORDER BY isPinned DESC, lastOpenedMillis DESC")
    fun observeGroups(teacherId: String): Flow<List<ClassGroupEntity>>

    @Query("SELECT * FROM class_groups WHERE id = :groupId AND syncStatus != 2")
    fun observeGroup(groupId: String): Flow<ClassGroupEntity?>

    @Query("SELECT * FROM class_groups WHERE id = :groupId")
    suspend fun getGroupById(groupId: String): ClassGroupEntity?

    @Query("SELECT * FROM class_groups WHERE teacherId = :teacherId AND syncStatus != 2")
    suspend fun getGroups(teacherId: String): List<ClassGroupEntity>

    @Query("SELECT * FROM class_groups WHERE teacherId = :teacherId AND syncStatus != 0")
    suspend fun getPendingSync(teacherId: String): List<ClassGroupEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(group: ClassGroupEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(groups: List<ClassGroupEntity>)

    @Query("UPDATE class_groups SET lastOpenedMillis = :time WHERE id = :groupId")
    suspend fun touchLastOpened(groupId: String, time: Long)

    @Query("UPDATE class_groups SET syncStatus = 2, updatedAtMillis = :time WHERE id = :groupId")
    suspend fun markDeleted(groupId: String, time: Long)

    @Query("DELETE FROM class_groups WHERE id = :groupId")
    suspend fun hardDelete(groupId: String)

    @Query("UPDATE class_groups SET syncStatus = :status WHERE id = :id")
    suspend fun updateSyncStatus(id: String, status: Int)

    @Query("UPDATE class_groups SET teacherId = :newTeacherId, syncStatus = 1 WHERE teacherId = :oldTeacherId")
    suspend fun migrateTeacherId(oldTeacherId: String, newTeacherId: String)
}

@Dao
interface StudentDao {
    @Query("SELECT * FROM students WHERE classId = :classId AND syncStatus != 2 ORDER BY sequenceNumber ASC")
    fun observeStudentsForGroup(classId: String): Flow<List<StudentEntity>>

    @Query("SELECT * FROM students WHERE teacherId = :teacherId AND syncStatus != 2")
    fun observeAllStudents(teacherId: String): Flow<List<StudentEntity>>

    @Query("SELECT * FROM students WHERE classId = :classId AND syncStatus != 2 ORDER BY sequenceNumber ASC")
    suspend fun getStudentsForGroup(classId: String): List<StudentEntity>

    @Query("SELECT * FROM students WHERE teacherId = :teacherId AND syncStatus != 0")
    suspend fun getPendingSync(teacherId: String): List<StudentEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(student: StudentEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(students: List<StudentEntity>)

    @Update
    suspend fun updateAll(students: List<StudentEntity>)

    @Query("UPDATE students SET syncStatus = 2, updatedAtMillis = :time WHERE id = :studentId")
    suspend fun markDeleted(studentId: String, time: Long)

    @Query("DELETE FROM students WHERE id IN (:ids)")
    suspend fun hardDeleteByIds(ids: List<String>)

    @Query("DELETE FROM students WHERE id = :studentId")
    suspend fun hardDelete(studentId: String)

    @Query("UPDATE students SET syncStatus = :status WHERE id = :id")
    suspend fun updateSyncStatus(id: String, status: Int)

    @Query("UPDATE students SET bonusPoints = bonusPoints + :delta, participationCount = MAX(0, participationCount + :partDelta), updatedAtMillis = :now WHERE id = :studentId")
    suspend fun adjustBonusAndParticipation(studentId: String, delta: Double, partDelta: Int, now: Long)

    @Query("UPDATE students SET teacherNote = :note, updatedAtMillis = :now WHERE id = :studentId")
    suspend fun updateTeacherNote(studentId: String, note: String, now: Long)

    @Query("UPDATE students SET teacherId = :newTeacherId, syncStatus = 1 WHERE teacherId = :oldTeacherId")
    suspend fun migrateTeacherId(oldTeacherId: String, newTeacherId: String)
}

@Dao
interface LectureDao {
    @Query("SELECT * FROM lectures WHERE classId = :classId AND syncStatus != 2 ORDER BY lectureNumber ASC")
    fun observeLecturesForGroup(classId: String): Flow<List<LectureEntity>>

    @Query("SELECT * FROM lectures WHERE teacherId = :teacherId AND syncStatus != 2 ORDER BY createdAtMillis DESC")
    fun observeAllLectures(teacherId: String): Flow<List<LectureEntity>>

    @Query("SELECT * FROM lectures WHERE classId = :classId AND syncStatus != 2 ORDER BY lectureNumber ASC")
    suspend fun getLecturesForGroup(classId: String): List<LectureEntity>

    @Query("SELECT * FROM lectures WHERE id = :lectureId")
    suspend fun getLectureById(lectureId: String): LectureEntity?

    @Query("SELECT * FROM lectures WHERE teacherId = :teacherId AND syncStatus != 0")
    suspend fun getPendingSync(teacherId: String): List<LectureEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(lecture: LectureEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(lectures: List<LectureEntity>)

    @Query("UPDATE lectures SET syncStatus = 2, updatedAtMillis = :time WHERE id = :lectureId")
    suspend fun markDeleted(lectureId: String, time: Long)

    @Query("DELETE FROM lectures WHERE id = :lectureId")
    suspend fun hardDelete(lectureId: String)

    @Query("UPDATE lectures SET syncStatus = :status WHERE id = :id")
    suspend fun updateSyncStatus(id: String, status: Int)

    @Query("UPDATE lectures SET teacherId = :newTeacherId, syncStatus = 1 WHERE teacherId = :oldTeacherId")
    suspend fun migrateTeacherId(oldTeacherId: String, newTeacherId: String)
}

@Dao
interface AttendanceDao {
    @Query("SELECT * FROM attendance WHERE classId = :classId AND syncStatus != 2")
    fun observeAttendanceForGroup(classId: String): Flow<List<AttendanceEntity>>

    @Query("SELECT * FROM attendance WHERE lectureId = :lectureId AND syncStatus != 2")
    fun observeAttendanceForLecture(lectureId: String): Flow<List<AttendanceEntity>>

    @Query("SELECT * FROM attendance WHERE teacherId = :teacherId AND syncStatus != 2")
    fun observeAllAttendance(teacherId: String): Flow<List<AttendanceEntity>>

    @Query("SELECT * FROM attendance WHERE classId = :classId AND syncStatus != 2")
    suspend fun getAttendanceForGroup(classId: String): List<AttendanceEntity>

    @Query("SELECT * FROM attendance WHERE lectureId = :lectureId AND syncStatus != 2")
    suspend fun getAttendanceForLecture(lectureId: String): List<AttendanceEntity>

    @Query("SELECT * FROM attendance WHERE lectureId = :lectureId AND studentId = :studentId LIMIT 1")
    suspend fun getRecord(lectureId: String, studentId: String): AttendanceEntity?

    @Query("SELECT * FROM attendance WHERE teacherId = :teacherId AND syncStatus != 0")
    suspend fun getPendingSync(teacherId: String): List<AttendanceEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(record: AttendanceEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(records: List<AttendanceEntity>)

    @Query("UPDATE attendance SET syncStatus = 2, updatedAtMillis = :time WHERE lectureId = :lectureId AND studentId = :studentId")
    suspend fun markDeleted(lectureId: String, studentId: String, time: Long)

    @Query("UPDATE attendance SET syncStatus = 2, updatedAtMillis = :time WHERE lectureId = :lectureId")
    suspend fun markDeletedForLecture(lectureId: String, time: Long)

    @Query("UPDATE attendance SET syncStatus = 2, updatedAtMillis = :time WHERE classId = :classId")
    suspend fun markDeletedForGroup(classId: String, time: Long)

    @Query("DELETE FROM attendance WHERE id = :id")
    suspend fun hardDelete(id: String)

    @Query("UPDATE attendance SET syncStatus = :status WHERE id = :id")
    suspend fun updateSyncStatus(id: String, status: Int)

    @Query("UPDATE attendance SET teacherId = :newTeacherId, syncStatus = 1 WHERE teacherId = :oldTeacherId")
    suspend fun migrateTeacherId(oldTeacherId: String, newTeacherId: String)
}

@Dao
interface AuditLogDao {
    @Query("SELECT * FROM audit_logs WHERE classId = :classId ORDER BY createdAtMillis DESC LIMIT 200")
    fun observeLogsForGroup(classId: String): Flow<List<AuditLogEntity>>

    @Query("SELECT * FROM audit_logs WHERE teacherId = :teacherId AND syncStatus != 0")
    suspend fun getPendingSync(teacherId: String): List<AuditLogEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(log: AuditLogEntity)

    @Query("UPDATE audit_logs SET syncStatus = :status WHERE id = :id")
    suspend fun updateSyncStatus(id: String, status: Int)

    @Query("UPDATE audit_logs SET teacherId = :newTeacherId, syncStatus = 1 WHERE teacherId = :oldTeacherId")
    suspend fun migrateTeacherId(oldTeacherId: String, newTeacherId: String)
}

@Dao
interface StudentBonusEventDao {
    @Query("SELECT * FROM student_bonus_events WHERE classId = :classId ORDER BY createdAtMillis DESC")
    fun observeEventsForGroup(classId: String): Flow<List<StudentBonusEventEntity>>

    @Query("SELECT * FROM student_bonus_events WHERE studentId = :studentId ORDER BY createdAtMillis DESC")
    fun observeEventsForStudent(studentId: String): Flow<List<StudentBonusEventEntity>>

    @Query("SELECT * FROM student_bonus_events WHERE classId = :classId ORDER BY createdAtMillis DESC")
    suspend fun getEventsForGroup(classId: String): List<StudentBonusEventEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(event: StudentBonusEventEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(events: List<StudentBonusEventEntity>)

    @Query("DELETE FROM student_bonus_events WHERE id = :id")
    suspend fun deleteById(id: String)
}

@Dao
interface ScheduleSlotDao {
    @Query("SELECT * FROM schedule_slots WHERE teacherId = :teacherId ORDER BY dayOfWeek ASC, startHour ASC, startMinute ASC")
    fun observeAllSlots(teacherId: String): Flow<List<ScheduleSlotEntity>>

    @Query("SELECT * FROM schedule_slots WHERE classId = :classId ORDER BY dayOfWeek ASC, startHour ASC, startMinute ASC")
    fun observeSlotsForGroup(classId: String): Flow<List<ScheduleSlotEntity>>

    @Query("SELECT * FROM schedule_slots WHERE teacherId = :teacherId ORDER BY dayOfWeek ASC, startHour ASC, startMinute ASC")
    suspend fun getAllSlots(teacherId: String): List<ScheduleSlotEntity>

    @Query("SELECT * FROM schedule_slots WHERE reminderEnabled = 1")
    suspend fun getReminderEnabledSlots(): List<ScheduleSlotEntity>

    @Query("SELECT * FROM schedule_slots WHERE id = :id LIMIT 1")
    suspend fun getSlotById(id: String): ScheduleSlotEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(slot: ScheduleSlotEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(slots: List<ScheduleSlotEntity>)

    @Query("DELETE FROM schedule_slots WHERE id = :id")
    suspend fun deleteById(id: String)
}
