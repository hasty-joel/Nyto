package com.example.core.model

/**
 * Pure Kotlin domain models for NYTO.
 * Kept free of Android framework dependencies so a future web client (IndexedDB)
 * can share the exact data contracts and business rules.
 */

enum class TaskPriority(val level: Int, val label: String) {
    LOW(1, "Low"),
    MEDIUM(2, "Medium"),
    HIGH(3, "High");

    companion object {
        fun fromLevel(level: Int): TaskPriority =
            entries.firstOrNull { it.level == level } ?: MEDIUM

        fun fromName(name: String): TaskPriority =
            entries.firstOrNull { it.name.equals(name, ignoreCase = true) } ?: MEDIUM
    }
}

enum class TaskViewFilter(val label: String) {
    ALL("All"),
    TODAY("Today"),
    UPCOMING("Upcoming"),
    OVERDUE("Overdue"),
    COMPLETED("Completed")
}

enum class NoteSortOrder(val label: String) {
    MODIFIED_DESC("Last modified"),
    CREATED_DESC("Date created"),
    TITLE_ASC("Title A–Z")
}

enum class ThemeMode(val label: String) {
    DARK("Dark"),
    LIGHT("Light"),
    SYSTEM("System");

    companion object {
        fun fromName(name: String?): ThemeMode =
            entries.firstOrNull { it.name.equals(name, ignoreCase = true) } ?: DARK
    }
}

enum class AnimationIntensity(val label: String, val streamFactor: Float, val alphaScale: Float, val speedFactor: Float) {
    SUBTLE("Subtle", 0.55f, 0.6f, 0.72f),
    BALANCED("Balanced", 0.85f, 0.9f, 1.0f),
    VIVID("Vivid", 1.15f, 1.15f, 1.25f);

    companion object {
        fun fromName(name: String?): AnimationIntensity =
            entries.firstOrNull { it.name.equals(name, ignoreCase = true) } ?: BALANCED
    }
}

data class ChecklistItem(
    val id: String,
    val text: String,
    val isChecked: Boolean = false
)

data class NytoFolder(
    val id: String,
    val name: String,
    val colorHex: Long = 0xFF22D3EE,
    val createdAt: Long,
    val updatedAt: Long
)

data class NytoTag(
    val id: String,
    val name: String,
    val createdAt: Long
)

data class NytoNote(
    val id: String,
    val title: String,
    val body: String,
    val folderId: String? = null,
    val isPinned: Boolean = false,
    val checklist: List<ChecklistItem> = emptyList(),
    val tags: List<String> = emptyList(),
    val linkedTaskIds: List<String> = emptyList(),
    val createdAt: Long,
    val updatedAt: Long
)

data class NytoTask(
    val id: String,
    val title: String,
    val description: String = "",
    val isCompleted: Boolean = false,
    val isPinned: Boolean = false,
    val priority: TaskPriority = TaskPriority.MEDIUM,
    val folderId: String? = null,
    val dueAt: Long? = null,
    val reminderAt: Long? = null,
    val tags: List<String> = emptyList(),
    val linkedNoteIds: List<String> = emptyList(),
    val createdAt: Long,
    val updatedAt: Long,
    val completedAt: Long? = null
)

data class NytoSettings(
    val themeMode: ThemeMode = ThemeMode.DARK,
    val binaryAnimationEnabled: Boolean = true,
    val animationIntensity: AnimationIntensity = AnimationIntensity.BALANCED,
    val compactNotesPreview: Boolean = false,
    val showNoteTimestamps: Boolean = true,
    val showTaskDescriptions: Boolean = true,
    val showCompletedInAll: Boolean = true,
    val lastDriveBackupAt: Long? = null,
    val lastDriveBackupStatus: String = "Not connected",
    val driveAccountEmail: String? = null
)

data class NytoBackupPayload(
    val schemaVersion: Int = CURRENT_SCHEMA_VERSION,
    val appName: String = "NYTO",
    val exportedAt: Long,
    val folders: List<NytoFolder>,
    val tags: List<NytoTag>,
    val notes: List<NytoNote>,
    val tasks: List<NytoTask>,
    val settings: NytoSettings
) {
    companion object {
        const val CURRENT_SCHEMA_VERSION = 1
        const val MAX_IMPORT_BYTES = 10 * 1024 * 1024 // 10 MB safety limit
    }
}

sealed interface BackupValidationResult {
    data class Valid(val payload: NytoBackupPayload, val warnings: List<String> = emptyList()) : BackupValidationResult
    data class Invalid(val error: String) : BackupValidationResult
}

enum class ImportMergeMode(val label: String, val description: String) {
    MERGE_SKIP_DUPLICATES("Merge (skip existing)", "Adds new items only and keeps existing local items untouched."),
    MERGE_OVERWRITE_NEWER("Merge (update newer)", "Updates matching IDs only when the backup copy is newer."),
    REPLACE_ALL("Replace local data", "Replaces all current notes, tasks, folders, and tags with the backup.")
}

data class ImportSummary(
    val foldersImported: Int,
    val notesImported: Int,
    val tasksImported: Int,
    val skippedDuplicates: Int,
    val warnings: List<String> = emptyList()
)

enum class NytoDestination(val label: String) {
    HOME("Home"),
    TODAY("Today"),
    NOTES("Notes"),
    TODO("To-Do"),
    FOLDERS("Folders"),
    SEARCH("Search"),
    SETTINGS("Settings")
}
