package com.example.ui.viewmodel

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.importexport.BatchExportManager
import com.example.data.importexport.BatchExportProgress
import com.example.data.importexport.BatchFormat
import com.example.data.importexport.DocxReportExporter
import com.example.data.importexport.PdfReportExporter
import com.example.data.importexport.XlsxReportExporter
import com.example.data.local.AttendanceEntity
import com.example.data.local.ClassGroupEntity
import com.example.data.local.LectureEntity
import com.example.data.local.StudentEntity
import com.example.util.GroupCalculationResult
import com.example.util.LectureCalculationResult
import com.example.util.StudentCalculationResult
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.io.File

data class ExportArtifact(
    val file: File,
    val mimeType: String,
    val title: String,
    val isPdf: Boolean
)

sealed interface ExportUiState {
    data object Idle : ExportUiState
    data class Running(val progress: BatchExportProgress) : ExportUiState
    data class Ready(val artifact: ExportArtifact, val unrecordedWarningCount: Int = 0) : ExportUiState
    data class Error(val message: String) : ExportUiState
}

class ExportViewModel : ViewModel() {

    private val _state = MutableStateFlow<ExportUiState>(ExportUiState.Idle)
    val state: StateFlow<ExportUiState> = _state.asStateFlow()

    fun clear() {
        _state.value = ExportUiState.Idle
    }

    private fun exportDir(context: Context): File =
        File(context.cacheDir, "exports").apply { mkdirs() }

    fun exportLecturePdf(
        context: Context,
        group: ClassGroupEntity,
        lecture: LectureEntity,
        students: List<StudentEntity>,
        attendance: List<AttendanceEntity>,
        includeLogo: Boolean,
        logoUri: String?,
        onShareOrPrint: ((ExportArtifact) -> Unit)? = null
    ) {
        viewModelScope.launch {
            _state.value = ExportUiState.Running(BatchExportProgress(0, 1, "جاري إنشاء ملف PDF..."))
            runCatching {
                val fileName = PdfReportExporter.buildSuggestedFileName(group, "pdf", "م${lecture.lectureNumber}")
                val file = File(exportDir(context), fileName)
                PdfReportExporter(context).exportLecturePdf(file, group, lecture, students, attendance, includeLogo, logoUri)
                val activeIds = students.filter { it.isActive }.map { it.id }.toSet()
                val recorded = attendance.count { it.lectureId == lecture.id && it.studentId in activeIds }
                val unrecorded = (activeIds.size - recorded).coerceAtLeast(0)
                ExportArtifact(file, "application/pdf", fileName, true) to unrecorded
            }.fold(
                onSuccess = { (artifact, warn) ->
                    _state.value = ExportUiState.Ready(artifact, warn)
                    onShareOrPrint?.invoke(artifact)
                },
                onFailure = { e -> _state.value = ExportUiState.Error(e.localizedMessage ?: "فشل إنشاء PDF") }
            )
        }
    }

    fun exportLectureDocx(
        context: Context,
        group: ClassGroupEntity,
        lecture: LectureEntity,
        students: List<StudentEntity>,
        attendance: List<AttendanceEntity>
    ) {
        viewModelScope.launch {
            _state.value = ExportUiState.Running(BatchExportProgress(0, 1, "جاري إنشاء ملف Word..."))
            runCatching {
                val fileName = PdfReportExporter.buildSuggestedFileName(group, "docx", "م${lecture.lectureNumber}")
                val file = File(exportDir(context), fileName)
                DocxReportExporter.exportLectureDocx(file, group, lecture, students, attendance)
                ExportArtifact(file, "application/vnd.openxmlformats-officedocument.wordprocessingml.document", fileName, false)
            }.fold(
                onSuccess = { _state.value = ExportUiState.Ready(it) },
                onFailure = { e -> _state.value = ExportUiState.Error(e.localizedMessage ?: "فشل إنشاء Word") }
            )
        }
    }

    fun exportFullMatrixPdf(
        context: Context,
        group: ClassGroupEntity,
        students: List<StudentEntity>,
        lectures: List<LectureEntity>,
        attendance: List<AttendanceEntity>,
        studentResults: Map<String, StudentCalculationResult>,
        includeLogo: Boolean,
        logoUri: String?,
        unrecordedCount: Int
    ) {
        viewModelScope.launch {
            _state.value = ExportUiState.Running(BatchExportProgress(0, 1, "جاري إنشاء سجل الحضور الكامل PDF..."))
            runCatching {
                val fileName = PdfReportExporter.buildSuggestedFileName(group, "pdf", "السجل_الكامل")
                val file = File(exportDir(context), fileName)
                PdfReportExporter(context).exportFullMatrixPdf(file, group, students, lectures, attendance, studentResults, includeLogo, logoUri)
                ExportArtifact(file, "application/pdf", fileName, true)
            }.fold(
                onSuccess = { _state.value = ExportUiState.Ready(it, unrecordedCount) },
                onFailure = { e -> _state.value = ExportUiState.Error(e.localizedMessage ?: "فشل التصدير") }
            )
        }
    }

