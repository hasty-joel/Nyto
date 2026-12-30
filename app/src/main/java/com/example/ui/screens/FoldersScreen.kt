package com.example.ui.screens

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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.core.model.NytoFolder
import com.example.ui.NytoUiState
import com.example.ui.components.EmptyStatePanel
import com.example.ui.components.GlassCard
import com.example.ui.components.MetaChip
import com.example.ui.components.SectionHeader
import com.example.ui.theme.FolderAccentPalette
import com.example.ui.theme.LocalNytoColors

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FoldersScreen(
    state: NytoUiState,
    onCreateFolder: (name: String, colorHex: Long) -> Unit,
    onRenameFolder: (NytoFolder, String, Long) -> Unit,
    onDeleteFolder: (String) -> Unit,
    onOpenFolderInNotes: (String?) -> Unit,
    onOpenFolderInTasks: (String?) -> Unit,
    modifier: Modifier = Modifier
) {
    val extra = LocalNytoColors.current
    var newName by remember { mutableStateOf("") }
    var selectedColor by remember { mutableLongStateOf(FolderAccentPalette.first()) }
    var editingFolder by remember { mutableStateOf<NytoFolder?>(null) }
    var editName by remember { mutableStateOf("") }
    var editColor by remember { mutableLongStateOf(FolderAccentPalette.first()) }
    var pendingDeleteFolder by remember { mutableStateOf<NytoFolder?>(null) }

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
                    Text(
                        text = "Folders",
                        style = MaterialTheme.typography.headlineLarge,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        text = "Organize notes and tasks cleanly",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // Inline Folder Creator
            item {
                GlassCard(highlighted = true, contentPadding = 14.dp) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = newName,
                            onValueChange = { newName = it },
                            placeholder = { Text("New folder name…") },
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = MaterialTheme.colorScheme.primary,
                                unfocusedBorderColor = extra.cardBorder
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("folders_new_input")
                        )
                        Surface(
                            onClick = {
                                if (newName.isNotBlank()) {
                                    onCreateFolder(newName, selectedColor)
                                    newName = ""
                                }
                            },
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.testTag("folders_add_button")
                        ) {
                            Box(modifier = Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                                Icon(Icons.Rounded.Add, contentDescription = "Create folder", tint = MaterialTheme.colorScheme.onPrimary)
                            }
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(FolderAccentPalette) { hex ->
                            val isSelected = selectedColor == hex
                            Box(
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .size(32.dp)
                                    .clip(CircleShape)
                                    .background(Color(hex))
                                    .border(
                                        width = if (isSelected) 3.dp else 1.dp,
                                        color = if (isSelected) MaterialTheme.colorScheme.onBackground else Color.Transparent,
                                        shape = CircleShape
                                    )
                                    .clickable { selectedColor = hex }
                            )
                        }
                    }
                }
            }

            if (state.folders.isEmpty()) {
                item {
                    EmptyStatePanel(
                        icon = Icons.Outlined.Folder,
                        title = "No folders yet",
                        subtitle = "Create folders like Personal, Work, Projects, or Reading above."
                    )
                }
            }

            items(state.folders, key = { it.id }) { folder ->
                val noteCount = state.notes.count { it.folderId == folder.id }
                val taskCount = state.tasks.count { it.folderId == folder.id }
                val isEditing = editingFolder?.id == folder.id

                GlassCard(contentPadding = 14.dp) {
                    if (isEditing) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = editName,
                                onValueChange = { editName = it },
                                label = { Text("Rename folder") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                items(FolderAccentPalette) { hex ->
                                    Box(
                                        modifier = Modifier
                                            .minimumInteractiveComponentSize()
                                            .size(28.dp)
                                            .clip(CircleShape)
                                            .background(Color(hex))
                                            .border(
                                                width = if (editColor == hex) 3.dp else 0.dp,
                                                color = MaterialTheme.colorScheme.onBackground,
                                                shape = CircleShape
                                            )
                                            .clickable { editColor = hex }
                                    )
                                }
                            }
                            Row(horizontalArrangement = Arrangement.End, modifier = Modifier.fillMaxWidth()) {
                                TextButton(onClick = { editingFolder = null }) { Text("Cancel") }
                                TextButton(onClick = {
                                    if (editName.isNotBlank()) {
                                        onRenameFolder(folder, editName, editColor)
                                        editingFolder = null
                                    }
                                }) { Text("Save") }
                            }
                        }
                    } else {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(38.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(Color(folder.colorHex).copy(alpha = 0.2f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Folder,
                                    contentDescription = null,
                                    tint = Color(folder.colorHex),
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = folder.name,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = "$noteCount notes • $taskCount tasks",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            IconButton(onClick = {
                                editingFolder = folder
                                editName = folder.name
                                editColor = folder.colorHex
                            }) {
                                Icon(Icons.Outlined.Edit, contentDescription = "Rename folder", modifier = Modifier.size(18.dp))
                            }
                            IconButton(onClick = { pendingDeleteFolder = folder }) {
                                Icon(
                                    Icons.Outlined.DeleteOutline,
                                    contentDescription = "Delete folder",
                                    tint = extra.danger,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                        Spacer(Modifier.height(10.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            TextButton(onClick = { onOpenFolderInNotes(folder.id) }) {
                                Text("View Notes ($noteCount)")
                            }
                            TextButton(onClick = { onOpenFolderInTasks(folder.id) }) {
                                Text("View Tasks ($taskCount)")
                            }
                        }
                    }
                }
            }

            if (state.tags.isNotEmpty()) {
                item {
                    SectionHeader(title = "Tags in Use", count = state.tags.size)
                }
                item {
                    GlassCard(contentPadding = 14.dp) {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            state.tags.forEach { tag ->
                                MetaChip(text = "#${tag.name}", tint = MaterialTheme.colorScheme.primary)
                            }
                        }
                    }
                }
            }
        }
    }

    pendingDeleteFolder?.let { folder ->
        AlertDialog(
            onDismissRequest = { pendingDeleteFolder = null },
            title = { Text("Delete folder \"${folder.name}\"?") },
            text = { Text("The folder will be removed, but all notes and tasks inside it will be kept safely.") },
            confirmButton = {
                TextButton(onClick = {
                    onDeleteFolder(folder.id)
                    pendingDeleteFolder = null
                }) {
                    Text("Delete", color = extra.danger)
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDeleteFolder = null }) {
                    Text("Cancel")
                }
            }
        )
    }
}
