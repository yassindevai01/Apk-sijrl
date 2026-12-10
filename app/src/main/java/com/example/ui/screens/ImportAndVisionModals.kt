package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.TableChart
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import com.example.data.ai.AiExtractedRowReview
import com.example.data.ai.AiMatchState
import com.example.data.local.ClassGroupEntity
import com.example.data.local.StudentEntity
import com.example.ui.components.GlassCard
import com.example.ui.components.stageArabicName
import com.example.ui.theme.AbsentRed
import com.example.ui.theme.DeepBlue
import com.example.ui.theme.ExcusedYellow
import com.example.ui.theme.PresentGreen
import com.example.ui.theme.TealAccent
import com.example.ui.theme.WarningOrange
import com.example.ui.viewmodel.AiVisionUiState
import com.example.ui.viewmodel.ExcelImportUiState
import com.example.ui.viewmodel.SheetMappingConfig
import com.example.ui.viewmodel.SheetTargetMode
import com.example.util.AttendanceStatus
import java.io.File

@Composable
fun ExcelImportDialog(
    state: ExcelImportUiState,
    existingGroups: List<ClassGroupEntity>,
    canUndoImport: Boolean,
    onPickFile: (Uri) -> Unit,
    onToggleAutoCreatePerSheet: (Boolean) -> Unit,
    onUpdateSheetMapping: (Int, (SheetMappingConfig) -> SheetMappingConfig) -> Unit,
    onUpdateCandidate: (sheetIndex: Int, rowIndex: Int, newName: String?, selected: Boolean?) -> Unit,
    onCommitImport: () -> Unit,
    onUndoLastImport: () -> Unit,
    onDismiss: () -> Unit
) {
    val filePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) onPickFile(uri)
    }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 660.dp),
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surface
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.TableChart, contentDescription = null, tint = TealAccent)
                        Spacer(Modifier.width(8.dp))
                        Text("استيراد الطلبة من Excel / CSV", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Default.Close, contentDescription = "إغلاق")
                    }
                }
                HorizontalDivider()
                Spacer(Modifier.height(10.dp))

                if (state.isLoading) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        CircularProgressIndicator()
                        Spacer(Modifier.height(12.dp))
                        Text("جاري قراءة أوراق العمل واكتشاف الأسماء...")
                    }
                } else if (state.spreadsheet == null) {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = "يدعم التطبيق استيراد ملفات (.xlsx, .xls, .csv) ذات الورقة الواحدة أو متعددة الأوراق، مع الكشف التلقائي عن عمود الاسم ومنع التكرار.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (state.errorMessage != null) {
                            Text(state.errorMessage, color = AbsentRed, style = MaterialTheme.typography.bodySmall)
                        }
                        if (state.importResultMessage != null) {
                            Surface(color = PresentGreen.copy(alpha = 0.14f), shape = RoundedCornerShape(12.dp)) {
                                Text(
                                    state.importResultMessage,
                                    color = PresentGreen,
                                    style = MaterialTheme.typography.bodySmall,
                                    modifier = Modifier.padding(10.dp)
                                )
                            }
                        }
                        Button(
                            onClick = {
                                filePicker.launch(
                                    arrayOf(
                                        "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                                        "application/vnd.ms-excel",
                                        "text/csv",
                                        "text/comma-separated-values",
                                        "*/*"
                                    )
                                )
                            },
                            modifier = Modifier.fillMaxWidth().testTag("pick_excel_file_btn"),
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Icon(Icons.Default.FolderOpen, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text("اختيار ملف Excel أو CSV")
                        }
                        if (canUndoImport) {
                            OutlinedButton(
                                onClick = onUndoLastImport,
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(14.dp)
                            ) {
                                Icon(Icons.AutoMirrored.Filled.Undo, contentDescription = null)
                                Spacer(Modifier.width(6.dp))
                                Text("التراجع عن آخر عملية استيراد")
                            }
                        }
                    }
                } else {
                    val parsed = state.spreadsheet
                    Column(modifier = Modifier.weight(1f, fill = false)) {
                        Text(
                            text = "الملف: ${parsed.fileName} (${parsed.fileType}) — ${parsed.sheets.size} ورقة عمل",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold
                        )
                        if (parsed.sheets.size > 1) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 6.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("إنشاء كروب لكل Sheet تلقائياً", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
                                Switch(
                                    checked = state.autoCreateGroupPerSheet,
                                    onCheckedChange = onToggleAutoCreatePerSheet
                                )
                            }
                        }
                        Spacer(Modifier.height(6.dp))
                        LazyColumn(
                            modifier = Modifier.heightIn(max = 380.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            items(state.sheetConfigs, key = { it.sheetIndex }) { cfg ->
                                val sheet = parsed.sheets[cfg.sheetIndex]
                                var colDropdownOpen by remember(cfg.sheetIndex) { mutableStateOf(false) }
                                var groupDropdownOpen by remember(cfg.sheetIndex) { mutableStateOf(false) }
                                val validCount = cfg.candidates.count { it.isSelected && !it.isInvalid }
                                val dupCount = cfg.candidates.count { it.isDuplicateInFile || it.isAlreadyInGroup }
                                val invalidCount = cfg.candidates.count { it.isInvalid }

                                GlassCard(contentPadding = PaddingValues(12.dp)) {
                                    Text(
                                        text = "ورقة: ${cfg.sheetName}",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = DeepBlue
                                    )
                                    Text(
                                        text = "جديد محدد: $validCount • مكرر: $dupCount • غير صالح: $invalidCount",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Spacer(Modifier.height(6.dp))

                                    // Target Mode
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        FilterChip(
                                            selected = cfg.targetMode == SheetTargetMode.CREATE_NEW_GROUP,
                                            onClick = {
                                                onUpdateSheetMapping(cfg.sheetIndex) { it.copy(targetMode = SheetTargetMode.CREATE_NEW_GROUP) }
                                            },
                                            label = { Text("كروب جديد") }
                                        )
                                        if (existingGroups.isNotEmpty()) {
                                            Box {
                                                FilterChip(
                                                    selected = cfg.targetMode == SheetTargetMode.EXISTING_GROUP,
                                                    onClick = { groupDropdownOpen = true },
                                                    label = {
                                                        val gName = existingGroups.firstOrNull { it.id == cfg.existingGroupId }?.groupName ?: "كروب حالي"
                                                        Text(if (cfg.targetMode == SheetTargetMode.EXISTING_GROUP) gName else "كروب حالي")
                                                    }
                                                )
                                                DropdownMenu(expanded = groupDropdownOpen, onDismissRequest = { groupDropdownOpen = false }) {
                                                    existingGroups.forEach { grp ->
                                                        DropdownMenuItem(
                                                            text = { Text("${grp.groupName} (${grp.subjectName})") },
                                                            onClick = {
                                                                groupDropdownOpen = false
                                                                onUpdateSheetMapping(cfg.sheetIndex) {
                                                                    it.copy(targetMode = SheetTargetMode.EXISTING_GROUP, existingGroupId = grp.id)
                                                                }
                                                            }
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                        FilterChip(
                                            selected = cfg.targetMode == SheetTargetMode.SKIP,
                                            onClick = {
                                                onUpdateSheetMapping(cfg.sheetIndex) { it.copy(targetMode = SheetTargetMode.SKIP) }
                                            },
                                            label = { Text("تخطي") }
                                        )
                                    }

                                    if (cfg.targetMode != SheetTargetMode.SKIP) {
                                        if (cfg.targetMode == SheetTargetMode.CREATE_NEW_GROUP) {
                                            OutlinedTextField(
                                                value = cfg.groupName,
                                                onValueChange = { v ->
                                                    onUpdateSheetMapping(cfg.sheetIndex) { it.copy(groupName = v) }
                                                },
                                                label = { Text("اسم الكروب") },
                                                singleLine = true,
                                                modifier = Modifier.fillMaxWidth()
                                            )
                                            Spacer(Modifier.height(4.dp))
                                            Text("المرحلة: ${stageArabicName(cfg.stage)}", style = MaterialTheme.typography.labelSmall)
                                        }

                                        // Column Override Dropdown
                                        Box {
                                            OutlinedButton(onClick = { colDropdownOpen = true }, shape = RoundedCornerShape(10.dp)) {
                                                Text("عمود الاسم: ${sheet.headers.getOrNull(cfg.nameColumnIndex) ?: "عمود ${cfg.nameColumnIndex + 1}"}")
                                            }
                                            DropdownMenu(expanded = colDropdownOpen, onDismissRequest = { colDropdownOpen = false }) {
                                                sheet.headers.forEachIndexed { colIdx, header ->
                                                    DropdownMenuItem(
                                                        text = { Text(header) },
                                                        onClick = {
                                                            colDropdownOpen = false
                                                            onUpdateSheetMapping(cfg.sheetIndex) { it.copy(nameColumnIndex = colIdx) }
                                                        }
                                                    )
                                                }
                                            }
                                        }

                                        Spacer(Modifier.height(6.dp))
                                        // Preview top rows (editable)
                                        cfg.candidates.take(15).forEach { cand ->
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Checkbox(
                                                    checked = cand.isSelected,
                                                    onCheckedChange = { chk ->
                                                        onUpdateCandidate(cfg.sheetIndex, cand.rowIndex, null, chk)
                                                    }
                                                )
                                                OutlinedTextField(
                                                    value = cand.fullName,
                                                    onValueChange = { newName ->
                                                        onUpdateCandidate(cfg.sheetIndex, cand.rowIndex, newName, null)
                                                    },
                                                    singleLine = true,
                                                    isError = cand.isInvalid,
                                                    modifier = Modifier.weight(1f)
                                                )
                                                if (cand.isDuplicateInFile || cand.isAlreadyInGroup) {
                                                    Spacer(Modifier.width(4.dp))
                                                    Text("مكرر", color = WarningOrange, style = MaterialTheme.typography.labelSmall)
                                                }
                                            }
                                        }
                                        if (cfg.candidates.size > 15) {
                                            Text(
                                                text = "+ ${cfg.candidates.size - 15} طالب إضافي سيتم استيرادهم...",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    Spacer(Modifier.height(10.dp))
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = onDismiss, modifier = Modifier.weight(1f)) { Text("إلغاء") }
                        Button(
                            onClick = onCommitImport,
                            modifier = Modifier.weight(1f).testTag("commit_excel_import_btn")
                        ) { Text("تنفيذ الاستيراد") }
                    }
                }
            }
        }
    }
}

@Composable
fun AiVisionDialog(
    state: AiVisionUiState,
    groupStudents: List<StudentEntity>,
    onImageSelected: (Uri) -> Unit,
    onAnalyzeClicked: () -> Unit,
    onUpdateRow: (rowId: Int, matchedStudent: StudentEntity?, status: AttendanceStatus?, include: Boolean?, note: String?) -> Unit,
    onConfirmCommit: () -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    var tempCameraUri by remember { mutableStateOf<Uri?>(null) }

    val galleryPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) onImageSelected(uri)
    }

    val cameraCapture = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture()
    ) { success ->
        val uri = tempCameraUri
        if (success && uri != null) {
            onImageSelected(uri)
        }
    }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            val tmp = File(context.cacheDir, "ai_scan_${System.currentTimeMillis()}.jpg")
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", tmp)
            tempCameraUri = uri
            cameraCapture.launch(uri)
        } else {
            Toast.makeText(context, "يرجى منح إذن الكاميرا أو اختيار صورة من المعرض", Toast.LENGTH_SHORT).show()
        }
    }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 680.dp),
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surface
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.AutoAwesome, contentDescription = null, tint = TealAccent)
                        Spacer(Modifier.width(8.dp))
                        Text("مسح سجل الحضور بالذكاء الاصطناعي", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    }
                    IconButton(onClick = onDismiss) { Icon(Icons.Default.Close, contentDescription = "إغلاق") }
                }
                HorizontalDivider()
                Spacer(Modifier.height(10.dp))

                // Capture / Gallery Buttons
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = {
                            val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
                            if (granted) {
                                val tmp = File(context.cacheDir, "ai_scan_${System.currentTimeMillis()}.jpg")
                                val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", tmp)
                                tempCameraUri = uri
                                cameraCapture.launch(uri)
                            } else {
                                cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
                            }
                        },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Icon(Icons.Default.CameraAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("التقاط صورة")
                    }
                    OutlinedButton(
                        onClick = {
                            galleryPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                        },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Icon(Icons.Default.PhotoLibrary, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("من المعرض")
                    }
                }
                Spacer(Modifier.height(10.dp))

                when (state) {
                    is AiVisionUiState.Idle -> {
                        Text(
                            text = "التقط صورة واضحة لورقة الحضور الورقية. سيقرأ الذكاء الاصطناعي الأسماء والعلامات ويعرضها لك للمراجعة قبل الحفظ.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    is AiVisionUiState.PreviewReady -> {
                        Image(
                            bitmap = state.bitmap.asImageBitmap(),
                            contentDescription = "معاينة صورة السجل",
                            contentScale = ContentScale.Fit,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 220.dp)
                                .clip(RoundedCornerShape(14.dp))
                        )
                        Spacer(Modifier.height(10.dp))
                        Button(
                            onClick = onAnalyzeClicked,
                            modifier = Modifier.fillMaxWidth().testTag("analyze_ai_vision_btn"),
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Icon(Icons.Default.AutoAwesome, contentDescription = null)
                            Spacer(Modifier.width(6.dp))
                            Text("تحليل السجل بالذكاء الاصطناعي")
                        }
                    }
                    is AiVisionUiState.Analyzing -> {
                        Image(
                            bitmap = state.bitmap.asImageBitmap(),
                            contentDescription = null,
                            contentScale = ContentScale.Fit,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 160.dp)
                                .clip(RoundedCornerShape(14.dp))
                        )
                        Spacer(Modifier.height(12.dp))
                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                        Spacer(Modifier.height(6.dp))
                        Text("جاري تحليل الخط اليدوي ومطابقة الطلبة...", style = MaterialTheme.typography.bodySmall)
                    }
                    is AiVisionUiState.Error -> {
                        if (state.bitmap != null) {
                            Image(
                                bitmap = state.bitmap.asImageBitmap(),
                                contentDescription = "الصورة المحفوظة",
                                contentScale = ContentScale.Fit,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(max = 160.dp)
                                    .clip(RoundedCornerShape(14.dp))
                            )
                            Spacer(Modifier.height(8.dp))
                        }
                        Surface(
                            color = AbsentRed.copy(alpha = 0.12f),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Row(modifier = Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.ErrorOutline, contentDescription = null, tint = AbsentRed)
                                Spacer(Modifier.width(6.dp))
                                Text(state.message, color = AbsentRed, style = MaterialTheme.typography.bodySmall)
                            }
                        }
                        if (state.bitmap != null) {
                            Spacer(Modifier.height(8.dp))
                            Button(onClick = onAnalyzeClicked, modifier = Modifier.fillMaxWidth()) {
                                Icon(Icons.Default.Refresh, contentDescription = null)
                                Spacer(Modifier.width(6.dp))
                                Text("إعادة المحاولة")
                            }
                        }
                    }
                    is AiVisionUiState.ReviewReady -> {
                        var editingRow by remember { mutableStateOf<AiExtractedRowReview?>(null) }
                        Text(
                            text = "مراجعة النتائج (${state.rows.count { it.includeOnCommit }}/${state.rows.size} سيتم حفظها):",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(Modifier.height(6.dp))
                        LazyColumn(
                            modifier = Modifier.heightIn(max = 330.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            items(state.rows, key = { it.id }) { row ->
                                val stateColor = when (row.matchState) {
                                    AiMatchState.MATCHED -> PresentGreen
                                    AiMatchState.NEEDS_REVIEW -> WarningOrange
                                    AiMatchState.UNCLEAR_MARK -> ExcusedYellow
                                    AiMatchState.DUPLICATE, AiMatchState.NOT_FOUND -> AbsentRed
                                }
                                Surface(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { editingRow = row },
                                    shape = RoundedCornerShape(14.dp),
                                    border = BorderStroke(1.dp, stateColor.copy(alpha = 0.45f)),
                                    color = stateColor.copy(alpha = 0.08f)
                                ) {
                                    Row(
                                        modifier = Modifier.padding(10.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Checkbox(
                                            checked = row.includeOnCommit,
                                            onCheckedChange = { chk -> onUpdateRow(row.id, null, null, chk, null) }
                                        )
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = "في الصورة: ${row.extractedName}",
                                                style = MaterialTheme.typography.bodySmall,
                                                fontWeight = FontWeight.Bold
                                            )
                                            Text(
                                                text = "المطابق: ${row.matchedStudentName ?: "غير مطابق (اضغط للاختيار)"} • ثقة ${row.confidence}%",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = stateColor
                                            )
                                            Text(
                                                text = "الحالة: ${row.proposedStatus?.arabicLabel ?: "غير واضحة"} (${row.extractedMarkRaw})",
                                                style = MaterialTheme.typography.labelSmall
                                            )
                                        }
                                        Icon(Icons.Default.Edit, contentDescription = "تعديل الصف", modifier = Modifier.size(18.dp))
                                    }
                                }
                            }
                        }
                        Spacer(Modifier.height(10.dp))
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(onClick = onDismiss, modifier = Modifier.weight(1f)) { Text("إلغاء") }
                            Button(
                                onClick = onConfirmCommit,
                                enabled = state.rows.any { it.includeOnCommit && it.matchedStudentId != null && it.proposedStatus != null },
                                modifier = Modifier.weight(1f).testTag("confirm_ai_commit_btn")
                            ) {
                                Icon(Icons.Default.CheckCircle, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("تأكيد التسجيل")
                            }
                        }

                        // Row editor dialog
                        editingRow?.let { row ->
                            var stuDropOpen by remember { mutableStateOf(false) }
                            var noteVal by remember(row) { mutableStateOf(row.note) }
                            AlertDialog(
                                onDismissRequest = { editingRow = null },
                                title = { Text("تعديل صف: ${row.extractedName}") },
                                text = {
                                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Box {
                                            OutlinedButton(onClick = { stuDropOpen = true }, modifier = Modifier.fillMaxWidth()) {
                                                Text(row.matchedStudentName ?: "اختر الطالب من الكروب")
                                            }
                                            DropdownMenu(expanded = stuDropOpen, onDismissRequest = { stuDropOpen = false }) {
                                                groupStudents.filter { it.isActive }.forEach { s ->
                                                    DropdownMenuItem(
                                                        text = { Text("${s.sequenceNumber}. ${s.fullName}") },
                                                        onClick = {
                                                            stuDropOpen = false
                                                            onUpdateRow(row.id, s, null, true, null)
                                                            editingRow = row.copy(matchedStudentId = s.id, matchedStudentName = s.fullName)
                                                        }
                                                    )
                                                }
                                            }
                                        }
                                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                            AttendanceStatus.entries.forEach { st ->
                                                FilterChip(
                                                    selected = row.proposedStatus == st,
                                                    onClick = {
                                                        onUpdateRow(row.id, null, st, true, null)
                                                        editingRow = row.copy(proposedStatus = st)
                                                    },
                                                    label = { Text(st.arabicLabel) }
                                                )
                                            }
                                        }
                                        OutlinedTextField(
                                            value = noteVal,
                                            onValueChange = {
                                                noteVal = it
                                                onUpdateRow(row.id, null, null, null, it)
                                            },
                                            label = { Text("ملاحظة / سبب الإجازة") },
                                            singleLine = true
                                        )
                                    }
                                },
                                confirmButton = {
                                    Button(onClick = { editingRow = null }) { Text("تم") }
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}
