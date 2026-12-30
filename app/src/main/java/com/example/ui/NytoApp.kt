package com.example.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.model.NytoDestination
import com.example.core.model.TaskPriority
import com.example.ui.components.BinaryRainBackground
import com.example.ui.components.NytoBottomBar
import com.example.ui.components.NytoNavigationRail
import com.example.ui.screens.FoldersScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.NoteEditorScreen
import com.example.ui.screens.NotesScreen
import com.example.ui.screens.SearchScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.TasksScreen
import com.example.ui.screens.TodayScreen
import com.example.ui.theme.NytoTheme
import com.example.ui.util.DateTimeUtils

@Composable
fun NytoApp(
    viewModel: NytoViewModel,
    modifier: Modifier = Modifier
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val driveState by viewModel.driveState.collectAsStateWithLifecycle()
    val pendingImport by viewModel.pendingImport.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(Unit) {
        viewModel.messages.collect { message ->
            snackbarHostState.showSnackbar(message)
        }
    }

    val activeNote = remember(state.activeNoteId, state.notes) {
        state.activeNoteId?.let { id -> state.notes.firstOrNull { it.id == id } }
    }

    // Proper back navigation across custom destination stack
    BackHandler(enabled = activeNote == null && state.currentDestination != NytoDestination.HOME) {
        viewModel.navigateBack()
    }

    NytoTheme(themeMode = state.settings.themeMode) {
        BoxWithConstraints(modifier = modifier.fillMaxSize()) {
            val useNavigationRail = maxWidth >= 680.dp

            // Subtle animated binary background remains behind ALL content & never intercepts touches
            BinaryRainBackground(
                enabled = state.settings.binaryAnimationEnabled,
                intensity = state.settings.animationIntensity
            )

            if (activeNote != null) {
                NoteEditorScreen(
                    note = activeNote,
                    folders = state.folders,
                    allTasks = state.tasks,
                    saveStatus = state.saveStatus,
                    onSave = viewModel::saveNote,
                    onDelete = viewModel::deleteNote,
                    onToggleTaskLink = viewModel::toggleNoteTaskLink,
                    onQuickAddLinkedTask = { title ->
                        viewModel.createTask(
                            title = title,
                            priority = TaskPriority.MEDIUM,
                            folderId = activeNote.folderId,
                            linkToNoteId = activeNote.id
                        )
                    },
                    onBack = viewModel::closeNoteEditor
                )
            } else {
                Row(modifier = Modifier.fillMaxSize()) {
                    if (useNavigationRail) {
                        NytoNavigationRail(
                            currentDestination = state.currentDestination,
                            onSelect = viewModel::navigateTo
                        )
                    }

                    Scaffold(
                        modifier = Modifier.weight(1f),
                        containerColor = Color.Transparent,
                        contentWindowInsets = WindowInsets.safeDrawing,
                        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
                        bottomBar = {
                            if (!useNavigationRail) {
                                NytoBottomBar(
                                    currentDestination = state.currentDestination,
                                    onSelect = viewModel::navigateTo
                                )
                            }
                        }
                    ) { innerPadding ->
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(innerPadding)
                        ) {
                            AnimatedContent(
                                targetState = state.currentDestination,
                                transitionSpec = { fadeIn() togetherWith fadeOut() },
                                label = "nyto_destination_transition"
                            ) { destination ->
                                when (destination) {
                                    NytoDestination.HOME -> HomeScreen(
                                        state = state,
                                        onCreateNote = { viewModel.createAndOpenNote() },
                                        onOpenNote = viewModel::openNote,
                                        onQuickAddTask = { title, dueAt, priority ->
                                            viewModel.createTask(
                                                title = title,
                                                priority = priority,
                                                dueAt = dueAt
                                            )
                                        },
                                        onToggleTaskDone = viewModel::toggleTaskCompleted,
                                        onNavigate = viewModel::navigateTo,
                                        onOpenTasksFilter = { filter ->
                                            viewModel.setTaskViewFilter(filter)
                                            viewModel.navigateTo(NytoDestination.TODO)
                                        }
                                    )

                                    NytoDestination.TODAY -> TodayScreen(
                                        state = state,
                                        onAddTodayTask = { title ->
                                            viewModel.createTask(
                                                title = title,
                                                dueAt = DateTimeUtils.endOfToday()
                                            )
                                        },
                                        onToggleTaskDone = viewModel::toggleTaskCompleted,
                                        onOpenNote = viewModel::openNote,
                                        onOpenTasksFilter = { filter ->
                                            viewModel.setTaskViewFilter(filter)
                                            viewModel.navigateTo(NytoDestination.TODO)
                                        }
                                    )

                                    NytoDestination.NOTES -> NotesScreen(
                                        state = state,
                                        onCreateNote = viewModel::createAndOpenNote,
                                        onOpenNote = viewModel::openNote,
                                        onTogglePin = viewModel::toggleNotePin,
                                        onDeleteNote = viewModel::deleteNote,
                                        onSelectFolder = viewModel::setNotesFolderFilter,
                                        onSelectSort = viewModel::setNotesSortOrder
                                    )

                                    NytoDestination.TODO -> TasksScreen(
                                        state = state,
                                        onSelectView = viewModel::setTaskViewFilter,
                                        onSelectPriorityFilter = viewModel::setTaskPriorityFilter,
                                        onSelectFolderFilter = viewModel::setTaskFolderFilter,
                                        onCreateTask = { title, priority, folderId, dueAt ->
                                            viewModel.createTask(
                                                title = title,
                                                priority = priority,
                                                folderId = folderId,
                                                dueAt = dueAt
                                            )
                                        },
                                        onUpdateTask = viewModel::updateTask,
                                        onToggleDone = viewModel::toggleTaskCompleted,
                                        onTogglePin = viewModel::toggleTaskPin,
                                        onDeleteTask = viewModel::deleteTask,
                                        onToggleNoteLink = viewModel::toggleNoteTaskLink,
                                        onOpenNote = viewModel::openNote,
                                        onNotify = viewModel::emitMessage
                                    )

                                    NytoDestination.FOLDERS -> FoldersScreen(
                                        state = state,
                                        onCreateFolder = viewModel::createFolder,
                                        onRenameFolder = viewModel::renameFolder,
                                        onDeleteFolder = viewModel::deleteFolder,
                                        onOpenFolderInNotes = viewModel::openFolderInNotes,
                                        onOpenFolderInTasks = viewModel::openFolderInTasks
                                    )

                                    NytoDestination.SEARCH -> SearchScreen(
                                        state = state,
                                        onOpenNote = viewModel::openNote,
                                        onToggleTaskDone = viewModel::toggleTaskCompleted,
                                        onOpenTasks = { filter ->
                                            viewModel.setTaskViewFilter(filter)
                                            viewModel.navigateTo(NytoDestination.TODO)
                                        }
                                    )

                                    NytoDestination.SETTINGS -> SettingsScreen(
                                        state = state,
                                        driveState = driveState,
                                        pendingImport = pendingImport,
                                        onSetThemeMode = viewModel::setThemeMode,
                                        onSetBinaryEnabled = viewModel::setBinaryAnimationEnabled,
                                        onSetAnimationIntensity = viewModel::setAnimationIntensity,
                                        onSetCompactNotes = viewModel::setCompactNotesPreview,
                                        onSetShowTimestamps = viewModel::setShowNoteTimestamps,
                                        onSetShowTaskDescriptions = viewModel::setShowTaskDescriptions,
                                        onSetShowCompletedInAll = viewModel::setShowCompletedInAll,
                                        onGenerateBackupJson = viewModel::generateBackupJson,
                                        onStageImportJson = viewModel::stageImportFromJson,
                                        onDismissPendingImport = viewModel::dismissPendingImport,
                                        onConfirmPendingImport = viewModel::confirmPendingImport,
                                        onStartDriveAuth = viewModel::startGoogleDriveAuth,
                                        onDisconnectDrive = viewModel::disconnectGoogleDrive,
                                        onBackupNowToDrive = viewModel::backupNowToDrive,
                                        onRefreshDriveBackups = viewModel::refreshDriveBackups,
                                        onRestoreDriveBackup = viewModel::restoreFromDriveBackup,
                                        onClearAllData = viewModel::clearAllLocalData,
                                        onNotify = viewModel::emitMessage
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
