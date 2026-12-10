package com.example.ui.viewmodel

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.AttendanceRepository
import com.example.data.ai.AiExtractedRowReview
import com.example.data.ai.AiMatchState
import com.example.data.ai.AttendanceVisionRepository
import com.example.data.local.StudentEntity
import com.example.util.AttendanceStatus
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

sealed interface AiVisionUiState {
    data object Idle : AiVisionUiState
    data class PreviewReady(val bitmap: Bitmap) : AiVisionUiState
    data class Analyzing(val bitmap: Bitmap) : AiVisionUiState
    data class ReviewReady(
        val bitmap: Bitmap,
        val rows: List<AiExtractedRowReview>,
        val groupStudents: List<StudentEntity>
    ) : AiVisionUiState
    data class Error(val bitmap: Bitmap?, val message: String) : AiVisionUiState
}

class AiVisionViewModel(
    private val visionRepo: AttendanceVisionRepository,
    private val attendanceRepo: AttendanceRepository,
    private val currentUserId: String,
    private val currentUserEmail: String?
) : ViewModel() {

    private val _uiState = MutableStateFlow<AiVisionUiState>(AiVisionUiState.Idle)
    val uiState: StateFlow<AiVisionUiState> = _uiState.asStateFlow()

    private val _commitSummary = MutableStateFlow<String?>(null)
    val commitSummary: StateFlow<String?> = _commitSummary.asStateFlow()

    fun loadImage(context: Context, uri: Uri) {
        viewModelScope.launch {
            visionRepo.preprocessImageUri(context, uri).fold(
                onSuccess = { bmp -> _uiState.value = AiVisionUiState.PreviewReady(bmp) },
                onFailure = { err ->
                    _uiState.value = AiVisionUiState.Error(null, err.localizedMessage ?: "تعذر تحميل الصورة")
                }
            )
        }
    }

    fun analyzeCurrentImage(groupStudents: List<StudentEntity>) {
        val currentBitmap = when (val st = _uiState.value) {
            is AiVisionUiState.PreviewReady -> st.bitmap
            is AiVisionUiState.Error -> st.bitmap
            is AiVisionUiState.ReviewReady -> st.bitmap
            else -> null
        } ?: return

        viewModelScope.launch {
            _uiState.value = AiVisionUiState.Analyzing(currentBitmap)
            visionRepo.analyzeAttendanceSheet(currentBitmap, groupStudents).fold(
                onSuccess = { rows ->
                    _uiState.value = AiVisionUiState.ReviewReady(currentBitmap, rows, groupStudents)
                },
                onFailure = { err ->
                    _uiState.value = AiVisionUiState.Error(
                        bitmap = currentBitmap,
                        message = err.localizedMessage ?: "تعذر تحليل الصورة بالذكاء الاصطناعي. تم الاحتفاظ بالصورة ويمكنك المحاولة مجدداً."
                    )
                }
            )
        }
    }

    fun updateReviewRow(
        rowId: Int,
        matchedStudent: StudentEntity? = null,
        clearStudentMatch: Boolean = false,
        status: AttendanceStatus? = null,
        clearStatus: Boolean = false,
        include: Boolean? = null,
        note: String? = null
    ) {
        val st = _uiState.value as? AiVisionUiState.ReviewReady ?: return
        val updatedRows = st.rows.map { row ->
            if (row.id != rowId) row else {
                val nextStudentId = when {
                    clearStudentMatch -> null
                    matchedStudent != null -> matchedStudent.id
                    else -> row.matchedStudentId
                }
                val nextStudentName = when {
                    clearStudentMatch -> null
                    matchedStudent != null -> matchedStudent.fullName
                    else -> row.matchedStudentName
                }
                val nextStatus = when {
                    clearStatus -> null
                    status != null -> status
                    else -> row.proposedStatus
                }
                val nextState = when {
                    nextStudentId == null -> AiMatchState.NOT_FOUND
                    nextStatus == null -> AiMatchState.UNCLEAR_MARK
                    matchedStudent != null -> AiMatchState.MATCHED
                    else -> row.matchState
                }
                row.copy(
                    matchedStudentId = nextStudentId,
                    matchedStudentName = nextStudentName,
                    confidence = if (matchedStudent != null) 100 else row.confidence,
                    proposedStatus = nextStatus,
                    matchState = nextState,
                    note = note ?: row.note,
                    includeOnCommit = include ?: (nextStudentId != null && nextStatus != null)
                )
            }
        }
        _uiState.value = st.copy(rows = updatedRows)
    }

    fun confirmAndSave(classId: String, lectureId: String, onDone: (String) -> Unit) {
        val st = _uiState.value as? AiVisionUiState.ReviewReady ?: return
        viewModelScope.launch {
            val studentMap = st.groupStudents.associateBy { it.id }
            var savedCount = 0
            for (row in st.rows) {
                if (!row.includeOnCommit) continue
                val student = row.matchedStudentId?.let { studentMap[it] } ?: continue
                val status = row.proposedStatus ?: continue
                attendanceRepo.setAttendanceStatus(
                    teacherId = currentUserId,
                    classId = classId,
                    lectureId = lectureId,
                    student = student,
                    newStatus = status,
                    note = row.note.takeIf { it.isNotBlank() },
                    changedByEmail = currentUserEmail,
                    recordUndo = false
                )
                savedCount++
            }
            val msg = "تم اعتماد وحفظ $savedCount حالة حضور في المحاضرة المحددة"
            _commitSummary.value = msg
            _uiState.value = AiVisionUiState.Idle
            onDone(msg)
        }
    }

    fun reset() {
        _uiState.value = AiVisionUiState.Idle
        _commitSummary.value = null
    }
}
