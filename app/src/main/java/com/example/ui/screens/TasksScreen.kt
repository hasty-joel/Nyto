package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Alarm
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.core.model.NytoFolder
import com.example.core.model.NytoNote
import com.example.core.model.NytoTask
import com.example.core.model.TaskPriority
import com.example.core.model.TaskViewFilter
import com.example.ui.NytoUiState
import com.example.ui.components.EmptyStatePanel
import com.example.ui.components.GlassCard
import com.example.ui.components.MetaChip
import com.example.ui.components.PriorityBadge
import com.example.ui.theme.LocalNytoColors
import com.example.ui.util.DateTimeUtils

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun TasksScreen(
    state: NytoUiState,
    onSelectView: (TaskViewFilter) -> Unit,
    onSelectPriorityFilter: (TaskPriority?) -> Unit,
    onSelectFolderFilter: (String?) -> Unit,
    onCreateTask: (title: String, priority: TaskPriority, folderId: String?, dueAt: Long?) -> Unit,
    onUpdateTask: (NytoTask) -> Unit,
    onToggleDone: (NytoTask) -> Unit,
    onTogglePin: (NytoTask) -> Unit,
    onDeleteTask: (String) -> Unit,
    onToggleNoteLink: (noteId: String, taskId: String, currentlyLinked: Boolean) -> Unit,
    onOpenNote: (String) -> Unit,
    onNotify: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val extra = LocalNytoColors.current
    val context = LocalContext.current

    var inlineTitle by remember { mutableStateOf("") }
    var inlinePriority by remember { mutableStateOf(TaskPriority.MEDIUM) }
    var inlineDuePreset by remember { mutableStateOf<Long?>(null) }
    var expandedTaskId by remember { mutableStateOf<String?>(null) }
    var datePickerTask by remember { mutableStateOf<NytoTask?>(null) }
    var pendingDeleteTask by remember { mutableStateOf<NytoTask?>(null) }
    var pendingReminderTask by remember { mutableStateOf<NytoTask?>(null) }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        val task = pendingReminderTask
        pendingReminderTask = null
        if (granted && task != null) {
            val trigger = (task.dueAt ?: (System.currentTimeMillis() + 3_600_000L))
                .coerceAtLeast(System.currentTimeMillis() + 60_000L)
            onUpdateTask(task.copy(reminderAt = trigger))
            onNotify("Reminder scheduled for ${DateTimeUtils.formatReminderLabel(trigger)}")
        } else if (!granted) {
            onNotify("Notification permission denied. Task saved without alert.")
        }
    }

    val filteredTasks = remember(
        state.tasks,
        state.selectedTaskView,
        state.selectedTaskPriority,
        state.selectedTaskFolderId,
        state.settings.showCompletedInAll
    ) {
        val byFolderAndPriority = state.tasks.filter { task ->
            val okFolder = state.selectedTaskFolderId == null || task.folderId == state.selectedTaskFolderId
            val okPriority = state.selectedTaskPriority == null || task.priority == state.selectedTaskPriority
            okFolder && okPriority
        }
        val byView = when (state.selectedTaskView) {
            TaskViewFilter.ALL -> if (state.settings.showCompletedInAll) byFolderAndPriority
            else byFolderAndPriority.filter { !it.isCompleted }
            TaskViewFilter.TODAY -> byFolderAndPriority.filter {
                !it.isCompleted && (DateTimeUtils.isDueToday(it.dueAt) || DateTimeUtils.isOverdue(it.dueAt, false))
            }
            TaskViewFilter.UPCOMING -> byFolderAndPriority.filter { DateTimeUtils.isUpcoming(it.dueAt, it.isCompleted) }
            TaskViewFilter.OVERDUE -> byFolderAndPriority.filter { DateTimeUtils.isOverdue(it.dueAt, it.isCompleted) }
            TaskViewFilter.COMPLETED -> byFolderAndPriority.filter { it.isCompleted }
        }
        byView.sortedWith(
            compareBy<NytoTask> { it.isCompleted }
                .thenByDescending { it.isPinned }
                .thenBy { it.dueAt ?: Long.MAX_VALUE }
                .thenByDescending { it.priority.level }
        )
    }

    val totalCount = state.tasks.size
    val doneCount = state.tasks.count { it.isCompleted }
    val progress = if (totalCount > 0) doneCount.toFloat() / totalCount.toFloat() else 0f

    fun submitInlineTask() {
        val clean = inlineTitle.trim()
        if (clean.isEmpty()) return
        val due = inlineDuePreset ?: if (state.selectedTaskView == TaskViewFilter.TODAY) {
            DateTimeUtils.endOfToday()
        } else {
            null
        }
        onCreateTask(clean, inlinePriority, state.selectedTaskFolderId, due)
        inlineTitle = ""
    }

    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 720.dp),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Column {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.Bottom
                    ) {
                        Column {
                            Text(
                                text = "To-Do",
                                style = MaterialTheme.typography.headlineLarge,
                                color = MaterialTheme.colorScheme.onBackground
                            )
                            Text(
                                text = "$doneCount of $totalCount completed",
                                style = MaterialTheme.typography.labelMedium,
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
                            .height(5.dp)
                            .clip(RoundedCornerShape(999.dp)),
                        color = MaterialTheme.colorScheme.primary,
                        trackColor = MaterialTheme.colorScheme.surfaceVariant
                    )
                }
            }

            // Fast Inline Task Creation (no modal dialog!)
            item {
                GlassCard(highlighted = true, contentPadding = 12.dp) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = inlineTitle,
                            onValueChange = { inlineTitle = it },
                            placeholder = { Text("Add a task quickly…") },
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                            keyboardActions = KeyboardActions(onDone = { submitInlineTask() }),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = MaterialTheme.colorScheme.primary,
                                unfocusedBorderColor = extra.cardBorder
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("tasks_inline_input")
                        )
                        Surface(
                            onClick = { submitInlineTask() },
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.testTag("tasks_inline_add_button")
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
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(TaskPriority.entries) { p ->
                            FilterChip(
                                selected = inlinePriority == p,
                                onClick = { inlinePriority = p },
                                label = { Text(p.label, style = MaterialTheme.typography.labelSmall) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                    selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                            )
                        }
                        item {
                            val todaySelected = inlineDuePreset != null && DateTimeUtils.isDueToday(inlineDuePreset)
                            FilterChip(
                                selected = todaySelected,
                                onClick = {
                                    inlineDuePreset = if (todaySelected) null else DateTimeUtils.endOfToday()
                                },
                                label = { Text("Today", style = MaterialTheme.typography.labelSmall) }
                            )
                        }
                        item {
                            val tomorrowVal = DateTimeUtils.endOfTomorrow()
                            val tomorrowSelected = inlineDuePreset != null &&
                                kotlin.math.abs((inlineDuePreset ?: 0L) - tomorrowVal) < 60_000L
                            FilterChip(
                                selected = tomorrowSelected,
                                onClick = {
                                    inlineDuePreset = if (tomorrowSelected) null else tomorrowVal
                                },
                                label = { Text("Tomorrow", style = MaterialTheme.typography.labelSmall) }
                            )
                        }
                    }
                }
            }

            // View Tabs: All, Today, Upcoming, Overdue, Completed
            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(TaskViewFilter.entries) { view ->
                        val count = when (view) {
                            TaskViewFilter.ALL -> state.tasks.size
                            TaskViewFilter.TODAY -> state.tasks.count {
                                !it.isCompleted && (DateTimeUtils.isDueToday(it.dueAt) || DateTimeUtils.isOverdue(it.dueAt, false))
                            }
                            TaskViewFilter.UPCOMING -> state.tasks.count { DateTimeUtils.isUpcoming(it.dueAt, it.isCompleted) }
                            TaskViewFilter.OVERDUE -> state.tasks.count { DateTimeUtils.isOverdue(it.dueAt, it.isCompleted) }
                            TaskViewFilter.COMPLETED -> state.tasks.count { it.isCompleted }
                        }
                        FilterChip(
                            selected = state.selectedTaskView == view,
                            onClick = { onSelectView(view) },
                            label = { Text("${view.label} ($count)") },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = if (view == TaskViewFilter.OVERDUE && count > 0) extra.dangerContainer
                                else MaterialTheme.colorScheme.primaryContainer,
                                selectedLabelColor = if (view == TaskViewFilter.OVERDUE && count > 0) extra.danger
                                else MaterialTheme.colorScheme.onPrimaryContainer
                            ),
                            modifier = Modifier.testTag("tasks_view_${view.name.lowercase()}")
                        )
                    }
                }
            }

            // Priority & Folder Filters
            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(TaskPriority.entries) { priority ->
                        FilterChip(
                            selected = state.selectedTaskPriority == priority,
                            onClick = { onSelectPriorityFilter(priority) },
                            label = { Text("${priority.label} priority", style = MaterialTheme.typography.labelSmall) }
                        )
                    }
                    items(state.folders, key = { "tf_${it.id}" }) { folder ->
                        FilterChip(
                            selected = state.selectedTaskFolderId == folder.id,
                            onClick = {
                                onSelectFolderFilter(if (state.selectedTaskFolderId == folder.id) null else folder.id)
                            },
                            label = { Text(folder.name, style = MaterialTheme.typography.labelSmall) },
                            leadingIcon = {
                                Box(
                                    modifier = Modifier
                                        .size(8.dp)
                                        .clip(RoundedCornerShape(999.dp))
                                        .background(Color(folder.colorHex))
                                )
                            }
                        )
                    }
                }
            }

            if (filteredTasks.isEmpty()) {
                item {
                    EmptyStatePanel(
                        icon = Icons.Outlined.CheckCircle,
                        title = "No tasks in ${state.selectedTaskView.label}",
                        subtitle = "Type above and press + to add a task inline without pop-ups."
                    )
                }
            }

            items(filteredTasks, key = { it.id }) { task ->
                ExpandableTaskCard(
                    task = task,
                    folders = state.folders,
                    notes = state.notes,
                    expanded = expandedTaskId == task.id,
                    showDescriptionPreview = state.settings.showTaskDescriptions,
                    onToggleExpand = {
                        expandedTaskId = if (expandedTaskId == task.id) null else task.id
                    },
                    onToggleDone = { onToggleDone(task) },
                    onTogglePin = { onTogglePin(task) },
                    onUpdate = onUpdateTask,
                    onPickDate = { datePickerTask = task },
                    onToggleReminder = { target ->
                        if (target.reminderAt != null) {
                            onUpdateTask(target.copy(reminderAt = null))
                            onNotify("Reminder cleared")
                        } else {
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS)
                                != PackageManager.PERMISSION_GRANTED
                            ) {
                                pendingReminderTask = target
                                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                            } else {
                                val trigger = (target.dueAt ?: (System.currentTimeMillis() + 3_600_000L))
                                    .coerceAtLeast(System.currentTimeMillis() + 60_000L)
                                onUpdateTask(target.copy(reminderAt = trigger))
                                onNotify("Reminder set for ${DateTimeUtils.formatReminderLabel(trigger)}")
                            }
                        }
                    },
                    onToggleNoteLink = onToggleNoteLink,
                    onOpenNote = onOpenNote,
                    onDelete = { pendingDeleteTask = task }
                )
            }
        }
    }

    datePickerTask?.let { task ->
        val pickerState = rememberDatePickerState(
            initialSelectedDateMillis = task.dueAt ?: System.currentTimeMillis()
        )
        DatePickerDialog(
            onDismissRequest = { datePickerTask = null },
            confirmButton = {
                TextButton(onClick = {
                    val millis = pickerState.selectedDateMillis
                    if (millis != null) {
                        onUpdateTask(task.copy(dueAt = DateTimeUtils.endOfDay(millis)))
                    }
                    datePickerTask = null
                }) {
                    Text("Set date")
                }
            },
            dismissButton = {
                TextButton(onClick = {
                    onUpdateTask(task.copy(dueAt = null))
                    datePickerTask = null
                }) {
                    Text("Clear")
                }
            }
        ) {
            DatePicker(state = pickerState)
        }
    }

    pendingDeleteTask?.let { task ->
        AlertDialog(
            onDismissRequest = { pendingDeleteTask = null },
            title = { Text("Delete task?") },
            text = { Text("\"${task.title}\" will be removed permanently.") },
            confirmButton = {
                TextButton(onClick = {
                    onDeleteTask(task.id)
                    pendingDeleteTask = null
                }) {
                    Text("Delete", color = extra.danger)
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDeleteTask = null }) {
                    Text("Cancel")
                }
            }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ExpandableTaskCard(
    task: NytoTask,
    folders: List<NytoFolder>,
    notes: List<NytoNote>,
    expanded: Boolean,
    showDescriptionPreview: Boolean,
    onToggleExpand: () -> Unit,
    onToggleDone: () -> Unit,
    onTogglePin: () -> Unit,
    onUpdate: (NytoTask) -> Unit,
    onPickDate: () -> Unit,
    onToggleReminder: (NytoTask) -> Unit,
    onToggleNoteLink: (noteId: String, taskId: String, currentlyLinked: Boolean) -> Unit,
    onOpenNote: (String) -> Unit,
    onDelete: () -> Unit
) {
    val extra = LocalNytoColors.current
    val overdue = DateTimeUtils.isOverdue(task.dueAt, task.isCompleted)
    val folder = folders.firstOrNull { it.id == task.folderId }

    var editTitle by remember(task.id, expanded) { mutableStateOf(task.title) }
    var editDesc by remember(task.id, expanded) { mutableStateOf(task.description) }

    GlassCard(
        highlighted = task.isPinned && !task.isCompleted,
        onClick = onToggleExpand,
        contentPadding = 12.dp
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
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
                    style = MaterialTheme.typography.titleMedium,
                    color = if (task.isCompleted) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                    textDecoration = if (task.isCompleted) TextDecoration.LineThrough else TextDecoration.None,
                    maxLines = if (expanded) 3 else 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (!expanded && showDescriptionPreview && task.description.isNotBlank()) {
                    Text(
                        text = task.description,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(Modifier.height(4.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    PriorityBadge(priority = task.priority)
                    if (task.dueAt != null) {
                        MetaChip(
                            text = DateTimeUtils.formatDueLabel(task.dueAt),
                            icon = Icons.Outlined.Schedule,
                            tint = if (overdue) extra.danger else MaterialTheme.colorScheme.onSurfaceVariant,
                            backgroundColor = if (overdue) extra.dangerContainer else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f)
                        )
                    }
                    if (folder != null) {
                        MetaChip(text = folder.name, tint = Color(folder.colorHex))
                    }
                    if (task.reminderAt != null) {
                        MetaChip(text = "Reminder", icon = Icons.Outlined.Alarm, tint = MaterialTheme.colorScheme.primary)
                    }
                    if (task.linkedNoteIds.isNotEmpty()) {
                        MetaChip(text = "${task.linkedNoteIds.size} note", icon = Icons.Outlined.Link)
                    }
                }
            }
            IconButton(onClick = onTogglePin) {
                Icon(
                    imageVector = if (task.isPinned) Icons.Rounded.PushPin else Icons.Outlined.PushPin,
                    contentDescription = if (task.isPinned) "Unpin task" else "Pin task",
                    tint = if (task.isPinned) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp)
                )
            }
        }

        // Inline Edit Panel (no modal editor!)
        AnimatedVisibility(
            visible = expanded,
            enter = expandVertically(),
            exit = shrinkVertically()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 10.dp, start = 6.dp, end = 6.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = editTitle,
                    onValueChange = { editTitle = it },
                    label = { Text("Task title") },
                    singleLine = true,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = editDesc,
                    onValueChange = { editDesc = it },
                    label = { Text("Description") },
                    minLines = 2,
                    maxLines = 4,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                )

                // Priority inline chips
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TaskPriority.entries.forEach { p ->
                        FilterChip(
                            selected = task.priority == p,
                            onClick = { onUpdate(task.copy(priority = p)) },
                            label = { Text(p.label, style = MaterialTheme.typography.labelSmall) }
                        )
                    }
                }

                // Due date & reminder quick actions
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    TextButton(onClick = onPickDate) {
                        Icon(Icons.Outlined.Schedule, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(if (task.dueAt != null) "Change date" else "Set deadline")
                    }
                    TextButton(onClick = { onToggleReminder(task) }) {
                        Icon(Icons.Outlined.Alarm, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(if (task.reminderAt != null) "Clear reminder" else "Add reminder")
                    }
                }

                // Linked Notes inline section
                if (notes.isNotEmpty()) {
                    Text(
                        text = "Linked Notes",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        notes.take(8).forEach { note ->
                            val isLinked = note.id in task.linkedNoteIds
                            Surface(
                                onClick = {
                                    if (isLinked) onOpenNote(note.id)
                                    else onToggleNoteLink(note.id, task.id, false)
                                },
                                shape = RoundedCornerShape(8.dp),
                                color = if (isLinked) MaterialTheme.colorScheme.primaryContainer
                                else MaterialTheme.colorScheme.surfaceVariant
                            ) {
                                Text(
                                    text = (if (isLinked) "↗ " else "+ ") + note.title.ifBlank { "Untitled" },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (isLinked) MaterialTheme.colorScheme.onPrimaryContainer
                                    else MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                                )
                            }
                        }
                    }
                }

                // Folder assignment inline chips
                if (folders.isNotEmpty()) {
                    Text(
                        text = "Folder",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        item {
                            FilterChip(
                                selected = task.folderId == null,
                                onClick = { onUpdate(task.copy(folderId = null)) },
                                label = { Text("None", style = MaterialTheme.typography.labelSmall) }
                            )
                        }
                        items(folders, key = { "assign_${it.id}" }) { f ->
                            FilterChip(
                                selected = task.folderId == f.id,
                                onClick = { onUpdate(task.copy(folderId = f.id)) },
                                label = { Text(f.name, style = MaterialTheme.typography.labelSmall) }
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(onClick = onDelete) {
                        Icon(
                            Icons.Outlined.DeleteOutline,
                            contentDescription = null,
                            tint = extra.danger,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                        Text("Delete", color = extra.danger)
                    }
                    Surface(
                        onClick = {
                            if (editTitle.isNotBlank()) {
                                onUpdate(task.copy(title = editTitle.trim(), description = editDesc.trim()))
                                onToggleExpand()
                            }
                        },
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.primary
                    ) {
                        Text(
                            text = "Save changes",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                        )
                    }
                }
            }
        }
    }
}