    fun exportGradesPdf(
        context: Context,
        group: ClassGroupEntity,
        students: List<StudentEntity>,
        studentResults: Map<String, StudentCalculationResult>,
        warnedOnly: Boolean,
        includeLogo: Boolean,
        logoUri: String?
    ) {
        viewModelScope.launch {
            _state.value = ExportUiState.Running(BatchExportProgress(0, 1, "جاري إنشاء كشف PDF..."))
            runCatching {
                val suffix = if (warnedOnly) "المنذرين" else "الدرجات"
                val fileName = PdfReportExporter.buildSuggestedFileName(group, "pdf", suffix)
                val file = File(exportDir(context), fileName)
                PdfReportExporter(context).exportGradesOrWarnedPdf(file, group, students, studentResults, warnedOnly, includeLogo, logoUri)
                ExportArtifact(file, "application/pdf", fileName, true)
            }.fold(
                onSuccess = { _state.value = ExportUiState.Ready(it) },
                onFailure = { e -> _state.value = ExportUiState.Error(e.localizedMessage ?: "فشل التصدير") }
            )
        }
    }

    fun exportGroupStatsPdf(
        context: Context,
        group: ClassGroupEntity,
        groupStats: GroupCalculationResult,
        lectureStats: List<Pair<LectureEntity, LectureCalculationResult>>,
        includeLogo: Boolean,
        logoUri: String?
    ) {
        viewModelScope.launch {
            _state.value = ExportUiState.Running(BatchExportProgress(0, 1, "جاري إنشاء إحصائية الشعبة PDF..."))
            runCatching {
                val fileName = PdfReportExporter.buildSuggestedFileName(group, "pdf", "الإحصائية")
                val file = File(exportDir(context), fileName)
                PdfReportExporter(context).exportGroupStatisticsPdf(file, group, groupStats, lectureStats, includeLogo, logoUri)
                ExportArtifact(file, "application/pdf", fileName, true)
            }.fold(
                onSuccess = { _state.value = ExportUiState.Ready(it) },
                onFailure = { e -> _state.value = ExportUiState.Error(e.localizedMessage ?: "فشل التصدير") }
            )
        }
    }

    fun exportSingleStudentPdf(
        context: Context,
        group: ClassGroupEntity,
        student: StudentEntity,
        calc: StudentCalculationResult,
        lectures: List<LectureEntity>,
        attendance: List<AttendanceEntity>,
        includeLogo: Boolean,
        logoUri: String?
    ) {
        viewModelScope.launch {
            _state.value = ExportUiState.Running(BatchExportProgress(0, 1, "جاري إنشاء تقرير الطالب..."))
            runCatching {
                val fileName = PdfReportExporter.buildSuggestedFileName(group, "pdf", student.fullName.take(20))
                val file = File(exportDir(context), fileName)
                PdfReportExporter(context).exportSingleStudentPdf(file, group, student, calc, lectures, attendance, includeLogo, logoUri)
                ExportArtifact(file, "application/pdf", fileName, true)
            }.fold(
                onSuccess = { _state.value = ExportUiState.Ready(it) },
                onFailure = { e -> _state.value = ExportUiState.Error(e.localizedMessage ?: "فشل التصدير") }
            )
        }
    }

    fun exportGradesDocx(
        context: Context,
        group: ClassGroupEntity,
        students: List<StudentEntity>,
        studentResults: Map<String, StudentCalculationResult>
    ) {
        viewModelScope.launch {
            _state.value = ExportUiState.Running(BatchExportProgress(0, 1, "جاري إنشاء كشف Word..."))
            runCatching {
                val fileName = PdfReportExporter.buildSuggestedFileName(group, "docx", "الدرجات")
                val file = File(exportDir(context), fileName)
                DocxReportExporter.exportFullOrGradesDocx(file, group, students, studentResults)
                ExportArtifact(file, "application/vnd.openxmlformats-officedocument.wordprocessingml.document", fileName, false)
            }.fold(
                onSuccess = { _state.value = ExportUiState.Ready(it) },
                onFailure = { e -> _state.value = ExportUiState.Error(e.localizedMessage ?: "فشل التصدير") }
            )
        }
    }

