package com.example.ui.utilities

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.example.core.OsAppId
import com.example.core.SystemProbeHelper
import com.example.ui.components.OsAppHeader
import com.example.ui.theme.AlertAmber
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.PrivacyEmerald
import com.example.ui.theme.ThreatCrimson
import com.example.viewmodel.ExperimentOsViewModel

@Composable
fun TerminalApp(viewModel: ExperimentOsViewModel) {
    val st by viewModel.state.collectAsState()
    val context = LocalContext.current
    var commandInput by remember { mutableStateOf("") }
    val listState = rememberLazyListState()

    LaunchedEffect(st.terminalLines.size) {
        if (st.terminalLines.isNotEmpty()) {
            listState.animateScrollToItem(st.terminalLines.lastIndex)
        }
    }

    val quickCommands = listOf("help", "ls", "zipinfo", "meminfo", "df", "privacy", "termux-info", "uname", "su", "clear")

    Column(modifier = Modifier.fillMaxSize()) {
        OsAppHeader(
            appId = OsAppId.TERMINAL,
            subtitle = if (st.telemetry?.termuxInstalled == true) "Termux Detected • Sandbox Ready" else "Built-in OS Shell",
            onHomeRecents = viewModel::goHomeRecents
        ) {
            IconButton(
                onClick = {
                    val ok = SystemProbeHelper.openTermux(context)
                    if (!ok) {
                        viewModel.copyWithAutoClear("Termux Setup", "pkg update && pkg install coreutils zip unzip curl nano -y")
                        viewModel.showToast("Termux not installed — setup command copied")
                    }
                },
                modifier = Modifier.testTag("terminal_open_termux_button")
            ) {
                Icon(Icons.Rounded.Code, contentDescription = "Open Termux", tint = PrivacyEmerald)
            }
        }

        // Status strip
        Surface(
            color = Color(0xFF0A0D12),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    "arch=${st.telemetry?.arch ?: "arm64"}  su=${if (st.telemetry?.suBinaryDetected == true) "yes" else "no"}  termux=${if (st.telemetry?.termuxInstalled == true) "yes" else "no"}",
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                    color = PrivacyEmerald
                )
                IconButton(
                    onClick = {
                        val recipe = "cmd package set-home-activity ${context.packageName}/com.example.MainActivity"
                        viewModel.copyWithAutoClear("Launcher Command", recipe)
                    }
                ) {
                    Icon(Icons.Rounded.ContentCopy, contentDescription = "Copy home launcher command", tint = Color(0xFF94A3B8), modifier = Modifier.size(16.dp))
                }
            }
        }

        // Terminal output viewport
        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .background(Color(0xFF080A0F))
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            items(st.terminalLines, key = { it.id }) { line ->
                val color = when {
                    line.isError -> ThreatCrimson
                    line.isCommand -> Color(0xFF8B9DFF)
                    else -> Color(0xFFD7E3F4)
                }
                Text(
                    text = line.text,
                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFontFamily),
                    color = color
                )
            }
        }

        // Quick command chips
        Surface(color = MaterialTheme.colorScheme.surfaceContainer) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                quickCommands.forEach { cmd ->
                    AssistChip(
                        onClick = { viewModel.runTerminalCommand(cmd) },
                        label = { Text(cmd, style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily)) }
                    )
                }
            }
        }

        // Command input bar
        Surface(
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f))
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(Icons.Rounded.Terminal, contentDescription = null, tint = AlertAmber, modifier = Modifier.size(20.dp))
                OutlinedTextField(
                    value = commandInput,
                    onValueChange = { commandInput = it },
                    placeholder = { Text("Enter command (e.g. help, zipinfo, meminfo)") },
                    singleLine = true,
                    textStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = JetBrainsMonoFontFamily),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                    keyboardActions = KeyboardActions(onSend = {
                        viewModel.runTerminalCommand(commandInput)
                        commandInput = ""
                    }),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("terminal_input_field")
                )
                FilledIconButton(
                    onClick = {
                        viewModel.runTerminalCommand(commandInput)
                        commandInput = ""
                    },
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("terminal_send_button")
                ) {
                    Icon(Icons.AutoMirrored.Rounded.Send, contentDescription = "Run command")
                }
            }
        }
    }
}
