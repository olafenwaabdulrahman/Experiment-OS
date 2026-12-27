package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.core.*
import com.example.ui.theme.PrivacyEmerald
import com.example.viewmodel.ExperimentOsUiState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Locale

private sealed class SearchHit(
    val id: String,
    val title: String,
    val subtitle: String,
    val group: String,
    val locked: Boolean = false
) {
    class BuiltIn(val appId: OsAppId, locked: Boolean) :
        SearchHit("app_${appId.name}", appId.title, appId.subtitle, "Utilities", locked)

    class DeviceApp(val app: InstalledAppInfo, locked: Boolean) :
        SearchHit("ext_${app.packageName}", app.label, app.packageName, "Device Apps", locked)

    class WebApp(val webApp: InstalledWebApp, locked: Boolean) :
        SearchHit("web_${webApp.id}", webApp.name, webApp.techBadge, "Web Apps", locked)

    class NoteHit(val note: OsNote) :
        SearchHit("note_${note.id}", note.title, note.body.replace("\n", " ").take(64), "Notes")

    class DocHit(val doc: OsWordDoc) :
        SearchHit("doc_${doc.id}", doc.title, doc.content.replace("\n", " ").take(64), "Documents")

    class SheetHit(val sheet: OsSheet) :
        SearchHit("sheet_${sheet.id}", sheet.title, "${sheet.rows}×${sheet.cols} spreadsheet", "Spreadsheets")

    class VaultHit(val entry: VaultEntry) :
        SearchHit("vault_${entry.id}", entry.name, "${entry.folder} • ${formatBytes(entry.compressedBytes)}", "Vault Files")
}

