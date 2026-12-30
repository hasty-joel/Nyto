package com.example.ui.screens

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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Today
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material3.Icon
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.core.model.NytoTask
import com.example.core.model.TaskPriority
import com.example.core.model.TaskViewFilter
import com.example.ui.NytoUiState
import com.example.ui.components.EmptyStatePanel
import com.example.ui.components.GlassCard
import com.example.ui.components.SectionHeader
import com.example.ui.theme.LocalNytoColors
import com.example.ui.util.DateTimeUtils

@Composable
fun TodayScreen(
    state: NytoUiState,
    onAddTodayTask: (String) -> Unit,
    onToggleTaskDone: (NytoTask) -> Unit,
    onOpenNote: (String) -> Unit,
    onOpenTasksFilter: (TaskViewFilter) -> Unit,
    modifier: Modifier = Modifier
) {
    val extra = LocalNytoColors.current
    var quickTitle by remember { mutableStateOf("") }

    val overdueTasks = remember(state.tasks) {
        state.tasks.filter { DateTimeUtils.isOverdue(it.dueAt, it.isCompleted) }
    }
    val todayTasks = remember(state.tasks) {
        state.tasks.filter { DateTimeUtils.isDueToday(it.dueAt) }
            .sortedBy { it.isCompleted }
    }
    val todayNotes = remember(state.notes) {
        state.notes.filter { DateTimeUtils.isDueToday(it.updatedAt) || it.isPinned }.take(4)
    }

    val doneToday = todayTasks.count { it.isCompleted }
    val progress = if (todayTasks.isNotEmpty()) doneToday.toFloat() / todayTasks.size.toFloat() else 0f

    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 720.dp),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                GlassCard(highlighted = true, contentPadding = 18.dp) {
                    Text(
                        text = DateTimeUtils.formatCurrentDate().uppercase(),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "Today",
                        style = MaterialTheme.typography.headlineLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = if (todayTasks.isEmpty()) "No tasks scheduled yet"
                            else "$doneToday of ${todayTasks.size} completed today",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = "${(progress * 100).toInt()}%",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    Spacer(Modifier.height(6.dp))
                    LinearProgressIndicator(
                        progress = { progress },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(RoundedCornerShape(999.dp)),
                        color = MaterialTheme.colorScheme.primary,
                        trackColor = MaterialTheme.colorScheme.surfaceVariant
                    )
                    Spacer(Modifier.height(14.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedTextField(
                            value = quickTitle,
                            onValueChange = { quickTitle = it },
                            placeholder = { Text("Add a task for today…") },
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                            keyboardActions = KeyboardActions(onDone = {
                                if (quickTitle.isNotBlank()) {
                                    onAddTodayTask(quickTitle)
                                    quickTitle = ""
                                }
                            }),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = MaterialTheme.colorScheme.primary,
                                unfocusedBorderColor = extra.cardBorder
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("today_quick_input")
                        )
                        Surface(
                            onClick = {
                                if (quickTitle.isNotBlank()) {
                                    onAddTodayTask(quickTitle)
                                    quickTitle = ""
                                }
                            },
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.testTag("today_quick_add_button")
                        ) {
                            Box(modifier = Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                                Icon(Icons.Rounded.Add, contentDescription = "Add for today", tint = MaterialTheme.colorScheme.onPrimary)
                            }
                        }
                    }
                }
            }

            if (overdueTasks.isNotEmpty()) {
                item {
                    SectionHeader(
                        title = "Overdue",
                        count = overdueTasks.size,
                        actionLabel = "Manage",
                        onAction = { onOpenTasksFilter(TaskViewFilter.OVERDUE) }
                    )
                }
                item {
                    GlassCard(contentPadding = 10.dp) {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            overdueTasks.forEach { task ->
                                CompactTaskRow(
                                    task = task,
                                    onToggleDone = { onToggleTaskDone(task) },
                                    onClick = { onOpenTasksFilter(TaskViewFilter.OVERDUE) }
                                )
                            }
                        }
                    }
                }
            }

            if (todayTasks.isNotEmpty()) {
                item {
                    SectionHeader(title = "Today's Focus", count = todayTasks.size)
                }
                item {
                    GlassCard(contentPadding = 10.dp) {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            todayTasks.forEach { task ->
                                CompactTaskRow(
                                    task = task,
                                    onToggleDone = { onToggleTaskDone(task) },
                                    onClick = { onOpenTasksFilter(TaskViewFilter.TODAY) }
                                )
                            }
                        }
                    }
                }
            } else if (overdueTasks.isEmpty()) {
                item {
                    EmptyStatePanel(
                        icon = Icons.Outlined.Today,
                        title = "Clear horizon today",
                        subtitle = "Add a priority task above to focus your day."
                    )
                }
            }

            if (todayNotes.isNotEmpty()) {
                item {
                    SectionHeader(title = "Notes for Today", count = todayNotes.size)
                }
                items(todayNotes, key = { "tn_${it.id}" }) { note ->
                    GlassCard(onClick = { onOpenNote(note.id) }, contentPadding = 14.dp) {
                        Text(
                            text = note.title.ifBlank { "Untitled note" },
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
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
                    }
                }
            }
        }
    }
}
