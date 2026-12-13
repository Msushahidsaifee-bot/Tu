package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardTab
import androidx.compose.material.icons.automirrored.filled.Redo
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.example.editor.SyntaxHighlighter
import com.example.model.AgentSessionState
import com.example.model.AiOperator
import com.example.model.AppSettings
import com.example.model.GitStatusInfo
import com.example.model.OpenFileTab
import com.example.model.ProjectFileItem
import com.example.model.WebProject
import com.example.server.ServerState
import com.example.ui.theme.EditorSyntaxColors
import com.example.ui.theme.GitUntrackedSage
import com.example.ui.theme.JetBrainsMono
import com.example.ui.theme.LocalIsDarkTheme

@Composable
fun WorkspaceScreen(
    project: WebProject,
    settings: AppSettings,
    serverState: ServerState,
    currentSubPath: String,
    projectFiles: List<ProjectFileItem>,
    openTabs: List<OpenFileTab>,
    activeTabPath: String?,
    gitStatus: GitStatusInfo,
    agentState: AgentSessionState,
    openAgentSheetSignal: Boolean,
    initialShowManager: Boolean,
    onConsumeOpenAgentSheetSignal: () -> Unit,
    onRunAgentTask: (String) -> Unit,
    onStopAgentTask: () -> Unit,
    onClearAgentSession: () -> Unit,
    onRevertAgentChanges: () -> Unit,
    onOpenFileByPath: (String) -> Unit,
    onSaveAiOperatorConfig: (AiOperator, String, String, String) -> Unit,
    onAddCustomAiModel: (AiOperator, String) -> Unit = { _, _ -> },
    onRemoveCustomAiModel: (AiOperator, String) -> Unit = { _, _ -> },
    onUpdateAutoSwitchAi: (Boolean) -> Unit,
    onTestAiConnection: (AiOperator, String, String, String, (Result<String>) -> Unit) -> Unit,
    onExitProject: () -> Unit,
    onRunPreview: () -> Unit,
    onStartServer: () -> Unit,
    onInitializeDatabase: () -> Unit,
    onSelectTab: (String) -> Unit,
    onCloseTab: (String) -> Unit,
    onCloseOtherTabs: (String) -> Unit,
    onCloseAllTabs: () -> Unit,
    onTextChange: (String, Int) -> Unit,
    onCursorChange: (Int) -> Unit,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    onSave: () -> Unit,
    onFormat: () -> Unit,
    onJumpToLine: (Int) -> Unit,
    onReplaceAll: (String, String) -> Unit,
    onInsertSnippet: (String) -> Unit,
    onOpenDocs: () -> Unit,
    onNavigateSubPath: (String) -> Unit,
    onNavigateUpDir: () -> Unit,
    onSearchFiles: suspend (String) -> List<ProjectFileItem>,
    onCreateFileOrFolder: (String, Boolean) -> Unit,
    onImportFile: (android.net.Uri) -> Unit,
    onRenameFile: (String, String) -> Unit,
    onDeleteFile: (String) -> Unit,
    onOpenFile: (ProjectFileItem) -> Unit,
    onShareZip: () -> Unit,
    onSaveZipToUri: (android.net.Uri) -> Unit,
    onInitGit: () -> Unit,
    onCommitGit: (String) -> Unit,
    onCreateGitBranch: (String) -> Unit,
    onPullGit: () -> Unit,
    onPushGit: () -> Unit,
    onRefreshGit: () -> Unit,
    onDiscardGitFile: (String) -> Unit,
    onSaveGitHubCredentials: (String, String) -> Unit,
    onShowMessage: (String) -> Unit
) {
    var showDrawer by remember { mutableStateOf(initialShowManager) }
    var activeDrawerTab by remember { mutableStateOf(WorkspaceDrawerTab.FILES) }
    var showOverflowMenu by remember { mutableStateOf(false) }
    var showJumpDialog by remember { mutableStateOf(false) }
    var showFindReplace by remember { mutableStateOf(false) }
    var showFuncSnippets by remember { mutableStateOf(false) }
    var findQuery by remember { mutableStateOf("") }
    var replaceQuery by remember { mutableStateOf("") }

    LaunchedEffect(openAgentSheetSignal) {
        if (openAgentSheetSignal) {
            activeDrawerTab = WorkspaceDrawerTab.AI
            showDrawer = true
            onConsumeOpenAgentSheetSignal()
        }
    }

    val activeTab = openTabs.firstOrNull { it.relativePath == activeTabPath }
    val isDark = LocalIsDarkTheme.current

    BackHandler {
        if (showDrawer) {
            showDrawer = false
        } else {
            onExitProject()
        }
    }

    Scaffold(
        contentWindowInsets = WindowInsets.safeDrawing,
        containerColor = if (isDark) EditorSyntaxColors.DarkBackground else EditorSyntaxColors.LightBackground
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .imePadding()
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                // Minimalist Top App Bar (Android Code Studio Frame 00:00)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.background)
                        .padding(horizontal = 6.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = { showDrawer = true },
                        modifier = Modifier.testTag("open_project_drawer_handle")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Menu,
                            contentDescription = "Open Studio Drawer",
                            tint = MaterialTheme.colorScheme.onBackground
                        )
                    }

                    Spacer(modifier = Modifier.weight(1f))

                    IconButton(
                        onClick = onRunPreview,
                        modifier = Modifier.testTag("run_preview_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.PlayArrow,
                            contentDescription = "Run Website",
                            tint = GitUntrackedSage
                        )
                    }

                    IconButton(
                        onClick = {
                            activeDrawerTab = WorkspaceDrawerTab.AI
                            showDrawer = true
                        },
                        modifier = Modifier.testTag("editor_ai_agent_button")
                    ) {
                        if (agentState.isRunning) {
                            CircularProgressIndicator(
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(19.dp),
                                color = MaterialTheme.colorScheme.primary
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Default.AutoAwesome,
                                contentDescription = "AI Agent",
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                    }

                    IconButton(
                        onClick = { showFindReplace = !showFindReplace },
                        modifier = Modifier.testTag("editor_search_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Search,
                            contentDescription = "Search",
                            tint = MaterialTheme.colorScheme.onBackground
                        )
                    }

                    IconButton(
                        onClick = onSave,
                        enabled = activeTab != null,
                        modifier = Modifier.testTag("editor_save_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Save,
                            contentDescription = "Save",
                            tint = if (activeTab?.isDirty == true) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    Box {
                        IconButton(
                            onClick = { showOverflowMenu = true },
                            modifier = Modifier.testTag("editor_more_button")
                        ) {
                            Icon(
                                Icons.Default.MoreVert,
                                contentDescription = "Editor Options",
                                tint = MaterialTheme.colorScheme.onBackground
                            )
                        }
                        DropdownMenu(
                            expanded = showOverflowMenu,
                            onDismissRequest = { showOverflowMenu = false }
                        ) {
                            DropdownMenuItem(
                                text = { Text("Undo") },
                                leadingIcon = { Icon(Icons.AutoMirrored.Filled.Undo, contentDescription = null) },
                                enabled = activeTab?.undoStack?.isNotEmpty() == true,
                                onClick = { showOverflowMenu = false; onUndo() }
                            )
                            DropdownMenuItem(
                                text = { Text("Redo") },
                                leadingIcon = { Icon(Icons.AutoMirrored.Filled.Redo, contentDescription = null) },
                                enabled = activeTab?.redoStack?.isNotEmpty() == true,
                                onClick = { showOverflowMenu = false; onRedo() }
                            )
                            DropdownMenuItem(
                                text = { Text("Format Code") },
                                onClick = { showOverflowMenu = false; onFormat() }
                            )
                            DropdownMenuItem(
                                text = { Text("Jump To Line") },
                                onClick = { showOverflowMenu = false; showJumpDialog = true }
                            )
                            DropdownMenuItem(
                                text = { Text("Documentation") },
                                onClick = { showOverflowMenu = false; onOpenDocs() }
                            )
                            DropdownMenuItem(
                                text = { Text("Close Tab") },
                                onClick = {
                                    showOverflowMenu = false
                                    activeTab?.let { onCloseTab(it.relativePath) }
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("Close Others") },
                                onClick = {
                                    showOverflowMenu = false
                                    activeTab?.let { onCloseOtherTabs(it.relativePath) }
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("Close All") },
                                onClick = { showOverflowMenu = false; onCloseAllTabs() }
                            )
                            DropdownMenuItem(
                                text = { Text("Exit Project") },
                                onClick = { showOverflowMenu = false; onExitProject() }
                            )
                        }
                    }
                }

                // Open File Tabs Row
                if (openTabs.isNotEmpty()) {
                    LazyRow(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(MaterialTheme.colorScheme.background)
                            .padding(horizontal = 10.dp, vertical = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(openTabs, key = { it.relativePath }) { tab ->
                            val selected = tab.relativePath == activeTabPath
                            Surface(
                                shape = CircleShape,
                                color = if (selected) MaterialTheme.colorScheme.primaryContainer
                                else MaterialTheme.colorScheme.surfaceVariant,
                                border = BorderStroke(
                                    1.dp,
                                    if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.7f)
                                    else MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)
                                ),
                                modifier = Modifier
                                    .clickable { onSelectTab(tab.relativePath) }
                                    .testTag("file_tab_${tab.name}")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Description,
                                        contentDescription = null,
                                        modifier = Modifier.size(14.dp),
                                        tint = if (selected) MaterialTheme.colorScheme.primary
                                        else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = if (tab.isDirty) "${tab.name} *" else tab.name,
                                        style = MaterialTheme.typography.bodySmall,
                                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Icon(
                                        imageVector = Icons.Default.Close,
                                        contentDescription = "Close ${tab.name}",
                                        modifier = Modifier
                                            .size(14.dp)
                                            .clickable { onCloseTab(tab.relativePath) },
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }

                // Main Minimalist Editor Surface
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                ) {
                    if (activeTab == null) {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = 24.dp),
                            verticalArrangement = Arrangement.Center,
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = project.name,
                                style = MaterialTheme.typography.headlineSmall,
                                fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.onBackground
                            )
                            Spacer(modifier = Modifier.height(10.dp))
                            Text(
                                text = buildAnnotatedString {
                                    append("Open the left drawer for ")
                                    withStyle(SpanStyle(textDecoration = TextDecoration.Underline, color = MaterialTheme.colorScheme.primary)) {
                                        append("files")
                                    }
                                    append(".")
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.clickable {
                                    activeDrawerTab = WorkspaceDrawerTab.FILES
                                    showDrawer = true
                                }
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = buildAnnotatedString {
                                    append("Open ")
                                    withStyle(SpanStyle(textDecoration = TextDecoration.Underline, color = MaterialTheme.colorScheme.primary)) {
                                        append("AI Agent")
                                    }
                                    append(" or tap Play for live output.")
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.clickable {
                                    activeDrawerTab = WorkspaceDrawerTab.AI
                                    showDrawer = true
                                }
                            )
                        }
                    } else {
                        CodeEditorArea(
                            tab = activeTab,
                            isDark = isDark,
                            findQuery = if (showFindReplace) findQuery else "",
                            onTextChange = onTextChange,
                            onCursorChange = onCursorChange
                        )
                    }

                    // Bottom Status Pill (Android Code Studio "BUILD SUCCESSFUL" pill style)
                    val statusBannerText = when {
                        agentState.isRunning -> "AI: ${agentState.activeStatusLabel.ifBlank { "Working..." }}"
                        agentState.changedFiles.isNotEmpty() -> "AI SYNCED ${agentState.changedFiles.size} FILE(S) • TAP TO VIEW"
                        serverState.isRunning -> "SERVER READY at ${serverState.localUrl}"
                        else -> "OPEN DRAWER FOR FILES, GIT & AI"
                    }
                    Surface(
                        onClick = {
                            activeDrawerTab = if (agentState.isRunning || agentState.changedFiles.isNotEmpty()) {
                                WorkspaceDrawerTab.AI
                            } else {
                                WorkspaceDrawerTab.SERVER
                            }
                            showDrawer = true
                        },
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.92f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)),
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(horizontal = 16.dp, vertical = 12.dp)
                            .testTag("studio_status_pill")
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = statusBannerText,
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = activeTab?.let { "${it.relativePath} (${it.cursorLine}:${it.cursorColumn})" }
                                    ?: "Tap to open AI Agent, Server & Git tools.",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                // Symbols Bar (only when an open editor tab is active)
                if (activeTab != null) {
                    Surface(
                        color = MaterialTheme.colorScheme.surface,
                        tonalElevation = 2.dp
                    ) {
                        Column {
                            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(46.dp)
                                    .horizontalScroll(rememberScrollState())
                                    .padding(horizontal = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                TextButton(
                                    onClick = { showFuncSnippets = true },
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                    modifier = Modifier.testTag("func_snippets_button")
                                ) {
                                    Text(
                                        text = "Func",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }

                                IconButton(
                                    onClick = { onInsertSnippet("    ") },
                                    modifier = Modifier.size(38.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.KeyboardTab,
                                        contentDescription = "Tab",
                                        modifier = Modifier.size(18.dp),
                                        tint = MaterialTheme.colorScheme.onSurface
                                    )
                                }

                                settings.symbolTokens.forEach { symbol ->
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(8.dp))
                                            .clickable { onInsertSnippet(symbol) }
                                            .padding(horizontal = 11.dp, vertical = 8.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = symbol,
                                            fontFamily = JetBrainsMono,
                                            fontSize = 14.sp,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // Find & Replace Bar
                AnimatedVisibility(visible = showFindReplace) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(MaterialTheme.colorScheme.surfaceVariant)
                            .padding(horizontal = 12.dp, vertical = 8.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            OutlinedTextField(
                                value = findQuery,
                                onValueChange = { findQuery = it },
                                placeholder = { Text("Find Text") },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            TextButton(onClick = {
                                if (activeTab != null && findQuery.isNotEmpty()) {
                                    val start = (activeTab.cursorIndex + 1).coerceAtMost(activeTab.content.length)
                                    var idx = activeTab.content.indexOf(findQuery, start, ignoreCase = true)
                                    if (idx < 0) idx = activeTab.content.indexOf(findQuery, 0, ignoreCase = true)
                                    if (idx >= 0) onCursorChange(idx)
                                    else onShowMessage("No match found")
                                }
                            }) { Text("NEXT") }
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            OutlinedTextField(
                                value = replaceQuery,
                                onValueChange = { replaceQuery = it },
                                placeholder = { Text("Replace Text") },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            TextButton(onClick = { onReplaceAll(findQuery, replaceQuery) }) { Text("REP ALL") }
                            IconButton(onClick = { showFindReplace = false }) {
                                Icon(Icons.Default.Close, contentDescription = "Close Find & Replace")
                            }
                        }
                    }
                }
            }

            // Android Code Studio Left Navigation Drawer (Files | Server | Git | AI)
            if (showDrawer) {
                ProjectWorkspaceSheet(
                    project = project,
                    settings = settings,
                    serverState = serverState,
                    currentSubPath = currentSubPath,
                    projectFiles = projectFiles,
                    gitStatus = gitStatus,
                    agentState = agentState,
                    activeDrawerTab = activeDrawerTab,
                    onSelectDrawerTab = { activeDrawerTab = it },
                    onCollapseToEditor = { showDrawer = false },
                    onExitProject = onExitProject,
                    onStartServer = onStartServer,
                    onVisitServer = {
                        showDrawer = false
                        onRunPreview()
                    },
                    onInitializeDatabase = onInitializeDatabase,
                    onNavigateSubPath = onNavigateSubPath,
                    onNavigateUpDir = onNavigateUpDir,
                    onSearchFiles = onSearchFiles,
                    onCreateFileOrFolder = onCreateFileOrFolder,
                    onImportFile = onImportFile,
                    onRenameFile = onRenameFile,
                    onDeleteFile = onDeleteFile,
                    onOpenFile = { item ->
                        onOpenFile(item)
                        if (!item.isDirectory) showDrawer = false
                    },
                    onOpenFileByPath = onOpenFileByPath,
                    onShareZip = onShareZip,
                    onSaveZipToUri = onSaveZipToUri,
                    onInitGit = onInitGit,
                    onCommitGit = onCommitGit,
                    onCreateGitBranch = onCreateGitBranch,
                    onPullGit = onPullGit,
                    onPushGit = onPushGit,
                    onRefreshGit = onRefreshGit,
                    onDiscardGitFile = onDiscardGitFile,
                    onSaveGitHubCredentials = onSaveGitHubCredentials,
                    onRunAgentTask = onRunAgentTask,
                    onStopAgentTask = onStopAgentTask,
                    onClearAgentSession = onClearAgentSession,
                    onRevertAgentChanges = onRevertAgentChanges,
                    onSaveAiOperatorConfig = onSaveAiOperatorConfig,
                    onAddCustomAiModel = onAddCustomAiModel,
                    onRemoveCustomAiModel = onRemoveCustomAiModel,
                    onUpdateAutoSwitchAi = onUpdateAutoSwitchAi,
                    onTestAiConnection = onTestAiConnection,
                    onShowMessage = onShowMessage
                )
            }
        }
    }

    if (showJumpDialog) {
        var lineInput by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showJumpDialog = false },
            title = { Text("Jump To Line") },
            text = {
                OutlinedTextField(
                    value = lineInput,
                    onValueChange = { if (it.all { ch -> ch.isDigit() }) lineInput = it },
                    label = { Text("Line Number") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    val target = lineInput.toIntOrNull()
                    if (target != null && target > 0) onJumpToLine(target)
                    showJumpDialog = false
                }) { Text("OK") }
            },
            dismissButton = {
                TextButton(onClick = { showJumpDialog = false }) { Text("CANCEL") }
            }
        )
    }

    if (showFuncSnippets) {
        val snippets = listOf(
            "HTML5 Boilerplate" to "<!doctype html>\n<html lang=\"en\">\n<head>\n    <meta charset=\"UTF-8\">\n    <meta name=\"viewport\" content=\"width=device-width, initial-scale=1.0\">\n    <title>Page</title>\n</head>\n<body>\n    \n</body>\n</html>",
            "PHP Block" to "<?php\n    echo \"Hello World\";\n?>",
            "PHP SQLite Query" to "<?php\n\$pdo = new PDO('sqlite:db/database.sqlite');\n\$rows = \$pdo->query('SELECT * FROM items')->fetchAll();\nforeach (\$rows as \$row) { echo \$row['title']; }\n?>",
            "JS Console Log" to "console.log('');",
            "JS Fetch JSON" to "fetch('api.php')\n  .then(r => r.json())\n  .then(data => console.log(data));",
            "CSS Flex Center" to "display: flex;\njustify-content: center;\nalign-items: center;"
        )
        Dialog(onDismissRequest = { showFuncSnippets = false }) {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surface
            ) {
                Column(modifier = Modifier.padding(20.dp)) {
                    Text("Insert Snippet", style = MaterialTheme.typography.titleLarge)
                    Spacer(modifier = Modifier.height(12.dp))
                    snippets.forEach { (label, code) ->
                        Surface(
                            onClick = {
                                onInsertSnippet(code)
                                showFuncSnippets = false
                            },
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 4.dp)
                        ) {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.bodyLarge,
                                modifier = Modifier.padding(14.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CodeEditorArea(
    tab: OpenFileTab,
    isDark: Boolean,
    findQuery: String,
    onTextChange: (String, Int) -> Unit,
    onCursorChange: (Int) -> Unit
) {
    val ext = tab.name.substringAfterLast('.', "")
    val vScroll = rememberScrollState()
    val hScroll = rememberScrollState()

    val lineCount = remember(tab.content) { tab.content.count { it == '\n' } + 1 }
    val gutterColor = if (isDark) EditorSyntaxColors.DarkGutter else EditorSyntaxColors.LightGutter
    val lineNumColor = if (isDark) EditorSyntaxColors.DarkLineNumber else EditorSyntaxColors.LightLineNumber
    val cursorColor = MaterialTheme.colorScheme.primary

    val syntaxTransformation = remember(ext, isDark, findQuery) {
        VisualTransformation { text ->
            val annotated: AnnotatedString = SyntaxHighlighter.highlight(
                text = text.text,
                extension = ext,
                isDark = isDark,
                searchQuery = findQuery
            )
            TransformedText(annotated, OffsetMapping.Identity)
        }
    }

    var localFieldValue by remember(tab.relativePath) {
        mutableStateOf(
            TextFieldValue(
                text = tab.content,
                selection = TextRange(tab.cursorIndex.coerceIn(0, tab.content.length))
            )
        )
    }

    // Real-time synchronization whenever AI Agent or Undo/Redo/Format updates tab.content
    LaunchedEffect(tab.relativePath, tab.content) {
        if (localFieldValue.text != tab.content) {
            localFieldValue = TextFieldValue(
                text = tab.content,
                selection = TextRange(tab.cursorIndex.coerceIn(0, tab.content.length))
            )
        }
    }

    Row(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(vScroll)
    ) {
        Column(
            modifier = Modifier
                .background(gutterColor)
                .padding(horizontal = 10.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.End
        ) {
            for (line in 1..lineCount) {
                Text(
                    text = line.toString(),
                    fontFamily = JetBrainsMono,
                    fontSize = 14.sp,
                    lineHeight = 22.sp,
                    color = if (line == tab.cursorLine) MaterialTheme.colorScheme.primary else lineNumColor
                )
            }
        }

        VerticalDivider(
            modifier = Modifier.fillMaxHeight(),
            color = MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)
        )

        Box(
            modifier = Modifier
                .weight(1f)
                .horizontalScroll(hScroll)
                .padding(horizontal = 12.dp, vertical = 12.dp)
        ) {
            BasicTextField(
                value = localFieldValue,
                onValueChange = { updated ->
                    localFieldValue = updated
                    if (updated.text != tab.content) {
                        onTextChange(updated.text, updated.selection.start)
                    } else if (updated.selection.start != tab.cursorIndex) {
                        onCursorChange(updated.selection.start)
                    }
                },
                textStyle = TextStyle(
                    fontFamily = JetBrainsMono,
                    fontSize = 14.sp,
                    lineHeight = 22.sp
                ),
                cursorBrush = SolidColor(cursorColor),
                visualTransformation = syntaxTransformation,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("code_editor_input")
            )
        }
    }
}
