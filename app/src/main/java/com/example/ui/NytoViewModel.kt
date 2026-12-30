package com.example.ui

import android.content.Intent
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.core.model.AnimationIntensity
import com.example.core.model.BackupValidationResult
import com.example.core.model.ChecklistItem
import com.example.core.model.ImportMergeMode
import com.example.core.model.ImportSummary
import com.example.core.model.NoteSortOrder
import com.example.core.model.NytoBackupPayload
import com.example.core.model.NytoDestination
import com.example.core.model.NytoFolder
import com.example.core.model.NytoNote
import com.example.core.model.NytoSettings
import com.example.core.model.NytoTag
import com.example.core.model.NytoTask
import com.example.core.model.TaskPriority
import com.example.core.model.TaskViewFilter
import com.example.core.model.ThemeMode
import com.example.data.drive.DriveBackupFile
import com.example.data.drive.DriveResult
import com.example.data.drive.GoogleDriveBackupManager
import com.example.data.repository.NytoRepository
import com.example.ui.util.DateTimeUtils
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.util.UUID

sealed interface SaveStatus {
    data object Idle : SaveStatus
    data object Saving : SaveStatus
    data class Saved(val atMillis: Long) : SaveStatus
    data class Error(val message: String) : SaveStatus
}

data class PendingImportState(
    val payload: NytoBackupPayload,
    val warnings: List<String>,
    val sourceLabel: String
)

data class DriveUiState(
    val isConfigured: Boolean = false,
    val isConnected: Boolean = false,
    val isBusy: Boolean = false,
    val connectedEmail: String? = null,
    val backups: List<DriveBackupFile> = emptyList(),
    val statusMessage: String? = null,
    val errorMessage: String? = null
)

data class NytoUiState(
    val notes: List<NytoNote> = emptyList(),
    val tasks: List<NytoTask> = emptyList(),
    val folders: List<NytoFolder> = emptyList(),
    val tags: List<NytoTag> = emptyList(),
    val settings: NytoSettings = NytoSettings(),
    val currentDestination: NytoDestination = NytoDestination.HOME,
    val backStack: List<NytoDestination> = emptyList(),
    val activeNoteId: String? = null,
    val selectedNotesFolderId: String? = null,
    val selectedNotesSort: NoteSortOrder = NoteSortOrder.MODIFIED_DESC,
    val selectedTaskView: TaskViewFilter = TaskViewFilter.ALL,
    val selectedTaskPriority: TaskPriority? = null,
    val selectedTaskFolderId: String? = null,
    val saveStatus: SaveStatus = SaveStatus.Idle
)

