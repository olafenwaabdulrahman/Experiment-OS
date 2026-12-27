package com.example.ui.utilities

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.core.OsAppId
import com.example.core.OsWordDoc
import com.example.ui.components.OsAppHeader
import com.example.ui.components.formatRelative
import com.example.ui.theme.PrivacyEmerald
import com.example.viewmodel.ExperimentOsViewModel

@Composable
fun WordEditorApp(viewModel: ExperimentOsViewModel) {
    val st by viewModel.state.collectAsState()
    var activeDoc by remember { mutableStateOf<OsWordDoc?>(null) }
    var creatingNew by remember { mutableStateOf(false) }

    if (activeDoc != null || creatingNew) {
        DocEditorScreen(
            initial = activeDoc,
            encrypted = st.settings.encryptionEnabled,
            onBack = {
                activeDoc = null
                creatingNew = false
            },
            onSave = { title, content ->
                viewModel.upsertDoc(activeDoc?.id, title, content)
                activeDoc = null
                creatingNew = false
                viewModel.showToast("Document saved securely")
            },
            onDelete = {
                activeDoc?.let { viewModel.deleteDoc(it.id) }
                activeDoc = null
                creatingNew = false
            },
            onExportZip = { title, content ->
                viewModel.saveTextToZipVault("${title.ifBlank { "document" }}.md", content, "/Documents")
            }
        )
        return
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize()) {
            OsAppHeader(
                appId = OsAppId.WORD_EDITOR,
                subtitle = "Docs • ${st.docs.size} saved offline",
                onHomeRecents = viewModel::goHomeRecents
            )
            LazyColumn(
                contentPadding = PaddingValues(16.dp, 12.dp, 16.dp, 88.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                items(st.docs, key = { it.id }) { doc ->
                    val words = remember(doc.content) {
                        doc.content.trim().split(Regex("\\s+")).count { it.isNotBlank() }
                    }
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(MaterialTheme.shapes.large)
                            .clickable { activeDoc = doc },
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)),
                        shape = MaterialTheme.shapes.large
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(doc.title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                                if (doc.encrypted) {
                                    Icon(Icons.Rounded.Lock, contentDescription = "Encrypted", tint = PrivacyEmerald, modifier = Modifier.size(16.dp))
                                }
                            }
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                doc.content,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 3,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                "$words words • ${formatRelative(doc.updatedAtMs)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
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
                .testTag("add_doc_fab")
        ) {
            Icon(Icons.Rounded.Add, contentDescription = "New document")
        }
    }
}

@Composable
private fun DocEditorScreen(
    initial: OsWordDoc?,
    encrypted: Boolean,
    onBack: () -> Unit,
    onSave: (String, String) -> Unit,
    onDelete: () -> Unit,
    onExportZip: (String, String) -> Unit
) {
    var title by remember { mutableStateOf(initial?.title ?: "") }
    var content by remember { mutableStateOf(initial?.content ?: "") }
    var previewMode by remember { mutableStateOf(false) }

    val wordCount = remember(content) {
        content.trim().split(Regex("\\s+")).count { it.isNotBlank() }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        OsAppHeader(
            appId = OsAppId.WORD_EDITOR,
            subtitle = "$wordCount words • ${content.length} chars",
            onHomeRecents = onBack
        ) {
            IconButton(onClick = { previewMode = !previewMode }) {
                Icon(
                    if (previewMode) Icons.Rounded.Edit else Icons.Rounded.Visibility,
                    contentDescription = "Toggle preview"
                )
            }
            IconButton(onClick = { onExportZip(title, content) }) {
                Icon(Icons.Rounded.FolderZip, contentDescription = "Export document to ZIP Vault")
            }
            if (initial != null) {
                IconButton(onClick = onDelete) {
                    Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete document", tint = MaterialTheme.colorScheme.error)
                }
            }
        }

        // Formatting Toolbar
        if (!previewMode) {
            Surface(color = MaterialTheme.colorScheme.surfaceContainer) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    AssistChip(onClick = { content += "\n# " }, label = { Text("H1") })
                    AssistChip(onClick = { content += "\n## " }, label = { Text("H2") })
                    AssistChip(onClick = { content += "**bold**" }, label = { Text("B", fontWeight = FontWeight.Bold) })
                    AssistChip(onClick = { content += "*italic*" }, label = { Text("I", fontStyle = FontStyle.Italic) })
                    AssistChip(onClick = { content += "\n- " }, label = { Text("• List") })
                    AssistChip(onClick = { content += "\n[ ] " }, label = { Text("☑ Task") })
                    AssistChip(onClick = { content += "\n---\n" }, label = { Text("Rule") })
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
                label = { Text("Document Title") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            if (previewMode) {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    shape = MaterialTheme.shapes.large
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState())
                            .padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        content.lines().forEach { line ->
                            when {
                                line.startsWith("# ") -> Text(line.removePrefix("# "), style = MaterialTheme.typography.headlineMedium)
                                line.startsWith("## ") -> Text(line.removePrefix("## "), style = MaterialTheme.typography.titleLarge)
                                line.startsWith("- ") -> Text("• ${line.removePrefix("- ")}", style = MaterialTheme.typography.bodyLarge)
                                line.startsWith("[ ] ") -> Text("☐ ${line.removePrefix("[ ] ")}", style = MaterialTheme.typography.bodyLarge)
                                line.trim() == "---" -> HorizontalDivider()
                                else -> Text(line.replace("**", "").replace("*", ""), style = MaterialTheme.typography.bodyLarge)
                            }
                        }
                    }
                }
            } else {
                OutlinedTextField(
                    value = content,
                    onValueChange = { content = it },
                    label = { Text("Write document (supports Markdown)...") },
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                )
            }
            Button(
                onClick = { onSave(title, content) },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("save_doc_button")
            ) {
                Icon(Icons.Rounded.Save, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text(if (encrypted) "Encrypt & Save Doc" else "Save Doc")
            }
        }
    }
}
