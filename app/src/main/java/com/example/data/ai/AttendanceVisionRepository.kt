package com.example.data.ai

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Matrix
import android.graphics.Paint
import android.media.ExifInterface
import android.net.Uri
import android.util.Log
import com.example.data.local.StudentEntity
import com.example.util.ArabicNormalizer
import com.example.util.AttendanceStatus
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import kotlin.math.max

enum class AiMatchState(val arabicLabel: String) {
    MATCHED("مطابق"),
    NEEDS_REVIEW("يحتاج مراجعة"),
    NOT_FOUND("غير موجود بالكروب"),
    DUPLICATE("اسم مكرر"),
    UNCLEAR_MARK("علامة غير واضحة")
}

data class AiExtractedRowReview(
    val id: Int,
    val extractedName: String,
    val extractedMarkRaw: String,
    val matchedStudentId: String?,
    val matchedStudentName: String?,
    val confidence: Int,
    val proposedStatus: AttendanceStatus?,
    val matchState: AiMatchState,
    val note: String = "",
    val includeOnCommit: Boolean
)

class AttendanceVisionRepository {

    private val responseSchema = Schema.obj(
        properties = mapOf(
            "rows" to Schema.array(
                items = Schema.obj(
                    properties = mapOf(
                        "studentName" to Schema.string(description = "Student full name written on the attendance sheet"),
                        "mark" to Schema.enumeration(
                            values = listOf("PRESENT", "ABSENT", "EXCUSED", "UNCLEAR"),
                            description = "Explicitly visible mark next to the student name. Use UNCLEAR if blank, smudged, or ambiguous."
                        ),
                        "rawMarkText" to Schema.string(description = "Literal symbol or word observed next to the name"),
                        "note" to Schema.string(description = "Optional excuse reason or note if written")
                    ),
                    optionalProperties = listOf("rawMarkText", "note")
                ),
                description = "All student rows visible in the attendance paper"
            )
        )
    )

