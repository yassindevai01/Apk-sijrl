package com.example.ui.viewmodel

import android.content.Context
import android.net.Uri
import android.util.Base64
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.AttendanceRepository
import com.example.data.importexport.ParsedSpreadsheet
import com.example.data.importexport.SheetImportCandidate
import com.example.data.importexport.SpreadsheetImporter
import com.example.data.local.AppPreferences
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
import com.example.notifications.LectureReminderScheduler
import com.example.util.AcademicDayOfWeek
import com.example.util.ArabicNormalizer
import com.example.util.AttendanceCalculator
import com.example.util.AttendanceStatus
import com.example.util.ExcusedPolicy
import com.example.util.GroupCalculationResult
import com.example.util.LectureCalculationResult
import com.example.util.RoundingMode
import com.example.util.StudentCalculationResult
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

data class DashboardSummary(
    val totalStudents: Int = 0,
    val totalGroups: Int = 0,
    val totalLectures: Int = 0,
    val todayPresent: Int = 0,
    val todayAbsent: Int = 0,
    val todayExcused: Int = 0,
    val overallAttendancePercent: Double = 0.0,
    val recentGroups: List<ClassGroupEntity> = emptyList(),
    val recentLectures: List<Pair<LectureEntity, ClassGroupEntity?>> = emptyList()
)

data class SheetMappingConfig(
    val sheetIndex: Int,
    val sheetName: String,
    val nameColumnIndex: Int,
    val numberColumnIndex: Int?,
    val targetMode: SheetTargetMode = SheetTargetMode.CREATE_NEW_GROUP,
    val existingGroupId: String? = null,
    val stage: Int = 1,
    val groupName: String = "",
    val subjectName: String = "",
    val studyType: String = "صباحي",
    val candidates: List<SheetImportCandidate> = emptyList()
)

enum class SheetTargetMode { CREATE_NEW_GROUP, EXISTING_GROUP, SKIP }

data class ExcelImportUiState(
    val isLoading: Boolean = false,
    val spreadsheet: ParsedSpreadsheet? = null,
    val autoCreateGroupPerSheet: Boolean = true,
    val sheetConfigs: List<SheetMappingConfig> = emptyList(),
    val errorMessage: String? = null,
    val importResultMessage: String? = null
)

