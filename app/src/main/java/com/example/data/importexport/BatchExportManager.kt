package com.example.data.importexport

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.os.CancellationSignal
import android.os.ParcelFileDescriptor
import android.print.PageRange
import android.print.PrintAttributes
import android.print.PrintDocumentAdapter
import android.print.PrintDocumentInfo
import android.print.PrintManager
import androidx.core.content.FileProvider
import com.example.data.local.AttendanceEntity
import com.example.data.local.ClassGroupEntity
import com.example.data.local.LectureEntity
import com.example.data.local.StudentEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

enum class BatchFormat { PDF, DOCX, BOTH }

data class BatchExportProgress(
    val current: Int,
    val total: Int,
    val label: String
)

object BatchExportManager {

    suspend fun exportLecturesAsZip(
        context: Context,
        group: ClassGroupEntity,
        lectures: List<LectureEntity>,
        students: List<StudentEntity>,
        attendanceRecords: List<AttendanceEntity>,
        format: BatchFormat,
        includeLogo: Boolean,
        customLogoUri: String?,
        onProgress: (BatchExportProgress) -> Unit
    ): File = withContext(Dispatchers.IO) {
        val pdfExporter = PdfReportExporter(context)
        val exportDir = File(context.cacheDir, "exports").apply { mkdirs() }
        val safeGroup = group.groupName.replace(Regex("[\\\\/:*?\"<>|\\s]+"), "_")
        val folderInsideZip = "Attendance_${safeGroup}"
        val zipFile = File(exportDir, "${folderInsideZip}_${System.currentTimeMillis()}.zip")
        val tempFiles = mutableListOf<File>()

        val sortedLectures = lectures.sortedBy { it.lectureNumber }
        val total = sortedLectures.size.coerceAtLeast(1)

        ZipOutputStream(FileOutputStream(zipFile)).use { zos ->
            sortedLectures.forEachIndexed { idx, lecture ->
                onProgress(
                    BatchExportProgress(
                        current = idx + 1,
                        total = total,
                        label = "تجهيز محاضرة ${lecture.lectureNumber} (${lecture.lectureDate})"
                    )
                )
                val numStr = String.format(Locale.US, "%02d", lecture.lectureNumber)
                val dateSafe = lecture.lectureDate.replace('/', '-')

                if (format == BatchFormat.PDF || format == BatchFormat.BOTH) {
                    val pdfTmp = File(exportDir, "tmp_lec_${lecture.id}.pdf")
                    pdfExporter.exportLecturePdf(pdfTmp, group, lecture, students, attendanceRecords, includeLogo, customLogoUri)
                    tempFiles.add(pdfTmp)
                    zos.putNextEntry(ZipEntry("$folderInsideZip/Lecture_${numStr}_${dateSafe}.pdf"))
                    pdfTmp.inputStream().use { it.copyTo(zos) }
                    zos.closeEntry()
                }
                if (format == BatchFormat.DOCX || format == BatchFormat.BOTH) {
                    val docxTmp = File(exportDir, "tmp_lec_${lecture.id}.docx")
                    DocxReportExporter.exportLectureDocx(docxTmp, group, lecture, students, attendanceRecords)
                    tempFiles.add(docxTmp)
                    zos.putNextEntry(ZipEntry("$folderInsideZip/Lecture_${numStr}_${dateSafe}.docx"))
                    docxTmp.inputStream().use { it.copyTo(zos) }
                    zos.closeEntry()
                }
            }
        }

        tempFiles.forEach { it.delete() }
        zipFile
    }

    fun shareFile(context: Context, file: File, mimeType: String, chooserTitle: String = "مشاركة التقرير") {
        val uri: Uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val chooser = Intent.createChooser(intent, chooserTitle).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(chooser)
    }

    fun copyFileToUri(context: Context, source: File, destUri: Uri): Boolean {
        return runCatching {
            context.contentResolver.openOutputStream(destUri)?.use { out ->
                FileInputStream(source).use { inp -> inp.copyTo(out) }
            }
            true
        }.getOrDefault(false)
    }

    fun printPdfFile(context: Context, pdfFile: File, jobName: String) {
        val printManager = context.getSystemService(Context.PRINT_SERVICE) as? PrintManager ?: return
        val adapter = object : PrintDocumentAdapter() {
            override fun onLayout(
                oldAttributes: PrintAttributes?,
                newAttributes: PrintAttributes?,
                cancellationSignal: CancellationSignal?,
                callback: LayoutResultCallback?,
                extras: Bundle?
            ) {
                if (cancellationSignal?.isCanceled == true) {
                    callback?.onLayoutCancelled()
                    return
                }
                val info = PrintDocumentInfo.Builder(pdfFile.name)
                    .setContentType(PrintDocumentInfo.CONTENT_TYPE_DOCUMENT)
                    .setPageCount(PrintDocumentInfo.PAGE_COUNT_UNKNOWN)
                    .build()
                callback?.onLayoutFinished(info, true)
            }

            override fun onWrite(
                pages: Array<out PageRange>?,
                destination: ParcelFileDescriptor?,
                cancellationSignal: CancellationSignal?,
                callback: WriteResultCallback?
            ) {
                try {
                    FileInputStream(pdfFile).use { input ->
                        FileOutputStream(destination?.fileDescriptor).use { output ->
                            input.copyTo(output)
                        }
                    }
                    callback?.onWriteFinished(arrayOf(PageRange.ALL_PAGES))
                } catch (e: Exception) {
                    callback?.onWriteFailed(e.message)
                }
            }
        }
        printManager.print(jobName, adapter, PrintAttributes.Builder().build())
    }
}
