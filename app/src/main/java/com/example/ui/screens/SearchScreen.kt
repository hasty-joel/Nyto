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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Clear
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.core.model.NytoTask
import com.example.core.model.TaskViewFilter
import com.example.ui.NytoUiState
import com.example.ui.components.EmptyStatePanel
import com.example.ui.components.GlassCard
import com.example.ui.components.MetaChip
import com.example.ui.components.SectionHeader
import com.example.ui.theme.LocalNytoColors
import com.example.ui.util.DateTimeUtils

private enum class SearchScope(val label: String) {
    ALL("All"),
    NOTES("Notes"),
    TASKS("Tasks"),
    PINNED("Pinned")
}

@Composable
fun SearchScreen(
    state: NytoUiState,
    onOpenNote: (String) -> Unit,
    onToggleTaskDone: (NytoTask) -> Unit,
    onOpenTasks: (TaskViewFilter) -> Unit,
    modifier: Modifier = Modifier
) {
    val extra = LocalNytoColors.current
    var query by remember { mutableStateOf("") }
    var scope by remember { mutableStateOf(SearchScope.ALL) }

    val trimmed = query.trim()

    val matchingNotes = remember(state.notes, trimmed, scope) {
        if (scope == SearchScope.TASKS) return@remember emptyList()
        state.notes.filter { note ->
            val okPin = scope != SearchScope.PINNED || note.isPinned
            val okText = trimmed.isEmpty() ||
                note.title.contains(trimmed, ignoreCase = true) ||
                note.body.contains(trimmed, ignoreCase = true) ||
                note.tags.any { it.contains(trimmed, ignoreCase = true) } ||
                note.checklist.any { it.text.contains(trimmed, ignoreCase = true) }
            okPin && okText
        }
    }

    val matchingTasks = remember(state.tasks, trimmed, scope) {
        if (scope == SearchScope.NOTES) return@remember emptyList()
        state.tasks.filter { task ->
            val okPin = scope != SearchScope.PINNED || task.isPinned
            val okText = trimmed.isEmpty() ||
                task.title.contains(trimmed, ignoreCase = true) ||
                task.description.contains(trimmed, ignoreCase = true) ||
                task.tags.any { it.contains(trimmed, ignoreCase = true) }
            okPin && okText
        }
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
                Text(
                    text = "Search",
                    style = MaterialTheme.typography.headlineLarge,
                    color = MaterialTheme.colorScheme.onBackground
                )
            }
            item {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = { Text("Search notes, tasks, checklists, #tags…") },
                    leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
                    trailingIcon = {
                        if (query.isNotEmpty()) {
                            IconButton(onClick = { query = "" }) {
                                Icon(Icons.Outlined.Clear, contentDescription = "Clear search")
                            }
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = MaterialTheme.colorScheme.primary,
                        unfocusedBorderColor = extra.cardBorder,
                        focusedContainerColor = extra.glassSurfaceStrong,
                        unfocusedContainerColor = extra.glassSurface
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("global_search_input")
                )
            }
            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(SearchScope.entries) { s ->
                        FilterChip(
                            selected = scope == s,
                            onClick = { scope = s },
                            label = { Text(s.label) }
                        )
                    }
                }
            }

            if (matchingNotes.isEmpty() && matchingTasks.isEmpty()) {
                item {
                    EmptyStatePanel(
                        icon = Icons.Outlined.Search,
                        title = "No results found",
                        subtitle = "Everything is searched instantly and privately on your device."
                    )
                }
            }

            if (matchingNotes.isNotEmpty()) {
                item {
                    SectionHeader(title = "Notes", count = matchingNotes.size)
                }
                items(matchingNotes, key = { "sn_${it.id}" }) { note ->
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
                        Spacer(Modifier.height(6.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            MetaChip(text = DateTimeUtils.formatRelativeTimestamp(note.updatedAt))
                            note.tags.take(3).forEach { tag -> MetaChip(text = "#$tag") }
                        }
                    }
                }
            }

            if (matchingTasks.isNotEmpty()) {
                item {
                    SectionHeader(title = "Tasks", count = matchingTasks.size)
                }
                item {
                    GlassCard(contentPadding = 10.dp) {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            matchingTasks.forEach { task ->
                                CompactTaskRow(
                                    task = task,
                                    onToggleDone = { onToggleTaskDone(task) },
                                    onClick = { onOpenTasks(TaskViewFilter.ALL) }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
