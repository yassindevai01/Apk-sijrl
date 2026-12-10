package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Assessment
import androidx.compose.material.icons.filled.FactCheck
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.Assessment
import androidx.compose.material.icons.outlined.FactCheck
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.data.AttendanceRepository
import com.example.data.ai.AttendanceVisionRepository
import com.example.data.local.AppDatabase
import com.example.data.local.PreferencesManager
import com.example.notifications.LectureReminderScheduler
import com.example.ui.components.ExportHostHandler
import com.example.ui.components.GroupFormDialog
import com.example.ui.screens.AiVisionDialog
import com.example.ui.screens.AttendanceScreen
import com.example.ui.screens.DashboardScreen
import com.example.ui.screens.ExcelImportDialog
import com.example.ui.screens.GroupsScreen
import com.example.ui.screens.LectureEditorDialog
import com.example.ui.screens.LecturesScreen
import com.example.ui.screens.ReportsScreen
import com.example.ui.screens.ScheduleScreen
import com.example.ui.screens.StudentsScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.theme.AttendanceTheme
import com.example.ui.theme.NavyBlue
import com.example.ui.viewmodel.AiVisionViewModel
import com.example.ui.viewmodel.ExportViewModel
import com.example.ui.viewmodel.MainAttendanceViewModel
import com.example.util.configureAppCheck
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

enum class BottomTab(
    val route: String,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
) {
    DASHBOARD("dashboard", "الرئيسية", Icons.Filled.Home, Icons.Outlined.Home),
    GROUPS("groups", "الكروبات", Icons.Filled.Groups, Icons.Outlined.Groups),
    ATTENDANCE("attendance", "الحضور", Icons.Filled.FactCheck, Icons.Outlined.FactCheck),
    REPORTS("reports", "التقارير", Icons.Filled.Assessment, Icons.Outlined.Assessment),
    SETTINGS("settings", "الإعدادات", Icons.Filled.Settings, Icons.Outlined.Settings)
}

enum class SubPage { NONE, STUDENTS, LECTURES, SCHEDULE }

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        configureAppCheck(this, intent)
        val openGroupId = intent?.getStringExtra(LectureReminderScheduler.EXTRA_OPEN_GROUP_ID)

        setContent {
            AttendanceAppRoot(initialOpenGroupId = openGroupId)
        }
    }
}

@Composable
private fun AttendanceAppRoot(initialOpenGroupId: String? = null) {
    val context = LocalContext.current
    val prefsManager = remember(context) { PreferencesManager(context.applicationContext) }
    val appPrefs by prefsManager.preferencesFlow.collectAsStateWithLifecycle(
        initialValue = com.example.data.local.AppPreferences()
    )
    val darkTheme = when (appPrefs.themeMode) {
        "dark" -> true
        "light" -> false
        else -> isSystemInDarkTheme()
    }

    AttendanceTheme(
        darkTheme = darkTheme,
        isRtl = appPrefs.languageCode != "en",
        textScale = appPrefs.textScale
    ) {
        LocalAppShell(initialOpenGroupId = initialOpenGroupId)
    }
}

