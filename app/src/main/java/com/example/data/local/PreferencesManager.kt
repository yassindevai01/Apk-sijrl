package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "attendance_prefs")

data class AppPreferences(
    val teacherName: String = "",
    val defaultUniversity: String = "",
    val defaultCollege: String = "",
    val defaultDepartment: String = "",
    val defaultExcusedPolicy: String = "exclude",
    val defaultMaxGrade: Double = 20.0,
    val defaultWarningThreshold: Double = 10.0,
    val defaultRoundingMode: String = "two_decimals",
    val themeMode: String = "system", // "system", "light", "dark"
    val languageCode: String = "ar", // "ar", "en"
    val textScale: Float = 1.0f, // 0.85f .. 1.45f
    val autoSyncEnabled: Boolean = true,
    val activeGroupId: String? = null,
    val lastSyncMillis: Long = 0L,
    val includeLogoInReports: Boolean = true
)

class PreferencesManager(private val context: Context) {

    private object Keys {
        val TEACHER_NAME = stringPreferencesKey("teacher_name")
        val DEFAULT_UNIVERSITY = stringPreferencesKey("default_university")
        val DEFAULT_COLLEGE = stringPreferencesKey("default_college")
        val DEFAULT_DEPARTMENT = stringPreferencesKey("default_department")
        val DEFAULT_EXCUSED_POLICY = stringPreferencesKey("default_excused_policy")
        val DEFAULT_MAX_GRADE = doublePreferencesKey("default_max_grade")
        val DEFAULT_WARNING_THRESHOLD = doublePreferencesKey("default_warning_threshold")
        val DEFAULT_ROUNDING_MODE = stringPreferencesKey("default_rounding_mode")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val LANGUAGE_CODE = stringPreferencesKey("language_code")
        val TEXT_SCALE = floatPreferencesKey("text_scale")
        val AUTO_SYNC = booleanPreferencesKey("auto_sync")
        val ACTIVE_GROUP_ID = stringPreferencesKey("active_group_id")
        val LAST_SYNC_MILLIS = longPreferencesKey("last_sync_millis")
        val INCLUDE_LOGO = booleanPreferencesKey("include_logo")
    }

    val preferencesFlow: Flow<AppPreferences> = context.dataStore.data.map { prefs ->
        AppPreferences(
            teacherName = prefs[Keys.TEACHER_NAME] ?: "",
            defaultUniversity = prefs[Keys.DEFAULT_UNIVERSITY] ?: "",
            defaultCollege = prefs[Keys.DEFAULT_COLLEGE] ?: "",
            defaultDepartment = prefs[Keys.DEFAULT_DEPARTMENT] ?: "",
            defaultExcusedPolicy = prefs[Keys.DEFAULT_EXCUSED_POLICY] ?: "exclude",
            defaultMaxGrade = prefs[Keys.DEFAULT_MAX_GRADE] ?: 20.0,
            defaultWarningThreshold = prefs[Keys.DEFAULT_WARNING_THRESHOLD] ?: 10.0,
            defaultRoundingMode = prefs[Keys.DEFAULT_ROUNDING_MODE] ?: "two_decimals",
            themeMode = prefs[Keys.THEME_MODE] ?: "system",
            languageCode = prefs[Keys.LANGUAGE_CODE] ?: "ar",
            textScale = (prefs[Keys.TEXT_SCALE] ?: 1.0f).coerceIn(0.85f, 1.45f),
            autoSyncEnabled = prefs[Keys.AUTO_SYNC] ?: true,
            activeGroupId = prefs[Keys.ACTIVE_GROUP_ID],
            lastSyncMillis = prefs[Keys.LAST_SYNC_MILLIS] ?: 0L,
            includeLogoInReports = prefs[Keys.INCLUDE_LOGO] ?: true
        )
    }

    suspend fun updatePreferences(transform: (AppPreferences) -> AppPreferences) {
        context.dataStore.edit { prefs ->
            val current = AppPreferences(
                teacherName = prefs[Keys.TEACHER_NAME] ?: "",
                defaultUniversity = prefs[Keys.DEFAULT_UNIVERSITY] ?: "",
                defaultCollege = prefs[Keys.DEFAULT_COLLEGE] ?: "",
                defaultDepartment = prefs[Keys.DEFAULT_DEPARTMENT] ?: "",
                defaultExcusedPolicy = prefs[Keys.DEFAULT_EXCUSED_POLICY] ?: "exclude",
                defaultMaxGrade = prefs[Keys.DEFAULT_MAX_GRADE] ?: 20.0,
                defaultWarningThreshold = prefs[Keys.DEFAULT_WARNING_THRESHOLD] ?: 10.0,
                defaultRoundingMode = prefs[Keys.DEFAULT_ROUNDING_MODE] ?: "two_decimals",
                themeMode = prefs[Keys.THEME_MODE] ?: "system",
                languageCode = prefs[Keys.LANGUAGE_CODE] ?: "ar",
                textScale = (prefs[Keys.TEXT_SCALE] ?: 1.0f).coerceIn(0.85f, 1.45f),
                autoSyncEnabled = prefs[Keys.AUTO_SYNC] ?: true,
                activeGroupId = prefs[Keys.ACTIVE_GROUP_ID],
                lastSyncMillis = prefs[Keys.LAST_SYNC_MILLIS] ?: 0L,
                includeLogoInReports = prefs[Keys.INCLUDE_LOGO] ?: true
            )
            val updated = transform(current)
            prefs[Keys.TEACHER_NAME] = updated.teacherName
            prefs[Keys.DEFAULT_UNIVERSITY] = updated.defaultUniversity
            prefs[Keys.DEFAULT_COLLEGE] = updated.defaultCollege
            prefs[Keys.DEFAULT_DEPARTMENT] = updated.defaultDepartment
            prefs[Keys.DEFAULT_EXCUSED_POLICY] = updated.defaultExcusedPolicy
            prefs[Keys.DEFAULT_MAX_GRADE] = updated.defaultMaxGrade
            prefs[Keys.DEFAULT_WARNING_THRESHOLD] = updated.defaultWarningThreshold
            prefs[Keys.DEFAULT_ROUNDING_MODE] = updated.defaultRoundingMode
            prefs[Keys.THEME_MODE] = updated.themeMode
            prefs[Keys.LANGUAGE_CODE] = updated.languageCode
            prefs[Keys.TEXT_SCALE] = updated.textScale.coerceIn(0.85f, 1.45f)
            prefs[Keys.AUTO_SYNC] = updated.autoSyncEnabled
            if (updated.activeGroupId != null) {
                prefs[Keys.ACTIVE_GROUP_ID] = updated.activeGroupId
            } else {
                prefs.remove(Keys.ACTIVE_GROUP_ID)
            }
            prefs[Keys.LAST_SYNC_MILLIS] = updated.lastSyncMillis
            prefs[Keys.INCLUDE_LOGO] = updated.includeLogoInReports
        }
    }

    suspend fun setActiveGroupId(groupId: String?) {
        context.dataStore.edit { prefs ->
            if (groupId != null) prefs[Keys.ACTIVE_GROUP_ID] = groupId
            else prefs.remove(Keys.ACTIVE_GROUP_ID)
        }
    }

    suspend fun setLastSyncMillis(millis: Long) {
        context.dataStore.edit { prefs ->
            prefs[Keys.LAST_SYNC_MILLIS] = millis
        }
    }
}
