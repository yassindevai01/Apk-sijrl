package com.example.ui.screens

import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Backup
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.TextDecrease
import androidx.compose.material.icons.filled.TextIncrease
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import kotlin.math.roundToInt
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.data.local.AppPreferences
import com.example.data.local.InstitutionEntity
import com.example.ui.components.BrandHeroHeader
import com.example.ui.components.GlassCard
import com.example.ui.theme.DeepBlue
import com.example.util.ExcusedPolicy
import com.example.util.RoundingMode
import kotlinx.coroutines.launch

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    preferences: AppPreferences,
    institution: InstitutionEntity?,
    onUpdatePreferences: ((AppPreferences) -> AppPreferences) -> Unit,
    onSaveInstitution: (university: String, college: String, department: String, logoUri: Uri?) -> Unit,
    onGenerateBackupJson: suspend () -> String,
    onRestoreBackupJson: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var teacherName by remember(preferences.teacherName) { mutableStateOf(preferences.teacherName) }
    var university by remember(institution?.universityName, preferences.defaultUniversity) {
        mutableStateOf(institution?.universityName ?: preferences.defaultUniversity.ifBlank { "جامعة بغداد" })
    }
    var college by remember(institution?.collegeName, preferences.defaultCollege) {
        mutableStateOf(institution?.collegeName ?: preferences.defaultCollege.ifBlank { "كلية العلوم" })
    }
    var department by remember(institution?.departmentName, preferences.defaultDepartment) {
        mutableStateOf(institution?.departmentName ?: preferences.defaultDepartment.ifBlank { "قسم علوم الحاسوب" })
    }
    var selectedLogoUri by remember(institution?.logoUri) {
        mutableStateOf(institution?.logoUri?.let { runCatching { Uri.parse(it) }.getOrNull() })
    }

    var defaultMaxGrade by remember(preferences.defaultMaxGrade) { mutableStateOf(preferences.defaultMaxGrade.toString().removeSuffix(".0")) }
    var defaultWarning by remember(preferences.defaultWarningThreshold) { mutableStateOf(preferences.defaultWarningThreshold.toString().removeSuffix(".0")) }

    // Android Photo Picker (Zero-Permission Play compliant)
    val logoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) selectedLogoUri = uri
    }

    val backupSaveLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) {
            scope.launch {
                runCatching {
                    val json = onGenerateBackupJson()
                    context.contentResolver.openOutputStream(uri)?.use { it.write(json.toByteArray(Charsets.UTF_8)) }
                }.onSuccess {
                    Toast.makeText(context, "تم حفظ النسخة الاحتياطية بنجاح", Toast.LENGTH_SHORT).show()
                }.onFailure {
                    Toast.makeText(context, "فشل حفظ النسخة الاحتياطية", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    val backupRestoreLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val json = context.contentResolver.openInputStream(uri)?.use {
                    it.bufferedReader(Charsets.UTF_8).readText()
                }
                if (!json.isNullOrBlank()) onRestoreBackupJson(json)
            }
        }
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .widthIn(max = 900.dp),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            BrandHeroHeader(
                title = "الإعدادات والنسخ الاحتياطي",
                subtitle = "جميع البيانات تُحفظ تلقائياً ومحلياً على جهازك"
            )
        }

        // Institution & Logo Card
        item {
            GlassCard {
                Text("بيانات المؤسسة والتدريسي والشعار الرسمي", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = teacherName,
                    onValueChange = { teacherName = it },
                    label = { Text("اسم التدريسي") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = university,
                    onValueChange = { university = it },
                    label = { Text("اسم الجامعة") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = college,
                        onValueChange = { college = it },
                        label = { Text("الكلية") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = department,
                        onValueChange = { department = it },
                        label = { Text("القسم") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                Spacer(Modifier.height(10.dp))
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    if (selectedLogoUri != null) {
                        AsyncImage(
                            model = selectedLogoUri,
                            contentDescription = "شعار الجامعة",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.size(54.dp).clip(RoundedCornerShape(12.dp))
                        )
                    }
                    OutlinedButton(
                        onClick = {
                            logoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                        },
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(Icons.Default.Image, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("اختيار شعار الجامعة")
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("تضمين الشعار في تقارير PDF", style = MaterialTheme.typography.bodySmall)
                    Switch(
                        checked = preferences.includeLogoInReports,
                        onCheckedChange = { chk -> onUpdatePreferences { it.copy(includeLogoInReports = chk) } }
                    )
                }
                Spacer(Modifier.height(10.dp))
                Button(
                    onClick = {
                        onUpdatePreferences { it.copy(teacherName = teacherName.trim()) }
                        onSaveInstitution(university, college, department, selectedLogoUri)
                    },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Icon(Icons.Default.Save, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("حفظ بيانات المؤسسة")
                }
            }
        }

        // Academic Defaults
        item {
            GlassCard {
                Text("السياسات الافتراضية للكروبات الجديدة", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = defaultMaxGrade,
                        onValueChange = {
                            defaultMaxGrade = it
                            it.toDoubleOrNull()?.let { v -> onUpdatePreferences { p -> p.copy(defaultMaxGrade = v.coerceIn(1.0, 1000.0)) } }
                        },
                        label = { Text("الدرجة الكلية") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = defaultWarning,
                        onValueChange = {
                            defaultWarning = it
                            it.toDoubleOrNull()?.let { v -> onUpdatePreferences { p -> p.copy(defaultWarningThreshold = v.coerceIn(0.0, 100.0)) } }
                        },
                        label = { Text("حد الإنذار %") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                Spacer(Modifier.height(8.dp))
                Text("سياسة احتساب الإجازات:", style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    ExcusedPolicy.entries.forEach { pol ->
                        FilterChip(
                            selected = preferences.defaultExcusedPolicy == pol.key,
                            onClick = { onUpdatePreferences { it.copy(defaultExcusedPolicy = pol.key) } },
                            label = { Text(pol.arabicLabel) }
                        )
                    }
                }
                Spacer(Modifier.height(6.dp))
                Text("تقريب الدرجة:", style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    RoundingMode.entries.forEach { rnd ->
                        FilterChip(
                            selected = preferences.defaultRoundingMode == rnd.key,
                            onClick = { onUpdatePreferences { it.copy(defaultRoundingMode = rnd.key) } },
                            label = { Text(rnd.arabicLabel) }
                        )
                    }
                }
            }
        }

        // Theme & Text Size (Zoom In/Out)
        item {
            GlassCard {
                Text("المظهر وحجم النصوص", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(8.dp))
                Text("الوضع اللوني:", style = MaterialTheme.typography.labelLarge)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("system" to "تلقائي", "light" to "فاتح", "dark" to "داكن").forEach { (key, label) ->
                        FilterChip(
                            selected = preferences.themeMode == key,
                            onClick = { onUpdatePreferences { it.copy(themeMode = key) } },
                            label = { Text(label) }
                        )
                    }
                }
                HorizontalDivider(modifier = Modifier.padding(vertical = 10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("حجم النصوص (التكبير والتصغير):", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.primaryContainer
                    ) {
                        Text(
                            text = "${(preferences.textScale * 100).roundToInt()}%",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                }
                Spacer(Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    IconButton(
                        onClick = {
                            val next = ((preferences.textScale - 0.05f).coerceIn(0.85f, 1.45f) * 20).roundToInt() / 20f
                            onUpdatePreferences { it.copy(textScale = next) }
                        },
                        enabled = preferences.textScale > 0.85f,
                        modifier = Modifier.testTag("text_scale_decrease_btn")
                    ) {
                        Icon(Icons.Default.TextDecrease, contentDescription = "تصغير النص")
                    }
                    Slider(
                        value = preferences.textScale,
                        onValueChange = { raw ->
                            val snapped = (raw.coerceIn(0.85f, 1.45f) * 20).roundToInt() / 20f
                            onUpdatePreferences { it.copy(textScale = snapped) }
                        },
                        valueRange = 0.85f..1.45f,
                        steps = 11,
                        modifier = Modifier.weight(1f).testTag("text_scale_slider")
                    )
                    IconButton(
                        onClick = {
                            val next = ((preferences.textScale + 0.05f).coerceIn(0.85f, 1.45f) * 20).roundToInt() / 20f
                            onUpdatePreferences { it.copy(textScale = next) }
                        },
                        enabled = preferences.textScale < 1.45f,
                        modifier = Modifier.testTag("text_scale_increase_btn")
                    ) {
                        Icon(Icons.Default.TextIncrease, contentDescription = "تكبير النص")
                    }
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(
                        0.85f to "صغير",
                        1.00f to "عادي",
                        1.15f to "كبير",
                        1.30f to "كبير جداً"
                    ).forEach { (scale, label) ->
                        FilterChip(
                            selected = kotlin.math.abs(preferences.textScale - scale) < 0.03f,
                            onClick = { onUpdatePreferences { it.copy(textScale = scale) } },
                            label = { Text(label) }
                        )
                    }
                }
                Spacer(Modifier.height(6.dp))
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "معاينة: أسماء الطلبة ودرجات الحضور والغياب واضحة ومريحة للعين.",
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(10.dp)
                    )
                }
            }
        }

        // Local Backup & Restore
        item {
            GlassCard {
                Text("النسخ الاحتياطي المحلي", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "جميع بياناتك وسجلاتك محفوظة تلقائياً ومحلياً على جهازك. يمكنك تصدير نسخة احتياطية بصيغة JSON أو استعادتها في أي وقت.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(10.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = { backupSaveLauncher.launch("attendance_backup_${System.currentTimeMillis()}.json") },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(Icons.Default.Backup, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("نسخة احتياطية")
                    }
                    OutlinedButton(
                        onClick = { backupRestoreLauncher.launch(arrayOf("application/json", "*/*")) },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(Icons.Default.Restore, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("استعادة نسخة")
                    }
                }
            }
        }

        // App Info
        item {
            GlassCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Info, contentDescription = null, tint = DeepBlue)
                    Spacer(Modifier.width(8.dp))
                    Text("حول التطبيق والأمان", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                }
                Spacer(Modifier.height(6.dp))
                Text("تطبيق سجل حضور — الإصدار 1.0.0", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
                Text("المطور: Yassin Taha", style = MaterialTheme.typography.bodySmall, color = DeepBlue)
                Text(
                    "جميع السجلات تُحفظ تلقائياً على جهازك مع سجل تدقيق كامل وإمكانية أخذ نسخة احتياطية JSON في أي وقت.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}