@Composable
private fun LocalAppShell(initialOpenGroupId: String? = null) {
    val context = LocalContext.current
    val uid = AttendanceRepository.LOCAL_TEACHER_ID

    val mainVm: MainAttendanceViewModel = viewModel(
        key = "main_$uid",
        factory = viewModelFactory {
            initializer {
                val appCtx = context.applicationContext
                val db = AppDatabase.getInstance(appCtx)
                val prefs = PreferencesManager(appCtx)
                val repo = AttendanceRepository(db, prefs)
                MainAttendanceViewModel(repo, uid, null, null)
            }
        }
    )

    val aiVm: AiVisionViewModel = viewModel(
        key = "ai_$uid",
        factory = viewModelFactory {
            initializer {
                val appCtx = context.applicationContext
                val db = AppDatabase.getInstance(appCtx)
                val prefs = PreferencesManager(appCtx)
                val repo = AttendanceRepository(db, prefs)
                AiVisionViewModel(AttendanceVisionRepository(), repo, uid, null)
            }
        }
    )

    val exportVm: ExportViewModel = viewModel(key = "export_$uid")

    val preferences by mainVm.preferences.collectAsStateWithLifecycle()
    val groups by mainVm.groups.collectAsStateWithLifecycle()
    val institutions by mainVm.institutions.collectAsStateWithLifecycle()
    val activeGroup by mainVm.activeGroup.collectAsStateWithLifecycle()
    val activeStudents by mainVm.activeStudents.collectAsStateWithLifecycle()
    val activeLectures by mainVm.activeLectures.collectAsStateWithLifecycle()
    val activeAttendance by mainVm.activeAttendance.collectAsStateWithLifecycle()
    val dashboardSummary by mainVm.dashboardSummary.collectAsStateWithLifecycle()
    val studentCalcs by mainVm.activeStudentCalculations.collectAsStateWithLifecycle()
    val lectureCalcs by mainVm.activeLectureCalculations.collectAsStateWithLifecycle()
    val groupCalc by mainVm.activeGroupCalculation.collectAsStateWithLifecycle()
    val selectedLectureId by mainVm.selectedLectureId.collectAsStateWithLifecycle()
    val savedIndicator by mainVm.savedIndicatorVisible.collectAsStateWithLifecycle()
    val toastMsg by mainVm.toastMessage.collectAsStateWithLifecycle()
    val activeAuditLogs by mainVm.activeAuditLogs.collectAsStateWithLifecycle()
    val activeBonusEvents by mainVm.activeBonusEvents.collectAsStateWithLifecycle()
    val allScheduleSlots by mainVm.allScheduleSlots.collectAsStateWithLifecycle()
    val todayScheduleSlots by mainVm.todayScheduleSlots.collectAsStateWithLifecycle()
    val excelImportState by mainVm.excelImportState.collectAsStateWithLifecycle()
    val aiUiState by aiVm.uiState.collectAsStateWithLifecycle()
    val exportState by exportVm.state.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(toastMsg) {
        val msg = toastMsg
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            mainVm.clearToast()
        }
    }

    var currentTab by rememberSaveable { mutableStateOf(BottomTab.DASHBOARD) }
    var subPage by rememberSaveable { mutableStateOf(SubPage.NONE) }

    LaunchedEffect(Unit) {
        withContext(Dispatchers.IO) {
            runCatching { LectureReminderScheduler.rescheduleAllEnabled(context) }
        }
        if (!initialOpenGroupId.isNullOrBlank()) {
            mainVm.openScheduledClassAndEnsureTodayLecture(initialOpenGroupId) {
                subPage = SubPage.NONE
                currentTab = BottomTab.ATTENDANCE
            }
        }
    }
    var showCreateGroupDialog by remember { mutableStateOf(false) }
    var showQuickAddLectureDialog by remember { mutableStateOf(false) }
    var showExcelModal by remember { mutableStateOf(false) }
    var aiTargetLectureId by remember { mutableStateOf<String?>(null) }

    val activeInstitution = institutions.firstOrNull()
    val logoUriForReports = activeInstitution?.logoUri

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val isWideScreen = maxWidth >= 840.dp

        Scaffold(
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            snackbarHost = { SnackbarHost(snackbarHostState) },
            bottomBar = {
                if (!isWideScreen) {
                    MessengerBottomNavigationBar(
                        currentTab = currentTab,
                        onSelectTab = { tab ->
                            currentTab = tab
                            subPage = SubPage.NONE
                        }
                    )
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .statusBarsPadding()
            ) {
                if (isWideScreen) {
                    NavigationRail(
                        modifier = Modifier.fillMaxHeight(),
                        containerColor = MaterialTheme.colorScheme.surface
                    ) {
                        Spacer(Modifier.height(16.dp))
                        BottomTab.entries.forEach { tab ->
                            val selected = currentTab == tab && subPage == SubPage.NONE
                            NavigationRailItem(
                                selected = selected,
                                onClick = {
                                    currentTab = tab
                                    subPage = SubPage.NONE
                                },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = tab.label
                                    )
                                },
                                label = { Text(tab.label, style = MaterialTheme.typography.labelSmall) }
                            )
                        }
                    }
                }

                Box(
                    modifier = Modifier.weight(1f).fillMaxSize(),
                    contentAlignment = Alignment.TopCenter
                ) {
                    when {
                        subPage == SubPage.STUDENTS -> {
                            androidx.activity.compose.BackHandler { subPage = SubPage.NONE }
                            StudentsScreen(
                                activeGroup = activeGroup,
                                allGroups = groups,
                                students = activeStudents,
                                lectures = activeLectures,
                                attendance = activeAttendance,
                                bonusEvents = activeBonusEvents,
                                studentResults = studentCalcs,
                                onSelectGroup = mainVm::selectActiveGroup,
                                onTogglePinGroup = mainVm::toggleGroupPin,
                                onCreateNewGroup = { showCreateGroupDialog = true },
                                onAddStudent = mainVm::addStudent,
                                onAddStudentsBatch = mainVm::addStudentsBatch,
                                onUpdateStudent = mainVm::updateStudent,
                                onDeleteStudent = mainVm::deleteStudent,
                                onAdjustBonus = { stu, delta, isPart, reason ->
                                    val gId = activeGroup?.id ?: return@StudentsScreen
                                    mainVm.adjustStudentBonus(gId, stu, delta, isPart, reason, null)
                                },
                                onUpdateNote = mainVm::updateStudentNote,
                                onSortAlphabetically = mainVm::reorderStudentsAlphabetically,
                                onMoveOrder = mainVm::moveStudentOrder,
                                onOpenExcelImport = { showExcelModal = true },
                                onExportSingleStudentPdf = { stu, calc ->
                                    val g = activeGroup ?: return@StudentsScreen
                                    exportVm.exportSingleStudentPdf(
                                        context, g, stu, calc, activeLectures, activeAttendance,
                                        preferences.includeLogoInReports, logoUriForReports
                                    )
                                }
                            )
                        }
                        subPage == SubPage.LECTURES -> {
                            androidx.activity.compose.BackHandler { subPage = SubPage.NONE }
                            LecturesScreen(
                                activeGroup = activeGroup,
                                allGroups = groups,
                                lectures = activeLectures,
                                lectureCalculations = lectureCalcs,
                                onSelectGroup = mainVm::selectActiveGroup,
                                onTogglePinGroup = mainVm::toggleGroupPin,
                                onCreateNewGroup = { showCreateGroupDialog = true },
                                onCreateLecture = mainVm::createLecture,
                                onUpdateLecture = mainVm::updateLecture,
                                onDeleteLecture = mainVm::deleteLecture,
                                onDuplicateLecture = mainVm::duplicateLecture,
                                onOpenLectureAttendance = { lecId ->
                                    mainVm.selectLecture(lecId)
                                    subPage = SubPage.NONE
                                    currentTab = BottomTab.ATTENDANCE
                                },
                                onExportLecturePdf = { lec ->
                                    val g = activeGroup ?: return@LecturesScreen
                                    exportVm.exportLecturePdf(
                                        context, g, lec, activeStudents, activeAttendance,
                                        preferences.includeLogoInReports, logoUriForReports
                                    )
                                },
                                onExportLectureDocx = { lec ->
                                    val g = activeGroup ?: return@LecturesScreen
                                    exportVm.exportLectureDocx(context, g, lec, activeStudents, activeAttendance)
                                },
                                onExportBatchLectures = { selectedLecs, fmt, unified ->
                                    val g = activeGroup ?: return@LecturesScreen
                                    exportVm.exportBatchLectures(
                                        context, g, selectedLecs, activeStudents, activeAttendance,
                                        fmt, unified, preferences.includeLogoInReports, logoUriForReports
                                    )
                                }
                            )
                        }
                        subPage == SubPage.SCHEDULE -> {
                            androidx.activity.compose.BackHandler { subPage = SubPage.NONE }
                            ScheduleScreen(
                                slots = allScheduleSlots,
                                groups = groups,
                                activeGroupId = activeGroup?.id,
                                onSaveSlot = { editingSlot, classId, day, hour, minute, duration, room, reminderOn, leadMin ->
                                    mainVm.saveScheduleSlot(
                                        context, editingSlot, classId, day, hour, minute, duration, room, reminderOn, leadMin
                                    )
                                },
                                onToggleReminder = { slot, enable ->
                                    mainVm.toggleScheduleSlotReminder(context, slot, enable)
                                },
                                onDeleteSlot = { slot ->
                                    mainVm.deleteScheduleSlot(context, slot)
                                },
                                onStartRollCall = { groupId ->
                                    mainVm.openScheduledClassAndEnsureTodayLecture(groupId) {
                                        subPage = SubPage.NONE
                                        currentTab = BottomTab.ATTENDANCE
                                    }
                                },
                                onBack = { subPage = SubPage.NONE },
                                onNotifyPermissionDenied = {
                                    mainVm.showMessage("يرجى السماح بالإشعارات لتفعيل تذكير المحاضرات")
                                }
                            )
                        }
                        else -> when (currentTab) {
                            BottomTab.DASHBOARD -> DashboardScreen(
                                summary = dashboardSummary,
                                activeGroup = activeGroup,
                                preferences = preferences,
                                todaySchedule = todayScheduleSlots,
                                onSelectGroupAndOpenAttendance = { gId ->
                                    mainVm.selectActiveGroup(gId)
                                    currentTab = BottomTab.ATTENDANCE
                                },
                                onStartScheduledLecture = { gId ->
                                    mainVm.openScheduledClassAndEnsureTodayLecture(gId) {
                                        subPage = SubPage.NONE
                                        currentTab = BottomTab.ATTENDANCE
                                    }
                                },
                                onOpenScheduleClick = { subPage = SubPage.SCHEDULE },
                                onCreateGroupClick = { showCreateGroupDialog = true },
                                onAddLectureClick = {
                                    if (activeGroup == null) {
                                        showCreateGroupDialog = true
                                    } else {
                                        showQuickAddLectureDialog = true
                                    }
                                },
                                onImportExcelClick = { showExcelModal = true },
                                onOpenAttendanceClick = { currentTab = BottomTab.ATTENDANCE },
                                onOpenGroupsTab = { currentTab = BottomTab.GROUPS }
                            )
                            BottomTab.GROUPS -> GroupsScreen(
                                groups = groups,
                                activeGroupId = activeGroup?.id,
                                preferences = preferences,
                                onSelectGroup = mainVm::selectActiveGroup,
                                onSaveGroup = mainVm::saveGroup,
                                onTogglePin = mainVm::toggleGroupPin,
                                onToggleArchive = mainVm::toggleGroupArchive,
                                onDuplicateGroup = mainVm::duplicateGroup,
                                onDeleteGroup = mainVm::deleteGroup,
                                onOpenStudents = { gId ->
                                    mainVm.selectActiveGroup(gId)
                                    subPage = SubPage.STUDENTS
                                },
                                onOpenLectures = { gId ->
                                    mainVm.selectActiveGroup(gId)
                                    subPage = SubPage.LECTURES
                                },
                                onOpenAttendance = { gId ->
                                    mainVm.selectActiveGroup(gId)
                                    currentTab = BottomTab.ATTENDANCE
                                },
                                onOpenExcelImport = { showExcelModal = true },
                                onOpenSchedule = { subPage = SubPage.SCHEDULE }
                            )
                            BottomTab.ATTENDANCE -> AttendanceScreen(
                                activeGroup = activeGroup,
                                allGroups = groups,
                                students = activeStudents,
                                lectures = activeLectures,
                                attendance = activeAttendance,
                                auditLogs = activeAuditLogs,
                                studentResults = studentCalcs,
                                selectedLectureId = selectedLectureId,
                                savedIndicatorVisible = savedIndicator,
                                canUndo = mainVm.canUndoAttendance(),
                                textScale = preferences.textScale,
                                onUpdateTextScale = { scale ->
                                    mainVm.updatePreferences { it.copy(textScale = scale.coerceIn(0.85f, 1.45f)) }
                                },
                                onSelectGroup = mainVm::selectActiveGroup,
                                onTogglePinGroup = mainVm::toggleGroupPin,
                                onCreateNewGroup = { showCreateGroupDialog = true },
                                onSelectLecture = mainVm::selectLecture,
                                onCreateLecture = mainVm::createLecture,
                                onCycleCell = mainVm::cycleStudentAttendance,
                                onSetCellStatus = mainVm::setStudentAttendance,
                                onMarkBatch = mainVm::markBatchAttendance,
                                onMarkRemainingPresent = mainVm::markRemainingUnrecordedPresent,
                                onQuickParticipationBonus = { classId, lecId, stu ->
                                    mainVm.adjustStudentBonus(classId, stu, 1.0, true, "مشاركة", lecId)
                                },
                                onUndo = mainVm::undoLastAttendance,
                                onOpenAiVision = { lecId ->
                                    aiVm.reset()
                                    aiTargetLectureId = lecId
                                }
                            )
                            BottomTab.REPORTS -> ReportsScreen(
                                activeGroup = activeGroup,
                                allGroups = groups,
                                students = activeStudents,
                                lectures = activeLectures,
                                attendance = activeAttendance,
                                onSelectGroup = mainVm::selectActiveGroup,
                                onTogglePinGroup = mainVm::toggleGroupPin,
                                onCreateNewGroup = { showCreateGroupDialog = true },
                                onExportFullMatrixPdf = { unrecorded ->
                                    val g = activeGroup ?: return@ReportsScreen
                                    exportVm.exportFullMatrixPdf(
                                        context, g, activeStudents, activeLectures, activeAttendance,
                                        studentCalcs, preferences.includeLogoInReports, logoUriForReports, unrecorded
                                    )
                                },
                                onExportGradesPdf = { warnedOnly ->
                                    val g = activeGroup ?: return@ReportsScreen
                                    exportVm.exportGradesPdf(
                                        context, g, activeStudents, studentCalcs, warnedOnly,
                                        preferences.includeLogoInReports, logoUriForReports
                                    )
                                },
                                onExportGroupStatsPdf = {
                                    val g = activeGroup ?: return@ReportsScreen
                                    val lecPairs = activeLectures.mapNotNull { l -> lectureCalcs[l.id]?.let { l to it } }
                                    exportVm.exportGroupStatsPdf(
                                        context, g, groupCalc, lecPairs,
                                        preferences.includeLogoInReports, logoUriForReports
                                    )
                                },
                                onExportGradesDocx = {
                                    val g = activeGroup ?: return@ReportsScreen
                                    exportVm.exportGradesDocx(context, g, activeStudents, studentCalcs)
                                },
                                onExportXlsx = { type, unrecorded ->
                                    val g = activeGroup ?: return@ReportsScreen
                                    exportVm.exportFullXlsx(
                                        context, g, activeStudents, activeLectures, activeAttendance,
                                        studentCalcs, groupCalc, unrecorded, type
                                    )
                                },
                                onExportSingleStudentPdf = { stu, calc ->
                                    val g = activeGroup ?: return@ReportsScreen
                                    exportVm.exportSingleStudentPdf(
                                        context, g, stu, calc, activeLectures, activeAttendance,
                                        preferences.includeLogoInReports, logoUriForReports
                                    )
                                }
                            )
                            BottomTab.SETTINGS -> SettingsScreen(
                                preferences = preferences,
                                institution = activeInstitution,
                                onUpdatePreferences = mainVm::updatePreferences,
                                onSaveInstitution = { u, c, d, uri ->
                                    mainVm.saveInstitutionWithLogo(context, u, c, d, uri)
                                },
                                onGenerateBackupJson = mainVm::generateBackupJson,
                                onRestoreBackupJson = mainVm::restoreBackupJson
                            )
                        }
                    }
                }
            }
        }
    }

    if (showCreateGroupDialog) {
        GroupFormDialog(
            editingGroup = null,
            preferences = preferences,
            onDismiss = { showCreateGroupDialog = false },
            onSave = { univ, col, dept, gName, sType, stg, sec, subj, teach, yr, sem, maxG, plan, pol, rnd, warn, capBonus ->
                mainVm.saveGroup(null, univ, col, dept, gName, sType, stg, sec, subj, teach, yr, sem, maxG, plan, pol, rnd, warn, capBonus)
            }
        )
    }

    if (showQuickAddLectureDialog && activeGroup != null) {
        val g = activeGroup!!
        LectureEditorDialog(
            initial = null,
            nextNumber = (activeLectures.maxOfOrNull { it.lectureNumber } ?: 0) + 1,
            onDismiss = { showQuickAddLectureDialog = false },
            onSave = { num, title, date, notes, isCounted ->
                mainVm.createLecture(g.id, num, title, date, notes, isCounted)
                showQuickAddLectureDialog = false
                currentTab = BottomTab.ATTENDANCE
            }
        )
    }

    if (showExcelModal) {
        ExcelImportDialog(
            state = excelImportState,
            existingGroups = groups,
            canUndoImport = mainVm.canUndoImport(),
            onPickFile = { uri -> mainVm.loadExcelFile(context, uri) },
            onToggleAutoCreatePerSheet = mainVm::toggleAutoCreateGroupPerSheet,
            onUpdateSheetMapping = mainVm::updateSheetMapping,
            onUpdateCandidate = mainVm::updateCandidateInSheet,
            onCommitImport = {
                mainVm.commitExcelImport()
                showExcelModal = false
            },
            onUndoLastImport = {
                mainVm.undoLastExcelImport()
                showExcelModal = false
            },
            onDismiss = {
                mainVm.resetExcelImport()
                showExcelModal = false
            }
        )
    }

    aiTargetLectureId?.let { lecId ->
        val g = activeGroup
        if (g != null) {
            AiVisionDialog(
                state = aiUiState,
                groupStudents = activeStudents,
                onImageSelected = { uri -> aiVm.loadImage(context, uri) },
                onAnalyzeClicked = { aiVm.analyzeCurrentImage(activeStudents) },
                onUpdateRow = { rowId, stu, status, inc, note ->
                    aiVm.updateReviewRow(
                        rowId = rowId,
                        matchedStudent = stu,
                        status = status,
                        include = inc,
                        note = note
                    )
                },
                onConfirmCommit = {
                    aiVm.confirmAndSave(g.id, lecId) { summaryMsg ->
                        mainVm.showMessage(summaryMsg)
                        aiTargetLectureId = null
                    }
                },
                onDismiss = {
                    aiVm.reset()
                    aiTargetLectureId = null
                }
            )
        }
    }

    ExportHostHandler(
        exportState = exportState,
        onDismiss = exportVm::clear
    )
}