@Composable
fun GlobalSearchOverlay(
    state: ExperimentOsUiState,
    onDismiss: () -> Unit,
    onOpenUtility: (OsAppId) -> Unit,
    onOpenDeviceApp: (InstalledAppInfo) -> Unit,
    onOpenWebApp: (InstalledWebApp) -> Unit
) {
    var query by remember { mutableStateOf("") }
    val trimmed = query.trim().lowercase(Locale.US)
    val lockedSet = remember(state.settings.lockedAppKeys, state.settings.lockEnabled) {
        if (state.settings.lockEnabled) state.settings.lockedAppKeys.toSet() else emptySet()
    }

    val results by remember(trimmed, state.installedApps, state.installedWebApps, state.notes, state.docs, state.sheets, state.vaultEntries, lockedSet) {
        derivedStateOf {
            val hits = mutableListOf<SearchHit>()
            OsAppId.entries.forEach { app ->
                if (trimmed.isBlank() ||
                    app.title.lowercase(Locale.US).contains(trimmed) ||
                    app.subtitle.lowercase(Locale.US).contains(trimmed)
                ) {
                    hits.add(SearchHit.BuiltIn(app, "app:${app.name}" in lockedSet))
                }
            }
            if (trimmed.isNotBlank()) {
                state.installedWebApps.forEach { w ->
                    if (w.name.lowercase(Locale.US).contains(trimmed) || w.techBadge.lowercase(Locale.US).contains(trimmed)) {
                        hits.add(SearchHit.WebApp(w, "web:${w.id}" in lockedSet))
                    }
                }
                state.installedApps.forEach { app ->
                    if (app.label.lowercase(Locale.US).contains(trimmed) || app.packageName.lowercase(Locale.US).contains(trimmed)) {
                        hits.add(SearchHit.DeviceApp(app, "ext:${app.packageName}" in lockedSet))
                    }
                }
                state.notes.forEach { n ->
                    if (n.title.lowercase(Locale.US).contains(trimmed) || n.body.lowercase(Locale.US).contains(trimmed)) {
                        hits.add(SearchHit.NoteHit(n))
                    }
                }
                state.docs.forEach { d ->
                    if (d.title.lowercase(Locale.US).contains(trimmed) || d.content.lowercase(Locale.US).contains(trimmed)) {
                        hits.add(SearchHit.DocHit(d))
                    }
                }
                state.sheets.forEach { sh ->
                    if (sh.title.lowercase(Locale.US).contains(trimmed)) {
                        hits.add(SearchHit.SheetHit(sh))
                    }
                }
                state.vaultEntries.filter { !it.isFolder }.forEach { entry ->
                    if (entry.name.lowercase(Locale.US).contains(trimmed) || entry.category.lowercase(Locale.US).contains(trimmed)) {
                        hits.add(SearchHit.VaultHit(entry))
                    }
                }
            } else {
                state.installedApps.take(8).forEach { app ->
                    hits.add(SearchHit.DeviceApp(app, "ext:${app.packageName}" in lockedSet))
                }
            }
            hits.take(40)
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.62f))
            .clickable(onClick = onDismiss)
            .testTag("global_search_overlay")
    ) {
        Surface(
            shape = RoundedCornerShape(bottomStart = 28.dp, bottomEnd = 28.dp),
            color = MaterialTheme.colorScheme.surfaceContainer,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)),
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 760.dp)
                .fillMaxHeight(0.84f)
                .align(Alignment.TopCenter)
                .clickable(enabled = false) {}
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))
        ) {
            Column(modifier = Modifier.fillMaxSize().padding(16.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = query,
                        onValueChange = { query = it },
                        placeholder = { Text("Search apps, terminal, notes, docs, vault...") },
                        leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                        trailingIcon = {
                            if (query.isNotEmpty()) {
                                IconButton(onClick = { query = "" }) {
                                    Icon(Icons.Rounded.Close, contentDescription = "Clear search")
                                }
                            }
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(50),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("global_search_input")
                    )
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.testTag("close_global_search_button")
                    ) {
                        Icon(Icons.Rounded.Close, contentDescription = "Close global search")
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                Text(
                    text = if (trimmed.isBlank()) "Quick Jump • Type to search notes, docs, sheets, vault & device apps"
                    else "${results.size} match(es) across Experiment OS",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Spacer(modifier = Modifier.height(8.dp))

                if (results.isEmpty()) {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(Icons.Rounded.SearchOff, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(34.dp))
                            Spacer(modifier = Modifier.height(8.dp))
                            Text("No matches for \"$query\"", style = MaterialTheme.typography.titleSmall)
                            Text("Try searching for Terminal, Notes, Camera, or an app name.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                } else {
                    LazyColumn(
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        items(results, key = { it.id }) { hit ->
                            SearchResultRow(
                                hit = hit,
                                onClick = {
                                    onDismiss()
                                    when (hit) {
                                        is SearchHit.BuiltIn -> onOpenUtility(hit.appId)
                                        is SearchHit.DeviceApp -> onOpenDeviceApp(hit.app)
                                        is SearchHit.WebApp -> onOpenWebApp(hit.webApp)
                                        is SearchHit.NoteHit -> onOpenUtility(OsAppId.NOTES)
                                        is SearchHit.DocHit -> onOpenUtility(OsAppId.WORD_EDITOR)
                                        is SearchHit.SheetHit -> onOpenUtility(OsAppId.SPREADSHEET)
                                        is SearchHit.VaultHit -> onOpenUtility(OsAppId.FILES)
                                    }
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SearchResultRow(
    hit: SearchHit,
    onClick: () -> Unit
) {
    val context = LocalContext.current
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = Modifier
            .fillMaxWidth()
            .minimumInteractiveComponentSize()
            .clip(MaterialTheme.shapes.medium)
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (hit is SearchHit.DeviceApp) {
                val bmp by produceState<android.graphics.Bitmap?>(null, hit.app.packageName) {
                    value = withContext(Dispatchers.IO) {
                        InstalledAppsHelper.loadAppIconBitmap(context, hit.app.packageName)
                    }
                }
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(MaterialTheme.colorScheme.secondaryContainer),
                    contentAlignment = Alignment.Center
                ) {
                    if (bmp != null) {
                        Image(
                            bitmap = bmp!!.asImageBitmap(),
                            contentDescription = hit.title,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        Text(hit.title.take(2).uppercase(Locale.US), style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                    }
                }
            } else {
                val icon: ImageVector = when (hit) {
                    is SearchHit.BuiltIn -> when (hit.appId) {
                        OsAppId.TERMINAL -> Icons.Rounded.Terminal
                        OsAppId.NOTES -> Icons.Rounded.Description
                        OsAppId.FILES -> Icons.Rounded.FolderZip
                        OsAppId.CAMERA -> Icons.Rounded.CameraAlt
                        OsAppId.GALLERY -> Icons.Rounded.PhotoLibrary
                        OsAppId.RECORDER -> Icons.Rounded.Mic
                        OsAppId.BROWSER -> Icons.Rounded.Public
                        OsAppId.CALCULATOR -> Icons.Rounded.Calculate
                        OsAppId.SPREADSHEET -> Icons.Rounded.TableChart
                        OsAppId.WORD_EDITOR -> Icons.Rounded.Article
                        OsAppId.PHOTO_EDITOR -> Icons.Rounded.AutoFixHigh
                        OsAppId.SETTINGS -> Icons.Rounded.Settings
                    }
                    is SearchHit.WebApp -> Icons.Rounded.Public
                    is SearchHit.NoteHit -> Icons.Rounded.Description
                    is SearchHit.DocHit -> Icons.Rounded.Article
                    is SearchHit.SheetHit -> Icons.Rounded.TableChart
                    is SearchHit.VaultHit -> Icons.Rounded.FolderZip
                    else -> Icons.Rounded.Apps
                }
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(MaterialTheme.colorScheme.primaryContainer),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.onPrimaryContainer, modifier = Modifier.size(20.dp))
                }
            }

            Column(modifier = Modifier.weight(1f)) {
                Text(hit.title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    hit.subtitle.ifBlank { hit.group },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            if (hit.locked) {
                Icon(Icons.Rounded.Lock, contentDescription = "PIN locked", tint = PrivacyEmerald, modifier = Modifier.size(16.dp))
            }
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainerHighest,
                shape = RoundedCornerShape(50)
            ) {
                Text(
                    hit.group,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                )
            }
        }
    }
}