    fun exportFullXlsx(
        context: Context,
        group: ClassGroupEntity,
        students: List<StudentEntity>,
        lectures: List<LectureEntity>,
        attendance: List<AttendanceEntity>,
        studentResults: Map<String, StudentCalculationResult>,
        groupStats: GroupCalculationResult,
        unrecordedCount: Int,
        reportType: String = "ALL" // ALL, MATRIX, GRADES, STATS, WARNED
    ) {
        viewModelScope.launch {
            _state.value = ExportUiState.Running(BatchExportProgress(0, 1, "جاري إنشاء ملف Excel (XLSX)..."))
            runCatching {
                val suffix = when (reportType) {
                    "MATRIX" -> "سجل_الحضور"
                    "GRADES" -> "الدرجات"
                    "STATS" -> "الإحصائية"
                    "WARNED" -> "المنذرين"
                    else -> "الشامل"
                }
                val fileName = PdfReportExporter.buildSuggestedFileName(group, "xlsx", suffix)
                val file = File(exportDir(context), fileName)
                when (reportType) {
                    "MATRIX" -> XlsxReportExporter.exportSingleReportWorkbook(
                        file, "سجل الحضور الكامل",
                        XlsxReportExporter.buildFullAttendanceSheetXml(group, students, lectures, attendance)
                    )
                    "GRADES" -> XlsxReportExporter.exportSingleReportWorkbook(
                        file, "كشف درجات الحضور",
                        XlsxReportExporter.buildGradesSheetXml(group, students, studentResults)
                    )
                    "STATS" -> XlsxReportExporter.exportSingleReportWorkbook(
                        file, "إحصائية الكروب",
                        XlsxReportExporter.buildGroupStatsSheetXml(group, groupStats)
                    )
                    "WARNED" -> XlsxReportExporter.exportSingleReportWorkbook(
                        file, "كشف المنذرين",
                        XlsxReportExporter.buildWarnedStudentsSheetXml(group, students, studentResults)
                    )
                    else -> XlsxReportExporter.exportFullWorkbook(
                        file, group, students, lectures, attendance, studentResults, groupStats
                    )
                }
                ExportArtifact(file, "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet", fileName, false)
            }.fold(
                onSuccess = { _state.value = ExportUiState.Ready(it, if (reportType in listOf("ALL", "MATRIX")) unrecordedCount else 0) },
                onFailure = { e -> _state.value = ExportUiState.Error(e.localizedMessage ?: "فشل إنشاء Excel") }
            )
        }
    }

    fun exportBatchLectures(
        context: Context,
        group: ClassGroupEntity,
        lectures: List<LectureEntity>,
        students: List<StudentEntity>,
        attendance: List<AttendanceEntity>,
        format: BatchFormat,
        unifiedPdf: Boolean,
        includeLogo: Boolean,
        logoUri: String?
    ) {
        if (lectures.isEmpty()) {
            _state.value = ExportUiState.Error("اختر محاضرة واحدة على الأقل للتصدير")
            return
        }
        viewModelScope.launch {
            _state.value = ExportUiState.Running(BatchExportProgress(0, lectures.size, "بدء التجهيز..."))
            runCatching {
                if (unifiedPdf) {
                    val fileName = PdfReportExporter.buildSuggestedFileName(group, "pdf", "جميع_المحاضرات")
                    val file = File(exportDir(context), fileName)
                    _state.value = ExportUiState.Running(BatchExportProgress(1, 1, "جاري دمج جميع المحاضرات في PDF موحد..."))
                    PdfReportExporter(context).exportUnifiedLecturesPdf(
                        file, group, lectures, students, attendance, includeLogo, logoUri
                    )
                    ExportArtifact(file, "application/pdf", fileName, true)
                } else {
                    val zip = BatchExportManager.exportLecturesAsZip(
                        context = context,
                        group = group,
                        lectures = lectures,
                        students = students,
                        attendanceRecords = attendance,
                        format = format,
                        includeLogo = includeLogo,
                        customLogoUri = logoUri,
                        onProgress = { p -> _state.value = ExportUiState.Running(p) }
                    )
                    ExportArtifact(zip, "application/zip", zip.name, false)
                }
            }.fold(
                onSuccess = { _state.value = ExportUiState.Ready(it) },
                onFailure = { e -> _state.value = ExportUiState.Error(e.localizedMessage ?: "فشل التصدير الدفعي") }
            )
        }
    }
}
