package com.example.data.repository

import androidx.room.withTransaction
import com.example.core.backup.NytoBackupCodec
import com.example.core.model.BackupValidationResult
import com.example.core.model.ChecklistItem
import com.example.core.model.ImportMergeMode
import com.example.core.model.ImportSummary
import com.example.core.model.NytoBackupPayload
import com.example.core.model.NytoFolder
import com.example.core.model.NytoNote
import com.example.core.model.NytoSettings
import com.example.core.model.NytoTag
import com.example.core.model.NytoTask
import com.example.core.model.TaskPriority
import com.example.data.local.FolderEntity
import com.example.data.local.NoteEntity
import com.example.data.local.NoteTaskLinkEntity
import com.example.data.local.NytoDatabase
import com.example.data.local.NytoPreferencesStore
import com.example.data.local.TagEntity
import com.example.data.local.TaskEntity
import com.example.data.reminder.TaskReminderScheduler
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

class NytoRepository(
    private val database: NytoDatabase,
    val preferences: NytoPreferencesStore,
    private val reminderScheduler: TaskReminderScheduler
) {
    private val folderDao = database.folderDao()
    private val tagDao = database.tagDao()
    private val noteDao = database.noteDao()
    private val taskDao = database.taskDao()
    private val linkDao = database.noteTaskLinkDao()

    val foldersFlow: Flow<List<NytoFolder>> = folderDao.observeAll().map { list ->
        list.map { it.toDomain() }
    }

    val tagsFlow: Flow<List<NytoTag>> = tagDao.observeAll().map { list ->
        list.map { NytoTag(it.id, it.name, it.createdAt) }
    }

    val notesFlow: Flow<List<NytoNote>> = combine(
        noteDao.observeAll(),
        linkDao.observeAll()
    ) { noteEntities, links ->
        val linksByNote = links.groupBy({ it.noteId }, { it.taskId })
        noteEntities.map { entity ->
            entity.toDomain(linkedTaskIds = linksByNote[entity.id].orEmpty())
        }
    }

    val tasksFlow: Flow<List<NytoTask>> = combine(
        taskDao.observeAll(),
        linkDao.observeAll()
    ) { taskEntities, links ->
        val linksByTask = links.groupBy({ it.taskId }, { it.noteId })
        taskEntities.map { entity ->
            entity.toDomain(linkedNoteIds = linksByTask[entity.id].orEmpty())
        }
    }

    val settingsFlow: Flow<NytoSettings> = preferences.settingsFlow

    // --- Notes ---

    suspend fun createNote(
        title: String = "",
        body: String = "",
        folderId: String? = null,
        isPinned: Boolean = false
    ): NytoNote {
        val now = System.currentTimeMillis()
        val note = NytoNote(
            id = UUID.randomUUID().toString(),
            title = title,
            body = body,
            folderId = folderId,
            isPinned = isPinned,
            createdAt = now,
            updatedAt = now
        )
        noteDao.upsert(note.toEntity())
        return note
    }

    suspend fun saveNote(note: NytoNote) {
        val updated = note.copy(updatedAt = System.currentTimeMillis())
        database.withTransaction {
            noteDao.upsert(updated.toEntity())
            registerTags(updated.tags, updated.updatedAt)
        }
    }

    suspend fun toggleNotePin(note: NytoNote) {
        noteDao.upsert(note.copy(isPinned = !note.isPinned, updatedAt = System.currentTimeMillis()).toEntity())
    }

    suspend fun deleteNote(noteId: String) {
        noteDao.deleteById(noteId)
    }

    // --- Tasks ---

    suspend fun createTask(
        title: String,
        description: String = "",
        priority: TaskPriority = TaskPriority.MEDIUM,
        folderId: String? = null,
        dueAt: Long? = null,
        reminderAt: Long? = null,
        isPinned: Boolean = false,
        tags: List<String> = emptyList(),
        linkToNoteId: String? = null
    ): NytoTask {
        val now = System.currentTimeMillis()
        val cleanTitle = title.trim()
        val task = NytoTask(
            id = UUID.randomUUID().toString(),
            title = cleanTitle,
            description = description.trim(),
            isCompleted = false,
            isPinned = isPinned,
            priority = priority,
            folderId = folderId,
            dueAt = dueAt,
            reminderAt = reminderAt,
            tags = tags.map { it.trim().lowercase() }.filter { it.isNotEmpty() }.distinct(),
            linkedNoteIds = if (linkToNoteId != null) listOf(linkToNoteId) else emptyList(),
            createdAt = now,
            updatedAt = now
        )
        database.withTransaction {
            taskDao.upsert(task.toEntity())
            registerTags(task.tags, now)
            if (linkToNoteId != null) {
                linkDao.insert(NoteTaskLinkEntity(noteId = linkToNoteId, taskId = task.id))
            }
        }
        if (reminderAt != null && reminderAt > now) {
            reminderScheduler.scheduleReminder(task.id, task.title, task.description, reminderAt)
        }
        return task
    }

    suspend fun saveTask(task: NytoTask) {
        val now = System.currentTimeMillis()
        val updated = task.copy(updatedAt = now)
        database.withTransaction {
            taskDao.upsert(updated.toEntity())
            registerTags(updated.tags, now)
        }
        if (!updated.isCompleted && updated.reminderAt != null && updated.reminderAt > now) {
            reminderScheduler.scheduleReminder(updated.id, updated.title, updated.description, updated.reminderAt)
        } else {
            reminderScheduler.cancelReminder(updated.id)
        }
    }

    suspend fun toggleTaskCompleted(task: NytoTask) {
        val now = System.currentTimeMillis()
        val newDone = !task.isCompleted
        val updated = task.copy(
            isCompleted = newDone,
            completedAt = if (newDone) now else null,
            updatedAt = now
        )
        taskDao.upsert(updated.toEntity())
        if (newDone) {
            reminderScheduler.cancelReminder(task.id)
        } else if (updated.reminderAt != null && updated.reminderAt > now) {
            reminderScheduler.scheduleReminder(updated.id, updated.title, updated.description, updated.reminderAt)
        }
    }

    suspend fun toggleTaskPin(task: NytoTask) {
        taskDao.upsert(task.copy(isPinned = !task.isPinned, updatedAt = System.currentTimeMillis()).toEntity())
    }

    suspend fun deleteTask(taskId: String) {
        reminderScheduler.cancelReminder(taskId)
        taskDao.deleteById(taskId)
    }

    // --- Links ---

    suspend fun linkNoteAndTask(noteId: String, taskId: String) {
        linkDao.insert(NoteTaskLinkEntity(noteId = noteId, taskId = taskId))
    }

    suspend fun unlinkNoteAndTask(noteId: String, taskId: String) {
        linkDao.delete(noteId = noteId, taskId = taskId)
    }

    // --- Folders ---

    suspend fun createFolder(name: String, colorHex: Long): NytoFolder {
        val now = System.currentTimeMillis()
        val folder = NytoFolder(
            id = UUID.randomUUID().toString(),
            name = name.trim().take(80),
            colorHex = colorHex,
            createdAt = now,
            updatedAt = now
        )
        folderDao.upsert(folder.toEntity())
        return folder
    }

    suspend fun updateFolder(folder: NytoFolder) {
        folderDao.update(folder.copy(name = folder.name.trim().take(80), updatedAt = System.currentTimeMillis()).toEntity())
    }

    suspend fun deleteFolder(folderId: String) {
        folderDao.deleteById(folderId)
    }

    // --- Backup Export & Import ---

    suspend fun buildBackupJson(): String {
        val now = System.currentTimeMillis()
        val folders = folderDao.getAll().map { it.toDomain() }
        val tags = tagDao.getAll().map { NytoTag(it.id, it.name, it.createdAt) }
        val links = linkDao.getAll()
        val linksByNote = links.groupBy({ it.noteId }, { it.taskId })
        val linksByTask = links.groupBy({ it.taskId }, { it.noteId })
        val notes = noteDao.getAll().map { it.toDomain(linksByNote[it.id].orEmpty()) }
        val tasks = taskDao.getAll().map { it.toDomain(linksByTask[it.id].orEmpty()) }
        val settings = preferences.getSettings()

        val payload = NytoBackupPayload(
            schemaVersion = NytoBackupPayload.CURRENT_SCHEMA_VERSION,
            exportedAt = now,
            folders = folders,
            tags = tags,
            notes = notes,
            tasks = tasks,
            settings = settings
        )
        return NytoBackupCodec.encode(payload)
    }

    fun validateBackupJson(rawJson: String): BackupValidationResult {
        return NytoBackupCodec.decodeAndValidate(rawJson)
    }

    suspend fun applyBackup(
        payload: NytoBackupPayload,
        mode: ImportMergeMode,
        includeSettings: Boolean,
        warnings: List<String> = emptyList()
    ): ImportSummary {
        var foldersImported = 0
        var notesImported = 0
        var tasksImported = 0
        var skipped = 0

        database.withTransaction {
            if (mode == ImportMergeMode.REPLACE_ALL) {
                linkDao.deleteAll()
                noteDao.deleteAll()
                taskDao.deleteAll()
                folderDao.deleteAll()
                tagDao.deleteAll()

                folderDao.upsertAll(payload.folders.map { it.toEntity() })
                tagDao.insertAllIgnore(payload.tags.map { TagEntity(it.id, it.name, it.createdAt) })
                noteDao.upsertAll(payload.notes.map { it.toEntity() })
                taskDao.upsertAll(payload.tasks.map { it.toEntity() })

                foldersImported = payload.folders.size
                notesImported = payload.notes.size
                tasksImported = payload.tasks.size
            } else {
                val existingFolders = folderDao.getAll().associateBy { it.id }
                val existingNotes = noteDao.getAll().associateBy { it.id }
                val existingTasks = taskDao.getAll().associateBy { it.id }

                payload.folders.forEach { folder ->
                    val current = existingFolders[folder.id]
                    when {
                        current == null -> {
                            folderDao.upsert(folder.toEntity())
                            foldersImported++
                        }
                        mode == ImportMergeMode.MERGE_OVERWRITE_NEWER && folder.updatedAt > current.updatedAt -> {
                            folderDao.upsert(folder.toEntity())
                            foldersImported++
                        }
                        else -> skipped++
                    }
                }

                tagDao.insertAllIgnore(payload.tags.map { TagEntity(it.id, it.name, it.createdAt) })

                payload.notes.forEach { note ->
                    val current = existingNotes[note.id]
                    when {
                        current == null -> {
                            noteDao.upsert(note.toEntity())
                            notesImported++
                        }
                        mode == ImportMergeMode.MERGE_OVERWRITE_NEWER && note.updatedAt > current.updatedAt -> {
                            noteDao.upsert(note.toEntity())
                            notesImported++
                        }
                        else -> skipped++
                    }
                }

                payload.tasks.forEach { task ->
                    val current = existingTasks[task.id]
                    when {
                        current == null -> {
                            taskDao.upsert(task.toEntity())
                            tasksImported++
                        }
                        mode == ImportMergeMode.MERGE_OVERWRITE_NEWER && task.updatedAt > current.updatedAt -> {
                            taskDao.upsert(task.toEntity())
                            tasksImported++
                        }
                        else -> skipped++
                    }
                }
            }

            // Rebuild valid note-task links safely
            val validNoteIds = noteDao.getAll().mapTo(mutableSetOf()) { it.id }
            val validTaskIds = taskDao.getAll().mapTo(mutableSetOf()) { it.id }
            val validLinks = buildList {
                payload.notes.forEach { note ->
                    if (note.id in validNoteIds) {
                        note.linkedTaskIds.forEach { taskId ->
                            if (taskId in validTaskIds) add(NoteTaskLinkEntity(note.id, taskId))
                        }
                    }
                }
                payload.tasks.forEach { task ->
                    if (task.id in validTaskIds) {
                        task.linkedNoteIds.forEach { noteId ->
                            if (noteId in validNoteIds) add(NoteTaskLinkEntity(noteId, task.id))
                        }
                    }
                }
            }.distinct()
            if (validLinks.isNotEmpty()) {
                linkDao.insertAll(validLinks)
            }
        }

        if (includeSettings) {
            preferences.applyImportedSettings(payload.settings)
        }

        return ImportSummary(
            foldersImported = foldersImported,
            notesImported = notesImported,
            tasksImported = tasksImported,
            skippedDuplicates = skipped,
            warnings = warnings
        )
    }

    suspend fun clearAllLocalData() {
        val allTasks = taskDao.getAll()
        allTasks.forEach { reminderScheduler.cancelReminder(it.id) }
        database.withTransaction {
            linkDao.deleteAll()
            noteDao.deleteAll()
            taskDao.deleteAll()
            folderDao.deleteAll()
            tagDao.deleteAll()
        }
        preferences.clearAll()
    }

    private suspend fun registerTags(tags: List<String>, now: Long) {
        val clean = tags.map { it.trim().lowercase() }.filter { it.isNotEmpty() }.distinct()
        if (clean.isEmpty()) return
        tagDao.insertAllIgnore(clean.map { tagName ->
            TagEntity(id = "tag_${tagName.hashCode()}", name = tagName, createdAt = now)
        })
    }

    // --- Entity Mappers ---

    private fun FolderEntity.toDomain() = NytoFolder(
        id = id,
        name = name,
        colorHex = colorHex,
        createdAt = createdAt,
        updatedAt = updatedAt
    )

    private fun NytoFolder.toEntity() = FolderEntity(
        id = id,
        name = name,
        colorHex = colorHex,
        createdAt = createdAt,
        updatedAt = updatedAt
    )

    private fun NoteEntity.toDomain(linkedTaskIds: List<String>) = NytoNote(
        id = id,
        title = title,
        body = body,
        folderId = folderId,
        isPinned = isPinned,
        checklist = decodeChecklist(checklistJson),
        tags = decodeStringList(tagsJson),
        linkedTaskIds = linkedTaskIds,
        createdAt = createdAt,
        updatedAt = updatedAt
    )

    private fun NytoNote.toEntity() = NoteEntity(
        id = id,
        title = title,
        body = body,
        folderId = folderId,
        isPinned = isPinned,
        checklistJson = encodeChecklist(checklist),
        tagsJson = JSONArray(tags).toString(),
        createdAt = createdAt,
        updatedAt = updatedAt
    )

    private fun TaskEntity.toDomain(linkedNoteIds: List<String>) = NytoTask(
        id = id,
        title = title,
        description = description,
        isCompleted = isCompleted,
        isPinned = isPinned,
        priority = TaskPriority.fromLevel(priorityLevel),
        folderId = folderId,
        dueAt = dueAt,
        reminderAt = reminderAt,
        tags = decodeStringList(tagsJson),
        linkedNoteIds = linkedNoteIds,
        createdAt = createdAt,
        updatedAt = updatedAt,
        completedAt = completedAt
    )

    private fun NytoTask.toEntity() = TaskEntity(
        id = id,
        title = title,
        description = description,
        isCompleted = isCompleted,
        isPinned = isPinned,
        priorityLevel = priority.level,
        folderId = folderId,
        dueAt = dueAt,
        reminderAt = reminderAt,
        tagsJson = JSONArray(tags).toString(),
        createdAt = createdAt,
        updatedAt = updatedAt,
        completedAt = completedAt
    )

    private fun encodeChecklist(items: List<ChecklistItem>): String {
        val arr = JSONArray()
        items.forEach { item ->
            arr.put(JSONObject().apply {
                put("id", item.id)
                put("text", item.text)
                put("isChecked", item.isChecked)
            })
        }
        return arr.toString()
    }

    private fun decodeChecklist(json: String): List<ChecklistItem> {
        return runCatching {
            val arr = JSONArray(json)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val id = obj.optString("id", "").ifBlank { UUID.randomUUID().toString() }
                    add(ChecklistItem(id, obj.optString("text", ""), obj.optBoolean("isChecked", false)))
                }
            }
        }.getOrDefault(emptyList())
    }

    private fun decodeStringList(json: String): List<String> {
        return runCatching {
            val arr = JSONArray(json)
            buildList {
                for (i in 0 until arr.length()) {
                    val value = arr.optString(i, "").trim()
                    if (value.isNotEmpty()) add(value)
                }
            }
        }.getOrDefault(emptyList())
    }
}