    private fun buildConfig(level: ThinkingLevel) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = this@AttendanceVisionRepository.responseSchema
        maxOutputTokens = 8192
        thinkingConfig = thinkingConfig {
            thinkingLevel = level
        }
    }

    private val primaryModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-4-hydrogen",
            generationConfig = buildConfig(ThinkingLevel.LOW)
        )
    }

    private val fallbackModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = buildConfig(ThinkingLevel.MINIMAL)
        )
    }

    suspend fun preprocessImageUri(context: Context, uri: Uri): Result<Bitmap> = withContext(Dispatchers.IO) {
        try {
            val rawBytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                ?: return@withContext Result.failure(IllegalStateException("تعذر فتح الصورة المحددة"))

            val orientation = context.contentResolver.openInputStream(uri)?.use { stream ->
                runCatching {
                    ExifInterface(stream).getAttributeInt(
                        ExifInterface.TAG_ORIENTATION,
                        ExifInterface.ORIENTATION_NORMAL
                    )
                }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)
            } ?: ExifInterface.ORIENTATION_NORMAL

            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size, bounds)
            val maxDim = max(bounds.outWidth, bounds.outHeight)
            var sampleSize = 1
            while (maxDim / sampleSize > 1600) {
                sampleSize *= 2
            }

            val decoded = BitmapFactory.decodeByteArray(
                rawBytes,
                0,
                rawBytes.size,
                BitmapFactory.Options().apply { inSampleSize = sampleSize }
            ) ?: return@withContext Result.failure(IllegalStateException("تعذر فك ترميز الصورة"))

            val oriented = rotateIfNeeded(decoded, orientation)
            val enhanced = enhanceContrastForPaper(oriented)
            if (oriented !== decoded) decoded.recycle()
            if (enhanced !== oriented) oriented.recycle()
            Result.success(ensureUnderSizeLimit(enhanced))
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun analyzeAttendanceSheet(
        bitmap: Bitmap,
        groupStudents: List<StudentEntity>
    ): Result<List<AiExtractedRowReview>> {
        val candidates = groupStudents.filter { it.isActive }.map { it.id to it.fullName }
        val promptText = buildString {
            appendLine("أنت مساعد أكاديمي دقيق متخصص في قراءة سجلات حضور الطلبة الورقية باللغة العربية والإنجليزية.")
            appendLine("اقرأ جميع أسماء الطلبة الموجودة في الورقة وعلامات الحضور/الغياب/الإجازة الظاهرة بوضوح بجانب كل اسم.")
            appendLine("قواعد صارمة:")
            appendLine("1. لا تخمن أي علامة غير واضحة أو فارغة؛ استخدم UNCLEAR إذا كانت الخانة فارغة أو غير واضحة.")
            appendLine("2. لا تخترع أسماء غير مكتوبة في الصورة.")
            appendLine("3. تشمل علامات الحضور: ✓، صح، ح، P، حاضر. علامات الغياب: ✗، خطأ، غ، A، غائب. علامات الإجازة: مجاز، إجازة، E.")
            if (candidates.isNotEmpty()) {
                appendLine("للمساعدة في دقة قراءة الخط اليدوي فقط (دون افتراض وجود الطالب إن لم يكن في الصورة)، هذه قائمة طلبة الشعبة:")
                candidates.take(200).forEach { (_, name) -> appendLine("- $name") }
            }
        }

        return try {
            val jsonString = runWithFallback { model ->
                val prompt = content {
                    image(bitmap)
                    text(promptText)
                }
                val buffer = StringBuilder()
                model.generateContentStream(prompt).collect { chunk ->
                    buffer.append(chunk.text.orEmpty())
                }
                buffer.toString()
            }

            if (jsonString.isBlank()) {
                return Result.failure(IllegalStateException("لم يُرجع الذكاء الاصطناعي أي بيانات من الصورة"))
            }

            val rows = parseAndMatchResults(jsonString, candidates)
            Result.success(rows)
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "AI analysis timed out", e)
            Result.failure(IllegalStateException("انتهت مهلة تحليل الصورة. تم الاحتفاظ بالصورة ويمكنك إعادة المحاولة."))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "AI vision analysis failed", e)
            Result.failure(e)
        }
    }

    private fun parseAndMatchResults(
        jsonString: String,
        candidates: List<Pair<String, String>>
    ): List<AiExtractedRowReview> {
        val root = JSONObject(jsonString)
        val rowsArray = root.optJSONArray("rows") ?: return emptyList()
        val seenStudentIds = mutableSetOf<String>()
        val results = mutableListOf<AiExtractedRowReview>()

        for (i in 0 until rowsArray.length()) {
            val item = rowsArray.optJSONObject(i) ?: continue
            val extractedName = item.optString("studentName").trim()
            if (extractedName.isBlank()) continue
            val mark = item.optString("mark", "UNCLEAR").uppercase()
            val rawMarkText = item.optString("rawMarkText", "").trim()
            val note = item.optString("note", "").trim()

            val proposedStatus = when (mark) {
                "PRESENT" -> AttendanceStatus.PRESENT
                "ABSENT" -> AttendanceStatus.ABSENT
                "EXCUSED" -> AttendanceStatus.EXCUSED
                else -> null
            }

            val match = ArabicNormalizer.findBestStudentMatch(extractedName, candidates)
            val isDuplicate = match.studentId != null && !seenStudentIds.add(match.studentId)

            val matchState = when {
                match.studentId == null || match.confidence < 60 -> AiMatchState.NOT_FOUND
                isDuplicate -> AiMatchState.DUPLICATE
                proposedStatus == null -> AiMatchState.UNCLEAR_MARK
                match.confidence >= 88 -> AiMatchState.MATCHED
                else -> AiMatchState.NEEDS_REVIEW
            }

            val includeByDefault = matchState == AiMatchState.MATCHED && proposedStatus != null

            results.add(
                AiExtractedRowReview(
                    id = i + 1,
                    extractedName = extractedName,
                    extractedMarkRaw = rawMarkText.ifBlank { proposedStatus?.arabicLabel ?: "غير واضح" },
                    matchedStudentId = if (match.confidence >= 60) match.studentId else null,
                    matchedStudentName = if (match.confidence >= 60) match.studentName else null,
                    confidence = match.confidence,
                    proposedStatus = proposedStatus,
                    matchState = matchState,
                    note = note,
                    includeOnCommit = includeByDefault
                )
            )
        }
        return results
    }

    private suspend fun <T> runWithFallback(block: suspend (GenerativeModel) -> T): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primaryModel) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out; failing over to flash-lite", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) throw e
            Log.w(TAG, "Primary model transient error; failing over to flash-lite", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallbackModel) }
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) return true
        if (e is ServerException) {
            val msg = e.message.orEmpty().lowercase()
            if ("app check" in msg || NON_TRANSIENT_HTTP_REGEX.containsMatchIn(msg)) return false
            return TRANSIENT_HTTP_REGEX.containsMatchIn(msg) ||
                TRANSIENT_PHRASES.any { it in msg }
        }
        return false
    }

    private fun rotateIfNeeded(bitmap: Bitmap, orientation: Int): Bitmap {
        val degrees = when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> 90f
            ExifInterface.ORIENTATION_ROTATE_180 -> 180f
            ExifInterface.ORIENTATION_ROTATE_270 -> 270f
            else -> 0f
        }
        if (degrees == 0f) return bitmap
        val matrix = Matrix().apply { postRotate(degrees) }
        return Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
    }

    private fun enhanceContrastForPaper(src: Bitmap): Bitmap {
        val out = Bitmap.createBitmap(src.width, src.height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val paint = Paint().apply {
            val contrast = 1.12f
            val translate = (-0.5f * contrast + 0.5f) * 255f
            colorFilter = ColorMatrixColorFilter(
                ColorMatrix(
                    floatArrayOf(
                        contrast, 0f, 0f, 0f, translate,
                        0f, contrast, 0f, 0f, translate,
                        0f, 0f, contrast, 0f, translate,
                        0f, 0f, 0f, 1f, 0f
                    )
                )
            )
        }
        canvas.drawBitmap(src, 0f, 0f, paint)
        return out
    }

    private fun ensureUnderSizeLimit(bitmap: Bitmap): Bitmap {
        val stream = ByteArrayOutputStream()
        bitmap.compress(Bitmap.CompressFormat.JPEG, 85, stream)
        if (stream.size() <= 16 * 1024 * 1024) return bitmap
        val scale = 0.7f
        return Bitmap.createScaledBitmap(
            bitmap,
            (bitmap.width * scale).toInt(),
            (bitmap.height * scale).toInt(),
            true
        )
    }

    companion object {
        private const val TAG = "AttendanceVisionRepo"
        private const val PRIMARY_TIMEOUT_MS = 25_000L
        private const val FALLBACK_TIMEOUT_MS = 35_000L
        private val TRANSIENT_HTTP_REGEX = Regex("\\b(?:429|503|504)\\b")
        private val NON_TRANSIENT_HTTP_REGEX = Regex("\\b(?:400|401|403)\\b")
        private val TRANSIENT_PHRASES = listOf(
            "unavailable", "overloaded", "high demand", "resource exhausted",
            "resource_exhausted", "quota", "rate limit", "too many requests", "deadline exceeded"
        )
    }
}
