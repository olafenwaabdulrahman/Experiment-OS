package com.example.ui.utilities

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.core.OsAppId
import com.example.core.OsSheet
import com.example.core.SpreadsheetEngine
import com.example.ui.components.OsAppHeader
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.PrivacyEmerald
import com.example.viewmodel.ExperimentOsViewModel
import java.util.UUID

@Composable
fun SpreadsheetApp(viewModel: ExperimentOsViewModel) {
    val st by viewModel.state.collectAsState()
    var activeSheetId by remember { mutableStateOf(st.sheets.firstOrNull()?.id) }
    val activeSheet = st.sheets.firstOrNull { it.id == activeSheetId } ?: st.sheets.firstOrNull()

    var selectedCell by remember { mutableStateOf("B6") }
    var formulaInput by remember(activeSheet?.id, selectedCell) {
        mutableStateOf(activeSheet?.cells?.get(selectedCell).orEmpty())
    }

    Column(modifier = Modifier.fillMaxSize()) {
        OsAppHeader(
            appId = OsAppId.SPREADSHEET,
            subtitle = activeSheet?.title ?: "Encrypted Sheets",
            onHomeRecents = viewModel::goHomeRecents
        ) {
            IconButton(onClick = {
                activeSheet?.let { sheet ->
                    val csv = SpreadsheetEngine.exportCsv(sheet)
                    viewModel.copyWithAutoClear("CSV Export", csv)
                    viewModel.saveTextToZipVault("${sheet.title}.csv", csv, "/Documents")
                }
            }) {
                Icon(Icons.Rounded.FolderZip, contentDescription = "Export CSV to ZIP Vault")
            }
            IconButton(onClick = {
                val newSheet = OsSheet(
                    id = UUID.randomUUID().toString(),
                    title = "Sheet ${st.sheets.size + 1}",
                    rows = 8,
                    cols = 4,
                    cells = mapOf("A1" to "Item", "B1" to "Value", "A2" to "Sample", "B2" to "100")
                )
                viewModel.upsertSheet(newSheet)
                activeSheetId = newSheet.id
            }) {
                Icon(Icons.Rounded.Add, contentDescription = "New sheet")
            }
        }

        if (activeSheet == null) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Button(onClick = {
                    val created = OsSheet(UUID.randomUUID().toString(), "New Workbook", 8, 4, emptyMap())
                    viewModel.upsertSheet(created)
                    activeSheetId = created.id
                }) { Text("Create Workbook") }
            }
            return
        }

        // Formula bar
        Surface(
            color = MaterialTheme.colorScheme.surfaceContainer,
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Surface(
                    color = MaterialTheme.colorScheme.primaryContainer,
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Text(
                        selectedCell,
                        style = MaterialTheme.typography.labelLarge.copy(fontFamily = JetBrainsMonoFontFamily),
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                    )
                }
                OutlinedTextField(
                    value = formulaInput,
                    onValueChange = { formulaInput = it },
                    placeholder = { Text("Value or =SUM(B2:B5)") },
                    singleLine = true,
                    textStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = JetBrainsMonoFontFamily),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("sheet_formula_input")
                )
                FilledIconButton(
                    onClick = {
                        val updatedCells = activeSheet.cells.toMutableMap().apply {
                            if (formulaInput.isBlank()) remove(selectedCell) else put(selectedCell, formulaInput)
                        }
                        viewModel.upsertSheet(activeSheet.copy(cells = updatedCells))
                        viewModel.showToast("Updated $selectedCell")
                    },
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(Icons.Rounded.Check, contentDescription = "Apply cell value")
                }
            }
        }

        // Grid with horizontal + vertical scrolling
        val hScroll = rememberScrollState()
        val vScroll = rememberScrollState()
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(vScroll)
                .horizontalScroll(hScroll)
                .padding(12.dp)
        ) {
            // Header row
            Row {
                Box(
                    modifier = Modifier
                        .width(42.dp)
                        .height(34.dp)
                        .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                        .border(0.5.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)),
                    contentAlignment = Alignment.Center
                ) {
                    Text("fx", style = MaterialTheme.typography.labelSmall, color = PrivacyEmerald)
                }
                for (c in 0 until activeSheet.cols) {
                    Box(
                        modifier = Modifier
                            .width(104.dp)
                            .height(34.dp)
                            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                            .border(0.5.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            SpreadsheetEngine.colLabel(c),
                            style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMonoFontFamily),
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }

            // Data rows
            for (r in 0 until activeSheet.rows) {
                Row {
                    Box(
                        modifier = Modifier
                            .width(42.dp)
                            .height(44.dp)
                            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                            .border(0.5.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            "${r + 1}",
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    for (c in 0 until activeSheet.cols) {
                        val key = SpreadsheetEngine.cellKey(c, r)
                        val isSel = key == selectedCell
                        val evaluated = remember(activeSheet.cells, key) {
                            SpreadsheetEngine.evaluate(key, activeSheet.cells)
                        }
                        val isFormula = activeSheet.cells[key]?.startsWith("=") == true
                        Box(
                            modifier = Modifier
                                .width(104.dp)
                                .height(44.dp)
                                .background(
                                    if (isSel) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)
                                    else MaterialTheme.colorScheme.surfaceContainerLowest
                                )
                                .border(
                                    width = if (isSel) 1.5.dp else 0.5.dp,
                                    color = if (isSel) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)
                                )
                                .clickable { selectedCell = key }
                                .padding(horizontal = 8.dp),
                            contentAlignment = Alignment.CenterStart
                        ) {
                            Text(
                                text = evaluated,
                                style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                color = if (isFormula) PrivacyEmerald else MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }

        // Row / Column controls bar
        Surface(color = MaterialTheme.colorScheme.surfaceContainer, tonalElevation = 2.dp) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedButton(
                    onClick = { viewModel.upsertSheet(activeSheet.copy(rows = activeSheet.rows + 1)) },
                    modifier = Modifier.weight(1f)
                ) { Text("+ Row") }
                OutlinedButton(
                    onClick = {
                        if (activeSheet.cols < 12) viewModel.upsertSheet(activeSheet.copy(cols = activeSheet.cols + 1))
                    },
                    modifier = Modifier.weight(1f)
                ) { Text("+ Col") }
                Text(
                    "SUM/AVG/MIN/MAX",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}