@Composable
private fun MessengerBottomNavigationBar(
    currentTab: BottomTab,
    onSelectTab: (BottomTab) -> Unit
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 10.dp, vertical = 6.dp)
            .shadow(10.dp, RoundedCornerShape(26.dp), spotColor = NavyBlue.copy(alpha = 0.18f)),
        shape = RoundedCornerShape(26.dp),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.38f))
    ) {
        NavigationBar(
            containerColor = Color.Transparent,
            tonalElevation = 0.dp,
            windowInsets = WindowInsets(0, 0, 0, 0),
            modifier = Modifier.heightIn(min = 70.dp)
        ) {
            BottomTab.entries.forEach { tab ->
                val selected = currentTab == tab
                NavigationBarItem(
                    selected = selected,
                    onClick = { onSelectTab(tab) },
                    modifier = Modifier.testTag("nav_tab_${tab.route}"),
                    icon = {
                        Icon(
                            imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                            contentDescription = tab.label,
                            modifier = Modifier.size(23.dp)
                        )
                    },
                    label = {
                        Text(
                            text = tab.label,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                            maxLines = 1
                        )
                    },
                    colors = NavigationBarItemDefaults.colors(
                        selectedIconColor = MaterialTheme.colorScheme.primary,
                        selectedTextColor = MaterialTheme.colorScheme.primary,
                        indicatorColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.75f),
                        unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                )
            }
        }
    }
}
