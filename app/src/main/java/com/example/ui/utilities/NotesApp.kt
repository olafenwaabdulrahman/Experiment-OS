package com.example.ui.utilities

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.core.OsAppId
import com.example.core.OsNote
import com.example.ui.components.OsAppHeader
import com.example.ui.components.formatRelative
import com.example.ui.theme.PrivacyEmerald
import com.example.viewmodel.ExperimentOsViewModel

@Composable
fun NotesApp(viewModel: ExperimentOsViewModel) {
    val st by viewModel.state.collectAsState()
    var query by remember { mutableStateOf("") }
    var editingNote by remember { mutableStateOf<OsNote?>(null) }
    var creatingNew by remember { mutableStateOf(false) }

    val filtered = remember(st.notes, query) {
        st.notes.filter {
            query.isBlank() ||
                it.title.contains(query, ignoreCase = true) ||
                it.body.contains(query, ignoreCase = true) ||
                it.tags.any { tag -> tag.contains(query, ignoreCase = true) }
        }
    }

    if (editingNote != null || creatingNew) {
        NoteEditorPane(
            initial = editingNote,
            encrypted = st.settings.encryptionEnabled,
            onBack = {
                editingNote = null
                creatingNew = false
            },
            onSave = { title, body, tags, pinned ->
                viewModel.upsertNote(editingNote?.id, title, body, tags, pinned)
                editingNote = null
                creatingNew = false
                viewModel.showToast("Note saved locally")
            },
            onDelete = {
                editingNote?.let { viewModel.deleteNote(it.id) }
                editingNote = null
                creatingNew = false
            },
            onExportZip = { title, body ->
                viewModel.saveTextToZipVault("${title.ifBlank { "note" }}.txt", body, "/Documents")
            }
        )
        return
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize()) {
            OsAppHeader(
                appId = OsAppId.NOTES,
                subtitle = if (st.settings.encryptionEnabled) "AES-256-GCM Encrypted • Offline" else "Offline Storage",
                onHomeRecents = viewModel::goHomeRecents
            )

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 16.dp)
            ) {
                Spacer(modifier = Modifier.height(10.dp))
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = { Text("Search encrypted notes...") },
                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                    singleLine = true,
                    shape = RoundedCornerShape(50),
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(12.dp))

                if (filtered.isEmpty()) {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(Icons.Rounded.Lock, contentDescription = null, tint = PrivacyEmerald, modifier = Modifier.size(34.dp))
                            Spacer(modifier = Modifier.height(8.dp))
                            Text("No notes found", style = MaterialTheme.typography.titleMedium)
                            Text("Tap + to create an encrypted offline note.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                } else {
                    LazyColumn(
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        contentPadding = PaddingValues(bottom = 88.dp)
                    ) {
                        items(filtered, key = { it.id }) { note ->
                            Surface(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(MaterialTheme.shapes.large)
                                    .clickable { editingNote = note },
                                color = MaterialTheme.colorScheme.surfaceContainer,
                                border = BorderStroke(
                                    1.dp,
                                    if (note.pinned) MaterialTheme.colorScheme.primary.copy(alpha = 0.65f)
                                    else MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)
                                ),
                                shape = MaterialTheme.shapes.large
                            ) {
                                Column(modifier = Modifier.padding(16.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            note.title,
                                            style = MaterialTheme.typography.titleMedium,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f)
                                        )
                                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                            if (note.pinned) {
                                                Icon(Icons.Rounded.PushPin, contentDescription = "Pinned", tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(16.dp))
                                            }
                                            if (note.encrypted) {
                                                Icon(Icons.Rounded.Lock, contentDescription = "Encrypted", tint = PrivacyEmerald, modifier = Modifier.size(15.dp))
                                            }
                                        }
                                    }
                                    Spacer(modifier = Modifier.height(6.dp))
                                    Text(
                                        note.body,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 3,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Spacer(modifier = Modifier.height(8.dp))
                                    Text(
                                        buildString {
                                            append(formatRelative(note.updatedAtMs))
                                            if (note.tags.isNotEmpty()) append(" • #${note.tags.joinToString(" #")}")
                                        },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        FloatingActionButton(
            onClick = { creatingNew = true },
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(20.dp)
                .testTag("add_note_fab")
        ) {
            Icon(Icons.Rounded.Add, contentDescription = "New encrypted note")
        }
    }
}

@Composable
private fun NoteEditorPane(
    initial: OsNote?,
    encrypted: Boolean,
    onBack: () -> Unit,
    onSave: (String, String, List<String>, Boolean) -> Unit,
    onDelete: () -> Unit,
    onExportZip: (String, String) -> Unit
) {
    var title by remember { mutableStateOf(initial?.title ?: "") }
    var body by remember { mutableStateOf(initial?.body ?: "") }
    var tagsText by remember { mutableStateOf(initial?.tags?.joinToString(", ") ?: "") }
    var pinned by remember { mutableStateOf(initial?.pinned ?: false) }

    Column(modifier = Modifier.fillMaxSize()) {
        OsAppHeader(
            appId = OsAppId.NOTES,
            subtitle = if (encrypted) "Editing • Will encrypt with AES-256" else "Editing • Offline",
            onHomeRecents = onBack
        ) {
            IconButton(onClick = { pinned = !pinned }) {
                Icon(
                    Icons.Rounded.PushPin,
                    contentDescription = "Pin note",
                    tint = if (pinned) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            IconButton(onClick = { onExportZip(title, body) }) {
                Icon(Icons.Rounded.FolderZip, contentDescription = "Export note to ZIP Vault")
            }
            if (initial != null) {
                IconButton(onClick = onDelete) {
                    Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete note", tint = MaterialTheme.colorScheme.error)
                }
            }
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            OutlinedTextField(
                value = title,
                onValueChange = { title = it },
                label = { Text("Title") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = tagsText,
                onValueChange = { tagsText = it },
                label = { Text("Tags (comma separated)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = body,
                onValueChange = { body = it },
                label = { Text("Write securely offline...") },
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
            )
            Button(
                onClick = {
                    val tags = tagsText.split(",").map { it.trim() }.filter { it.isNotBlank() }
                    onSave(title, body, tags, pinned)
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("save_note_button")
            ) {
                Icon(Icons.Rounded.Save, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text(if (encrypted) "Encrypt & Save Note" else "Save Note")
            }
        }
    }
}
