package com.example.data

import com.example.data.local.AppDatabase
import com.example.data.local.AttendanceEntity
import com.example.data.local.AuditLogEntity
import com.example.data.local.ClassGroupEntity
import com.example.data.local.InstitutionEntity
import com.example.data.local.LectureEntity
import com.example.data.local.PreferencesManager
import com.example.data.local.ScheduleSlotEntity
import com.example.data.local.StudentBonusEventEntity
import com.example.data.local.StudentEntity
import com.example.data.local.SyncState
import com.example.util.ArabicNormalizer
import com.example.util.AttendanceStatus
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

data class UndoAttendanceAction(
    val lectureId: String,
    val studentId: String,
    val previousStatus: String?,
    val previousNote: String?,
    val studentName: String
)

data class UndoImportBatch(
    val createdGroupIds: List<String>,
    val createdStudentIds: List<String>,
    val description: String
)

class AttendanceRepository(
    val localDb: AppDatabase,
    val preferences: PreferencesManager
) {

    private val undoStack = ArrayDeque<UndoAttendanceAction>()
    private var lastImportBatch: UndoImportBatch? = null

    fun observeGroups(teacherId: String): Flow<List<ClassGroupEntity>> =
        localDb.classGroupDao().observeGroups(teacherId)

    fun observeGroup(groupId: String): Flow<ClassGroupEntity?> =
        localDb.classGroupDao().observeGroup(groupId)

    fun observeAllStudents(teacherId: String): Flow<List<StudentEntity>> =
        localDb.studentDao().observeAllStudents(teacherId)

    fun observeStudentsForGroup(classId: String): Flow<List<StudentEntity>> =
        localDb.studentDao().observeStudentsForGroup(classId)

    fun observeAllLectures(teacherId: String): Flow<List<LectureEntity>> =
        localDb.lectureDao().observeAllLectures(teacherId)

    fun observeLecturesForGroup(classId: String): Flow<List<LectureEntity>> =
        localDb.lectureDao().observeLecturesForGroup(classId)

    fun observeAllAttendance(teacherId: String): Flow<List<AttendanceEntity>> =
        localDb.attendanceDao().observeAllAttendance(teacherId)

    fun observeAttendanceForGroup(classId: String): Flow<List<AttendanceEntity>> =
        localDb.attendanceDao().observeAttendanceForGroup(classId)

    fun observeInstitutions(teacherId: String): Flow<List<InstitutionEntity>> =
        localDb.institutionDao().observeInstitutions(teacherId)

    fun observeAuditLogs(classId: String): Flow<List<AuditLogEntity>> =
        localDb.auditLogDao().observeLogsForGroup(classId)

    fun observeBonusEventsForGroup(classId: String): Flow<List<StudentBonusEventEntity>> =
        localDb.studentBonusEventDao().observeEventsForGroup(classId)

    fun observeBonusEventsForStudent(studentId: String): Flow<List<StudentBonusEventEntity>> =
        localDb.studentBonusEventDao().observeEventsForStudent(studentId)

    fun observeAllScheduleSlots(teacherId: String): Flow<List<ScheduleSlotEntity>> =
        localDb.scheduleSlotDao().observeAllSlots(teacherId)

    fun observeScheduleSlotsForGroup(classId: String): Flow<List<ScheduleSlotEntity>> =
        localDb.scheduleSlotDao().observeSlotsForGroup(classId)

    fun canUndoAttendance(): Boolean = undoStack.isNotEmpty()
    fun canUndoImport(): Boolean = lastImportBatch != null
    fun getLastImportDescription(): String? = lastImportBatch?.description

    suspend fun saveInstitution(institution: InstitutionEntity) {
        val now = System.currentTimeMillis()
        localDb.institutionDao().upsert(
            institution.copy(syncStatus = SyncState.PENDING_UPSERT, updatedAtMillis = now)
        )
    }

    suspend fun createOrUpdateGroup(group: ClassGroupEntity): ClassGroupEntity {
        val now = System.currentTimeMillis()
        val updated = group.copy(
            syncStatus = SyncState.PENDING_UPSERT,
            updatedAtMillis = now,
            lastOpenedMillis = now
        )
        localDb.classGroupDao().upsert(updated)
        preferences.setActiveGroupId(updated.id)
        return updated
    }

    suspend fun touchGroupOpened(groupId: String) {
        localDb.classGroupDao().touchLastOpened(groupId, System.currentTimeMillis())
        preferences.setActiveGroupId(groupId)
    }

    suspend fun duplicateGroupWithStudents(source: ClassGroupEntity, newGroupName: String, newAcademicYear: String, newSemester: String): ClassGroupEntity {
        val now = System.currentTimeMillis()
        val newGroupId = "grp_${UUID.randomUUID().toString().replace("-", "").take(16)}"
        val newGroup = source.copy(
            id = newGroupId,
            groupName = newGroupName,
            academicYear = newAcademicYear,
            semester = newSemester,
            isPinned = false,
            isArchived = false,
            lastOpenedMillis = now,
            syncStatus = SyncState.PENDING_UPSERT,
            createdAtMillis = now,
            updatedAtMillis = now
        )
        val students = localDb.studentDao().getStudentsForGroup(source.id).filter { it.isActive }
        val copiedStudents = students.mapIndexed { idx, s ->
            StudentEntity(
                id = "stu_${UUID.randomUUID().toString().replace("-", "").take(16)}",
                teacherId = source.teacherId,
                classId = newGroupId,
                sequenceNumber = idx + 1,
                fullName = s.fullName,
                studentNumber = s.studentNumber,
                isActive = true,
                syncStatus = SyncState.PENDING_UPSERT,
                createdAtMillis = now,
                updatedAtMillis = now
            )
        }
        localDb.runInTransaction {
            localDb.classGroupDao().upsert(newGroup)
            if (copiedStudents.isNotEmpty()) {
                localDb.studentDao().upsertAll(copiedStudents)
            }
        }
        preferences.setActiveGroupId(newGroupId)
        return newGroup
    }

    suspend fun deleteGroup(group: ClassGroupEntity) {
        val now = System.currentTimeMillis()
        localDb.runInTransaction {
            val students = localDb.studentDao().getStudentsForGroup(group.id)
            students.forEach { localDb.studentDao().markDeleted(it.id, now) }
            val lectures = localDb.lectureDao().getLecturesForGroup(group.id)
            lectures.forEach { localDb.lectureDao().markDeleted(it.id, now) }
            localDb.attendanceDao().markDeletedForGroup(group.id, now)
            localDb.classGroupDao().markDeleted(group.id, now)
        }
    }

    suspend fun addStudent(teacherId: String, classId: String, fullName: String, studentNumber: String?): StudentEntity {
        val now = System.currentTimeMillis()
        val existing = localDb.studentDao().getStudentsForGroup(classId)
        val nextSeq = (existing.maxOfOrNull { it.sequenceNumber } ?: 0) + 1
        val student = StudentEntity(
            id = "stu_${UUID.randomUUID().toString().replace("-", "").take(16)}",
            teacherId = teacherId,
            classId = classId,
            sequenceNumber = nextSeq,
            fullName = fullName.trim(),
            studentNumber = studentNumber?.trim()?.takeIf { it.isNotBlank() },
            isActive = true,
            syncStatus = SyncState.PENDING_UPSERT,
            createdAtMillis = now,
            updatedAtMillis = now
        )
        localDb.studentDao().upsert(student)
        return student
    }

    suspend fun addStudentsBatch(teacherId: String, classId: String, names: List<String>): Int {
        val cleanNames = names.map { it.trim() }.filter { it.isNotBlank() }
        if (cleanNames.isEmpty()) return 0
        val now = System.currentTimeMillis()
        val existing = localDb.studentDao().getStudentsForGroup(classId)
        val existingNorm = existing.map { ArabicNormalizer.normalize(it.fullName) }.toMutableSet()
        var seq = (existing.maxOfOrNull { it.sequenceNumber } ?: 0) + 1
        val toInsert = mutableListOf<StudentEntity>()
        for (name in cleanNames) {
            val norm = ArabicNormalizer.normalize(name)
            if (norm.isBlank() || norm in existingNorm) continue
            existingNorm.add(norm)
            toInsert.add(
                StudentEntity(
                    id = "stu_${UUID.randomUUID().toString().replace("-", "").take(16)}",
                    teacherId = teacherId,
                    classId = classId,
                    sequenceNumber = seq++,
                    fullName = name,
                    isActive = true,
                    syncStatus = SyncState.PENDING_UPSERT,
                    createdAtMillis = now,
                    updatedAtMillis = now
                )
            )
        }
        if (toInsert.isNotEmpty()) {
            localDb.studentDao().upsertAll(toInsert)
            }
        return toInsert.size
    }

    suspend fun updateStudent(student: StudentEntity) {
        val now = System.currentTimeMillis()
        localDb.studentDao().upsert(
            student.copy(syncStatus = SyncState.PENDING_UPSERT, updatedAtMillis = now)
        )
    }

    suspend fun deleteStudent(student: StudentEntity) {
        localDb.studentDao().markDeleted(student.id, System.currentTimeMillis())
    }

    suspend fun adjustStudentBonus(
        teacherId: String,
        classId: String,
        studentId: String,
        delta: Double,
        isParticipation: Boolean,
        reason: String,
        lectureId: String? = null
    ) {
        val now = System.currentTimeMillis()
        val partDelta = when {
            !isParticipation -> 0
            delta >= 0.0 -> 1
            else -> -1
        }
        val event = StudentBonusEventEntity(
            id = "bon_${UUID.randomUUID().toString().replace("-", "").take(16)}",
            teacherId = teacherId,
            classId = classId,
            studentId = studentId,
            pointsDelta = delta,
            isParticipation = isParticipation,
            reason = reason.trim(),
            lectureId = lectureId,
            createdAtMillis = now
        )
        localDb.runInTransaction {
            localDb.studentDao().adjustBonusAndParticipation(studentId, delta, partDelta, now)
            localDb.studentBonusEventDao().insert(event)
        }
    }

    suspend fun updateStudentNote(studentId: String, note: String) {
        localDb.studentDao().updateTeacherNote(studentId, note.trim(), System.currentTimeMillis())
    }

    suspend fun upsertScheduleSlot(slot: ScheduleSlotEntity) {
        localDb.scheduleSlotDao().upsert(slot.copy(updatedAtMillis = System.currentTimeMillis()))
    }

    suspend fun deleteScheduleSlot(slotId: String) {
        localDb.scheduleSlotDao().deleteById(slotId)
    }

    suspend fun getReminderEnabledSlots(): List<ScheduleSlotEntity> =
        localDb.scheduleSlotDao().getReminderEnabledSlots()

    suspend fun ensureTodayLectureForGroup(teacherId: String, groupId: String): LectureEntity {
        val today = todayFormatted()
        val existing = localDb.lectureDao().getLecturesForGroup(groupId)
        val todayLec = existing.lastOrNull { it.lectureDate == today }
        if (todayLec != null) return todayLec
        val nextNum = (existing.maxOfOrNull { it.lectureNumber } ?: 0) + 1
        return createLecture(
            teacherId = teacherId,
            classId = groupId,
            lectureNumber = nextNum,
            title = "محاضرة $nextNum",
            date = today,
            notes = "",
            isCounted = true
        )
    }

    suspend fun reorderStudentsAlphabetically(teacherId: String, classId: String) {
        val students = localDb.studentDao().getStudentsForGroup(classId)
        val sorted = students.sortedBy { ArabicNormalizer.normalize(it.fullName) }
        val now = System.currentTimeMillis()
        val updated = sorted.mapIndexed { idx, s ->
            s.copy(sequenceNumber = idx + 1, syncStatus = SyncState.PENDING_UPSERT, updatedAtMillis = now)
        }
        localDb.studentDao().updateAll(updated)
    }

    suspend fun moveStudentOrder(teacherId: String, classId: String, studentId: String, moveUp: Boolean) {
        val students = localDb.studentDao().getStudentsForGroup(classId).toMutableList()
        val idx = students.indexOfFirst { it.id == studentId }
        if (idx == -1) return
        val targetIdx = if (moveUp) idx - 1 else idx + 1
        if (targetIdx !in students.indices) return
        val swapped = students[idx]
        students[idx] = students[targetIdx]
        students[targetIdx] = swapped
        val now = System.currentTimeMillis()
        val renumbered = students.mapIndexed { i, s ->
            s.copy(sequenceNumber = i + 1, syncStatus = SyncState.PENDING_UPSERT, updatedAtMillis = now)
        }
        localDb.studentDao().updateAll(renumbered)
    }

    suspend fun commitExcelImportTransaction(
        teacherId: String,
        newGroups: List<ClassGroupEntity>,
        studentsToInsert: List<StudentEntity>,
        description: String
    ) {
        localDb.runInTransaction {
            if (newGroups.isNotEmpty()) {
                localDb.classGroupDao().upsertAll(newGroups)
            }
            if (studentsToInsert.isNotEmpty()) {
                localDb.studentDao().upsertAll(studentsToInsert)
            }
        }
        lastImportBatch = UndoImportBatch(
            createdGroupIds = newGroups.map { it.id },
            createdStudentIds = studentsToInsert.map { it.id },
            description = description
        )
        if (newGroups.isNotEmpty()) {
            preferences.setActiveGroupId(newGroups.first().id)
        }
    }

    suspend fun undoLastExcelImport(teacherId: String): Boolean {
        val batch = lastImportBatch ?: return false
        val now = System.currentTimeMillis()
        localDb.runInTransaction {
            batch.createdStudentIds.forEach { localDb.studentDao().markDeleted(it, now) }
            batch.createdGroupIds.forEach { localDb.classGroupDao().markDeleted(it, now) }
        }
        lastImportBatch = null
        return true
    }

    suspend fun createLecture(
        teacherId: String,
        classId: String,
        lectureNumber: Int,
        title: String,
        date: String,
        notes: String = "",
        isCounted: Boolean = true
    ): LectureEntity {
        val now = System.currentTimeMillis()
        val lecture = LectureEntity(
            id = "lec_${UUID.randomUUID().toString().replace("-", "").take(16)}",
            teacherId = teacherId,
            classId = classId,
            lectureNumber = lectureNumber,
            lectureTitle = title.trim().ifBlank { "محاضرة $lectureNumber" },
            lectureDate = date.trim().ifBlank { todayFormatted() },
            notes = notes.trim(),
            isCounted = isCounted,
            syncStatus = SyncState.PENDING_UPSERT,
            createdAtMillis = now,
            updatedAtMillis = now
        )
        localDb.lectureDao().upsert(lecture)
        return lecture
    }

    suspend fun updateLecture(lecture: LectureEntity) {
        localDb.lectureDao().upsert(
            lecture.copy(syncStatus = SyncState.PENDING_UPSERT, updatedAtMillis = System.currentTimeMillis())
        )
    }

    suspend fun deleteLecture(lecture: LectureEntity) {
        val now = System.currentTimeMillis()
        localDb.runInTransaction {
            localDb.attendanceDao().markDeletedForLecture(lecture.id, now)
            localDb.lectureDao().markDeleted(lecture.id, now)
        }
    }

    suspend fun duplicateLecture(source: LectureEntity, newNumber: Int, newDate: String): LectureEntity {
        return createLecture(
            teacherId = source.teacherId,
            classId = source.classId,
            lectureNumber = newNumber,
            title = "${source.lectureTitle} (نسخة)",
            date = newDate,
            notes = source.notes,
            isCounted = source.isCounted
        )
    }

    suspend fun setAttendanceStatus(
        teacherId: String,
        classId: String,
        lectureId: String,
        student: StudentEntity,
        newStatus: AttendanceStatus?,
        note: String? = null,
        changedByEmail: String? = null,
        recordUndo: Boolean = true
    ) {
        val existing = localDb.attendanceDao().getRecord(lectureId, student.id)
        val prevStatus = if (existing != null && existing.syncStatus != SyncState.PENDING_DELETE) existing.status else null
        val prevNote = if (existing != null && existing.syncStatus != SyncState.PENDING_DELETE) existing.note else null

        if (recordUndo) {
            undoStack.addLast(
                UndoAttendanceAction(
                    lectureId = lectureId,
                    studentId = student.id,
                    previousStatus = prevStatus,
                    previousNote = prevNote,
                    studentName = student.fullName
                )
            )
            if (undoStack.size > 40) undoStack.removeFirst()
        }

        val now = System.currentTimeMillis()
        if (newStatus == null) {
            if (existing != null) {
                localDb.attendanceDao().markDeleted(lectureId, student.id, now)
            }
        } else {
            val recordId = "${lectureId}_${student.id}"
            localDb.attendanceDao().upsert(
                AttendanceEntity(
                    id = recordId,
                    teacherId = teacherId,
                    classId = classId,
                    lectureId = lectureId,
                    studentId = student.id,
                    status = newStatus.code,
                    note = note?.trim()?.takeIf { it.isNotBlank() },
                    syncStatus = SyncState.PENDING_UPSERT,
                    createdAtMillis = existing?.createdAtMillis ?: now,
                    updatedAtMillis = now
                )
            )
        }

        localDb.auditLogDao().insert(
            AuditLogEntity(
                id = "log_${UUID.randomUUID().toString().replace("-", "").take(16)}",
                teacherId = teacherId,
                classId = classId,
                lectureId = lectureId,
                studentId = student.id,
                studentName = student.fullName,
                previousStatus = prevStatus,
                newStatus = newStatus?.code ?: "NONE",
                changedByEmail = changedByEmail,
                syncStatus = SyncState.PENDING_UPSERT,
                createdAtMillis = now
            )
        )
    }

    suspend fun setBatchAttendanceStatus(
        teacherId: String,
        classId: String,
        lectureId: String,
        students: List<StudentEntity>,
        status: AttendanceStatus?,
        note: String? = null,
        changedByEmail: String? = null
    ) {
        val now = System.currentTimeMillis()
        localDb.runInTransaction {
            for (student in students) {
                val existing = localDb.attendanceDao().getRecord(lectureId, student.id)
                val prevStatus = if (existing != null && existing.syncStatus != SyncState.PENDING_DELETE) existing.status else null
                if (status == null) {
                    if (existing != null) {
                        localDb.attendanceDao().markDeleted(lectureId, student.id, now)
                    }
                } else {
                    localDb.attendanceDao().upsert(
                        AttendanceEntity(
                            id = "${lectureId}_${student.id}",
                            teacherId = teacherId,
                            classId = classId,
                            lectureId = lectureId,
                            studentId = student.id,
                            status = status.code,
                            note = note?.trim()?.takeIf { it.isNotBlank() },
                            syncStatus = SyncState.PENDING_UPSERT,
                            createdAtMillis = existing?.createdAtMillis ?: now,
                            updatedAtMillis = now
                        )
                    )
                }
                localDb.auditLogDao().insert(
                    AuditLogEntity(
                        id = "log_${UUID.randomUUID().toString().replace("-", "").take(16)}",
                        teacherId = teacherId,
                        classId = classId,
                        lectureId = lectureId,
                        studentId = student.id,
                        studentName = student.fullName,
                        previousStatus = prevStatus,
                        newStatus = status?.code ?: "NONE",
                        changedByEmail = changedByEmail,
                        syncStatus = SyncState.PENDING_UPSERT,
                        createdAtMillis = now
                    )
                )
            }
        }
    }

    suspend fun undoLastAttendanceChange(teacherId: String, classId: String, changedByEmail: String?): UndoAttendanceAction? {
        val action = undoStack.removeLastOrNull() ?: return null
        val student = localDb.studentDao().getStudentsForGroup(classId).firstOrNull { it.id == action.studentId }
            ?: return null
        setAttendanceStatus(
            teacherId = teacherId,
            classId = classId,
            lectureId = action.lectureId,
            student = student,
            newStatus = AttendanceStatus.fromCode(action.previousStatus),
            note = action.previousNote,
            changedByEmail = changedByEmail,
            recordUndo = false
        )
        return action
    }

    suspend fun exportLocalBackupJson(teacherId: String): String = withContext(Dispatchers.IO) {
        val groups = localDb.classGroupDao().getGroups(teacherId)
        val root = JSONObject()
        root.put("version", "2.0.0")
        root.put("exportedAt", System.currentTimeMillis())
        val groupsArr = JSONArray()
        for (g in groups) {
            val gJson = JSONObject().apply {
                put("id", g.id)
                put("universityName", g.universityName)
                put("collegeName", g.collegeName)
                put("departmentName", g.departmentName)
                put("groupName", g.groupName)
                put("studyType", g.studyType)
                put("stage", g.stage)
                put("section", g.section)
                put("subjectName", g.subjectName)
                put("teacherName", g.teacherName)
                put("academicYear", g.academicYear)
                put("semester", g.semester)
                put("maxGrade", g.maxGrade)
                put("plannedLectures", g.plannedLectures)
                put("excusedPolicy", g.excusedPolicy)
                put("roundingMode", g.roundingMode)
                put("warningThreshold", g.warningThreshold)
                put("capBonusAtMaxGrade", g.capBonusAtMaxGrade)
            }
            val stuArr = JSONArray()
            localDb.studentDao().getStudentsForGroup(g.id).forEach { s ->
                stuArr.put(JSONObject().apply {
                    put("id", s.id)
                    put("sequenceNumber", s.sequenceNumber)
                    put("fullName", s.fullName)
                    put("studentNumber", s.studentNumber ?: "")
                    put("isActive", s.isActive)
                    put("bonusPoints", s.bonusPoints)
                    put("participationCount", s.participationCount)
                    put("teacherNote", s.teacherNote)
                })
            }
            val lecArr = JSONArray()
            localDb.lectureDao().getLecturesForGroup(g.id).forEach { l ->
                lecArr.put(JSONObject().apply {
                    put("id", l.id)
                    put("lectureNumber", l.lectureNumber)
                    put("lectureTitle", l.lectureTitle)
                    put("lectureDate", l.lectureDate)
                    put("notes", l.notes)
                    put("isCounted", l.isCounted)
                })
            }
            val attArr = JSONArray()
            localDb.attendanceDao().getAttendanceForGroup(g.id).forEach { a ->
                attArr.put(JSONObject().apply {
                    put("lectureId", a.lectureId)
                    put("studentId", a.studentId)
                    put("status", a.status)
                    put("note", a.note ?: "")
                })
            }
            val bonusArr = JSONArray()
            localDb.studentBonusEventDao().getEventsForGroup(g.id).forEach { b ->
                bonusArr.put(JSONObject().apply {
                    put("id", b.id)
                    put("studentId", b.studentId)
                    put("pointsDelta", b.pointsDelta)
                    put("isParticipation", b.isParticipation)
                    put("reason", b.reason)
                    put("lectureId", b.lectureId ?: "")
                    put("createdAtMillis", b.createdAtMillis)
                })
            }
            gJson.put("students", stuArr)
            gJson.put("lectures", lecArr)
            gJson.put("attendance", attArr)
            gJson.put("bonusEvents", bonusArr)
            groupsArr.put(gJson)
        }
        val scheduleArr = JSONArray()
        localDb.scheduleSlotDao().getAllSlots(teacherId).forEach { slot ->
            scheduleArr.put(JSONObject().apply {
                put("id", slot.id)
                put("classId", slot.classId)
                put("dayOfWeek", slot.dayOfWeek)
                put("startHour", slot.startHour)
                put("startMinute", slot.startMinute)
                put("durationMinutes", slot.durationMinutes)
                put("roomOrHall", slot.roomOrHall)
                put("reminderEnabled", slot.reminderEnabled)
                put("reminderMinutesBefore", slot.reminderMinutesBefore)
            })
        }
        root.put("groups", groupsArr)
        root.put("scheduleSlots", scheduleArr)
        root.toString(2)
    }

    suspend fun restoreLocalBackupJson(teacherId: String, jsonText: String): Result<Int> = withContext(Dispatchers.IO) {
        try {
            val root = JSONObject(jsonText)
            val groupsArr = root.getJSONArray("groups")
            val now = System.currentTimeMillis()
            var restoredGroups = 0
            localDb.runInTransaction {
                for (i in 0 until groupsArr.length()) {
                    val gObj = groupsArr.getJSONObject(i)
                    val groupId = gObj.optString("id").ifBlank { "grp_${UUID.randomUUID().toString().replace("-", "").take(16)}" }
                    val group = ClassGroupEntity(
                        id = groupId,
                        teacherId = teacherId,
                        institutionId = "default_inst",
                        universityName = gObj.optString("universityName", "الجامعة"),
                        collegeName = gObj.optString("collegeName", "الكلية"),
                        departmentName = gObj.optString("departmentName", "القسم"),
                        groupName = gObj.optString("groupName", "كروب مستعاد"),
                        studyType = gObj.optString("studyType", "صباحي"),
                        stage = gObj.optInt("stage", 1),
                        section = gObj.optString("section", ""),
                        subjectName = gObj.optString("subjectName", "المادة"),
                        teacherName = gObj.optString("teacherName", "التدريسي"),
                        academicYear = gObj.optString("academicYear", "2026-2027"),
                        semester = gObj.optString("semester", "الأول"),
                        maxGrade = gObj.optDouble("maxGrade", 20.0),
                        plannedLectures = gObj.optInt("plannedLectures", 30),
                        excusedPolicy = gObj.optString("excusedPolicy", "exclude"),
                        roundingMode = gObj.optString("roundingMode", "two_decimals"),
                        warningThreshold = gObj.optDouble("warningThreshold", 10.0),
                        capBonusAtMaxGrade = gObj.optBoolean("capBonusAtMaxGrade", true),
                        syncStatus = SyncState.PENDING_UPSERT,
                        createdAtMillis = now,
                        updatedAtMillis = now
                    )
                    localDb.classGroupDao().upsert(group)

                    val stuArr = gObj.optJSONArray("students") ?: JSONArray()
                    val students = (0 until stuArr.length()).map { idx ->
                        val s = stuArr.getJSONObject(idx)
                        StudentEntity(
                            id = s.optString("id").ifBlank { "stu_${UUID.randomUUID().toString().replace("-", "").take(16)}" },
                            teacherId = teacherId,
                            classId = groupId,
                            sequenceNumber = s.optInt("sequenceNumber", idx + 1),
                            fullName = s.optString("fullName"),
                            studentNumber = s.optString("studentNumber").takeIf { it.isNotBlank() },
                            isActive = s.optBoolean("isActive", true),
                            bonusPoints = s.optDouble("bonusPoints", 0.0),
                            participationCount = s.optInt("participationCount", 0),
                            teacherNote = s.optString("teacherNote", ""),
                            syncStatus = SyncState.PENDING_UPSERT,
                            createdAtMillis = now,
                            updatedAtMillis = now
                        )
                    }
                    if (students.isNotEmpty()) localDb.studentDao().upsertAll(students)

                    val lecArr = gObj.optJSONArray("lectures") ?: JSONArray()
                    val lectures = (0 until lecArr.length()).map { idx ->
                        val l = lecArr.getJSONObject(idx)
                        LectureEntity(
                            id = l.optString("id").ifBlank { "lec_${UUID.randomUUID().toString().replace("-", "").take(16)}" },
                            teacherId = teacherId,
                            classId = groupId,
                            lectureNumber = l.optInt("lectureNumber", idx + 1),
                            lectureTitle = l.optString("lectureTitle", "محاضرة"),
                            lectureDate = l.optString("lectureDate", todayFormatted()),
                            notes = l.optString("notes", ""),
                            isCounted = l.optBoolean("isCounted", true),
                            syncStatus = SyncState.PENDING_UPSERT,
                            createdAtMillis = now,
                            updatedAtMillis = now
                        )
                    }
                    if (lectures.isNotEmpty()) localDb.lectureDao().upsertAll(lectures)

                    val attArr = gObj.optJSONArray("attendance") ?: JSONArray()
                    val records = (0 until attArr.length()).map { idx ->
                        val a = attArr.getJSONObject(idx)
                        val lecId = a.getString("lectureId")
                        val stuId = a.getString("studentId")
                        AttendanceEntity(
                            id = "${lecId}_${stuId}",
                            teacherId = teacherId,
                            classId = groupId,
                            lectureId = lecId,
                            studentId = stuId,
                            status = a.optString("status", "P"),
                            note = a.optString("note").takeIf { it.isNotBlank() },
                            syncStatus = SyncState.PENDING_UPSERT,
                            createdAtMillis = now,
                            updatedAtMillis = now
                        )
                    }
                    if (records.isNotEmpty()) localDb.attendanceDao().upsertAll(records)

                    val bonusArr = gObj.optJSONArray("bonusEvents") ?: JSONArray()
                    val bonusEvents = (0 until bonusArr.length()).mapNotNull { idx ->
                        val b = bonusArr.getJSONObject(idx)
                        val stuId = b.optString("studentId")
                        if (stuId.isBlank()) null else {
                            StudentBonusEventEntity(
                                id = b.optString("id").ifBlank { "bon_${UUID.randomUUID().toString().replace("-", "").take(16)}" },
                                teacherId = teacherId,
                                classId = groupId,
                                studentId = stuId,
                                pointsDelta = b.optDouble("pointsDelta", 0.0),
                                isParticipation = b.optBoolean("isParticipation", true),
                                reason = b.optString("reason", ""),
                                lectureId = b.optString("lectureId").takeIf { it.isNotBlank() },
                                createdAtMillis = b.optLong("createdAtMillis", now)
                            )
                        }
                    }
                    if (bonusEvents.isNotEmpty()) localDb.studentBonusEventDao().insertAll(bonusEvents)

                    restoredGroups++
                }

                val scheduleArr = root.optJSONArray("scheduleSlots") ?: JSONArray()
                val slots = (0 until scheduleArr.length()).mapNotNull { idx ->
                    val sl = scheduleArr.getJSONObject(idx)
                    val classId = sl.optString("classId")
                    if (classId.isBlank()) null else {
                        ScheduleSlotEntity(
                            id = sl.optString("id").ifBlank { "sch_${UUID.randomUUID().toString().replace("-", "").take(16)}" },
                            teacherId = teacherId,
                            classId = classId,
                            dayOfWeek = sl.optInt("dayOfWeek", 1),
                            startHour = sl.optInt("startHour", 8),
                            startMinute = sl.optInt("startMinute", 30),
                            durationMinutes = sl.optInt("durationMinutes", 60),
                            roomOrHall = sl.optString("roomOrHall", ""),
                            reminderEnabled = sl.optBoolean("reminderEnabled", false),
                            reminderMinutesBefore = sl.optInt("reminderMinutesBefore", 15),
                            createdAtMillis = now,
                            updatedAtMillis = now
                        )
                    }
                }
                if (slots.isNotEmpty()) localDb.scheduleSlotDao().upsertAll(slots)
            }
            Result.success(restoredGroups)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    companion object {
        const val LOCAL_TEACHER_ID = "local_teacher"

        fun todayFormatted(): String =
            SimpleDateFormat("dd/MM/yyyy", Locale.US).format(Date())
    }
}