class NytoViewModel(
    private val repository: NytoRepository,
    private val driveManager: GoogleDriveBackupManager
) : ViewModel() {

    private val _currentDestination = MutableStateFlow(NytoDestination.HOME)
    private val _backStack = MutableStateFlow<List<NytoDestination>>(emptyList())
    private val _activeNoteId = MutableStateFlow<String?>(null)
    private val _selectedNotesFolderId = MutableStateFlow<String?>(null)
    private val _selectedNotesSort = MutableStateFlow(NoteSortOrder.MODIFIED_DESC)
    private val _selectedTaskView = MutableStateFlow(TaskViewFilter.ALL)
    private val _selectedTaskPriority = MutableStateFlow<TaskPriority?>(null)
    private val _selectedTaskFolderId = MutableStateFlow<String?>(null)
    private val _saveStatus = MutableStateFlow<SaveStatus>(SaveStatus.Idle)

    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val messages = _messages.asSharedFlow()

    private val _pendingImport = MutableStateFlow<PendingImportState?>(null)
    val pendingImport: StateFlow<PendingImportState?> = _pendingImport.asStateFlow()

    private val _driveState = MutableStateFlow(
        DriveUiState(
            isConfigured = driveManager.isConfigured,
            isConnected = driveManager.isConnected,
            connectedEmail = driveManager.connectedEmail
        )
    )
    val driveState: StateFlow<DriveUiState> = _driveState.asStateFlow()

    private val navStateFlow = combine(
        _currentDestination,
        _backStack,
        _activeNoteId,
        _selectedNotesFolderId,
        _selectedNotesSort
    ) { dest, stack, noteId, folderId, sort ->
        NavTuple(dest, stack, noteId, folderId, sort)
    }

    private val filterStateFlow = combine(
        _selectedTaskView,
        _selectedTaskPriority,
        _selectedTaskFolderId,
        _saveStatus
    ) { taskView, priority, taskFolder, saveStatus ->
        FilterTuple(taskView, priority, taskFolder, saveStatus)
    }

    val uiState: StateFlow<NytoUiState> = combine(
        repository.notesFlow,
        repository.tasksFlow,
        repository.foldersFlow,
        repository.tagsFlow,
        repository.settingsFlow
    ) { notes, tasks, folders, tags, settings ->
        DataTuple(notes, tasks, folders, tags, settings)
    }.combine(navStateFlow) { data, nav ->
        data to nav
    }.combine(filterStateFlow) { (data, nav), filter ->
        NytoUiState(
            notes = data.notes,
            tasks = data.tasks,
            folders = data.folders,
            tags = data.tags,
            settings = data.settings,
            currentDestination = nav.destination,
            backStack = nav.backStack,
            activeNoteId = nav.activeNoteId,
            selectedNotesFolderId = nav.selectedNotesFolderId,
            selectedNotesSort = nav.selectedNotesSort,
            selectedTaskView = filter.taskView,
            selectedTaskPriority = filter.taskPriority,
            selectedTaskFolderId = filter.taskFolderId,
            saveStatus = filter.saveStatus
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = NytoUiState()
    )

    // --- Navigation ---

    fun navigateTo(destination: NytoDestination) {
        val current = _currentDestination.value
        if (current == destination) return
        _activeNoteId.value = null
        if (destination == NytoDestination.HOME) {
            _backStack.value = emptyList()
        } else {
            val nextStack = (_backStack.value + current).distinct().takeLast(6)
            _backStack.value = nextStack
        }
        _currentDestination.value = destination
    }

    fun navigateBack(): Boolean {
        if (_activeNoteId.value != null) {
            _activeNoteId.value = null
            _saveStatus.value = SaveStatus.Idle
            return true
        }
        val stack = _backStack.value
        if (stack.isNotEmpty()) {
            _currentDestination.value = stack.last()
            _backStack.value = stack.dropLast(1)
            return true
        }
        if (_currentDestination.value != NytoDestination.HOME) {
            _currentDestination.value = NytoDestination.HOME
            return true
        }
        return false
    }

    fun openFolderInNotes(folderId: String?) {
        _selectedNotesFolderId.value = folderId
        navigateTo(NytoDestination.NOTES)
    }

    fun openFolderInTasks(folderId: String?) {
        _selectedTaskFolderId.value = folderId
        navigateTo(NytoDestination.TODO)
    }

    fun setNotesFolderFilter(folderId: String?) {
        _selectedNotesFolderId.value = folderId
    }

    fun setNotesSortOrder(order: NoteSortOrder) {
        _selectedNotesSort.value = order
    }

    fun setTaskViewFilter(view: TaskViewFilter) {
        _selectedTaskView.value = view
    }

    fun setTaskPriorityFilter(priority: TaskPriority?) {
        _selectedTaskPriority.value = if (_selectedTaskPriority.value == priority) null else priority
    }

    fun setTaskFolderFilter(folderId: String?) {
        _selectedTaskFolderId.value = folderId
    }

    // --- Notes Actions ---

    fun createAndOpenNote(folderId: String? = null) {
        viewModelScope.launch {
            runCatching {
                repository.createNote(folderId = folderId)
            }.onSuccess { note ->
                _saveStatus.value = SaveStatus.Saved(note.updatedAt)
                _activeNoteId.value = note.id
            }.onFailure { err ->
                emitMessage("Could not create note: ${err.message ?: "storage error"}")
            }
        }
    }

    fun openNote(noteId: String) {
        _saveStatus.value = SaveStatus.Idle
        _activeNoteId.value = noteId
    }

    fun closeNoteEditor() {
        _activeNoteId.value = null
        _saveStatus.value = SaveStatus.Idle
    }

    fun saveNote(note: NytoNote) {
        _saveStatus.value = SaveStatus.Saving
        viewModelScope.launch {
            runCatching {
                repository.saveNote(note)
            }.onSuccess {
                _saveStatus.value = SaveStatus.Saved(System.currentTimeMillis())
            }.onFailure { err ->
                _saveStatus.value = SaveStatus.Error(err.message ?: "Save failed")
            }
        }
    }

    fun toggleNotePin(note: NytoNote) {
        viewModelScope.launch {
            runCatching { repository.toggleNotePin(note) }
                .onFailure { emitMessage("Could not update pin state.") }
        }
    }

    fun deleteNote(noteId: String) {
        viewModelScope.launch {
            runCatching { repository.deleteNote(noteId) }
                .onSuccess {
                    if (_activeNoteId.value == noteId) {
                        _activeNoteId.value = null
                    }
                    emitMessage("Note deleted")
                }
                .onFailure { emitMessage("Could not delete note.") }
        }
    }

    fun addChecklistItem(note: NytoNote, text: String) {
        val clean = text.trim()
        if (clean.isEmpty()) return
        val item = ChecklistItem(id = UUID.randomUUID().toString(), text = clean, isChecked = false)
        saveNote(note.copy(checklist = note.checklist + item))
    }

    // --- Task Actions ---

    fun createTask(
        title: String,
        description: String = "",
        priority: TaskPriority = TaskPriority.MEDIUM,
        folderId: String? = null,
        dueAt: Long? = null,
        reminderAt: Long? = null,
        linkToNoteId: String? = null
    ) {
        val clean = title.trim()
        if (clean.isEmpty()) return
        viewModelScope.launch {
            runCatching {
                repository.createTask(
                    title = clean,
                    description = description,
                    priority = priority,
                    folderId = folderId,
                    dueAt = dueAt,
                    reminderAt = reminderAt,
                    linkToNoteId = linkToNoteId
                )
            }.onFailure {
                emitMessage("Could not save task.")
            }
        }
    }

    fun updateTask(task: NytoTask) {
        if (task.title.isBlank()) return
        viewModelScope.launch {
            runCatching { repository.saveTask(task) }
                .onFailure { emitMessage("Could not update task.") }
        }
    }

    fun toggleTaskCompleted(task: NytoTask) {
        viewModelScope.launch {
            runCatching { repository.toggleTaskCompleted(task) }
                .onFailure { emitMessage("Could not update task status.") }
        }
    }

    fun toggleTaskPin(task: NytoTask) {
        viewModelScope.launch {
            runCatching { repository.toggleTaskPin(task) }
                .onFailure { emitMessage("Could not update task pin.") }
        }
    }

    fun deleteTask(taskId: String) {
        viewModelScope.launch {
            runCatching { repository.deleteTask(taskId) }
                .onSuccess { emitMessage("Task deleted") }
                .onFailure { emitMessage("Could not delete task.") }
        }
    }

    fun toggleNoteTaskLink(noteId: String, taskId: String, currentlyLinked: Boolean) {
        viewModelScope.launch {
            runCatching {
                if (currentlyLinked) {
                    repository.unlinkNoteAndTask(noteId, taskId)
                } else {
                    repository.linkNoteAndTask(noteId, taskId)
                }
            }.onFailure { emitMessage("Could not update link.") }
        }
    }

    // --- Folders ---

    fun createFolder(name: String, colorHex: Long) {
        val clean = name.trim()
        if (clean.isEmpty()) return
        viewModelScope.launch {
            runCatching { repository.createFolder(clean, colorHex) }
                .onFailure { emitMessage("Could not create folder.") }
        }
    }

    fun renameFolder(folder: NytoFolder, newName: String, colorHex: Long = folder.colorHex) {
        val clean = newName.trim()
        if (clean.isEmpty()) return
        viewModelScope.launch {
            runCatching { repository.updateFolder(folder.copy(name = clean, colorHex = colorHex)) }
                .onFailure { emitMessage("Could not update folder.") }
        }
    }

    fun deleteFolder(folderId: String) {
        viewModelScope.launch {
            runCatching {
                repository.deleteFolder(folderId)
                if (_selectedNotesFolderId.value == folderId) _selectedNotesFolderId.value = null
                if (_selectedTaskFolderId.value == folderId) _selectedTaskFolderId.value = null
            }.onSuccess {
                emitMessage("Folder removed (items kept safely)")
            }.onFailure {
                emitMessage("Could not delete folder.")
            }
        }
    }

    // --- Settings ---

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch { repository.preferences.updateThemeMode(mode) }
    }

    fun setBinaryAnimationEnabled(enabled: Boolean) {
        viewModelScope.launch { repository.preferences.updateBinaryAnimationEnabled(enabled) }
    }

    fun setAnimationIntensity(intensity: AnimationIntensity) {
        viewModelScope.launch { repository.preferences.updateAnimationIntensity(intensity) }
    }

    fun setCompactNotesPreview(compact: Boolean) {
        viewModelScope.launch { repository.preferences.updateCompactNotesPreview(compact) }
    }

    fun setShowNoteTimestamps(show: Boolean) {
        viewModelScope.launch { repository.preferences.updateShowNoteTimestamps(show) }
    }

    fun setShowTaskDescriptions(show: Boolean) {
        viewModelScope.launch { repository.preferences.updateShowTaskDescriptions(show) }
    }

    fun setShowCompletedInAll(show: Boolean) {
        viewModelScope.launch { repository.preferences.updateShowCompletedInAll(show) }
    }

    fun clearAllLocalData() {
        viewModelScope.launch {
            runCatching {
                repository.clearAllLocalData()
                driveManager.disconnect()
                _driveState.value = _driveState.value.copy(
                    isConnected = false,
                    connectedEmail = null,
                    backups = emptyList(),
                    statusMessage = "Local data cleared"
                )
            }.onSuccess {
                emitMessage("All local NYTO data cleared")
            }.onFailure {
                emitMessage("Failed to clear local data.")
            }
        }
    }

    // --- Local JSON Export / Import ---

    suspend fun generateBackupJson(): String = repository.buildBackupJson()

    fun stageImportFromJson(rawJson: String, sourceLabel: String) {
        when (val result = repository.validateBackupJson(rawJson)) {
            is BackupValidationResult.Valid -> {
                _pendingImport.value = PendingImportState(
                    payload = result.payload,
                    warnings = result.warnings,
                    sourceLabel = sourceLabel
                )
            }
            is BackupValidationResult.Invalid -> {
                emitMessage("Import rejected: ${result.error}")
            }
        }
    }

    fun dismissPendingImport() {
        _pendingImport.value = null
    }

    fun confirmPendingImport(mode: ImportMergeMode, includeSettings: Boolean) {
        val pending = _pendingImport.value ?: return
        _pendingImport.value = null
        viewModelScope.launch {
            runCatching {
                repository.applyBackup(
                    payload = pending.payload,
                    mode = mode,
                    includeSettings = includeSettings,
                    warnings = pending.warnings
                )
            }.onSuccess { summary: ImportSummary ->
                val detail = "Restored ${summary.notesImported} notes, ${summary.tasksImported} tasks" +
                    if (summary.skippedDuplicates > 0) " (${summary.skippedDuplicates} skipped)" else ""
                emitMessage(detail)
            }.onFailure { err ->
                emitMessage("Restore failed: ${err.message ?: "storage error"}")
            }
        }
    }

    // --- Google Drive Backup (official Drive REST v3 appDataFolder + OAuth PKCE) ---

    fun startGoogleDriveAuth(onLaunchIntent: (Intent) -> Unit) {
        when (val result = driveManager.createAuthorizationIntent()) {
            is DriveResult.Success -> {
                _driveState.value = _driveState.value.copy(
                    errorMessage = null,
                    statusMessage = "Opening Google sign-in…"
                )
                onLaunchIntent(result.value)
            }
            is DriveResult.Error -> {
                _driveState.value = _driveState.value.copy(
                    errorMessage = result.message,
                    statusMessage = null
                )
            }
        }
    }

    fun handleOAuthRedirect(uri: Uri) {
        viewModelScope.launch {
            _driveState.value = _driveState.value.copy(isBusy = true, errorMessage = null)
            when (val result = driveManager.handleOAuthRedirect(uri)) {
                is DriveResult.Success -> {
                    val email = result.value.accountEmail
                    repository.preferences.updateDriveStatus(
                        email = email,
                        lastBackupAt = null,
                        status = "Connected"
                    )
                    _driveState.value = _driveState.value.copy(
                        isBusy = false,
                        isConnected = true,
                        connectedEmail = email,
                        statusMessage = "Connected to Google Drive"
                    )
                    refreshDriveBackups()
                }
                is DriveResult.Error -> {
                    _driveState.value = _driveState.value.copy(
                        isBusy = false,
                        errorMessage = result.message
                    )
                }
            }
        }
    }

    fun disconnectGoogleDrive() {
        driveManager.disconnect()
        viewModelScope.launch {
            repository.preferences.updateDriveStatus(
                email = null,
                lastBackupAt = null,
                status = "Disconnected"
            )
            _driveState.value = _driveState.value.copy(
                isConnected = false,
                connectedEmail = null,
                backups = emptyList(),
                statusMessage = "Disconnected from Google Drive",
                errorMessage = null
            )
        }
    }

    fun backupNowToDrive() {
        viewModelScope.launch {
            _driveState.value = _driveState.value.copy(isBusy = true, errorMessage = null)
            val json = runCatching { repository.buildBackupJson() }.getOrElse {
                _driveState.value = _driveState.value.copy(
                    isBusy = false,
                    errorMessage = "Could not serialize local backup."
                )
                return@launch
            }
            val fileName = DateTimeUtils.formatBackupFileName()
            when (val result = driveManager.uploadBackupJson(json, fileName)) {
                is DriveResult.Success -> {
                    val now = System.currentTimeMillis()
                    repository.preferences.updateDriveStatus(
                        email = driveManager.connectedEmail,
                        lastBackupAt = now,
                        status = "Synced ${result.value.name}"
                    )
                    _driveState.value = _driveState.value.copy(
                        isBusy = false,
                        statusMessage = "Backup uploaded to app-private Drive folder."
                    )
                    refreshDriveBackups()
                }
                is DriveResult.Error -> {
                    _driveState.value = _driveState.value.copy(
                        isBusy = false,
                        errorMessage = result.message
                    )
                }
            }
        }
    }

    fun refreshDriveBackups() {
        viewModelScope.launch {
            _driveState.value = _driveState.value.copy(isBusy = true, errorMessage = null)
            when (val result = driveManager.listBackups()) {
                is DriveResult.Success -> {
                    _driveState.value = _driveState.value.copy(
                        isBusy = false,
                        backups = result.value
                    )
                }
                is DriveResult.Error -> {
                    _driveState.value = _driveState.value.copy(
                        isBusy = false,
                        errorMessage = result.message
                    )
                }
            }
        }
    }

    fun restoreFromDriveBackup(file: DriveBackupFile) {
        viewModelScope.launch {
            _driveState.value = _driveState.value.copy(isBusy = true, errorMessage = null)
            when (val result = driveManager.downloadBackup(file.id)) {
                is DriveResult.Success -> {
                    _driveState.value = _driveState.value.copy(isBusy = false)
                    stageImportFromJson(result.value, "Google Drive • ${file.name}")
                }
                is DriveResult.Error -> {
                    _driveState.value = _driveState.value.copy(
                        isBusy = false,
                        errorMessage = result.message
                    )
                }
            }
        }
    }

    fun emitMessage(message: String) {
        _messages.tryEmit(message)
    }

    private data class DataTuple(
        val notes: List<NytoNote>,
        val tasks: List<NytoTask>,
        val folders: List<NytoFolder>,
        val tags: List<NytoTag>,
        val settings: NytoSettings
    )

    private data class NavTuple(
        val destination: NytoDestination,
        val backStack: List<NytoDestination>,
        val activeNoteId: String?,
        val selectedNotesFolderId: String?,
        val selectedNotesSort: NoteSortOrder
    )

    private data class FilterTuple(
        val taskView: TaskViewFilter,
        val taskPriority: TaskPriority?,
        val taskFolderId: String?,
        val saveStatus: SaveStatus
    )
}

class NytoViewModelFactory(
    private val repository: NytoRepository,
    private val driveManager: GoogleDriveBackupManager
) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        if (modelClass.isAssignableFrom(NytoViewModel::class.java)) {
            return NytoViewModel(repository, driveManager) as T
        }
        throw IllegalArgumentException("Unknown ViewModel class: ${modelClass.name}")
    }
}
