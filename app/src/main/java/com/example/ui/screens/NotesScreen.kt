package com.example.ui.screens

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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Clear
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.automirrored.outlined.NoteAdd
import androidx.compose.material.icons.automirrored.outlined.Sort
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.core.model.NoteSortOrder
import com.example.core.model.NytoNote
import com.example.ui.NytoUiState
import com.example.ui.components.EmptyStatePanel
import com.example.ui.components.GlassCard
import com.example.ui.components.MetaChip
import com.example.ui.components.SectionHeader
import com.example.ui.theme.LocalNytoColors
import com.example.ui.util.DateTimeUtils

@Composable
fun NotesScreen(
    state: NytoUiState,
    onCreateNote: (folderId: String?) -> Unit,
    onOpenNote: (String) -> Unit,
    onTogglePin: (NytoNote) -> Unit,
    onDeleteNote: (String) -> Unit,
    onSelectFolder: (String?) -> Unit,
    onSelectSort: (NoteSortOrder) -> Unit,
    modifier: Modifier = Modifier
) {
    val extra = LocalNytoColors.current
    var query by remember { mutableStateOf("") }
    var showSortMenu by remember { mutableStateOf(false) }
    var pendingDeleteNote by remember { mutableStateOf<NytoNote?>(null) }

    val filteredNotes = remember(
        state.notes,
        state.selectedNotesFolderId,
        query,
        state.selectedNotesSort
    ) {
        val base = state.notes.filter { note ->
            val matchesFolder = state.selectedNotesFolderId == null || note.folderId == state.selectedNotesFolderId
            val trimmed = query.trim()
            val matchesQuery = trimmed.isEmpty() ||
                note.title.contains(trimmed, ignoreCase = true) ||
                note.body.contains(trimmed, ignoreCase = true) ||
                note.tags.any { it.contains(trimmed, ignoreCase = true) } ||
                note.checklist.any { it.text.contains(trimmed, ignoreCase = true) }
            matchesFolder && matchesQuery
        }
        when (state.selectedNotesSort) {
            NoteSortOrder.MODIFIED_DESC -> base.sortedWith(
                compareByDescending<NytoNote> { it.isPinned }.thenByDescending { it.updatedAt }
            )
            NoteSortOrder.CREATED_DESC -> base.sortedWith(
                compareByDescending<NytoNote> { it.isPinned }.thenByDescending { it.createdAt }
            )
            NoteSortOrder.TITLE_ASC -> base.sortedWith(
                compareByDescending<NytoNote> { it.isPinned }.thenBy { it.title.ifBlank { "zzz" }.lowercase() }
            )
        }
    }

    val pinned = remember(filteredNotes) { filteredNotes.filter { it.isPinned } }
    val others = remember(filteredNotes) { filteredNotes.filter { !it.isPinned } }

    Box(modifier = modifier.fillMaxSize()) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 720.dp),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 92.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                text = "Notes",
                                style = MaterialTheme.typography.headlineLarge,
                                color = MaterialTheme.colorScheme.onBackground
                            )
                            Text(
                                text = "${filteredNotes.size} ${if (filteredNotes.size == 1) "note" else "notes"}",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Box {
                            IconButton(
                                onClick = { showSortMenu = true },
                                modifier = Modifier.testTag("notes_sort_button")
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Outlined.Sort,
                                    contentDescription = "Sort notes",
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            }
                            DropdownMenu(
                                expanded = showSortMenu,
                                onDismissRequest = { showSortMenu = false },
                                containerColor = MaterialTheme.colorScheme.surfaceContainer,
                                modifier = Modifier.border(1.dp, extra.cardBorder, RoundedCornerShape(14.dp))
                            ) {
                                NoteSortOrder.entries.forEach { order ->
                                    DropdownMenuItem(
                                        text = {
                                            Text(
                                                text = order.label,
                                                color = if (state.selectedNotesSort == order) {
                                                    MaterialTheme.colorScheme.primary
                                                } else {
                                                    MaterialTheme.colorScheme.onSurface
                                                }
                                            )
                                        },
                                        onClick = {
                                            onSelectSort(order)
                                            showSortMenu = false
                                        }
                                    )
                                }
                            }
                        }
                    }
                }

                // Inline Search Bar
                item {
                    OutlinedTextField(
                        value = query,
                        onValueChange = { query = it },
                        placeholder = { Text("Search note titles, content, tags…") },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Outlined.Search,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        },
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
                            .testTag("notes_search_input")
                    )
                }

                // Folder Filter Chips
                if (state.folders.isNotEmpty()) {
                    item {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            item {
                                FilterChip(
                                    selected = state.selectedNotesFolderId == null,
                                    onClick = { onSelectFolder(null) },
                                    label = { Text("All") },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                        selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                                    )
                                )
                            }
                            items(state.folders, key = { it.id }) { folder ->
                                FilterChip(
                                    selected = state.selectedNotesFolderId == folder.id,
                                    onClick = { onSelectFolder(folder.id) },
                                    label = { Text(folder.name) },
                                    leadingIcon = {
                                        Box(
                                            modifier = Modifier
                                                .size(8.dp)
                                                .clip(RoundedCornerShape(999.dp))
                                                .background(Color(folder.colorHex))
                                        )
                                    },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                        selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                                    )
                                )
                            }
                        }
                    }
                }

                if (filteredNotes.isEmpty()) {
                    item {
                        EmptyStatePanel(
                            icon = Icons.Outlined.Description,
                            title = if (query.isNotBlank()) "No matching notes" else "No notes yet",
                            subtitle = if (query.isNotBlank()) {
                                "Try a different keyword or clear the folder filter."
                            } else {
                                "Tap the button below to capture a thought with instant autosave."
                            },
                            actionLabel = if (query.isBlank()) "Create Note" else null,
                            onAction = if (query.isBlank()) { { onCreateNote(state.selectedNotesFolderId) } } else null
                        )
                    }
                }

                if (pinned.isNotEmpty()) {
                    item {
                        SectionHeader(title = "Pinned", count = pinned.size)
                    }
                    items(pinned, key = { it.id }) { note ->
                        NoteListCard(
                            note = note,
                            folderName = state.folders.firstOrNull { it.id == note.folderId }?.name,
                            compact = state.settings.compactNotesPreview,
                            showTimestamp = state.settings.showNoteTimestamps,
                            onClick = { onOpenNote(note.id) },
                            onTogglePin = { onTogglePin(note) },
                            onDelete = { pendingDeleteNote = note }
                        )
                    }
                }

                if (others.isNotEmpty()) {
                    if (pinned.isNotEmpty()) {
                        item {
                            SectionHeader(title = "All Notes", count = others.size)
                        }
                    }
                    items(others, key = { it.id }) { note ->
                        NoteListCard(
                            note = note,
                            folderName = state.folders.firstOrNull { it.id == note.folderId }?.name,
                            compact = state.settings.compactNotesPreview,
                            showTimestamp = state.settings.showNoteTimestamps,
                            onClick = { onOpenNote(note.id) },
                            onTogglePin = { onTogglePin(note) },
                            onDelete = { pendingDeleteNote = note }
                        )
                    }
                }
            }
        }

        FloatingActionButton(
            onClick = { onCreateNote(state.selectedNotesFolderId) },
            containerColor = MaterialTheme.colorScheme.primary,
            contentColor = MaterialTheme.colorScheme.onPrimary,
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(18.dp)
                .testTag("notes_fab_create")
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Outlined.NoteAdd,
                contentDescription = "New note"
            )
        }
    }

    pendingDeleteNote?.let { note ->
        AlertDialog(
            onDismissRequest = { pendingDeleteNote = null },
            title = { Text("Delete note?") },
            text = {
                Text("\"${note.title.ifBlank { "Untitled note" }}\" will be permanently removed from this device.")
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onDeleteNote(note.id)
                        pendingDeleteNote = null
                    }
                ) {
                    Text("Delete", color = extra.danger)
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDeleteNote = null }) {
                    Text("Cancel")
                }
            }
        )
    }
}

