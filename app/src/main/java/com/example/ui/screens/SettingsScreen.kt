package com.example.ui.screens

import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CloudUpload
import androidx.compose.material.icons.outlined.DeleteForever
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.UploadFile
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.BuildConfig
import com.example.core.model.AnimationIntensity
import com.example.core.model.ImportMergeMode
import com.example.core.model.ThemeMode
import com.example.data.drive.DriveBackupFile
import com.example.data.drive.GoogleDriveBackupManager
import com.example.ui.DriveUiState
import com.example.ui.NytoUiState
import com.example.ui.PendingImportState
import com.example.ui.components.GlassCard
import com.example.ui.components.NytoBrandLogo
import com.example.ui.theme.LocalNytoColors
import com.example.ui.util.DateTimeUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun SettingsScreen(
    state: NytoUiState,
    driveState: DriveUiState,
    pendingImport: PendingImportState?,
    onSetThemeMode: (ThemeMode) -> Unit,
    onSetBinaryEnabled: (Boolean) -> Unit,
    onSetAnimationIntensity: (AnimationIntensity) -> Unit,
    onSetCompactNotes: (Boolean) -> Unit,
    onSetShowTimestamps: (Boolean) -> Unit,
    onSetShowTaskDescriptions: (Boolean) -> Unit,
    onSetShowCompletedInAll: (Boolean) -> Unit,
    onGenerateBackupJson: suspend () -> String,
    onStageImportJson: (String, String) -> Unit,
    onDismissPendingImport: () -> Unit,
    onConfirmPendingImport: (ImportMergeMode, Boolean) -> Unit,
    onStartDriveAuth: ((Intent) -> Unit) -> Unit,
    onDisconnectDrive: () -> Unit,
    onBackupNowToDrive: () -> Unit,
    onRefreshDriveBackups: () -> Unit,
    onRestoreDriveBackup: (DriveBackupFile) -> Unit,
    onClearAllData: () -> Unit,
    onNotify: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val extra = LocalNytoColors.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var expandAppearance by remember { mutableStateOf(true) }
    var expandDisplay by remember { mutableStateOf(false) }
    var expandDrive by remember { mutableStateOf(true) }
    var expandRecovery by remember { mutableStateOf(false) }
    var expandPrivacy by remember { mutableStateOf(false) }
    var expandAbout by remember { mutableStateOf(false) }
    var confirmClearAll by remember { mutableStateOf(false) }

    val exportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            runCatching {
                val json = onGenerateBackupJson()
                withContext(Dispatchers.IO) {
                    context.contentResolver.openOutputStream(uri)?.use { stream ->
                        stream.write(json.toByteArray(Charsets.UTF_8))
                    } ?: error("Unable to open destination file.")
                }
            }.onSuccess {
                onNotify("Exported NYTO JSON backup")
            }.onFailure { err ->
                onNotify("Export failed: ${err.message ?: "storage error"}")
            }
        }
    }

    val importLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            runCatching {
                withContext(Dispatchers.IO) {
                    context.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use {
                        it.readText()
                    } ?: error("Unable to read selected file.")
                }
            }.onSuccess { raw ->
                onStageImportJson(raw, uri.lastPathSegment ?: "Selected backup")
            }.onFailure { err ->
                onNotify("Import failed: ${err.message ?: "read error"}")
            }
        }
    }

    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 720.dp),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Column {
                    Text(
                        text = "Settings",
                        style = MaterialTheme.typography.headlineLarge,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        text = "Appearance, local storage, and backup",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // Appearance & Binary Background
            item {
                ExpandableSettingsSection(
                    icon = Icons.Outlined.Palette,
                    title = "Appearance & Backdrop",
                    subtitle = "${state.settings.themeMode.label} theme • Binary ${if (state.settings.binaryAnimationEnabled) "On" else "Off"}",
                    expanded = expandAppearance,
                    onToggle = { expandAppearance = !expandAppearance }
                ) {
                    Text(
                        text = "Theme",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(Modifier.height(6.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ThemeMode.entries.forEach { mode ->
                            FilterChip(
                                selected = state.settings.themeMode == mode,
                                onClick = { onSetThemeMode(mode) },
                                label = { Text(mode.label) },
                                modifier = Modifier.testTag("settings_theme_${mode.name.lowercase()}")
                            )
                        }
                    }

                    Spacer(Modifier.height(12.dp))
                    HorizontalDivider(color = extra.cardBorder)
                    Spacer(Modifier.height(12.dp))

                    SwitchRow(
                        title = "Animated binary background",
                        subtitle = "Pauses in background and respects reduced motion",
                        checked = state.settings.binaryAnimationEnabled,
                        onCheckedChange = onSetBinaryEnabled,
                        testTag = "settings_binary_toggle"
                    )

                    AnimatedVisibility(visible = state.settings.binaryAnimationEnabled) {
                        Column(modifier = Modifier.padding(top = 8.dp)) {
                            Text(
                                text = "Animation intensity",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Spacer(Modifier.height(6.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                AnimationIntensity.entries.forEach { intensity ->
                                    FilterChip(
                                        selected = state.settings.animationIntensity == intensity,
                                        onClick = { onSetAnimationIntensity(intensity) },
                                        label = { Text(intensity.label) }
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Display Preferences
            item {
                ExpandableSettingsSection(
                    icon = Icons.Outlined.Tune,
                    title = "Notes & Task Display",
                    subtitle = "Preview density, timestamps, completed filter",
                    expanded = expandDisplay,
                    onToggle = { expandDisplay = !expandDisplay }
                ) {
                    SwitchRow(
                        title = "Compact note cards",
                        subtitle = "Hide body previews in the Notes list",
                        checked = state.settings.compactNotesPreview,
                        onCheckedChange = onSetCompactNotes
                    )
                    SwitchRow(
                        title = "Show note timestamps",
                        subtitle = "Display last updated times on note cards",
                        checked = state.settings.showNoteTimestamps,
                        onCheckedChange = onSetShowTimestamps
                    )
                    SwitchRow(
                        title = "Show task descriptions",
                        subtitle = "Preview descriptions below task titles",
                        checked = state.settings.showTaskDescriptions,
                        onCheckedChange = onSetShowTaskDescriptions
                    )
                    SwitchRow(
                        title = "Show completed in All Tasks",
                        subtitle = "Keep finished tasks visible inside the All tab",
                        checked = state.settings.showCompletedInAll,
                        onCheckedChange = onSetShowCompletedInAll
                    )
                }
            }

            // Google Drive Backup (official appDataFolder REST v3 + OAuth PKCE)
            item {
                ExpandableSettingsSection(
                    icon = Icons.Outlined.CloudUpload,
                    title = "Google Drive Backup",
                    subtitle = if (driveState.isConnected) {
                        "Connected • ${driveState.connectedEmail ?: "Google Account"}"
                    } else if (!driveState.isConfigured) {
                        "Optional • Cloud setup required"
                    } else {
                        "Optional • Not connected"
                    },
                    expanded = expandDrive,
                    onToggle = { expandDrive = !expandDrive }
                ) {
                    Text(
                        text = "Backups use Google's app-private Drive storage (drive.appdata scope). Nothing uploads automatically without your tap.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(8.dp))

                    state.settings.lastDriveBackupAt?.let { lastAt ->
                        Text(
                            text = "Last Drive backup: ${DateTimeUtils.formatBackupTimestamp(lastAt)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = extra.success
                        )
                        Spacer(Modifier.height(6.dp))
                    }

                    if (!driveState.isConfigured) {
                        GlassCard(contentPadding = 12.dp) {
                            Text(
                                text = "Google Cloud setup needed to enable Drive sync",
                                style = MaterialTheme.typography.labelLarge,
                                color = extra.warning
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = "1. Open Google Cloud Console and enable Google Drive API.\n" +
                                    "2. Create an OAuth 2.0 Client ID (Android/Web) with package com.aistudio.nyto.qkzvrm and redirect URI:\n" +
                                    "   ${GoogleDriveBackupManager.REDIRECT_URI}\n" +
                                    "3. Add scope: drive.appdata\n" +
                                    "4. Add GOOGLE_OAUTH_CLIENT_ID in AI Studio Secrets (no client secret is ever embedded in the APK).",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    driveState.errorMessage?.let { err ->
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = err,
                            style = MaterialTheme.typography.bodySmall,
                            color = extra.danger
                        )
                    }
                    driveState.statusMessage?.let { msg ->
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = msg,
                            style = MaterialTheme.typography.bodySmall,
                            color = extra.success
                        )
                    }

                    Spacer(Modifier.height(10.dp))
                    if (driveState.isBusy) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                            Spacer(Modifier.width(8.dp))
                            Text("Working with Google Drive…", style = MaterialTheme.typography.bodySmall)
                        }
                    } else if (!driveState.isConnected) {
                        Button(
                            onClick = {
                                onStartDriveAuth { intent ->
                                    runCatching { context.startActivity(intent) }
                                        .onFailure { onNotify("No browser available for Google sign-in.") }
                                }
                            },
                            enabled = driveState.isConfigured,
                            modifier = Modifier.testTag("drive_connect_button")
                        ) {
                            Text("Connect Google Account")
                        }
                    } else {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = onBackupNowToDrive,
                                modifier = Modifier.testTag("drive_backup_now_button")
                            ) {
                                Text("Back up now")
                            }
                            OutlinedButton(onClick = onRefreshDriveBackups) {
                                Icon(Icons.Outlined.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Refresh")
                            }
                            TextButton(onClick = onDisconnectDrive) {
                                Text("Disconnect")
                            }
                        }

                        if (driveState.backups.isNotEmpty()) {
                            Spacer(Modifier.height(10.dp))
                            Text(
                                text = "Available backups (appDataFolder)",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Spacer(Modifier.height(4.dp))
                            driveState.backups.forEach { file ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = file.name,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        Text(
                                            text = "${file.modifiedTime.take(16)} • ${file.sizeBytes / 1024} KB",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    TextButton(onClick = { onRestoreDriveBackup(file) }) {
                                        Text("Restore")
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Offline Local Data Recovery (SAF JSON Export / Import)
            item {
                ExpandableSettingsSection(
                    icon = Icons.Outlined.Download,
                    title = "Export & Import (Offline JSON)",
                    subtitle = "Versioned recovery without needing Drive",
                    expanded = expandRecovery,
                    onToggle = { expandRecovery = !expandRecovery }
                ) {
                    Text(
                        text = "Export all notes, tasks, folders, tags, and settings to a versioned JSON file using Android's zero-permission file picker. Imports are strictly validated before changing local data.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Button(
                            onClick = { exportLauncher.launch(DateTimeUtils.formatBackupFileName()) },
                            modifier = Modifier.testTag("settings_export_json_button")
                        ) {
                            Icon(Icons.Outlined.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Export JSON")
                        }
                        OutlinedButton(
                            onClick = { importLauncher.launch(arrayOf("application/json", "text/*")) },
                            modifier = Modifier.testTag("settings_import_json_button")
                        ) {
                            Icon(Icons.Outlined.UploadFile, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Import JSON")
                        }
                    }
                }
            }

            // Privacy & Security Information
            item {
                ExpandableSettingsSection(
                    icon = Icons.Outlined.Security,
                    title = "Privacy & Security",
                    subtitle = "Local-first • No ads • No tracking SDKs",
                    expanded = expandPrivacy,
                    onToggle = { expandPrivacy = !expandPrivacy }
                ) {
                    Text(
                        text = "• All notes, tasks, folders, tags, and preferences live in private SQLite & DataStore storage inside the app sandbox.\n" +
                            "• Zero advertising SDKs, zero analytics/tracking SDKs, zero background data uploads.\n" +
                            "• No contacts, microphone, camera, location, or broad storage permissions.\n" +
                            "• Optional Internet access is used only when you explicitly initiate Google Drive backup/restore.\n" +
                            "• Android auto-backup is disabled so raw local files stay under your direct control.\n" +
                            "• Release builds use standard HTTPS-only networking (cleartext disabled).",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // App Information
            item {
                ExpandableSettingsSection(
                    icon = Icons.Outlined.Info,
                    title = "About NYTO",
                    subtitle = "Version ${BuildConfig.VERSION_NAME} • Offline-capable",
                    expanded = expandAbout,
                    onToggle = { expandAbout = !expandAbout }
                ) {
                    NytoBrandLogo(height = 28.dp)
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = "Your mind. Your notes. Your day.",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "Package: ${BuildConfig.APPLICATION_ID}\n" +
                            "Storage: ${state.notes.size} notes • ${state.tasks.size} tasks • ${state.folders.size} folders",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // Destructive Danger Zone
            item {
                GlassCard(contentPadding = 14.dp) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Clear local data",
                                style = MaterialTheme.typography.titleSmall,
                                color = extra.danger
                            )
                            Text(
                                text = "Permanently wipe all notes, tasks, folders, and settings on this device.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Spacer(Modifier.width(10.dp))
                        OutlinedButton(
                            onClick = { confirmClearAll = true },
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = extra.danger),
                            modifier = Modifier.testTag("settings_clear_data_button")
                        ) {
                            Icon(Icons.Outlined.DeleteForever, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Clear")
                        }
                    }
                }
            }
        }
    }

    // Validated Import Preview & Merge Mode Dialog (protects against accidental overwrite)
    pendingImport?.let { staged ->
        var mergeMode by remember { mutableStateOf(ImportMergeMode.MERGE_SKIP_DUPLICATES) }
        var includeSettings by remember { mutableStateOf(true) }

        AlertDialog(
            onDismissRequest = onDismissPendingImport,
            title = { Text("Import validated backup") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Source: ${staged.sourceLabel}\n" +
                            "Schema v${staged.payload.schemaVersion} • ${staged.payload.notes.size} notes, " +
                            "${staged.payload.tasks.size} tasks, ${staged.payload.folders.size} folders",
                        style = MaterialTheme.typography.bodySmall
                    )
                    if (staged.warnings.isNotEmpty()) {
                        Text(
                            text = "Warnings: ${staged.warnings.take(2).joinToString(" ")}",
                            style = MaterialTheme.typography.labelSmall,
                            color = extra.warning
                        )
                    }
                    ImportMergeMode.entries.forEach { mode ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { mergeMode = mode }
                                .padding(vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(selected = mergeMode == mode, onClick = { mergeMode = mode })
                            Column {
                                Text(text = mode.label, style = MaterialTheme.typography.labelLarge)
                                Text(
                                    text = mode.description,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.clickable { includeSettings = !includeSettings }
                    ) {
                        Checkbox(checked = includeSettings, onCheckedChange = { includeSettings = it })
                        Text("Apply backup appearance & display settings", style = MaterialTheme.typography.bodySmall)
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { onConfirmPendingImport(mergeMode, includeSettings) }) {
                    Text(
                        text = if (mergeMode == ImportMergeMode.REPLACE_ALL) "Replace All" else "Restore",
                        color = if (mergeMode == ImportMergeMode.REPLACE_ALL) extra.danger else MaterialTheme.colorScheme.primary
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = onDismissPendingImport) { Text("Cancel") }
            }
        )
    }

    if (confirmClearAll) {
        AlertDialog(
            onDismissRequest = { confirmClearAll = false },
            title = { Text("Clear all local NYTO data?") },
            text = { Text("This deletes every note, task, folder, tag, and preference stored on this device. Export a JSON backup first if you want to keep a copy.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmClearAll = false
                    onClearAllData()
                }) {
                    Text("Clear Everything", color = extra.danger)
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmClearAll = false }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun ExpandableSettingsSection(
    icon: ImageVector,
    title: String,
    subtitle: String,
    expanded: Boolean,
    onToggle: () -> Unit,
    content: @Composable () -> Unit
) {
    GlassCard(contentPadding = 0.dp) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onToggle)
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(22.dp)
            )
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Icon(
                imageVector = if (expanded) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
                contentDescription = if (expanded) "Collapse" else "Expand",
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        AnimatedVisibility(
            visible = expanded,
            enter = expandVertically(),
            exit = shrinkVertically()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 16.dp, end = 16.dp, bottom = 16.dp)
            ) {
                content()
            }
        }
    }
}

@Composable
private fun SwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    testTag: String? = null
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Spacer(Modifier.width(12.dp))
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = if (testTag != null) Modifier.testTag(testTag) else Modifier
        )
    }
}
