package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.core.model.AnimationIntensity
import com.example.core.model.NytoSettings
import com.example.core.model.ThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.nytoDataStore: DataStore<Preferences> by preferencesDataStore(name = "nyto_preferences")

class NytoPreferencesStore(private val context: Context) {

    private object Keys {
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val BINARY_ENABLED = booleanPreferencesKey("binary_animation_enabled")
        val ANIMATION_INTENSITY = stringPreferencesKey("animation_intensity")
        val COMPACT_NOTES = booleanPreferencesKey("compact_notes_preview")
        val SHOW_NOTE_TIMESTAMPS = booleanPreferencesKey("show_note_timestamps")
        val SHOW_TASK_DESCRIPTIONS = booleanPreferencesKey("show_task_descriptions")
        val SHOW_COMPLETED_IN_ALL = booleanPreferencesKey("show_completed_in_all")
        val LAST_DRIVE_BACKUP_AT = longPreferencesKey("last_drive_backup_at")
        val LAST_DRIVE_STATUS = stringPreferencesKey("last_drive_backup_status")
        val DRIVE_ACCOUNT_EMAIL = stringPreferencesKey("drive_account_email")
    }

    val settingsFlow: Flow<NytoSettings> = context.nytoDataStore.data.map { prefs ->
        NytoSettings(
            themeMode = ThemeMode.fromName(prefs[Keys.THEME_MODE]),
            binaryAnimationEnabled = prefs[Keys.BINARY_ENABLED] ?: true,
            animationIntensity = AnimationIntensity.fromName(prefs[Keys.ANIMATION_INTENSITY]),
            compactNotesPreview = prefs[Keys.COMPACT_NOTES] ?: false,
            showNoteTimestamps = prefs[Keys.SHOW_NOTE_TIMESTAMPS] ?: true,
            showTaskDescriptions = prefs[Keys.SHOW_TASK_DESCRIPTIONS] ?: true,
            showCompletedInAll = prefs[Keys.SHOW_COMPLETED_IN_ALL] ?: true,
            lastDriveBackupAt = prefs[Keys.LAST_DRIVE_BACKUP_AT],
            lastDriveBackupStatus = prefs[Keys.LAST_DRIVE_STATUS] ?: "Not connected",
            driveAccountEmail = prefs[Keys.DRIVE_ACCOUNT_EMAIL]
        )
    }

    suspend fun getSettings(): NytoSettings = settingsFlow.first()

    suspend fun updateThemeMode(mode: ThemeMode) {
        context.nytoDataStore.edit { it[Keys.THEME_MODE] = mode.name }
    }

    suspend fun updateBinaryAnimationEnabled(enabled: Boolean) {
        context.nytoDataStore.edit { it[Keys.BINARY_ENABLED] = enabled }
    }

    suspend fun updateAnimationIntensity(intensity: AnimationIntensity) {
        context.nytoDataStore.edit { it[Keys.ANIMATION_INTENSITY] = intensity.name }
    }

    suspend fun updateCompactNotesPreview(compact: Boolean) {
        context.nytoDataStore.edit { it[Keys.COMPACT_NOTES] = compact }
    }

    suspend fun updateShowNoteTimestamps(show: Boolean) {
        context.nytoDataStore.edit { it[Keys.SHOW_NOTE_TIMESTAMPS] = show }
    }

    suspend fun updateShowTaskDescriptions(show: Boolean) {
        context.nytoDataStore.edit { it[Keys.SHOW_TASK_DESCRIPTIONS] = show }
    }

    suspend fun updateShowCompletedInAll(show: Boolean) {
        context.nytoDataStore.edit { it[Keys.SHOW_COMPLETED_IN_ALL] = show }
    }

    suspend fun updateDriveStatus(email: String?, lastBackupAt: Long?, status: String) {
        context.nytoDataStore.edit { prefs ->
            if (email != null) prefs[Keys.DRIVE_ACCOUNT_EMAIL] = email else prefs.remove(Keys.DRIVE_ACCOUNT_EMAIL)
            if (lastBackupAt != null) prefs[Keys.LAST_DRIVE_BACKUP_AT] = lastBackupAt
            prefs[Keys.LAST_DRIVE_STATUS] = status
        }
    }

    suspend fun applyImportedSettings(settings: NytoSettings) {
        context.nytoDataStore.edit { prefs ->
            prefs[Keys.THEME_MODE] = settings.themeMode.name
            prefs[Keys.BINARY_ENABLED] = settings.binaryAnimationEnabled
            prefs[Keys.ANIMATION_INTENSITY] = settings.animationIntensity.name
            prefs[Keys.COMPACT_NOTES] = settings.compactNotesPreview
            prefs[Keys.SHOW_NOTE_TIMESTAMPS] = settings.showNoteTimestamps
            prefs[Keys.SHOW_TASK_DESCRIPTIONS] = settings.showTaskDescriptions
            prefs[Keys.SHOW_COMPLETED_IN_ALL] = settings.showCompletedInAll
        }
    }

    suspend fun clearAll() {
        context.nytoDataStore.edit { it.clear() }
    }
}
