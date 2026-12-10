package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.CleaningServices
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.local.DistroInstanceEntity
import com.example.engine.OutputTone
import com.example.ui.i18n.LocalAppStrings
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.TerminalColors
import com.example.ui.viewmodel.TerminalSessionState

@Composable
fun TerminalScreen(
    distros: List<DistroInstanceEntity>,
    sessions: Map<String, TerminalSessionState>,
    activeDistroId: String?,
    fontSizeSp: Float,
    onSelectSession: (String) -> Unit,
    onExecuteCommand: (String, String) -> Unit,
    onClearTerminal: (String) -> Unit,
    onAutocomplete: (String, String) -> String,
    onStopDistro: (String) -> Unit,
    onGoToDashboard: () -> Unit,
    modifier: Modifier = Modifier
) {
    val strings = LocalAppStrings.current
    val currentSession = activeDistroId?.let { sessions[it] } ?: sessions.values.firstOrNull()
    val currentDistro = currentSession?.let { sess -> distros.firstOrNull { it.id == sess.distroId } }

    if (currentSession == null || currentDistro == null) {
        Scaffold(
            modifier = modifier.fillMaxSize(),
            containerColor = MaterialTheme.colorScheme.background
        ) { innerPadding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .padding(24.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(72.dp)
                            .clip(RoundedCornerShape(20.dp))
                            .background(MaterialTheme.colorScheme.primaryContainer),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Terminal,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(38.dp)
                        )
                    }
                    Text(
                        text = strings.noActiveSessionTitle,
                        style = MaterialTheme.typography.headlineSmall,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        text = strings.noActiveSessionSubtitle,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(6.dp))
                    Button(
                        onClick = onGoToDashboard,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.testTag("terminal_go_dashboard_btn")
                    ) {
                        Text(strings.goToDashboard)
                    }
                }
            }
        }
        return
    }

    var inputCommand by remember(currentDistro.id) { mutableStateOf("") }
    var historyCursor by remember(currentDistro.id) { mutableIntStateOf(-1) }
    val listState = rememberLazyListState()

    LaunchedEffect(currentSession.lines.size) {
        if (currentSession.lines.isNotEmpty()) {
            listState.animateScrollToItem(currentSession.lines.lastIndex)
        }
    }

    val quickCommands = remember(currentDistro.packageManager) {
        listOf(
            "neofetch",
            "ls -la",
            "uname -a",
            "free -h",
            "df -h",
            "ps",
            "cat /etc/os-release",
            "${currentDistro.packageManager} list",
            "help"
        )
    }

    Scaffold(
        modifier = modifier
            .fillMaxSize()
            .imePadding(),
        containerColor = TerminalColors.Background
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(
                    top = innerPadding.calculateTopPadding(),
                    bottom = innerPadding.calculateBottomPadding()
                )
                .background(TerminalColors.Background)
        ) {
            // Session Tabs & Header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(TerminalColors.HeaderBg)
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    sessions.keys.forEach { sessId ->
                        val d = distros.firstOrNull { it.id == sessId } ?: return@forEach
                        val selected = sessId == currentDistro.id
                        val accent = Color(d.accentHex)
                        Surface(
                            color = if (selected) accent.copy(alpha = 0.22f) else TerminalColors.KeyCapBg,
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(
                                1.dp,
                                if (selected) accent else Color.Transparent
                            ),
                            modifier = Modifier
                                .clickable { onSelectSession(sessId) }
                                .testTag("terminal_tab_$sessId")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(7.dp)
                                        .clip(CircleShape)
                                        .background(if (selected) TerminalColors.Green else TerminalColors.MutedText)
                                )
                                Text(
                                    text = "${d.distroName} (${d.hostname})",
                                    fontFamily = JetBrainsMonoFontFamily,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (selected) Color.White else TerminalColors.MutedText,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }

                IconButton(
                    onClick = { onClearTerminal(currentDistro.id) },
                    modifier = Modifier.testTag("terminal_clear_btn")
                ) {
                    Icon(
                        Icons.Filled.CleaningServices,
                        contentDescription = strings.clearScreen,
                        tint = TerminalColors.Cyan,
                        modifier = Modifier.size(20.dp)
                    )
                }
                IconButton(
                    onClick = { onStopDistro(currentDistro.id) },
                    modifier = Modifier.testTag("terminal_stop_btn")
                ) {
                    Icon(
                        Icons.Filled.Stop,
                        contentDescription = strings.stopAction,
                        tint = TerminalColors.Red,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            // Quick commands strip
            LazyRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(TerminalColors.HeaderBg.copy(alpha = 0.7f))
                    .padding(vertical = 6.dp),
                contentPadding = PaddingValues(horizontal = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                items(quickCommands) { quick ->
                    AssistChip(
                        onClick = { onExecuteCommand(currentDistro.id, quick) },
                        label = {
                            Text(
                                text = quick,
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 11.sp,
                                color = TerminalColors.DefaultText
                            )
                        },
                        colors = AssistChipDefaults.assistChipColors(
                            containerColor = TerminalColors.KeyCapBg
                        ),
                        border = BorderStroke(1.dp, TerminalColors.MutedText.copy(alpha = 0.25f)),
                        modifier = Modifier
                            .height(30.dp)
                            .testTag("quick_cmd_${quick.replace(" ", "_")}")
                    )
                }
            }

            // Terminal Output Viewport (Always LTR for authentic POSIX output)
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                SelectionContainer(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                ) {
                    LazyColumn(
                        state = listState,
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        items(currentSession.lines) { line ->
                            val lineColor = when (line.tone) {
                                OutputTone.NORMAL -> TerminalColors.DefaultText
                                OutputTone.INFO -> TerminalColors.Cyan
                                OutputTone.SUCCESS -> TerminalColors.Green
                                OutputTone.WARNING -> TerminalColors.Yellow
                                OutputTone.ERROR -> TerminalColors.Red
                                OutputTone.PROMPT -> Color(currentDistro.accentHex)
                            }
                            Text(
                                text = line.text,
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = fontSizeSp.sp,
                                lineHeight = (fontSizeSp + 5f).sp,
                                fontWeight = if (line.tone == OutputTone.PROMPT) FontWeight.SemiBold else FontWeight.Normal,
                                color = lineColor
                            )
                        }
                    }
                }

                // Extra Keys Row (Mobile Terminal Ergonomics)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(TerminalColors.ExtraKeysBg)
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    ExtraKeyCap("TAB") {
                        inputCommand = onAutocomplete(currentDistro.id, inputCommand)
                    }
                    ExtraKeyCap("↑") {
                        val hist = currentSession.commandHistory
                        if (hist.isNotEmpty()) {
                            val nextIdx = if (historyCursor == -1) hist.lastIndex else (historyCursor - 1).coerceAtLeast(0)
                            historyCursor = nextIdx
                            inputCommand = hist[nextIdx]
                        }
                    }
                    ExtraKeyCap("↓") {
                        val hist = currentSession.commandHistory
                        if (historyCursor in hist.indices) {
                            if (historyCursor == hist.lastIndex) {
                                historyCursor = -1
                                inputCommand = ""
                            } else {
                                historyCursor += 1
                                inputCommand = hist[historyCursor]
                            }
                        }
                    }
                    listOf("|", ">", "/", "~", "-", "\"", "\$").forEach { sym ->
                        ExtraKeyCap(sym) { inputCommand += sym }
                    }
                }

                // Prompt & Input Bar
                val promptSymbol = if (currentDistro.username == "root") "#" else "$"
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(TerminalColors.HeaderBg)
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "${currentDistro.username}@${currentDistro.hostname}:${currentSession.cwd}$promptSymbol",
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = TerminalColors.Green,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(end = 8.dp)
                    )

                    Box(modifier = Modifier.weight(1f)) {
                        if (inputCommand.isEmpty()) {
                            Text(
                                text = "cmd...",
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = fontSizeSp.sp,
                                color = TerminalColors.MutedText
                            )
                        }
                        BasicTextField(
                            value = inputCommand,
                            onValueChange = { inputCommand = it },
                            singleLine = true,
                            textStyle = TextStyle(
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = fontSizeSp.sp,
                                color = Color.White
                            ),
                            cursorBrush = SolidColor(TerminalColors.Green),
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                            keyboardActions = KeyboardActions(
                                onSend = {
                                    if (inputCommand.isNotBlank()) {
                                        onExecuteCommand(currentDistro.id, inputCommand)
                                        inputCommand = ""
                                        historyCursor = -1
                                    }
                                }
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("terminal_command_input")
                        )
                    }

                    IconButton(
                        onClick = {
                            if (inputCommand.isNotBlank()) {
                                onExecuteCommand(currentDistro.id, inputCommand)
                                inputCommand = ""
                                historyCursor = -1
                            }
                        },
                        modifier = Modifier.testTag("terminal_run_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.Send,
                            contentDescription = strings.runCommand,
                            tint = TerminalColors.Green
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ExtraKeyCap(label: String, onClick: () -> Unit) {
    Surface(
        color = TerminalColors.KeyCapBg,
        shape = RoundedCornerShape(8.dp),
        border = BorderStroke(1.dp, TerminalColors.MutedText.copy(alpha = 0.25f)),
        modifier = Modifier
            .clickable(onClick = onClick)
            .testTag("extra_key_$label")
    ) {
        Text(
            text = label,
            fontFamily = JetBrainsMonoFontFamily,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            color = TerminalColors.DefaultText,
            modifier = Modifier.padding(horizontal = 11.dp, vertical = 7.dp)
        )
    }
}