@Composable
private fun NoteListCard(
    note: NytoNote,
    folderName: String?,
    compact: Boolean,
    showTimestamp: Boolean,
    onClick: () -> Unit,
    onTogglePin: () -> Unit,
    onDelete: () -> Unit
) {
    GlassCard(
        highlighted = note.isPinned,
        onClick = onClick,
        contentPadding = 14.dp
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = note.title.ifBlank { "Untitled note" },
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (!compact && note.body.isNotBlank()) {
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
            IconButton(onClick = onTogglePin) {
                Icon(
                    imageVector = if (note.isPinned) Icons.Rounded.PushPin else Icons.Outlined.PushPin,
                    contentDescription = if (note.isPinned) "Unpin note" else "Pin note",
                    tint = if (note.isPinned) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(19.dp)
                )
            }
            IconButton(onClick = onDelete) {
                Icon(
                    imageVector = Icons.Outlined.DeleteOutline,
                    contentDescription = "Delete note",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(19.dp)
                )
            }
        }
        Spacer(Modifier.height(6.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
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
                val checked = note.checklist.count { it.isChecked }
                MetaChip(text = "$checked/${note.checklist.size}", icon = Icons.Outlined.CheckCircle)
            }
            if (note.linkedTaskIds.isNotEmpty()) {
                MetaChip(text = "${note.linkedTaskIds.size} linked", icon = Icons.Outlined.Link)
            }
        }
        if (note.tags.isNotEmpty()) {
            Spacer(Modifier.height(6.dp))
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(note.tags.take(4)) { tag ->
                    MetaChip(text = "#$tag")
                }
            }
        }
    }
}
