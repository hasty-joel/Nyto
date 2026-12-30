package com.example.core.backup

import com.example.core.model.AnimationIntensity
import com.example.core.model.BackupValidationResult
import com.example.core.model.ChecklistItem
import com.example.core.model.NytoBackupPayload
import com.example.core.model.NytoFolder
import com.example.core.model.NytoNote
import com.example.core.model.NytoSettings
import com.example.core.model.NytoTag
import com.example.core.model.NytoTask
import com.example.core.model.TaskPriority
import com.example.core.model.ThemeMode
import org.json.JSONArray
import org.json.JSONObject

/**
 * Versioned JSON serializer and strict validator for NYTO backup files.
 * Rejects oversized, malformed, unsupported-version, or corrupted payloads before touching SQLite.
 */
object NytoBackupCodec {

    private const val MAX_ITEMS_PER_COLLECTION = 50_000
    private const val MAX_TEXT_LENGTH = 250_000

    fun encode(payload: NytoBackupPayload): String {
        val root = JSONObject().apply {
            put("app", "NYTO")
            put("schemaVersion", payload.schemaVersion)
            put("exportedAt", payload.exportedAt)

            put("settings", JSONObject().apply {
                put("themeMode", payload.settings.themeMode.name)
                put("binaryAnimationEnabled", payload.settings.binaryAnimationEnabled)
                put("animationIntensity", payload.settings.animationIntensity.name)
                put("compactNotesPreview", payload.settings.compactNotesPreview)
                put("showNoteTimestamps", payload.settings.showNoteTimestamps)
                put("showTaskDescriptions", payload.settings.showTaskDescriptions)
                put("showCompletedInAll", payload.settings.showCompletedInAll)
            })

            put("folders", JSONArray().apply {
                payload.folders.forEach { folder ->
                    put(JSONObject().apply {
                        put("id", folder.id)
                        put("name", folder.name)
                        put("colorHex", folder.colorHex)
                        put("createdAt", folder.createdAt)
                        put("updatedAt", folder.updatedAt)
                    })
                }
            })

            put("tags", JSONArray().apply {
                payload.tags.forEach { tag ->
                    put(JSONObject().apply {
                        put("id", tag.id)
                        put("name", tag.name)
                        put("createdAt", tag.createdAt)
                    })
                }
            })

            put("notes", JSONArray().apply {
                payload.notes.forEach { note ->
                    put(JSONObject().apply {
                        put("id", note.id)
                        put("title", note.title)
                        put("body", note.body)
                        if (note.folderId != null) put("folderId", note.folderId) else put("folderId", JSONObject.NULL)
                        put("isPinned", note.isPinned)
                        put("createdAt", note.createdAt)
                        put("updatedAt", note.updatedAt)
                        put("tags", JSONArray(note.tags))
                        put("linkedTaskIds", JSONArray(note.linkedTaskIds))
                        put("checklist", JSONArray().apply {
                            note.checklist.forEach { item ->
                                put(JSONObject().apply {
                                    put("id", item.id)
                                    put("text", item.text)
                                    put("isChecked", item.isChecked)
                                })
                            }
                        })
                    })
                }
            })

            put("tasks", JSONArray().apply {
                payload.tasks.forEach { task ->
                    put(JSONObject().apply {
                        put("id", task.id)
                        put("title", task.title)
                        put("description", task.description)
                        put("isCompleted", task.isCompleted)
                        put("isPinned", task.isPinned)
                        put("priority", task.priority.name)
                        if (task.folderId != null) put("folderId", task.folderId) else put("folderId", JSONObject.NULL)
                        if (task.dueAt != null) put("dueAt", task.dueAt) else put("dueAt", JSONObject.NULL)
                        if (task.reminderAt != null) put("reminderAt", task.reminderAt) else put("reminderAt", JSONObject.NULL)
                        if (task.completedAt != null) put("completedAt", task.completedAt) else put("completedAt", JSONObject.NULL)
                        put("tags", JSONArray(task.tags))
                        put("linkedNoteIds", JSONArray(task.linkedNoteIds))
                        put("createdAt", task.createdAt)
                        put("updatedAt", task.updatedAt)
                    })
                }
            })
        }
        return root.toString(2)
    }