class MainAttendanceViewModel(
    private val repository: AttendanceRepository,
    private val currentUserId: String,
    private val currentUserEmail: String?,
    private val currentUserDisplayName: String?
) : ViewModel() {

    val preferences: StateFlow<AppPreferences> = repository.preferences.preferencesFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), AppPreferences())

    val groups: StateFlow<List<ClassGroupEntity>> = repository.observeGroups(currentUserId)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val institutions: StateFlow<List<InstitutionEntity>> = repository.observeInstitutions(currentUserId)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val allStudents = repository.observeAllStudents(currentUserId)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val allLectures = repository.observeAllLectures(currentUserId)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val allAttendance = repository.observeAllAttendance(currentUserId)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val activeGroup: StateFlow<ClassGroupEntity?> = combine(groups, preferences) { list, prefs ->
        val nonArchived = list.filter { !it.isArchived }
        list.firstOrNull { it.id == prefs.activeGroupId }
            ?: nonArchived.firstOrNull()
            ?: list.firstOrNull()
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    @OptIn(ExperimentalCoroutinesApi::class)
    val activeStudents: StateFlow<List<StudentEntity>> = activeGroup
        .flatMapLatest { g -> if (g == null) flowOf(emptyList()) else repository.observeStudentsForGroup(g.id) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    @OptIn(ExperimentalCoroutinesApi::class)
    val activeLectures: StateFlow<List<LectureEntity>> = activeGroup
        .flatMapLatest { g -> if (g == null) flowOf(emptyList()) else repository.observeLecturesForGroup(g.id) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    @OptIn(ExperimentalCoroutinesApi::class)
    val activeAttendance: StateFlow<List<AttendanceEntity>> = activeGroup
        .flatMapLatest { g -> if (g == null) flowOf(emptyList()) else repository.observeAttendanceForGroup(g.id) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    @OptIn(ExperimentalCoroutinesApi::class)
    val activeAuditLogs: StateFlow<List<AuditLogEntity>> = activeGroup
        .flatMapLatest { g -> if (g == null) flowOf(emptyList()) else repository.observeAuditLogs(g.id) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    @OptIn(ExperimentalCoroutinesApi::class)
    val activeBonusEvents: StateFlow<List<StudentBonusEventEntity>> = activeGroup
        .flatMapLatest { g -> if (g == null) flowOf(emptyList()) else repository.observeBonusEventsForGroup(g.id) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val allScheduleSlots: StateFlow<List<ScheduleSlotEntity>> = repository.observeAllScheduleSlots(currentUserId)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val todayScheduleSlots: StateFlow<List<Pair<ScheduleSlotEntity, ClassGroupEntity>>> = combine(
        allScheduleSlots,
        groups
    ) { slots, grpList ->
        val todayCode = AcademicDayOfWeek.today().code
        val grpMap = grpList.filter { !it.isArchived }.associateBy { it.id }
        slots
            .filter { it.dayOfWeek == todayCode }
            .mapNotNull { slot -> grpMap[slot.classId]?.let { g -> slot to g } }
            .sortedBy { (slot, _) -> slot.startHour * 60 + slot.startMinute }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val dashboardSummary: StateFlow<DashboardSummary> = combine(
        groups,
        allStudents,
        allLectures,
        allAttendance
    ) { grpList, stuList, lecList, attList ->
        val activeGroups = grpList.filter { !it.isArchived }
        val activeStus = stuList.filter { it.isActive }
        val today = AttendanceRepository.todayFormatted()
        val todayLecIds = lecList.filter { it.lectureDate == today }.map { it.id }.toSet()
        val todayAtt = attList.filter { it.lectureId in todayLecIds }
        val todayP = todayAtt.count { it.status == "P" }
        val todayA = todayAtt.count { it.status == "A" }
        val todayE = todayAtt.count { it.status == "E" }

        val countedLecIds = lecList.filter { it.isCounted }.map { it.id }.toSet()
        val countedAtt = attList.filter { it.lectureId in countedLecIds }
        val pAll = countedAtt.count { it.status == "P" }
        val aAll = countedAtt.count { it.status == "A" }
        val overallPct = if (pAll + aAll > 0) {
            AttendanceCalculator.roundOneDecimal((pAll.toDouble() / (pAll + aAll)) * 100.0)
        } else 0.0

        val groupMap = grpList.associateBy { it.id }
        val recentLecs = lecList.take(5).map { it to groupMap[it.classId] }

        DashboardSummary(
            totalStudents = activeStus.size,
            totalGroups = activeGroups.size,
            totalLectures = lecList.size,
            todayPresent = todayP,
            todayAbsent = todayA,
            todayExcused = todayE,
            overallAttendancePercent = overallPct,
            recentGroups = activeGroups.take(4),
            recentLectures = recentLecs
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), DashboardSummary())

    val activeStudentCalculations: StateFlow<Map<String, StudentCalculationResult>> = combine(
        activeGroup,
        activeStudents,
        activeLectures,
        activeAttendance
    ) { group, students, lectures, attendance ->
        if (group == null) return@combine emptyMap()
        computeStudentResults(group, students, lectures, attendance)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyMap())

    val activeLectureCalculations: StateFlow<Map<String, LectureCalculationResult>> = combine(
        activeStudents,
        activeLectures,
        activeAttendance
    ) { students, lectures, attendance ->
        val activeStus = students.filter { it.isActive }
        val map = attendance.associateBy { "${it.lectureId}_${it.studentId}" }
        lectures.associate { lec ->
            val statuses = activeStus.map { s -> AttendanceStatus.fromCode(map["${lec.id}_${s.id}"]?.status) }
            lec.id to AttendanceCalculator.calculateLecture(lec.id, statuses)
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyMap())

    val activeGroupCalculation: StateFlow<GroupCalculationResult> = combine(
        activeGroup,
        activeLectures,
        activeStudentCalculations
    ) { group, lectures, studentCalcs ->
        val countedCount = lectures.count { it.isCounted }
        val policy = ExcusedPolicy.fromKey(group?.excusedPolicy)
        AttendanceCalculator.calculateGroup(studentCalcs.values.toList(), countedCount, policy)
    }.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        AttendanceCalculator.calculateGroup(emptyList(), 0, ExcusedPolicy.EXCLUDE)
    )

    private val _selectedLectureId = MutableStateFlow<String?>(null)
    val selectedLectureId: StateFlow<String?> = _selectedLectureId.asStateFlow()

    private val _savedIndicatorVisible = MutableStateFlow(false)
    val savedIndicatorVisible: StateFlow<Boolean> = _savedIndicatorVisible.asStateFlow()

    private val _toastMessage = MutableStateFlow<String?>(null)
    val toastMessage: StateFlow<String?> = _toastMessage.asStateFlow()

    private val _excelImportState = MutableStateFlow(ExcelImportUiState())
    val excelImportState: StateFlow<ExcelImportUiState> = _excelImportState.asStateFlow()

    init {
        viewModelScope.launch {
            val prefs = repository.preferences
            prefs.updatePreferences { cur ->
                if (cur.teacherName.isBlank() && !currentUserDisplayName.isNullOrBlank()) {
                    cur.copy(teacherName = currentUserDisplayName)
                } else cur
            }
        }
    }

    fun selectActiveGroup(groupId: String) {
        viewModelScope.launch {
            repository.touchGroupOpened(groupId)
            _selectedLectureId.value = null
        }
    }

    fun selectLecture(lectureId: String?) {
        _selectedLectureId.value = lectureId
    }

    fun clearToast() {
        _toastMessage.value = null
    }

    fun showMessage(msg: String) {
        _toastMessage.value = msg
    }

    fun computeStudentResults(
        group: ClassGroupEntity,
        students: List<StudentEntity>,
        lectures: List<LectureEntity>,
        attendance: List<AttendanceEntity>
    ): Map<String, StudentCalculationResult> {
        val countedLectures = lectures.filter { it.isCounted }
        val policy = ExcusedPolicy.fromKey(group.excusedPolicy)
        val rounding = RoundingMode.fromKey(group.roundingMode)
        val recordMap = attendance.associateBy { "${it.lectureId}_${it.studentId}" }

        return students.filter { it.isActive }.associate { student ->
            val statuses = countedLectures.map { lec ->
                AttendanceStatus.fromCode(recordMap["${lec.id}_${student.id}"]?.status)
            }
            student.id to AttendanceCalculator.calculateStudent(
                studentId = student.id,
                statusesForCountedLectures = statuses,
                maxGrade = group.maxGrade,
                excusedPolicy = policy,
                roundingMode = rounding,
                warningThresholdPercent = group.warningThreshold,
                bonusPoints = student.bonusPoints,
                capBonusAtMaxGrade = group.capBonusAtMaxGrade
            )
        }
    }

    // --- Group Operations ---
    fun saveGroup(
        editingGroup: ClassGroupEntity?,
        universityName: String,
        collegeName: String,
        departmentName: String,
        groupName: String,
        studyType: String,
        stage: Int,
        section: String,
        subjectName: String,
        teacherName: String,
        academicYear: String,
        semester: String,
        maxGrade: Double,
        plannedLectures: Int,
        excusedPolicy: String,
        roundingMode: String,
        warningThreshold: Double,
        capBonusAtMaxGrade: Boolean = true
    ) {
        viewModelScope.launch {
            val now = System.currentTimeMillis()
            val entity = if (editingGroup == null) {
                ClassGroupEntity(
                    id = "grp_${UUID.randomUUID().toString().replace("-", "").take(16)}",
                    teacherId = currentUserId,
                    institutionId = institutions.value.firstOrNull()?.id ?: "default_inst",
                    universityName = universityName.trim().ifBlank { "الجامعة" },
                    collegeName = collegeName.trim().ifBlank { "الكلية" },
                    departmentName = departmentName.trim().ifBlank { "القسم" },
                    groupName = groupName.trim().ifBlank { "المرحلة $stage - $section".trim(' ', '-') },
                    studyType = studyType,
                    stage = stage.coerceIn(1, 6),
                    section = section.trim(),
                    subjectName = subjectName.trim(),
                    teacherName = teacherName.trim(),
                    academicYear = academicYear.trim(),
                    semester = semester,
                    maxGrade = maxGrade.coerceIn(1.0, 1000.0),
                    plannedLectures = plannedLectures.coerceIn(0, 500),
                    excusedPolicy = excusedPolicy,
                    roundingMode = roundingMode,
                    warningThreshold = warningThreshold.coerceIn(0.0, 100.0),
                    capBonusAtMaxGrade = capBonusAtMaxGrade,
                    createdAtMillis = now,
                    updatedAtMillis = now
                )
            } else {
                editingGroup.copy(
                    universityName = universityName.trim().ifBlank { "الجامعة" },
                    collegeName = collegeName.trim().ifBlank { "الكلية" },
                    departmentName = departmentName.trim().ifBlank { "القسم" },
                    groupName = groupName.trim(),
                    studyType = studyType,
                    stage = stage.coerceIn(1, 6),
                    section = section.trim(),
                    subjectName = subjectName.trim(),
                    teacherName = teacherName.trim(),
                    academicYear = academicYear.trim(),
                    semester = semester,
                    maxGrade = maxGrade.coerceIn(1.0, 1000.0),
                    plannedLectures = plannedLectures.coerceIn(0, 500),
                    excusedPolicy = excusedPolicy,
                    roundingMode = roundingMode,
                    warningThreshold = warningThreshold.coerceIn(0.0, 100.0),
                    capBonusAtMaxGrade = capBonusAtMaxGrade
                )
            }
            repository.createOrUpdateGroup(entity)
            // Also persist default institution metadata for future groups
            repository.preferences.updatePreferences {
                it.copy(
                    defaultUniversity = entity.universityName,
                    defaultCollege = entity.collegeName,
                    defaultDepartment = entity.departmentName,
                    teacherName = entity.teacherName
                )
            }
            _toastMessage.value = if (editingGroup == null) "تم إنشاء الكروب بنجاح" else "تم تحديث بيانات الكروب"
        }
    }

    fun toggleGroupPin(group: ClassGroupEntity) {
        viewModelScope.launch {
            repository.createOrUpdateGroup(group.copy(isPinned = !group.isPinned))
        }
    }

    fun toggleGroupArchive(group: ClassGroupEntity) {
        viewModelScope.launch {
            repository.createOrUpdateGroup(group.copy(isArchived = !group.isArchived))
            _toastMessage.value = if (!group.isArchived) "تمت أرشفة الكروب" else "تمت استعادة الكروب من الأرشيف"
        }
    }

    fun duplicateGroup(group: ClassGroupEntity, newName: String, newYear: String, newSemester: String) {
        viewModelScope.launch {
            repository.duplicateGroupWithStudents(group, newName, newYear, newSemester)
            _toastMessage.value = "تم نسخ الكروب مع جميع طلبته"
        }
    }

    fun deleteGroup(group: ClassGroupEntity) {
        viewModelScope.launch {
            repository.deleteGroup(group)
            _toastMessage.value = "تم حذف الكروب"
        }
    }

    // --- Student Operations ---
    fun addStudent(classId: String, fullName: String, studentNumber: String?) {
        if (fullName.isBlank()) return
        viewModelScope.launch {
            repository.addStudent(currentUserId, classId, fullName, studentNumber)
            _toastMessage.value = "تمت إضافة الطالب"
        }
    }

    fun addStudentsBatch(classId: String, multilineNames: String) {
        val names = multilineNames.lines().map { it.trim() }.filter { it.isNotBlank() }
        if (names.isEmpty()) return
        viewModelScope.launch {
            val added = repository.addStudentsBatch(currentUserId, classId, names)
            _toastMessage.value = "تمت إضافة $added طالب (تم تجاهل المكرر)"
        }
    }

    fun updateStudent(student: StudentEntity) {
        viewModelScope.launch {
            repository.updateStudent(student)
            _toastMessage.value = "تم تحديث بيانات الطالب"
        }
    }

    fun deleteStudent(student: StudentEntity) {
        viewModelScope.launch {
            repository.deleteStudent(student)
            _toastMessage.value = "تم حذف الطالب"
        }
    }

    fun reorderStudentsAlphabetically(classId: String) {
        viewModelScope.launch {
            repository.reorderStudentsAlphabetically(currentUserId, classId)
            _toastMessage.value = "تم ترتيب الطلبة أبجدياً"
        }
    }

    fun moveStudentOrder(classId: String, studentId: String, moveUp: Boolean) {
        viewModelScope.launch {
            repository.moveStudentOrder(currentUserId, classId, studentId, moveUp)
        }
    }

    fun adjustStudentBonus(
        classId: String,
        student: StudentEntity,
        delta: Double,
        isParticipation: Boolean,
        reason: String,
        lectureId: String? = null
    ) {
        viewModelScope.launch {
            repository.adjustStudentBonus(
                teacherId = currentUserId,
                classId = classId,
                studentId = student.id,
                delta = delta,
                isParticipation = isParticipation,
                reason = reason,
                lectureId = lectureId
            )
            val sign = if (delta >= 0) "+" else ""
            _toastMessage.value = "تم تسجيل $sign$delta بونص لـ ${student.fullName}"
        }
    }

    fun updateStudentNote(student: StudentEntity, note: String) {
        viewModelScope.launch {
            repository.updateStudentNote(student.id, note)
            _toastMessage.value = "تم حفظ ملاحظة الطالب"
        }
    }

    // --- Weekly Schedule & Reminders ---
    fun saveScheduleSlot(
        context: Context,
        editingSlot: ScheduleSlotEntity?,
        classId: String,
        dayOfWeek: Int,
        startHour: Int,
        startMinute: Int,
        durationMinutes: Int,
        roomOrHall: String,
        reminderEnabled: Boolean,
        reminderMinutesBefore: Int
    ) {
        viewModelScope.launch {
            val now = System.currentTimeMillis()
            val slot = ScheduleSlotEntity(
                id = editingSlot?.id ?: "sch_${UUID.randomUUID().toString().replace("-", "").take(16)}",
                teacherId = currentUserId,
                classId = classId,
                dayOfWeek = dayOfWeek.coerceIn(1, 7),
                startHour = startHour.coerceIn(0, 23),
                startMinute = startMinute.coerceIn(0, 59),
                durationMinutes = durationMinutes.coerceIn(15, 360),
                roomOrHall = roomOrHall.trim(),
                reminderEnabled = reminderEnabled,
                reminderMinutesBefore = reminderMinutesBefore.coerceIn(5, 180),
                createdAtMillis = editingSlot?.createdAtMillis ?: now,
                updatedAtMillis = now
            )
            repository.upsertScheduleSlot(slot)
            val grp = groups.value.firstOrNull { it.id == classId }
            if (slot.reminderEnabled) {
                LectureReminderScheduler.scheduleSlot(context.applicationContext, slot, grp)
            } else {
                LectureReminderScheduler.cancelSlot(context.applicationContext, slot.id)
            }
            _toastMessage.value = if (editingSlot == null) "تمت إضافة موعد المحاضرة" else "تم تحديث موعد المحاضرة"
        }
    }

    fun toggleScheduleSlotReminder(context: Context, slot: ScheduleSlotEntity, enabled: Boolean) {
        viewModelScope.launch {
            val updated = slot.copy(reminderEnabled = enabled)
            repository.upsertScheduleSlot(updated)
            val grp = groups.value.firstOrNull { it.id == slot.classId }
            if (enabled) {
                LectureReminderScheduler.scheduleSlot(context.applicationContext, updated, grp)
                _toastMessage.value = "تم تفعيل التذكير قبل المحاضرة بـ ${updated.reminderMinutesBefore} دقيقة"
            } else {
                LectureReminderScheduler.cancelSlot(context.applicationContext, updated.id)
                _toastMessage.value = "تم إيقاف التذكير لهذه الحصة"
            }
        }
    }

    fun deleteScheduleSlot(context: Context, slot: ScheduleSlotEntity) {
        viewModelScope.launch {
            LectureReminderScheduler.cancelSlot(context.applicationContext, slot.id)
            repository.deleteScheduleSlot(slot.id)
            _toastMessage.value = "تم حذف الحصة من الجدول"
        }
    }

    fun openScheduledClassAndEnsureTodayLecture(groupId: String, onReady: () -> Unit) {
        viewModelScope.launch {
            repository.touchGroupOpened(groupId)
            val lec = repository.ensureTodayLectureForGroup(currentUserId, groupId)
            _selectedLectureId.value = lec.id
            onReady()
        }
    }

    // --- Lecture Operations ---
    fun createLecture(classId: String, number: Int, title: String, date: String, notes: String, isCounted: Boolean) {
        viewModelScope.launch {
            val lec = repository.createLecture(currentUserId, classId, number, title, date, notes, isCounted)
            _selectedLectureId.value = lec.id
            _toastMessage.value = "تمت إضافة المحاضرة رقم ${lec.lectureNumber}"
        }
    }

    fun updateLecture(lecture: LectureEntity) {
        viewModelScope.launch {
            repository.updateLecture(lecture)
            _toastMessage.value = "تم تحديث المحاضرة"
        }
    }

    fun deleteLecture(lecture: LectureEntity) {
        viewModelScope.launch {
            if (_selectedLectureId.value == lecture.id) _selectedLectureId.value = null
            repository.deleteLecture(lecture)
            _toastMessage.value = "تم حذف المحاضرة"
        }
    }

    fun duplicateLecture(lecture: LectureEntity) {
        viewModelScope.launch {
            val nextNum = (activeLectures.value.maxOfOrNull { it.lectureNumber } ?: 0) + 1
            repository.duplicateLecture(lecture, nextNum, AttendanceRepository.todayFormatted())
            _toastMessage.value = "تم نسخ المحاضرة"
        }
    }

    // --- Attendance Operations ---
    fun cycleStudentAttendance(classId: String, lectureId: String, student: StudentEntity, currentStatus: AttendanceStatus?) {
        val next = AttendanceStatus.nextInCycle(currentStatus)
        setStudentAttendance(classId, lectureId, student, next, note = null)
    }

    fun setStudentAttendance(
        classId: String,
        lectureId: String,
        student: StudentEntity,
        newStatus: AttendanceStatus?,
        note: String?
    ) {
        viewModelScope.launch {
            repository.setAttendanceStatus(
                teacherId = currentUserId,
                classId = classId,
                lectureId = lectureId,
                student = student,
                newStatus = newStatus,
                note = note,
                changedByEmail = currentUserEmail
            )
            flashSavedIndicator()
        }
    }

    fun markBatchAttendance(
        classId: String,
        lectureId: String,
        students: List<StudentEntity>,
        status: AttendanceStatus?,
        note: String? = null
    ) {
        if (students.isEmpty()) return
        viewModelScope.launch {
            repository.setBatchAttendanceStatus(
                teacherId = currentUserId,
                classId = classId,
                lectureId = lectureId,
                students = students,
                status = status,
                note = note,
                changedByEmail = currentUserEmail
            )
            flashSavedIndicator()
        }
    }

    fun markRemainingUnrecordedPresent(
        classId: String,
        lectureId: String,
        candidateStudents: List<StudentEntity>
    ) {
        val recordedStudentIds = activeAttendance.value
            .filter { it.lectureId == lectureId }
            .map { it.studentId }
            .toSet()
        val unrecorded = candidateStudents.filter { it.id !in recordedStudentIds }
        if (unrecorded.isEmpty()) {
            _toastMessage.value = "جميع الطلبة في القائمة مسجلون بالفعل"
            return
        }
        viewModelScope.launch {
            repository.setBatchAttendanceStatus(
                teacherId = currentUserId,
                classId = classId,
                lectureId = lectureId,
                students = unrecorded,
                status = AttendanceStatus.PRESENT,
                note = null,
                changedByEmail = currentUserEmail
            )
            flashSavedIndicator()
            _toastMessage.value = "تم تسجيل ${unrecorded.size} طالب غير مسجلين كـ حاضر"
        }
    }

    fun undoLastAttendance(classId: String) {
        viewModelScope.launch {
            val undone = repository.undoLastAttendanceChange(currentUserId, classId, currentUserEmail)
            if (undone != null) {
                flashSavedIndicator()
                _toastMessage.value = "تم التراجع عن تعديل: ${undone.studentName}"
            } else {
                _toastMessage.value = "لا يوجد تعديل للتراجع عنه"
            }
        }
    }

    fun canUndoAttendance(): Boolean = repository.canUndoAttendance()
    fun canUndoImport(): Boolean = repository.canUndoImport()

    private fun flashSavedIndicator() {
        viewModelScope.launch {
            _savedIndicatorVisible.value = true
            delay(1800)
            _savedIndicatorVisible.value = false
        }
    }

    // --- Excel Import Wizard Operations ---
    fun loadExcelFile(context: Context, uri: Uri) {
        viewModelScope.launch {
            _excelImportState.value = ExcelImportUiState(isLoading = true)
            val result = SpreadsheetImporter.parseUri(context, uri)
            result.fold(
                onSuccess = { parsed ->
                    val curGroup = activeGroup.value
                    val existingNames = if (curGroup != null) {
                        repository.localDb.studentDao().getStudentsForGroup(curGroup.id).map { it.fullName }
                    } else emptyList()

                    val singleSheet = parsed.sheets.size == 1
                    val configs = parsed.sheets.mapIndexed { idx, sheet ->
                        val defaultTarget = if (singleSheet && curGroup != null) {
                            SheetTargetMode.EXISTING_GROUP
                        } else {
                            SheetTargetMode.CREATE_NEW_GROUP
                        }
                        val targetGroupNames = if (defaultTarget == SheetTargetMode.EXISTING_GROUP) existingNames else emptyList()
                        SheetMappingConfig(
                            sheetIndex = idx,
                            sheetName = sheet.sheetName,
                            nameColumnIndex = sheet.detectedNameColumnIndex,
                            numberColumnIndex = sheet.detectedNumberColumnIndex,
                            targetMode = defaultTarget,
                            existingGroupId = curGroup?.id,
                            stage = sheet.suggestedStage ?: (idx + 1).coerceIn(1, 6),
                            groupName = sheet.suggestedGroupName,
                            subjectName = curGroup?.subjectName ?: "",
                            studyType = curGroup?.studyType ?: "صباحي",
                            candidates = SpreadsheetImporter.extractCandidatesFromSheet(
                                sheet, sheet.detectedNameColumnIndex, sheet.detectedNumberColumnIndex, targetGroupNames
                            )
                        )
                    }
                    _excelImportState.value = ExcelImportUiState(
                        isLoading = false,
                        spreadsheet = parsed,
                        autoCreateGroupPerSheet = !singleSheet || curGroup == null,
                        sheetConfigs = configs
                    )
                },
                onFailure = { err ->
                    _excelImportState.value = ExcelImportUiState(
                        isLoading = false,
                        errorMessage = err.localizedMessage ?: "تعذر قراءة ملف Excel"
                    )
                }
            )
        }
    }

    fun toggleAutoCreateGroupPerSheet(enabled: Boolean) {
        val state = _excelImportState.value
        val parsed = state.spreadsheet ?: return
        viewModelScope.launch {
            val updated = state.sheetConfigs.map { cfg ->
                val mode = if (enabled) SheetTargetMode.CREATE_NEW_GROUP else {
                    if (activeGroup.value != null) SheetTargetMode.EXISTING_GROUP else SheetTargetMode.CREATE_NEW_GROUP
                }
                val existingNames = if (mode == SheetTargetMode.EXISTING_GROUP && cfg.existingGroupId != null) {
                    repository.localDb.studentDao().getStudentsForGroup(cfg.existingGroupId).map { it.fullName }
                } else emptyList()
                val sheet = parsed.sheets[cfg.sheetIndex]
                cfg.copy(
                    targetMode = mode,
                    existingGroupId = cfg.existingGroupId ?: activeGroup.value?.id,
                    candidates = SpreadsheetImporter.extractCandidatesFromSheet(
                        sheet, cfg.nameColumnIndex, cfg.numberColumnIndex, existingNames
                    )
                )
            }
            _excelImportState.value = state.copy(autoCreateGroupPerSheet = enabled, sheetConfigs = updated)
        }
    }

    fun updateSheetMapping(sheetIndex: Int, transform: (SheetMappingConfig) -> SheetMappingConfig) {
        val state = _excelImportState.value
        val parsed = state.spreadsheet ?: return
        viewModelScope.launch {
            val updated = state.sheetConfigs.map { cfg ->
                if (cfg.sheetIndex != sheetIndex) cfg else {
                    val next = transform(cfg)
                    val existingNames = if (next.targetMode == SheetTargetMode.EXISTING_GROUP && next.existingGroupId != null) {
                        repository.localDb.studentDao().getStudentsForGroup(next.existingGroupId).map { it.fullName }
                    } else emptyList()
                    val sheet = parsed.sheets[sheetIndex]
                    next.copy(
                        candidates = SpreadsheetImporter.extractCandidatesFromSheet(
                            sheet, next.nameColumnIndex, next.numberColumnIndex, existingNames
                        )
                    )
                }
            }
            _excelImportState.value = state.copy(sheetConfigs = updated)
        }
    }

    fun updateCandidateInSheet(sheetIndex: Int, rowIndex: Int, newName: String? = null, selected: Boolean? = null) {
        val state = _excelImportState.value
        val updated = state.sheetConfigs.map { cfg ->
            if (cfg.sheetIndex != sheetIndex) cfg else {
                cfg.copy(
                    candidates = cfg.candidates.map { c ->
                        if (c.rowIndex != rowIndex) c else c.copy(
                            fullName = newName ?: c.fullName,
                            isSelected = selected ?: c.isSelected,
                            isInvalid = (newName ?: c.fullName).isBlank()
                        )
                    }
                )
            }
        }
        _excelImportState.value = state.copy(sheetConfigs = updated)
    }

    fun commitExcelImport() {
        val state = _excelImportState.value
        if (state.sheetConfigs.isEmpty()) return
        viewModelScope.launch {
            val prefs = preferences.value
            val now = System.currentTimeMillis()
            val newGroups = mutableListOf<ClassGroupEntity>()
            val studentsToInsert = mutableListOf<StudentEntity>()
            val existingSeqTracker = mutableMapOf<String, Int>()
            val existingNormTracker = mutableMapOf<String, MutableSet<String>>()

            for (cfg in state.sheetConfigs) {
                if (cfg.targetMode == SheetTargetMode.SKIP) continue
                val selectedCandidates = cfg.candidates.filter { it.isSelected && it.fullName.isNotBlank() }
                if (selectedCandidates.isEmpty() && cfg.targetMode != SheetTargetMode.CREATE_NEW_GROUP) continue

                val targetGroupId: String
                if (cfg.targetMode == SheetTargetMode.CREATE_NEW_GROUP || cfg.existingGroupId == null) {
                    targetGroupId = "grp_${UUID.randomUUID().toString().replace("-", "").take(16)}"
                    newGroups.add(
                        ClassGroupEntity(
                            id = targetGroupId,
                            teacherId = currentUserId,
                            institutionId = institutions.value.firstOrNull()?.id ?: "default_inst",
                            universityName = prefs.defaultUniversity.ifBlank { "الجامعة" },
                            collegeName = prefs.defaultCollege.ifBlank { "الكلية" },
                            departmentName = prefs.defaultDepartment.ifBlank { "القسم" },
                            groupName = cfg.groupName.trim().ifBlank { cfg.sheetName },
                            studyType = cfg.studyType,
                            stage = cfg.stage.coerceIn(1, 6),
                            section = "",
                            subjectName = cfg.subjectName.trim().ifBlank { cfg.groupName.ifBlank { "مادة دراسية" } },
                            teacherName = prefs.teacherName.ifBlank { currentUserDisplayName ?: "التدريسي" },
                            academicYear = "2026-2027",
                            semester = "الأول",
                            maxGrade = prefs.defaultMaxGrade,
                            plannedLectures = 30,
                            excusedPolicy = prefs.defaultExcusedPolicy,
                            roundingMode = prefs.defaultRoundingMode,
                            warningThreshold = prefs.defaultWarningThreshold,
                            createdAtMillis = now,
                            updatedAtMillis = now
                        )
                    )
                    existingSeqTracker[targetGroupId] = 1
                    existingNormTracker[targetGroupId] = mutableSetOf()
                } else {
                    targetGroupId = cfg.existingGroupId
                    if (targetGroupId !in existingSeqTracker) {
                        val existing = repository.localDb.studentDao().getStudentsForGroup(targetGroupId)
                        existingSeqTracker[targetGroupId] = (existing.maxOfOrNull { it.sequenceNumber } ?: 0) + 1
                        existingNormTracker[targetGroupId] = existing.map { ArabicNormalizer.normalize(it.fullName) }.toMutableSet()
                    }
                }

                val norms = existingNormTracker[targetGroupId]!!
                var seq = existingSeqTracker[targetGroupId]!!
                for (cand in selectedCandidates) {
                    val norm = ArabicNormalizer.normalize(cand.fullName)
                    if (norm in norms) continue
                    norms.add(norm)
                    studentsToInsert.add(
                        StudentEntity(
                            id = "stu_${UUID.randomUUID().toString().replace("-", "").take(16)}",
                            teacherId = currentUserId,
                            classId = targetGroupId,
                            sequenceNumber = seq++,
                            fullName = cand.fullName.trim(),
                            studentNumber = cand.studentNumber,
                            isActive = true,
                            syncStatus = SyncState.PENDING_UPSERT,
                            createdAtMillis = now,
                            updatedAtMillis = now
                        )
                    )
                }
                existingSeqTracker[targetGroupId] = seq
            }

            repository.commitExcelImportTransaction(
                teacherId = currentUserId,
                newGroups = newGroups,
                studentsToInsert = studentsToInsert,
                description = "استيراد ${studentsToInsert.size} طالب في ${newGroups.size} كروب"
            )
            _excelImportState.value = ExcelImportUiState(
                importResultMessage = "تم استيراد ${studentsToInsert.size} طالب بنجاح" +
                    if (newGroups.isNotEmpty()) " وإنشاء ${newGroups.size} كروب جديد" else ""
            )
            _toastMessage.value = _excelImportState.value.importResultMessage
        }
    }

    fun resetExcelImport() {
        _excelImportState.value = ExcelImportUiState()
    }

    fun undoLastExcelImport() {
        viewModelScope.launch {
            if (repository.undoLastExcelImport(currentUserId)) {
                _toastMessage.value = "تم التراجع عن آخر عملية استيراد Excel"
            }
        }
    }

    // --- Settings, Sync & Department Reports ---
    fun updatePreferences(transform: (AppPreferences) -> AppPreferences) {
        viewModelScope.launch {
            repository.preferences.updatePreferences(transform)
        }
    }

    fun saveInstitutionWithLogo(context: Context, university: String, college: String, department: String, logoUri: Uri?) {
        viewModelScope.launch {
            var base64: String? = institutions.value.firstOrNull()?.logoBase64
            var savedUri: String? = institutions.value.firstOrNull()?.logoUri
            if (logoUri != null) {
                savedUri = logoUri.toString()
                base64 = withContext(Dispatchers.IO) {
                    runCatching {
                        context.contentResolver.openInputStream(logoUri)?.use { it.readBytes() }
                            ?.takeIf { it.size <= 140_000 }
                            ?.let { Base64.encodeToString(it, Base64.NO_WRAP) }
                    }.getOrNull()
                }
            }
            val curInst = institutions.value.firstOrNull()
            val inst = InstitutionEntity(
                id = curInst?.id ?: "inst_${currentUserId.take(12)}",
                teacherId = currentUserId,
                universityName = university.trim().ifBlank { "الجامعة" },
                collegeName = college.trim().ifBlank { "الكلية" },
                departmentName = department.trim().ifBlank { "القسم" },
                logoUri = savedUri,
                logoBase64 = base64
            )
            repository.saveInstitution(inst)
            repository.preferences.updatePreferences {
                it.copy(
                    defaultUniversity = inst.universityName,
                    defaultCollege = inst.collegeName,
                    defaultDepartment = inst.departmentName
                )
            }
            _toastMessage.value = "تم حفظ بيانات المؤسسة والشعار"
        }
    }

    suspend fun generateBackupJson(): String = repository.exportLocalBackupJson(currentUserId)

    fun restoreBackupJson(json: String) {
        viewModelScope.launch {
            repository.restoreLocalBackupJson(currentUserId, json).fold(
                onSuccess = { count -> _toastMessage.value = "تمت استعادة $count كروب بنجاح" },
                onFailure = { _toastMessage.value = "ملف النسخة الاحتياطية غير صالح" }
            )
        }
    }
}
