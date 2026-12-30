package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AddTask
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.automirrored.outlined.NoteAdd
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.core.model.NytoDestination
import com.example.core.model.NytoNote
import com.example.core.model.NytoTask
import com.example.core.model.TaskPriority
import com.example.core.model.TaskViewFilter
import com.example.ui.NytoUiState
import com.example.ui.components.EmptyStatePanel
import com.example.ui.components.GlassCard
import com.example.ui.components.MetaChip
import com.example.ui.components.NytoBrandLogo
import com.example.ui.components.OfflineStatusPill
import com.example.ui.components.PriorityBadge
import com.example.ui.components.SectionHeader
import com.example.ui.theme.LocalNytoColors
import com.example.ui.util.DateTimeUtils

@Composable
fun HomeScreen(
    state: NytoUiState,
    onCreateNote: () -> Unit,
    onOpenNote: (String) -> Unit,
    onQuickAddTask: (title: String, dueAt: Long?, priority: TaskPriority) -> Unit,
    onToggleTaskDone: (NytoTask) -> Unit,
    onNavigate: (NytoDestination) -> Unit,
    onOpenTasksFilter: (TaskViewFilter) -> Unit,
    modifier: Modifier = Modifier
) {
    val extra = LocalNytoColors.current
    var showQuickTaskInput by remember { mutableStateOf(false) }
    var quickTaskTitle by remember { mutableStateOf("") }
    var quickTaskDueToday by remember { mutableStateOf(true) }

    val pendingCount = state.tasks.count { !it.isCompleted }
    val completedCount = state.tasks.count { it.isCompleted }
    val totalTasks = state.tasks.size
    val progress = if (totalTasks > 0) completedCount.toFloat() / totalTasks.toFloat() else 0f

    val todaysTasks = remember(state.tasks) {
        state.tasks.filter { !it.isCompleted && (DateTimeUtils.isDueToday(it.dueAt) || DateTimeUtils.isOverdue(it.dueAt, false)) }
            .take(5)
    }
    val upcomingTasks = remember(state.tasks) {
        state.tasks.filter { DateTimeUtils.isUpcoming(it.dueAt, it.isCompleted) }
            .sortedBy { it.dueAt }
            .take(4)
    }
    val pinnedNotes = remember(state.notes) {
        state.notes.filter { it.isPinned }.take(4)
    }
    val recentNotes = remember(state.notes) {
        state.notes.sortedByDescending { it.updatedAt }.take(4)
    }

    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 720.dp),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Top Brand Bar
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    NytoBrandLogo(height = 28.dp)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        OfflineStatusPill()
                        IconButton(
                            onClick = { onNavigate(NytoDestination.SEARCH) },
                            modifier = Modifier.testTag("home_search_button")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Search,
                                contentDescription = "Search NYTO",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        IconButton(
                            onClick = { onNavigate(NytoDestination.SETTINGS) },
                            modifier = Modifier.testTag("home_settings_button")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Settings,
                                contentDescription = "Settings",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            // Greeting + Progress Cockpit
            item {
                GlassCard(highlighted = true, contentPadding = 18.dp) {
                    Text(
                        text = DateTimeUtils.formatCurrentDate().uppercase(),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = DateTimeUtils.greetingForNow(),
                        style = MaterialTheme.typography.headlineLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = "Your mind. Your notes. Your day.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(16.dp))

                    // Progress metrics
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.Bottom
                    ) {
                        Column {
                            Text(
                                text = "$pendingCount pending",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "$completedCount of $totalTasks tasks completed",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Text(
                            text = "${(progress * 100).toInt()}%",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    LinearProgressIndicator(
                        progress = { progress },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(RoundedCornerShape(999.dp)),
                        color = MaterialTheme.colorScheme.primary,
                        trackColor = MaterialTheme.colorScheme.surfaceVariant
                    )

                    Spacer(Modifier.height(16.dp))

                    // Quick Action Buttons (inline, zero modal pop-ups)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Surface(
                            onClick = onCreateNote,
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("home_quick_note_button")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.Center
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Outlined.NoteAdd,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onPrimary,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = "Quick Note",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onPrimary,
                                    maxLines = 1
                                )
                            }
                        }

                        Surface(
                            onClick = { showQuickTaskInput = !showQuickTaskInput },
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            border = androidx.compose.foundation.BorderStroke(1.dp, extra.cardBorderAccent),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("home_quick_task_button")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.AddTask,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = "Quick Task",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1
                                )
                            }
                        }
                    }

                    // Inline Quick Task Creator
                    AnimatedVisibility(
                        visible = showQuickTaskInput,
                        enter = expandVertically() + fadeIn(),
                        exit = shrinkVertically() + fadeOut()
                    ) {
                        Column(modifier = Modifier.padding(top = 12.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedTextField(
                                    value = quickTaskTitle,
                                    onValueChange = { quickTaskTitle = it },
                                    placeholder = { Text("What needs doing?") },
                                    singleLine = true,
                                    shape = RoundedCornerShape(12.dp),
                                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                                    keyboardActions = KeyboardActions(
                                        onDone = {
                                            if (quickTaskTitle.isNotBlank()) {
                                                onQuickAddTask(
                                                    quickTaskTitle,
                                                    if (quickTaskDueToday) DateTimeUtils.endOfToday() else null,
                                                    TaskPriority.MEDIUM
                                                )
                                                quickTaskTitle = ""
                                                showQuickTaskInput = false
                                            }
                                        }
                                    ),
                                    colors = OutlinedTextFieldDefaults.colors(
                                        focusedBorderColor = MaterialTheme.colorScheme.primary,
                                        unfocusedBorderColor = extra.cardBorder,
                                        focusedContainerColor = MaterialTheme.colorScheme.background.copy(alpha = 0.6f),
                                        unfocusedContainerColor = MaterialTheme.colorScheme.background.copy(alpha = 0.4f)
                                    ),
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("home_quick_task_input")
                                )
                                Surface(
                                    onClick = {
                                        if (quickTaskTitle.isNotBlank()) {
                                            onQuickAddTask(
                                                quickTaskTitle,
                                                if (quickTaskDueToday) DateTimeUtils.endOfToday() else null,
                                                TaskPriority.MEDIUM
                                            )
                                            quickTaskTitle = ""
                                            showQuickTaskInput = false
                                        }
                                    },
                                    shape = RoundedCornerShape(12.dp),
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.testTag("home_quick_task_submit")
                                ) {
                                    Box(
                                        modifier = Modifier.size(48.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Add,
                                            contentDescription = "Add task",
                                            tint = MaterialTheme.colorScheme.onPrimary
                                        )
                                    }
                                }
                            }
                            Spacer(Modifier.height(8.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Surface(
                                    onClick = { quickTaskDueToday = !quickTaskDueToday },
                                    shape = RoundedCornerShape(8.dp),
                                    color = if (quickTaskDueToday) MaterialTheme.colorScheme.primaryContainer
                                    else MaterialTheme.colorScheme.surfaceVariant
                                ) {
                                    Text(
                                        text = if (quickTaskDueToday) "Due Today" else "No Due Date",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (quickTaskDueToday) MaterialTheme.colorScheme.onPrimaryContainer
                                        else MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Welcome empty panel when database is completely fresh
            if (state.notes.isEmpty() && state.tasks.isEmpty()) {
                item {
                    EmptyStatePanel(
                        icon = Icons.Outlined.Description,
                        title = "Your private workspace is ready",
                        subtitle = "Everything is stored locally on your device. Capture your first note or add a task above.",
                        actionLabel = "Write First Note",
                        onAction = onCreateNote
                    )
                }
            }

            // Today's Tasks Section
            if (todaysTasks.isNotEmpty()) {
                item {
                    SectionHeader(
                        title = "Today's Tasks",
                        count = todaysTasks.size,
                        actionLabel = "View all",
                        onAction = { onOpenTasksFilter(TaskViewFilter.TODAY) }
                    )
                }
                item {
                    GlassCard(contentPadding = 10.dp) {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            todaysTasks.forEach { task ->
                                CompactTaskRow(
                                    task = task,
                                    onToggleDone = { onToggleTaskDone(task) },
                                    onClick = { onOpenTasksFilter(TaskViewFilter.TODAY) }
                                )
                            }
                        }
                    }
                }
            }

            // Upcoming Deadlines
            if (upcomingTasks.isNotEmpty()) {
                item {
                    SectionHeader(
                        title = "Upcoming Deadlines",
                        count = upcomingTasks.size,
                        actionLabel = "To-Do",
                        onAction = { onOpenTasksFilter(TaskViewFilter.UPCOMING) }
                    )
                }
                item {
                    GlassCard(contentPadding = 10.dp) {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            upcomingTasks.forEach { task ->
                                CompactTaskRow(
                                    task = task,
                                    onToggleDone = { onToggleTaskDone(task) },
                                    onClick = { onOpenTasksFilter(TaskViewFilter.UPCOMING) }
                                )
                            }
                        }
                    }
                }
            }

            // Pinned Notes
            if (pinnedNotes.isNotEmpty()) {
                item {
                    SectionHeader(
                        title = "Pinned Notes",
                        count = pinnedNotes.size,
                        actionLabel = "Notes",
                        onAction = { onNavigate(NytoDestination.NOTES) }
                    )
                }
                item {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        items(pinnedNotes, key = { "pin_${it.id}" }) { note ->
                            PinnedNoteTile(note = note, onClick = { onOpenNote(note.id) })
                        }
                    }
                }
            }

            // Recent Notes
            if (recentNotes.isNotEmpty()) {
                item {
                    SectionHeader(
                        title = "Recent Notes",
                        count = recentNotes.size,
                        actionLabel = "All notes",
                        onAction = { onNavigate(NytoDestination.NOTES) }
                    )
                }
                items(recentNotes, key = { "recent_${it.id}" }) { note ->
                    val folderName = state.folders.firstOrNull { it.id == note.folderId }?.name
                    RecentNoteRow(
                        note = note,
                        folderName = folderName,
                        showTimestamp = state.settings.showNoteTimestamps,
                        onClick = { onOpenNote(note.id) }
                    )
                }
            }
        }
    }
}

@Composable
fun CompactTaskRow(
    task: NytoTask,
    onToggleDone: () -> Unit,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val extra = LocalNytoColors.current
    val overdue = DateTimeUtils.isOverdue(task.dueAt, task.isCompleted)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(end = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconButton(onClick = onToggleDone) {
            Icon(
                imageVector = if (task.isCompleted) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                contentDescription = if (task.isCompleted) "Mark incomplete" else "Mark complete",
                tint = if (task.isCompleted) extra.success else MaterialTheme.colorScheme.primary
            )
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = task.title,
                style = MaterialTheme.typography.bodyMedium,
                color = if (task.isCompleted) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                textDecoration = if (task.isCompleted) TextDecoration.LineThrough else TextDecoration.None,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (task.dueAt != null) {
                Text(
                    text = DateTimeUtils.formatDueLabel(task.dueAt),
                    style = MaterialTheme.typography.labelSmall,
                    color = if (overdue) extra.danger else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        Spacer(Modifier.width(8.dp))
        PriorityBadge(priority = task.priority)
    }
}

@Composable
private fun PinnedNoteTile(
    note: NytoNote,
    onClick: () -> Unit
) {
    GlassCard(
        highlighted = true,
        onClick = onClick,
        contentPadding = 14.dp,
        modifier = Modifier.width(190.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.PushPin,
                contentDescription = "Pinned",
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(14.dp)
            )
            Text(
                text = note.title.ifBlank { "Untitled note" },
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Spacer(Modifier.height(6.dp))
        Text(
            text = note.body.ifBlank {
                if (note.checklist.isNotEmpty()) "${note.checklist.count { it.isChecked }}/${note.checklist.size} checklist items"
                else "Empty note"
            },
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = DateTimeUtils.formatRelativeTimestamp(note.updatedAt),
            style = MaterialTheme.typography.labelSmall,
            color = LocalNytoColors.current.dimText
        )
    }
}

@Composable
private fun RecentNoteRow(
    note: NytoNote,
    folderName: String?,
    showTimestamp: Boolean,
    onClick: () -> Unit
) {
    GlassCard(onClick = onClick, contentPadding = 14.dp) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = note.title.ifBlank { "Untitled note" },
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            if (note.isPinned) {
                Icon(
                    imageVector = Icons.Outlined.PushPin,
                    contentDescription = "Pinned",
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(15.dp)
                )
            }
        }
        if (note.body.isNotBlank()) {
            Spacer(Modifier.height(4.dp))
            Text(
                text = note.body,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
        Spacer(Modifier.height(8.dp))
        Row(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (folderName != null) {
                MetaChip(text = folderName, tint = MaterialTheme.colorScheme.primary)
            }
            if (showTimestamp) {
                MetaChip(
                    text = DateTimeUtils.formatRelativeTimestamp(note.updatedAt),
                    icon = Icons.Outlined.Schedule
                )
            }
            if (note.checklist.isNotEmpty()) {
                val done = note.checklist.count { it.isChecked }
                MetaChip(
                    text = "$done/${note.checklist.size}",
                    icon = Icons.Outlined.CheckCircle
                )
            }
        }
    }
}
