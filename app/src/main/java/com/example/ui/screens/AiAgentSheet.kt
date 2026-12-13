package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.Error
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.model.AgentChangeType
import com.example.model.AgentFileChange
import com.example.model.AgentSessionState
import com.example.model.AgentStepLog
import com.example.model.AgentStepStatus
import com.example.model.AiOperator
import com.example.model.AppSettings
import com.example.ui.theme.GitModifiedAmber
import com.example.ui.theme.GitUntrackedSage
import com.example.ui.theme.JetBrainsMono
import com.example.ui.theme.LocalIsDarkTheme
import com.example.ui.theme.WarningBannerBgDark
import com.example.ui.theme.WarningBannerBgLight

private enum class AiRailSection { CHAT, SETTINGS }
private enum class AiChatTab { CHAT, HISTORY }

@Composable
fun AiAgentDrawerContent(
    settings: AppSettings,
    agentState: AgentSessionState,
    onCollapseDrawer: () -> Unit,
    onRunTask: (String) -> Unit,
    onStopTask: () -> Unit,
    onClearSession: () -> Unit,
    onRevertChanges: () -> Unit,
    onOpenChangedFile: (String) -> Unit,
    onOpenPreview: () -> Unit,
    onSaveOperatorConfig: (AiOperator, String, String, String) -> Unit,
    onAddCustomModel: (AiOperator, String) -> Unit = { _, _ -> },
    onRemoveCustomModel: (AiOperator, String) -> Unit = { _, _ -> },
    onUpdateAutoSwitch: (Boolean) -> Unit,
    onTestConnection: (AiOperator, String, String, String, (Result<String>) -> Unit) -> Unit
) {
    var activeSection by remember { mutableStateOf(AiRailSection.CHAT) }
    var activeChatTab by remember { mutableStateOf(AiChatTab.CHAT) }
    var railExpanded by remember { mutableStateOf(true) }
    var promptInput by remember { mutableStateOf("") }
    var chatModelMenuOpen by remember { mutableStateOf(false) }
    var showChatAddCustomModel by remember { mutableStateOf(false) }

    val operator = settings.selectedAiOperator
    val profile = settings.activeAiProfile
    val savedCustomModels = settings.aiProfiles[operator.name]?.customModels.orEmpty()
    val hasKey = profile.apiKey.isNotBlank()
    val listState = rememberLazyListState()

    LaunchedEffect(agentState.steps.size) {
        if (agentState.steps.isNotEmpty()) {
            listState.animateScrollToItem((agentState.steps.size - 1).coerceAtLeast(0))
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .testTag("antigravity_agent_sheet")
    ) {
        // Minimalist Header (Android Code Studio style)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = { railExpanded = !railExpanded },
                modifier = Modifier.testTag("agent_rail_toggle")
            ) {
                Icon(Icons.Default.Menu, contentDescription = "Toggle AI Navigation")
            }
            Text(
                text = "AI Agent",
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f)
            )
            IconButton(
                onClick = onCollapseDrawer,
                modifier = Modifier.testTag("agent_close_button")
            ) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Collapse to Editor")
            }
        }

        Row(modifier = Modifier.weight(1f).fillMaxWidth()) {
            // Collapsible Left Mini-Rail (Chat | Settings)
            AnimatedVisibility(visible = railExpanded) {
                Column(
                    modifier = Modifier
                        .width(74.dp)
                        .fillMaxHeight()
                        .padding(horizontal = 6.dp, vertical = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    RailNavItem(
                        icon = Icons.AutoMirrored.Filled.Chat,
                        label = "Chat",
                        selected = activeSection == AiRailSection.CHAT,
                        onClick = { activeSection = AiRailSection.CHAT },
                        tag = "agent_rail_chat"
                    )
                    RailNavItem(
                        icon = Icons.Default.Settings,
                        label = "Settings",
                        selected = activeSection == AiRailSection.SETTINGS,
                        onClick = { activeSection = AiRailSection.SETTINGS },
                        tag = "agent_rail_settings"
                    )
                }
            }

            // Right Main Panel
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .padding(end = 12.dp)
            ) {
                when (activeSection) {
                    AiRailSection.CHAT -> {
                        Column(modifier = Modifier.fillMaxSize()) {
                            // Chat | History Pill Segmented Row
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(bottom = 10.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Surface(
                                    onClick = { activeChatTab = AiChatTab.CHAT },
                                    shape = RoundedCornerShape(16.dp),
                                    color = if (activeChatTab == AiChatTab.CHAT) MaterialTheme.colorScheme.primaryContainer
                                    else Color.Transparent,
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Box(
                                        modifier = Modifier.padding(vertical = 10.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = "Chat",
                                            style = MaterialTheme.typography.labelLarge,
                                            color = if (activeChatTab == AiChatTab.CHAT) MaterialTheme.colorScheme.onPrimaryContainer
                                            else MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                                Surface(
                                    onClick = { activeChatTab = AiChatTab.HISTORY },
                                    shape = RoundedCornerShape(16.dp),
                                    color = if (activeChatTab == AiChatTab.HISTORY) MaterialTheme.colorScheme.primaryContainer
                                    else Color.Transparent,
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Box(
                                        modifier = Modifier.padding(vertical = 10.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = "History",
                                            style = MaterialTheme.typography.labelLarge,
                                            color = if (activeChatTab == AiChatTab.HISTORY) MaterialTheme.colorScheme.onPrimaryContainer
                                            else MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }

                            if (activeChatTab == AiChatTab.CHAT) {
                                // Outlined Prompt Box (matching Android Code Studio)
                                OutlinedTextField(
                                    value = promptInput,
                                    onValueChange = { promptInput = it },
                                    placeholder = { Text("What would you like me...") },
                                    minLines = 2,
                                    maxLines = 4,
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("agent_prompt_input")
                                )

                                Spacer(modifier = Modifier.height(10.dp))

                                // Clear & Send / Stop Pill Buttons
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    OutlinedButton(
                                        onClick = {
                                            promptInput = ""
                                            if (!agentState.isRunning) onClearSession()
                                        },
                                        shape = CircleShape,
                                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(44.dp)
                                            .testTag("agent_clear_button")
                                    ) {
                                        Icon(Icons.Default.Close, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("Clear")
                                    }

                                    if (agentState.isRunning) {
                                        Button(
                                            onClick = onStopTask,
                                            shape = CircleShape,
                                            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                                            modifier = Modifier
                                                .weight(1f)
                                                .height(44.dp)
                                                .testTag("agent_stop_button")
                                        ) {
                                            Icon(Icons.Default.Stop, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text("Stop")
                                        }
                                    } else {
                                        Button(
                                            onClick = {
                                                if (!hasKey) {
                                                    activeSection = AiRailSection.SETTINGS
                                                } else if (promptInput.isNotBlank()) {
                                                    val task = promptInput
                                                    promptInput = ""
                                                    onRunTask(task)
                                                }
                                            },
                                            shape = CircleShape,
                                            colors = ButtonDefaults.buttonColors(
                                                containerColor = MaterialTheme.colorScheme.primary,
                                                contentColor = MaterialTheme.colorScheme.onPrimary
                                            ),
                                            modifier = Modifier
                                                .weight(1f)
                                                .height(44.dp)
                                                .testTag("agent_send_button")
                                        ) {
                                            Icon(Icons.AutoMirrored.Filled.Send, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text("Send")
                                        }
                                    }
                                }

                                Spacer(modifier = Modifier.height(10.dp))

                                // Minimalist Quick Prompts
                                val quickPrompts = listOf(
                                    "Build UI" to "Inspect files and build a clean responsive web UI, host it, and run browser test.",
                                    "PHP + SQLite" to "Initialize SQLite, build a working PHP + SQLite app in index.php, host and test it.",
                                    "Fix & Test" to "Host the app, run browser test, and fix any HTML/CSS/JS/PHP errors found."
                                )
                                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    items(quickPrompts) { (label, full) ->
                                        FilterChip(
                                            selected = false,
                                            onClick = {
                                                if (!hasKey) activeSection = AiRailSection.SETTINGS
                                                else if (!agentState.isRunning) onRunTask(full)
                                            },
                                            label = { Text(label, style = MaterialTheme.typography.labelMedium) }
                                        )
                                    }
                                }

                                Spacer(modifier = Modifier.height(8.dp))
                                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f))
                                Spacer(modifier = Modifier.height(10.dp))

                                // Status Header + Quick Model Switcher Pill
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "Status",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Box {
                                        Surface(
                                            onClick = { chatModelMenuOpen = true },
                                            shape = CircleShape,
                                            color = MaterialTheme.colorScheme.surfaceVariant,
                                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)),
                                            modifier = Modifier.testTag("chat_model_switcher")
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Text(
                                                    text = profile.model,
                                                    fontFamily = JetBrainsMono,
                                                    fontSize = 11.sp,
                                                    color = MaterialTheme.colorScheme.primary,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                    modifier = Modifier.width(128.dp)
                                                )
                                                Spacer(modifier = Modifier.width(4.dp))
                                                Icon(
                                                    imageVector = Icons.Default.ExpandMore,
                                                    contentDescription = "Switch AI model",
                                                    tint = MaterialTheme.colorScheme.primary,
                                                    modifier = Modifier.size(14.dp)
                                                )
                                            }
                                        }
                                        DropdownMenu(
                                            expanded = chatModelMenuOpen,
                                            onDismissRequest = { chatModelMenuOpen = false }
                                        ) {
                                            if (savedCustomModels.isNotEmpty()) {
                                                DropdownMenuItem(
                                                    text = {
                                                        Text(
                                                            "Custom Models",
                                                            style = MaterialTheme.typography.labelSmall,
                                                            color = MaterialTheme.colorScheme.primary
                                                        )
                                                    },
                                                    enabled = false,
                                                    onClick = {}
                                                )
                                                savedCustomModels.forEach { custom ->
                                                    DropdownMenuItem(
                                                        text = { Text(custom, fontFamily = JetBrainsMono, fontSize = 12.sp) },
                                                        onClick = {
                                                            chatModelMenuOpen = false
                                                            onSaveOperatorConfig(
                                                                operator,
                                                                profile.apiKey,
                                                                custom,
                                                                profile.baseUrl
                                                            )
                                                        }
                                                    )
                                                }
                                                HorizontalDivider()
                                            }
                                            operator.suggestedModels.forEach { preset ->
                                                DropdownMenuItem(
                                                    text = { Text(preset, fontFamily = JetBrainsMono, fontSize = 12.sp) },
                                                    onClick = {
                                                        chatModelMenuOpen = false
                                                        onSaveOperatorConfig(
                                                            operator,
                                                            profile.apiKey,
                                                            preset,
                                                            profile.baseUrl
                                                        )
                                                    }
                                                )
                                            }
                                            if (operator.suggestedModels.isNotEmpty()) {
                                                HorizontalDivider()
                                            }
                                            DropdownMenuItem(
                                                text = {
                                                    Text(
                                                        "Add Custom Model...",
                                                        color = MaterialTheme.colorScheme.primary,
                                                        fontWeight = FontWeight.SemiBold
                                                    )
                                                },
                                                leadingIcon = {
                                                    Icon(
                                                        Icons.Default.Add,
                                                        contentDescription = null,
                                                        tint = MaterialTheme.colorScheme.primary
                                                    )
                                                },
                                                onClick = {
                                                    chatModelMenuOpen = false
                                                    showChatAddCustomModel = true
                                                }
                                            )
                                        }
                                    }
                                }
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = when {
                                        agentState.isRunning && agentState.liveWritingPath != null ->
                                            "Writing ${agentState.liveWritingPath} in real time..."
                                        agentState.isRunning ->
                                            agentState.activeStatusLabel.ifBlank { "Running..." }
                                        agentState.errorMessage != null -> "Error occurred"
                                        agentState.steps.isNotEmpty() -> "Task completed • ${operator.displayName}"
                                        else -> "Project loaded successfully • ${operator.displayName} (${profile.model})"
                                    },
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = if (agentState.isRunning) MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.onSurfaceVariant
                                )

                                Spacer(modifier = Modifier.height(8.dp))
                                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))

                                LazyColumn(
                                    state = listState,
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxWidth(),
                                    contentPadding = PaddingValues(vertical = 10.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    if (!hasKey && agentState.steps.isEmpty()) {
                                        item {
                                            StudioWarningBanner(
                                                text = "No valid API key for ${operator.displayName}. Tap to configure operator & key.",
                                                onClick = { activeSection = AiRailSection.SETTINGS }
                                            )
                                        }
                                    }

                                    items(agentState.steps, key = { it.id }) { step ->
                                        AgentStepRow(step)
                                    }

                                    // Real-Time Changed Files & Live Code Diff Cards
                                    if (agentState.changedFiles.isNotEmpty()) {
                                        item {
                                            Text(
                                                text = "Real-Time File Changes (${agentState.changedFiles.size})",
                                                style = MaterialTheme.typography.labelLarge,
                                                color = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.padding(top = 4.dp)
                                            )
                                        }
                                        items(agentState.changedFiles, key = { it.path }) { ch ->
                                            RealTimeDiffCard(
                                                change = ch,
                                                onOpenInEditor = {
                                                    if (ch.type != AgentChangeType.DELETED) {
                                                        onOpenChangedFile(ch.path)
                                                        onCollapseDrawer()
                                                    }
                                                }
                                            )
                                        }
                                    }

                                    agentState.lastTestReport?.let { report ->
                                        item {
                                            Card(
                                                shape = RoundedCornerShape(16.dp),
                                                colors = CardDefaults.cardColors(
                                                    containerColor = MaterialTheme.colorScheme.surfaceVariant
                                                ),
                                                border = BorderStroke(
                                                    1.dp,
                                                    if (report.passed) GitUntrackedSage.copy(alpha = 0.6f)
                                                    else MaterialTheme.colorScheme.error.copy(alpha = 0.6f)
                                                )
                                            ) {
                                                Column(modifier = Modifier.padding(12.dp)) {
                                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                                        Icon(
                                                            imageVector = Icons.Default.Public,
                                                            contentDescription = null,
                                                            tint = if (report.passed) GitUntrackedSage else MaterialTheme.colorScheme.error,
                                                            modifier = Modifier.size(18.dp)
                                                        )
                                                        Spacer(modifier = Modifier.width(8.dp))
                                                        Text(
                                                            text = if (report.passed) "Browser Test Passed" else "Browser Test Failed",
                                                            style = MaterialTheme.typography.titleSmall,
                                                            fontWeight = FontWeight.SemiBold,
                                                            modifier = Modifier.weight(1f)
                                                        )
                                                        Text(
                                                            text = "HTTP ${report.httpStatus}",
                                                            fontFamily = JetBrainsMono,
                                                            fontSize = 11.sp,
                                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                                        )
                                                    }
                                                    Spacer(modifier = Modifier.height(4.dp))
                                                    Text(
                                                        text = "Errors: ${report.consoleErrors.size} • ${agentState.hostedUrl ?: report.url}",
                                                        style = MaterialTheme.typography.bodySmall,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                                    )
                                                    if (report.consoleErrors.isNotEmpty()) {
                                                        Spacer(modifier = Modifier.height(4.dp))
                                                        Text(
                                                            text = report.consoleErrors.take(2).joinToString("\n"),
                                                            fontFamily = JetBrainsMono,
                                                            fontSize = 11.sp,
                                                            color = MaterialTheme.colorScheme.error
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }

                                    agentState.errorMessage?.let { err ->
                                        item {
                                            Card(
                                                shape = RoundedCornerShape(14.dp),
                                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer)
                                            ) {
                                                Text(
                                                    text = err,
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onErrorContainer,
                                                    modifier = Modifier.padding(12.dp)
                                                )
                                            }
                                        }
                                    }

                                    agentState.finalSummary?.let { summary ->
                                        item {
                                            Card(
                                                shape = RoundedCornerShape(16.dp),
                                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                                            ) {
                                                Column(modifier = Modifier.padding(14.dp)) {
                                                    Text(
                                                        text = "Summary of Changes",
                                                        style = MaterialTheme.typography.titleSmall,
                                                        fontWeight = FontWeight.Bold,
                                                        color = MaterialTheme.colorScheme.primary
                                                    )
                                                    Spacer(modifier = Modifier.height(6.dp))
                                                    Text(
                                                        text = summary,
                                                        style = MaterialTheme.typography.bodySmall,
                                                        color = MaterialTheme.colorScheme.onSurface
                                                    )
                                                    Spacer(modifier = Modifier.height(10.dp))
                                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                                        if (agentState.canRevert && !agentState.isRunning) {
                                                            OutlinedButton(
                                                                onClick = onRevertChanges,
                                                                shape = CircleShape,
                                                                modifier = Modifier.testTag("agent_revert_button")
                                                            ) {
                                                                Icon(Icons.AutoMirrored.Filled.Undo, contentDescription = null, modifier = Modifier.size(15.dp))
                                                                Spacer(modifier = Modifier.width(4.dp))
                                                                Text("Revert")
                                                            }
                                                        }
                                                        if (!agentState.isRunning) {
                                                            Button(
                                                                onClick = {
                                                                    onCollapseDrawer()
                                                                    onOpenPreview()
                                                                },
                                                                shape = CircleShape,
                                                                modifier = Modifier.testTag("agent_open_preview_button")
                                                            ) {
                                                                Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(15.dp))
                                                                Spacer(modifier = Modifier.width(4.dp))
                                                                Text("Preview")
                                                            }
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            } else {
                                // History Sub-Tab
                                if (agentState.history.isEmpty()) {
                                    Box(
                                        modifier = Modifier.fillMaxSize(),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                            Icon(
                                                imageVector = Icons.Default.History,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.size(36.dp)
                                            )
                                            Spacer(modifier = Modifier.height(8.dp))
                                            Text(
                                                text = "No agent history yet",
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                } else {
                                    LazyColumn(
                                        modifier = Modifier.fillMaxSize(),
                                        verticalArrangement = Arrangement.spacedBy(10.dp),
                                        contentPadding = PaddingValues(vertical = 8.dp)
                                    ) {
                                        items(agentState.history, key = { it.id }) { entry ->
                                            Card(
                                                shape = RoundedCornerShape(16.dp),
                                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f))
                                            ) {
                                                Column(modifier = Modifier.padding(14.dp)) {
                                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                                        Text(
                                                            text = "${entry.operatorName} • ${entry.modelName}",
                                                            style = MaterialTheme.typography.labelMedium,
                                                            color = MaterialTheme.colorScheme.primary,
                                                            modifier = Modifier.weight(1f)
                                                        )
                                                        Text(
                                                            text = entry.timestamp,
                                                            style = MaterialTheme.typography.labelSmall,
                                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                                        )
                                                    }
                                                    Spacer(modifier = Modifier.height(4.dp))
                                                    Text(
                                                        text = entry.prompt,
                                                        style = MaterialTheme.typography.titleSmall,
                                                        maxLines = 2,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                    Spacer(modifier = Modifier.height(4.dp))
                                                    Text(
                                                        text = entry.summary,
                                                        style = MaterialTheme.typography.bodySmall,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                        maxLines = 3,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    AiRailSection.SETTINGS -> {
                        AiOperatorSettingsPanel(
                            settings = settings,
                            onSave = onSaveOperatorConfig,
                            onAddCustomModel = onAddCustomModel,
                            onRemoveCustomModel = onRemoveCustomModel,
                            onUpdateAutoSwitch = onUpdateAutoSwitch,
                            onTestConnection = onTestConnection
                        )
                    }
                }
            }
        }
    }

    if (showChatAddCustomModel) {
        AddCustomModelDialog(
            operator = operator,
            onDismiss = { showChatAddCustomModel = false },
            onConfirm = { newModel ->
                showChatAddCustomModel = false
                onAddCustomModel(operator, newModel)
            }
        )
    }
}

@Composable
private fun AiOperatorSettingsPanel(
    settings: AppSettings,
    onSave: (AiOperator, String, String, String) -> Unit,
    onAddCustomModel: (AiOperator, String) -> Unit,
    onRemoveCustomModel: (AiOperator, String) -> Unit,
    onUpdateAutoSwitch: (Boolean) -> Unit,
    onTestConnection: (AiOperator, String, String, String, (Result<String>) -> Unit) -> Unit
) {
    var selectedOp by remember(settings.selectedAiOperator) { mutableStateOf(settings.selectedAiOperator) }
    val initialProfile = settings.aiProfiles[selectedOp.name]
    var apiKey by remember(selectedOp) { mutableStateOf(initialProfile?.apiKey.orEmpty()) }
    var modelName by remember(selectedOp) {
        mutableStateOf(initialProfile?.model?.takeIf { it.isNotBlank() } ?: selectedOp.defaultModel)
    }
    var baseUrl by remember(selectedOp) {
        mutableStateOf(initialProfile?.baseUrl?.takeIf { it.isNotBlank() } ?: selectedOp.defaultBaseUrl)
    }
    var showKey by remember { mutableStateOf(false) }
    var opMenuOpen by remember { mutableStateOf(false) }
    var modelMenuOpen by remember { mutableStateOf(false) }
    var showAddCustomDialog by remember { mutableStateOf(false) }
    var isTesting by remember { mutableStateOf(false) }
    var testMessage by remember { mutableStateOf<Pair<Boolean, String>?>(null) }

    val savedCustomModels = settings.aiProfiles[selectedOp.name]?.customModels.orEmpty()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Main Card (matching Android Code Studio Settings Frame 00:18)
        Card(
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f))
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // AI Provider Dropdown
                Box {
                    OutlinedTextField(
                        value = selectedOp.displayName,
                        onValueChange = {},
                        readOnly = true,
                        label = { Text("AI Provider") },
                        trailingIcon = { Icon(Icons.Default.ExpandMore, contentDescription = null) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { opMenuOpen = true }
                            .testTag("ai_provider_dropdown")
                    )
                    Box(
                        modifier = Modifier
                            .matchParentSize()
                            .clickable { opMenuOpen = true }
                    )
                    DropdownMenu(
                        expanded = opMenuOpen,
                        onDismissRequest = { opMenuOpen = false }
                    ) {
                        AiOperator.entries.forEach { op ->
                            DropdownMenuItem(
                                text = { Text(op.displayName) },
                                onClick = {
                                    opMenuOpen = false
                                    selectedOp = op
                                    val saved = settings.aiProfiles[op.name]
                                    apiKey = saved?.apiKey.orEmpty()
                                    modelName = saved?.model?.takeIf { it.isNotBlank() } ?: op.defaultModel
                                    baseUrl = saved?.baseUrl?.takeIf { it.isNotBlank() } ?: op.defaultBaseUrl
                                    testMessage = null
                                }
                            )
                        }
                    }
                }

                // Model / Agent Field + Built-in & Custom Model Dropdown
                Box {
                    OutlinedTextField(
                        value = modelName,
                        onValueChange = { modelName = it },
                        label = { Text("Model / Agent") },
                        leadingIcon = { Icon(Icons.Default.Code, contentDescription = null, modifier = Modifier.size(18.dp)) },
                        trailingIcon = {
                            IconButton(
                                onClick = { modelMenuOpen = true },
                                modifier = Modifier.testTag("ai_model_dropdown_button")
                            ) {
                                Icon(Icons.Default.ExpandMore, contentDescription = "Pick or add model")
                            }
                        },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("ai_model_name_input")
                    )
                    DropdownMenu(
                        expanded = modelMenuOpen,
                        onDismissRequest = { modelMenuOpen = false }
                    ) {
                        if (savedCustomModels.isNotEmpty()) {
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        "Custom Models",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                },
                                enabled = false,
                                onClick = {}
                            )
                            savedCustomModels.forEach { custom ->
                                DropdownMenuItem(
                                    text = { Text(custom, fontFamily = JetBrainsMono, fontSize = 12.sp) },
                                    trailingIcon = {
                                        IconButton(
                                            onClick = {
                                                onRemoveCustomModel(selectedOp, custom)
                                                if (modelName == custom) {
                                                    modelName = selectedOp.defaultModel
                                                }
                                            },
                                            modifier = Modifier.size(24.dp)
                                        ) {
                                            Icon(
                                                Icons.Default.Close,
                                                contentDescription = "Remove custom model",
                                                modifier = Modifier.size(14.dp)
                                            )
                                        }
                                    },
                                    onClick = {
                                        modelName = custom
                                        modelMenuOpen = false
                                    }
                                )
                            }
                            HorizontalDivider()
                        }
                        if (selectedOp.suggestedModels.isNotEmpty()) {
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        "Suggested Models",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                },
                                enabled = false,
                                onClick = {}
                            )
                            selectedOp.suggestedModels.forEach { preset ->
                                DropdownMenuItem(
                                    text = { Text(preset, fontFamily = JetBrainsMono, fontSize = 12.sp) },
                                    onClick = {
                                        modelName = preset
                                        modelMenuOpen = false
                                    }
                                )
                            }
                            HorizontalDivider()
                        }
                        DropdownMenuItem(
                            text = {
                                Text(
                                    "Add Custom Model...",
                                    color = MaterialTheme.colorScheme.primary,
                                    fontWeight = FontWeight.SemiBold
                                )
                            },
                            leadingIcon = {
                                Icon(
                                    Icons.Default.Add,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            },
                            onClick = {
                                modelMenuOpen = false
                                showAddCustomDialog = true
                            }
                        )
                    }
                }

                // Quick Custom Model Action + Saved Custom Models Chips
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    item {
                        FilterChip(
                            selected = modelName !in selectedOp.suggestedModels && modelName.isNotBlank(),
                            onClick = { showAddCustomDialog = true },
                            leadingIcon = {
                                Icon(
                                    Icons.Default.Add,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                            },
                            label = {
                                Text(
                                    "Custom Model",
                                    style = MaterialTheme.typography.labelMedium
                                )
                            },
                            modifier = Modifier.testTag("add_custom_model_button")
                        )
                    }
                    items(savedCustomModels) { customId ->
                        FilterChip(
                            selected = modelName == customId,
                            onClick = { modelName = customId },
                            label = {
                                Text(
                                    customId,
                                    fontFamily = JetBrainsMono,
                                    fontSize = 11.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            },
                            trailingIcon = {
                                Icon(
                                    Icons.Default.Close,
                                    contentDescription = "Remove $customId",
                                    modifier = Modifier
                                        .size(14.dp)
                                        .clickable {
                                            onRemoveCustomModel(selectedOp, customId)
                                            if (modelName == customId) {
                                                modelName = selectedOp.defaultModel
                                            }
                                        }
                                )
                            }
                        )
                    }
                }

                // API Key Input
                OutlinedTextField(
                    value = apiKey,
                    onValueChange = { apiKey = it; testMessage = null },
                    label = { Text("API Key") },
                    placeholder = { Text(selectedOp.keyHint) },
                    singleLine = true,
                    visualTransformation = if (showKey) VisualTransformation.None else PasswordVisualTransformation(),
                    trailingIcon = {
                        IconButton(onClick = { showKey = !showKey }) {
                            Icon(
                                imageVector = if (showKey) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                contentDescription = if (showKey) "Hide key" else "Show key"
                            )
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("ai_api_key_input")
                )

                // API Base URL
                OutlinedTextField(
                    value = baseUrl,
                    onValueChange = { baseUrl = it },
                    label = { Text("Base URL") },
                    singleLine = true,
                    trailingIcon = {
                        IconButton(onClick = { baseUrl = selectedOp.defaultBaseUrl }) {
                            Icon(Icons.Default.Refresh, contentDescription = "Reset URL")
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("ai_base_url_input")
                )

                // Auto-Switch Provider Switch (matching Frame 00:18)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Auto-Switch Provider",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "Automatically switch provider on errors",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = settings.autoSwitchAiProvider,
                        onCheckedChange = onUpdateAutoSwitch,
                        modifier = Modifier.testTag("ai_autoswitch_toggle")
                    )
                }

                // Test & Save Buttons
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        enabled = !isTesting && apiKey.isNotBlank(),
                        onClick = {
                            isTesting = true
                            testMessage = null
                            onTestConnection(selectedOp, apiKey, modelName, baseUrl) { res ->
                                isTesting = false
                                testMessage = res.fold(
                                    onSuccess = { true to "Connected ($modelName)" },
                                    onFailure = { false to (it.message ?: "Connection failed") }
                                )
                            }
                        },
                        shape = CircleShape,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("test_ai_connection_button")
                    ) {
                        if (isTesting) {
                            CircularProgressIndicator(strokeWidth = 2.dp, modifier = Modifier.size(14.dp))
                        } else {
                            Text("Test Key")
                        }
                    }

                    Button(
                        onClick = {
                            onSave(
                                selectedOp,
                                apiKey.trim(),
                                modelName.trim().ifBlank { selectedOp.defaultModel },
                                baseUrl.trim().ifBlank { selectedOp.defaultBaseUrl }
                            )
                        },
                        shape = CircleShape,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("save_ai_operator_button")
                    ) {
                        Text("Save")
                    }
                }

                testMessage?.let { (ok, msg) ->
                    Text(
                        text = msg,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (ok) GitUntrackedSage else MaterialTheme.colorScheme.error
                    )
                }
            }
        }

        // Bottom Live Info Card (matching Frame 00:20)
        Card(
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f))
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Provider:", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(selectedOp.displayName, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Medium)
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Model:", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(modelName, fontFamily = JetBrainsMono, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                if (apiKey.isBlank()) {
                    StudioWarningBanner(
                        text = "No valid API key for ${selectedOp.displayName}",
                        onClick = {}
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(16.dp))
    }

    if (showAddCustomDialog) {
        AddCustomModelDialog(
            operator = selectedOp,
            onDismiss = { showAddCustomDialog = false },
            onConfirm = { newModel ->
                showAddCustomDialog = false
                modelName = newModel
                onAddCustomModel(selectedOp, newModel)
            }
        )
    }
}

@Composable
private fun AddCustomModelDialog(
    operator: AiOperator,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit
) {
    var customId by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add Custom AI Model") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Provider: ${operator.displayName}",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary
                )
                OutlinedTextField(
                    value = customId,
                    onValueChange = { customId = it },
                    label = { Text("Model ID") },
                    placeholder = { Text(operator.defaultModel) },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("custom_model_id_input")
                )
                Text(
                    text = "Enter any exact model ID supported by ${operator.displayName}. It will be saved to your model picker.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        confirmButton = {
            Button(
                enabled = customId.isNotBlank(),
                onClick = { onConfirm(customId.trim()) },
                shape = CircleShape,
                modifier = Modifier.testTag("confirm_add_custom_model_button")
            ) {
                Text("Add & Use")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}

@Composable
private fun StudioWarningBanner(text: String, onClick: () -> Unit) {
    val isDark = LocalIsDarkTheme.current
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(12.dp),
        color = if (isDark) WarningBannerBgDark else WarningBannerBgLight,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Default.Warning,
                contentDescription = null,
                tint = GitModifiedAmber,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = text,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

@Composable
private fun RealTimeDiffCard(
    change: AgentFileChange,
    onOpenInEditor: () -> Unit
) {
    Card(
        onClick = onOpenInEditor,
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f))
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                val badgeLetter = when (change.type) {
                    AgentChangeType.CREATED -> "A"
                    AgentChangeType.EDITED -> "M"
                    AgentChangeType.DELETED -> "D"
                }
                val badgeColor = when (change.type) {
                    AgentChangeType.CREATED -> GitUntrackedSage
                    AgentChangeType.EDITED -> GitModifiedAmber
                    AgentChangeType.DELETED -> MaterialTheme.colorScheme.error
                }
                Box(
                    modifier = Modifier
                        .size(20.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(badgeColor),
                    contentAlignment = Alignment.Center
                ) {
                    Text(badgeLetter, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color.Black)
                }
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = change.path,
                    fontFamily = JetBrainsMono,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = change.summary,
                    fontFamily = JetBrainsMono,
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.primary
                )
            }
            if (change.liveSnippet.isNotBlank()) {
                Spacer(modifier = Modifier.height(6.dp))
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.background
                ) {
                    Text(
                        text = change.liveSnippet,
                        fontFamily = JetBrainsMono,
                        fontSize = 10.sp,
                        lineHeight = 14.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 5,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(8.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun AgentStepRow(step: AgentStepLog) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f))
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        when (step.status) {
            AgentStepStatus.RUNNING -> CircularProgressIndicator(
                strokeWidth = 2.dp,
                modifier = Modifier.size(16.dp),
                color = MaterialTheme.colorScheme.primary
            )
            AgentStepStatus.DONE -> Icon(
                imageVector = Icons.Default.CheckCircle,
                contentDescription = "Done",
                tint = GitUntrackedSage,
                modifier = Modifier.size(16.dp)
            )
            AgentStepStatus.FIXED -> Icon(
                imageVector = Icons.Default.Build,
                contentDescription = "Fixed",
                tint = GitModifiedAmber,
                modifier = Modifier.size(16.dp)
            )
            AgentStepStatus.ERROR -> Icon(
                imageVector = Icons.Default.Error,
                contentDescription = "Error",
                tint = MaterialTheme.colorScheme.error,
                modifier = Modifier.size(16.dp)
            )
        }
        Spacer(modifier = Modifier.width(8.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = step.title,
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurface
            )
            if (step.detail.isNotBlank()) {
                Text(
                    text = step.detail,
                    fontFamily = JetBrainsMono,
                    fontSize = 10.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
fun RailNavItem(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    tag: String
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 4.dp)
            .testTag(tag)
    ) {
        Surface(
            shape = CircleShape,
            color = if (selected) MaterialTheme.colorScheme.primaryContainer else Color.Transparent,
            modifier = Modifier.size(width = 52.dp, height = 32.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = icon,
                    contentDescription = label,
                    tint = if (selected) MaterialTheme.colorScheme.onPrimaryContainer
                    else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
        Spacer(modifier = Modifier.height(3.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = if (selected) MaterialTheme.colorScheme.onSurface
            else MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1
        )
    }
}

@Composable
fun AiOperatorConfigDialog(
    settings: AppSettings,
    onDismiss: () -> Unit,
    onSave: (operator: AiOperator, apiKey: String, model: String, baseUrl: String) -> Unit,
    onAddCustomModel: (AiOperator, String) -> Unit = { _, _ -> },
    onRemoveCustomModel: (AiOperator, String) -> Unit = { _, _ -> },
    onUpdateAutoSwitch: (Boolean) -> Unit = {},
    onTestConnection: ((AiOperator, String, String, String, (Result<String>) -> Unit) -> Unit)? = null
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 6.dp,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp)
                .testTag("ai_operator_config_dialog")
        ) {
            Column(
                modifier = Modifier
                    .padding(18.dp)
                    .height(560.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "AI Provider & Model",
                        style = MaterialTheme.typography.titleLarge,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Default.Close, contentDescription = "Close")
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
                Box(modifier = Modifier.weight(1f)) {
                    AiOperatorSettingsPanel(
                        settings = settings,
                        onSave = { op, key, model, url ->
                            onSave(op, key, model, url)
                        },
                        onAddCustomModel = onAddCustomModel,
                        onRemoveCustomModel = onRemoveCustomModel,
                        onUpdateAutoSwitch = onUpdateAutoSwitch,
                        onTestConnection = onTestConnection ?: { _, _, _, _, cb ->
                            cb(Result.failure(IllegalStateException("Test from AI Agent settings")))
                        }
                    )
                }
            }
        }
    }
}
