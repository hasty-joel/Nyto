package com.example.ui.screens

import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.CheckBox
import androidx.compose.material.icons.outlined.CheckBoxOutlineBlank
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.automirrored.outlined.Label
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.core.model.ChecklistItem
import com.example.core.model.NytoFolder
import com.example.core.model.NytoNote
import com.example.core.model.NytoTask
import com.example.ui.SaveStatus
import com.example.ui.components.GlassCard
import com.example.ui.theme.LocalNytoColors
import com.example.ui.util.DateTimeUtils
import kotlinx.coroutines.delay
import java.util.UUID

/**
 * Full-screen distraction-free mobile note editor with debounced autosave (zero save button required),
 * inline checklist support, inline tags, folder picker, and bidirectional task linking.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun NoteEditorScreen(
    note: NytoNote,
    folders: List<NytoFolder>,
    allTasks: List<NytoTask>,
    saveStatus: SaveStatus,
    onSave: (NytoNote) -> Unit,
    onDelete: (String) -> Unit,
    onToggleTaskLink: (noteId: String, taskId: String, currentlyLinked: Boolean) -> Unit,
    onQuickAddLinkedTask: (title: String) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val extra = LocalNytoColors.current

    var title by remember(note.id) { mutableStateOf(note.title) }
    var body by remember(note.id) { mutableStateOf(note.body) }
    var isPinned by remember(note.id) { mutableStateOf(note.isPinned) }
    var folderId by remember(note.id) { mutableStateOf(note.folderId) }
    var checklist by remember(note.id) { mutableStateOf(note.checklist) }
    var tags by remember(note.id) { mutableStateOf(note.tags) }

    var showFolderMenu by remember { mutableStateOf(false) }
    var showChecklistSection by remember(note.id) { mutableStateOf(note.checklist.isNotEmpty()) }
    var newChecklistText by remember { mutableStateOf("") }
    var showTagInput by remember { mutableStateOf(false) }
    var newTagText by remember { mutableStateOf("") }
    var showLinksSection by remember { mutableStateOf(false) }
    var newLinkedTaskTitle by remember { mutableStateOf("") }
    var confirmDelete by remember { mutableStateOf(false) }
    var dirty by remember(note.id) { mutableStateOf(false) }

    fun currentSnapshot(): NytoNote = note.copy(
        title = title,
        body = body,
        isPinned = isPinned,
        folderId = folderId,
        checklist = checklist,
        tags = tags
    )

    // Debounced autosave — prevents excessive SQLite writes while never losing content
    LaunchedEffect(title, body, isPinned, folderId, checklist, tags) {
        if (!dirty) return@LaunchedEffect
        delay(350L)
        onSave(currentSnapshot())
        dirty = false
    }

    // Flush any pending edit if user exits or activity pauses/disposes
    DisposableEffect(note.id) {
        onDispose {
            if (dirty) {
                onSave(currentSnapshot())
            }
        }
    }

    val handleBack = {
        if (dirty) {
            onSave(currentSnapshot())
            dirty = false
        }
        onBack()
    }

    BackHandler(onBack = handleBack)

    val selectedFolder = folders.firstOrNull { it.id == folderId }

    Surface(
        modifier = modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .imePadding(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Top minimal editor bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 760.dp)
                    .padding(horizontal = 6.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = handleBack,
                        modifier = Modifier.testTag("editor_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "Back",
                            tint = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    // Subtle live autosave indicator
                    val (statusText, statusColor) = when (saveStatus) {
                        SaveStatus.Saving -> "Saving…" to MaterialTheme.colorScheme.primary
                        is SaveStatus.Saved -> "Saved" to extra.success
                        is SaveStatus.Error -> "Save error" to extra.danger
                        SaveStatus.Idle -> if (dirty) "Editing…" to MaterialTheme.colorScheme.primary
                        else DateTimeUtils.formatRelativeTimestamp(note.updatedAt) to MaterialTheme.colorScheme.onSurfaceVariant
                    }
                    Text(
                        text = statusText,
                        style = MaterialTheme.typography.labelMedium,
                        color = statusColor,
                        modifier = Modifier.padding(start = 4.dp)
                    )
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = {
                            isPinned = !isPinned
                            dirty = true
                        },
                        modifier = Modifier.testTag("editor_pin_button")
                    ) {
                        Icon(
                            imageVector = if (isPinned) Icons.Rounded.PushPin else Icons.Outlined.PushPin,
                            contentDescription = if (isPinned) "Unpin note" else "Pin note",
                            tint = if (isPinned) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    IconButton(
                        onClick = { showChecklistSection = !showChecklistSection },
                        modifier = Modifier.testTag("editor_checklist_toggle")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.CheckBox,
                            contentDescription = "Toggle checklist",
                            tint = if (showChecklistSection) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    IconButton(
                        onClick = { showLinksSection = !showLinksSection },
                        modifier = Modifier.testTag("editor_links_toggle")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Link,
                            contentDescription = "Link tasks",
                            tint = if (showLinksSection || note.linkedTaskIds.isNotEmpty()) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            }
                        )
                    }
                    IconButton(
                        onClick = { confirmDelete = true },
                        modifier = Modifier.testTag("editor_delete_button")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.DeleteOutline,
                            contentDescription = "Delete note",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            HorizontalDivider(color = extra.cardBorder, thickness = 1.dp)

            // Scrollable writing canvas
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .widthIn(max = 760.dp)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 18.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Metadata Chips (Folder + Tags)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box {
                        Surface(
                            onClick = { showFolderMenu = true },
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
                            border = androidx.compose.foundation.BorderStroke(1.dp, extra.cardBorder)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Folder,
                                    contentDescription = null,
                                    tint = selectedFolder?.let { Color(it.colorHex) } ?: MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(15.dp)
                                )
                                Text(
                                    text = selectedFolder?.name ?: "No folder",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                        DropdownMenu(
                            expanded = showFolderMenu,
                            onDismissRequest = { showFolderMenu = false },
                            containerColor = MaterialTheme.colorScheme.surfaceContainer
                        ) {
                            DropdownMenuItem(
                                text = { Text("No folder") },
                                onClick = {
                                    folderId = null
                                    dirty = true
                                    showFolderMenu = false
                                }
                            )
                            folders.forEach { folder ->
                                DropdownMenuItem(
                                    leadingIcon = {
                                        Box(
                                            modifier = Modifier
                                                .size(10.dp)
                                                .clip(RoundedCornerShape(999.dp))
                                                .background(Color(folder.colorHex))
                                        )
                                    },
                                    text = { Text(folder.name) },
                                    onClick = {
                                        folderId = folder.id
                                        dirty = true
                                        showFolderMenu = false
                                    }
                                )
                            }
                        }
                    }

                    tags.forEach { tag ->
                        Surface(
                            onClick = {
                                tags = tags.filterNot { it == tag }
                                dirty = true
                            },
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 9.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = "#$tag",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                                Icon(
                                    imageVector = Icons.Outlined.Close,
                                    contentDescription = "Remove tag $tag",
                                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.size(12.dp)
                                )
                            }
                        }
                    }

                    Surface(
                        onClick = { showTagInput = !showTagInput },
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                        border = androidx.compose.foundation.BorderStroke(1.dp, extra.cardBorder)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Outlined.Label,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                text = "Add tag",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }

                AnimatedVisibility(visible = showTagInput) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedTextField(
                            value = newTagText,
                            onValueChange = { newTagText = it },
                            placeholder = { Text("Tag name (e.g. ideas)") },
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                            keyboardActions = KeyboardActions(onDone = {
                                val cleaned = newTagText.trim().lowercase().removePrefix("#")
                                if (cleaned.isNotEmpty() && cleaned !in tags) {
                                    tags = tags + cleaned
                                    dirty = true
                                }
                                newTagText = ""
                                showTagInput = false
                            }),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = MaterialTheme.colorScheme.primary,
                                unfocusedBorderColor = extra.cardBorder
                            ),
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(onClick = {
                            val cleaned = newTagText.trim().lowercase().removePrefix("#")
                            if (cleaned.isNotEmpty() && cleaned !in tags) {
                                tags = tags + cleaned
                                dirty = true
                            }
                            newTagText = ""
                            showTagInput = false
                        }) {
                            Text("Add")
                        }
                    }
                }

                // Title Input
                BasicTextField(
                    value = title,
                    onValueChange = {
                        title = it
                        dirty = true
                    },
                    textStyle = MaterialTheme.typography.headlineMedium.copy(
                        color = MaterialTheme.colorScheme.onBackground
                    ),
                    cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                    decorationBox = { innerTextField ->
                        Box {
                            if (title.isEmpty()) {
                                Text(
                                    text = "Note title",
                                    style = MaterialTheme.typography.headlineMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f)
                                )
                            }
                            innerTextField()
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("editor_title_input")
                )

                // Body Input (multiline, preserved formatting)
                BasicTextField(
                    value = body,
                    onValueChange = {
                        body = it
                        dirty = true
                    },
                    textStyle = MaterialTheme.typography.bodyLarge.copy(
                        color = MaterialTheme.colorScheme.onSurface
                    ),
                    cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                    decorationBox = { innerTextField ->
                        Box(modifier = Modifier.fillMaxWidth()) {
                            if (body.isEmpty()) {
                                Text(
                                    text = "Start writing… changes autosave locally as you type.",
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
                                )
                            }
                            innerTextField()
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 220.dp)
                        .testTag("editor_body_input")
                )

                // Optional Inline Checklist Section
                AnimatedVisibility(
                    visible = showChecklistSection,
                    enter = expandVertically(),
                    exit = shrinkVertically()
                ) {
                    GlassCard(contentPadding = 12.dp) {
                        Text(
                            text = "Checklist",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Spacer(Modifier.height(6.dp))
                        checklist.forEach { item ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                IconButton(onClick = {
                                    checklist = checklist.map {
                                        if (it.id == item.id) it.copy(isChecked = !it.isChecked) else it
                                    }
                                    dirty = true
                                }) {
                                    Icon(
                                        imageVector = if (item.isChecked) Icons.Outlined.CheckBox else Icons.Outlined.CheckBoxOutlineBlank,
                                        contentDescription = if (item.isChecked) "Uncheck" else "Check",
                                        tint = if (item.isChecked) extra.success else MaterialTheme.colorScheme.primary
                                    )
                                }
                                Text(
                                    text = item.text,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = if (item.isChecked) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                                    textDecoration = if (item.isChecked) TextDecoration.LineThrough else TextDecoration.None,
                                    modifier = Modifier.weight(1f)
                                )
                                IconButton(onClick = {
                                    checklist = checklist.filterNot { it.id == item.id }
                                    dirty = true
                                }) {
                                    Icon(
                                        imageVector = Icons.Outlined.Close,
                                        contentDescription = "Remove checklist item",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedTextField(
                                value = newChecklistText,
                                onValueChange = { newChecklistText = it },
                                placeholder = { Text("Add checklist item…") },
                                singleLine = true,
                                shape = RoundedCornerShape(10.dp),
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                                keyboardActions = KeyboardActions(onDone = {
                                    val clean = newChecklistText.trim()
                                    if (clean.isNotEmpty()) {
                                        checklist = checklist + ChecklistItem(UUID.randomUUID().toString(), clean, false)
                                        newChecklistText = ""
                                        dirty = true
                                    }
                                }),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedBorderColor = MaterialTheme.colorScheme.primary,
                                    unfocusedBorderColor = extra.cardBorder
                                ),
                                modifier = Modifier.weight(1f)
                            )
                            IconButton(onClick = {
                                val clean = newChecklistText.trim()
                                if (clean.isNotEmpty()) {
                                    checklist = checklist + ChecklistItem(UUID.randomUUID().toString(), clean, false)
                                    newChecklistText = ""
                                    dirty = true
                                }
                            }) {
                                Icon(Icons.Outlined.Add, contentDescription = "Add checklist item", tint = MaterialTheme.colorScheme.primary)
                            }
                        }
                    }
                }

                // Inline Linked Tasks Section
                AnimatedVisibility(
                    visible = showLinksSection || note.linkedTaskIds.isNotEmpty(),
                    enter = expandVertically(),
                    exit = shrinkVertically()
                ) {
                    GlassCard(contentPadding = 12.dp) {
                        Text(
                            text = "Linked Tasks",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Spacer(Modifier.height(6.dp))
                        val linkedTasks = allTasks.filter { it.id in note.linkedTaskIds }
                        val unlinkableTasks = allTasks.filter { it.id !in note.linkedTaskIds && !it.isCompleted }.take(5)

                        linkedTasks.forEach { task ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Link,
                                    contentDescription = null,
                                    tint = extra.success,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = task.title,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                TextButton(onClick = { onToggleTaskLink(note.id, task.id, true) }) {
                                    Text("Unlink")
                                }
                            }
                        }

                        if (showLinksSection) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedTextField(
                                    value = newLinkedTaskTitle,
                                    onValueChange = { newLinkedTaskTitle = it },
                                    placeholder = { Text("Create & link a task…") },
                                    singleLine = true,
                                    shape = RoundedCornerShape(10.dp),
                                    colors = OutlinedTextFieldDefaults.colors(
                                        focusedBorderColor = MaterialTheme.colorScheme.primary,
                                        unfocusedBorderColor = extra.cardBorder
                                    ),
                                    modifier = Modifier.weight(1f)
                                )
                                TextButton(onClick = {
                                    if (newLinkedTaskTitle.isNotBlank()) {
                                        onQuickAddLinkedTask(newLinkedTaskTitle.trim())
                                        newLinkedTaskTitle = ""
                                    }
                                }) {
                                    Text("Link")
                                }
                            }
                            if (unlinkableTasks.isNotEmpty()) {
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    text = "Link existing task",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                unlinkableTasks.forEach { task ->
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(8.dp))
                                            .clickable { onToggleTaskLink(note.id, task.id, false) }
                                            .padding(horizontal = 6.dp, vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(
                                            text = task.title,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f)
                                        )
                                        Text(
                                            text = "+ Link",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                Spacer(Modifier.height(24.dp))
                Text(
                    text = "Created ${DateTimeUtils.formatBackupTimestamp(note.createdAt)} • Updated ${DateTimeUtils.formatRelativeTimestamp(note.updatedAt)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = extra.dimText
                )
            }
        }
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Delete this note?") },
            text = { Text("This action cannot be undone. Your note will be removed from local storage.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmDelete = false
                    dirty = false
                    onDelete(note.id)
                }) {
                    Text("Delete", color = extra.danger)
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmDelete = false }) {
                    Text("Cancel")
                }
            }
        )
    }
}