    fun decodeAndValidate(rawJson: String): BackupValidationResult {
        if (rawJson.isBlank()) {
            return BackupValidationResult.Invalid("Backup file is empty.")
        }
        val bytes = rawJson.toByteArray(Charsets.UTF_8).size
        if (bytes > NytoBackupPayload.MAX_IMPORT_BYTES) {
            return BackupValidationResult.Invalid("Backup file exceeds the 10 MB safety limit.")
        }

        val root = try {
            JSONObject(rawJson)
        } catch (e: Exception) {
            return BackupValidationResult.Invalid("File is not valid JSON: ${e.message ?: "parse error"}")
        }

        val appName = root.optString("app", "")
        if (appName != "NYTO") {
            return BackupValidationResult.Invalid("This file is not a NYTO backup (missing app identifier).")
        }

        if (!root.has("schemaVersion")) {
            return BackupValidationResult.Invalid("Backup is missing required schemaVersion field.")
        }
        val schemaVersion = root.optInt("schemaVersion", -1)
        if (schemaVersion < 1 || schemaVersion > NytoBackupPayload.CURRENT_SCHEMA_VERSION) {
            return BackupValidationResult.Invalid(
                "Unsupported backup version ($schemaVersion). Current supported version is ${NytoBackupPayload.CURRENT_SCHEMA_VERSION}."
            )
        }

        val exportedAt = root.optLong("exportedAt", System.currentTimeMillis())
        val warnings = mutableListOf<String>()

        val settingsObj = root.optJSONObject("settings")
        val settings = if (settingsObj != null) {
            NytoSettings(
                themeMode = ThemeMode.fromName(settingsObj.optString("themeMode", "DARK")),
                binaryAnimationEnabled = settingsObj.optBoolean("binaryAnimationEnabled", true),
                animationIntensity = AnimationIntensity.fromName(settingsObj.optString("animationIntensity", "BALANCED")),
                compactNotesPreview = settingsObj.optBoolean("compactNotesPreview", false),
                showNoteTimestamps = settingsObj.optBoolean("showNoteTimestamps", true),
                showTaskDescriptions = settingsObj.optBoolean("showTaskDescriptions", true),
                showCompletedInAll = settingsObj.optBoolean("showCompletedInAll", true)
            )
        } else {
            warnings += "Backup had no settings section; existing preferences will be kept."
            NytoSettings()
        }

        val foldersArray = root.optJSONArray("folders") ?: JSONArray()
        if (foldersArray.length() > MAX_ITEMS_PER_COLLECTION) {
            return BackupValidationResult.Invalid("Backup contains too many folders.")
        }
        val folders = mutableListOf<NytoFolder>()
        val folderIds = mutableSetOf<String>()
        for (i in 0 until foldersArray.length()) {
            val obj = foldersArray.optJSONObject(i) ?: continue
            val id = obj.optString("id", "").trim()
            val name = obj.optString("name", "").trim().take(120)
            if (id.isEmpty() || name.isEmpty()) {
                warnings += "Skipped an invalid folder entry at index $i."
                continue
            }
            if (!folderIds.add(id)) {
                warnings += "Deduplicated folder '$name' inside backup."
                continue
            }
            folders += NytoFolder(
                id = id,
                name = name,
                colorHex = obj.optLong("colorHex", 0xFF22D3EE),
                createdAt = obj.optLong("createdAt", exportedAt),
                updatedAt = obj.optLong("updatedAt", exportedAt)
            )
        }

        val tagsArray = root.optJSONArray("tags") ?: JSONArray()
        val tags = mutableListOf<NytoTag>()
        val tagIds = mutableSetOf<String>()
        for (i in 0 until minOf(tagsArray.length(), MAX_ITEMS_PER_COLLECTION)) {
            val obj = tagsArray.optJSONObject(i) ?: continue
            val id = obj.optString("id", "").trim()
            val name = obj.optString("name", "").trim().take(60)
            if (id.isEmpty() || name.isEmpty() || !tagIds.add(id)) continue
            tags += NytoTag(id = id, name = name, createdAt = obj.optLong("createdAt", exportedAt))
        }

        val notesArray = root.optJSONArray("notes") ?: JSONArray()
        if (notesArray.length() > MAX_ITEMS_PER_COLLECTION) {
            return BackupValidationResult.Invalid("Backup contains too many notes.")
        }
        val notes = mutableListOf<NytoNote>()
        val noteIds = mutableSetOf<String>()
        for (i in 0 until notesArray.length()) {
            val obj = notesArray.optJSONObject(i) ?: continue
            val id = obj.optString("id", "").trim()
            if (id.isEmpty() || !noteIds.add(id)) {
                warnings += "Skipped duplicate or missing-ID note at index $i."
                continue
            }
            val rawFolderId = if (obj.isNull("folderId")) null else obj.optString("folderId", "").ifBlank { null }
            val safeFolderId = if (rawFolderId != null && folderIds.contains(rawFolderId)) rawFolderId else null
            val checklistArray = obj.optJSONArray("checklist") ?: JSONArray()
            val checklist = buildList {
                for (c in 0 until minOf(checklistArray.length(), 1_000)) {
                    val cObj = checklistArray.optJSONObject(c) ?: continue
                    val cId = cObj.optString("id", "").trim()
                    val cText = cObj.optString("text", "").take(1_000)
                    if (cId.isNotEmpty()) {
                        add(ChecklistItem(cId, cText, cObj.optBoolean("isChecked", false)))
                    }
                }
            }
            notes += NytoNote(
                id = id,
                title = obj.optString("title", "").take(500),
                body = obj.optString("body", "").take(MAX_TEXT_LENGTH),
                folderId = safeFolderId,
                isPinned = obj.optBoolean("isPinned", false),
                checklist = checklist,
                tags = readStringList(obj.optJSONArray("tags"), maxItems = 50, maxLen = 60),
                linkedTaskIds = readStringList(obj.optJSONArray("linkedTaskIds"), maxItems = 200, maxLen = 100),
                createdAt = obj.optLong("createdAt", exportedAt),
                updatedAt = obj.optLong("updatedAt", exportedAt)
            )
        }

        val tasksArray = root.optJSONArray("tasks") ?: JSONArray()
        if (tasksArray.length() > MAX_ITEMS_PER_COLLECTION) {
            return BackupValidationResult.Invalid("Backup contains too many tasks.")
        }
        val tasks = mutableListOf<NytoTask>()
        val taskIds = mutableSetOf<String>()
        for (i in 0 until tasksArray.length()) {
            val obj = tasksArray.optJSONObject(i) ?: continue
            val id = obj.optString("id", "").trim()
            val title = obj.optString("title", "").trim().take(500)
            if (id.isEmpty() || title.isEmpty() || !taskIds.add(id)) {
                warnings += "Skipped invalid or duplicate task at index $i."
                continue
            }
            val rawFolderId = if (obj.isNull("folderId")) null else obj.optString("folderId", "").ifBlank { null }
            val safeFolderId = if (rawFolderId != null && folderIds.contains(rawFolderId)) rawFolderId else null
            tasks += NytoTask(
                id = id,
                title = title,
                description = obj.optString("description", "").take(20_000),
                isCompleted = obj.optBoolean("isCompleted", false),
                isPinned = obj.optBoolean("isPinned", false),
                priority = TaskPriority.fromName(obj.optString("priority", "MEDIUM")),
                folderId = safeFolderId,
                dueAt = if (obj.isNull("dueAt")) null else obj.optLong("dueAt"),
                reminderAt = if (obj.isNull("reminderAt")) null else obj.optLong("reminderAt"),
                tags = readStringList(obj.optJSONArray("tags"), maxItems = 50, maxLen = 60),
                linkedNoteIds = readStringList(obj.optJSONArray("linkedNoteIds"), maxItems = 200, maxLen = 100),
                createdAt = obj.optLong("createdAt", exportedAt),
                updatedAt = obj.optLong("updatedAt", exportedAt),
                completedAt = if (obj.isNull("completedAt")) null else obj.optLong("completedAt")
            )
        }

        return BackupValidationResult.Valid(
            payload = NytoBackupPayload(
                schemaVersion = schemaVersion,
                exportedAt = exportedAt,
                folders = folders,
                tags = tags,
                notes = notes,
                tasks = tasks,
                settings = settings
            ),
            warnings = warnings
        )
    }

    private fun readStringList(array: JSONArray?, maxItems: Int, maxLen: Int): List<String> {
        if (array == null) return emptyList()
        val seen = linkedSetOf<String>()
        for (i in 0 until minOf(array.length(), maxItems)) {
            val value = array.optString(i, "").trim().take(maxLen)
            if (value.isNotEmpty()) seen += value
        }
        return seen.toList()
    }
}
