package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ExitToApp
import androidx.compose.material.icons.filled.AccountTree
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Dns
import androidx.compose.material.icons.filled.DriveFileRenameOutline
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.FolderZip
import androidx.compose.material.icons.filled.NoteAdd
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.model.AgentSessionState
import com.example.model.AiOperator
import com.example.model.AppSettings
import com.example.model.GitStatusInfo
import com.example.model.ProjectFileItem
import com.example.model.WebProject
import com.example.server.ServerState
import com.example.ui.theme.GitUntrackedSage
import com.example.ui.theme.JetBrainsMono
import kotlinx.coroutines.launch
import java.io.File

enum class WorkspaceDrawerTab { FILES, SERVER, GIT, AI }

@Composable
fun ProjectWorkspaceSheet(
    project: WebProject,
    settings: AppSettings,
    serverState: ServerState,
    currentSubPath: String,
    projectFiles: List<ProjectFileItem>,
    gitStatus: GitStatusInfo,
    agentState: AgentSessionState,
    activeDrawerTab: WorkspaceDrawerTab,
    onSelectDrawerTab: (WorkspaceDrawerTab) -> Unit,
    onCollapseToEditor: () -> Unit,
    onExitProject: () -> Unit,
    onStartServer: () -> Unit,
    onVisitServer: () -> Unit,
    onInitializeDatabase: () -> Unit,
    onNavigateSubPath: (String) -> Unit,
    onNavigateUpDir: () -> Unit,
    onSearchFiles: suspend (String) -> List<ProjectFileItem>,
    onCreateFileOrFolder: (String, Boolean) -> Unit,
    onImportFile: (Uri) -> Unit,
    onRenameFile: (String, String) -> Unit,
    onDeleteFile: (String) -> Unit,
    onOpenFile: (ProjectFileItem) -> Unit,
    onOpenFileByPath: (String) -> Unit,
    onShareZip: () -> Unit,
    onSaveZipToUri: (Uri) -> Unit,
    onInitGit: () -> Unit,
    onCommitGit: (String) -> Unit,
    onCreateGitBranch: (String) -> Unit,
    onPullGit: () -> Unit,
    onPushGit: () -> Unit,
    onRefreshGit: () -> Unit,
    onDiscardGitFile: (String) -> Unit,
    onSaveGitHubCredentials: (String, String) -> Unit,
    onRunAgentTask: (String) -> Unit,
    onStopAgentTask: () -> Unit,
    onClearAgentSession: () -> Unit,
    onRevertAgentChanges: () -> Unit,
    onSaveAiOperatorConfig: (AiOperator, String, String, String) -> Unit,
    onAddCustomAiModel: (AiOperator, String) -> Unit = { _, _ -> },
    onRemoveCustomAiModel: (AiOperator, String) -> Unit = { _, _ -> },
    onUpdateAutoSwitchAi: (Boolean) -> Unit,
    onTestAiConnection: (AiOperator, String, String, String, (Result<String>) -> Unit) -> Unit,
    onShowMessage: (String) -> Unit
) {
    val context = LocalContext.current

    val zipSaveLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/zip")
    ) { uri ->
        if (uri != null) onSaveZipToUri(uri)
    }

    val importFileLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) onImportFile(uri)
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.45f))
            .clickable(onClick = onCollapseToEditor)
    ) {
        Surface(
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 4.dp,
            shape = RoundedCornerShape(topEnd = 22.dp, bottomEnd = 22.dp),
            modifier = Modifier
                .fillMaxHeight()
                .fillMaxWidth(0.90f)
                .widthIn(max = 420.dp)
                .align(Alignment.CenterStart)
                .clickable(enabled = false) {}
                .testTag("project_workspace_drawer")
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                // Active Drawer Tab Content
                Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                    when (activeDrawerTab) {
                        WorkspaceDrawerTab.FILES -> FilesDrawerContent(
                            project = project,
                            currentSubPath = currentSubPath,
                            projectFiles = projectFiles,
                            onCollapseDrawer = onCollapseToEditor,
                            onExitProject = onExitProject,
                            onNavigateSubPath = onNavigateSubPath,
                            onNavigateUpDir = onNavigateUpDir,
                            onSearchFiles = onSearchFiles,
                            onCreateFileOrFolder = onCreateFileOrFolder,
                            onRequestImportFile = { importFileLauncher.launch(arrayOf("*/*")) },
                            onRenameFile = onRenameFile,
                            onDeleteFile = onDeleteFile,
                            onOpenFile = onOpenFile
                        )

                        WorkspaceDrawerTab.SERVER -> ServerAndExportDrawerContent(
                            project = project,
                            serverState = serverState,
                            onCollapseDrawer = onCollapseToEditor,
                            onStartServer = onStartServer,
                            onVisitServer = onVisitServer,
                            onInitializeDatabase = onInitializeDatabase,
                            onSaveZip = { zipSaveLauncher.launch("${project.name}.zip") },
                            onShareZip = onShareZip,
                            onCopyUrl = { url ->
                                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                cm.setPrimaryClip(ClipData.newPlainText("Server URL", url))
                                onShowMessage("Copied $url")
                            }
                        )

                        WorkspaceDrawerTab.GIT -> GitClientDrawerContent(
                            gitStatus = gitStatus,
                            settings = settings,
                            onCollapseDrawer = onCollapseToEditor,
                            onInitGit = onInitGit,
                            onRefreshGit = onRefreshGit,
                            onCommitGit = onCommitGit,
                            onCreateBranch = onCreateGitBranch,
                            onPullGit = onPullGit,
                            onPushGit = onPushGit,
                            onDiscardFile = onDiscardGitFile,
                            onSaveGitHubCredentials = onSaveGitHubCredentials
                        )

                        WorkspaceDrawerTab.AI -> AiAgentDrawerContent(
                            settings = settings,
                            agentState = agentState,
                            onCollapseDrawer = onCollapseToEditor,
                            onRunTask = onRunAgentTask,
                            onStopTask = onStopAgentTask,
                            onClearSession = onClearAgentSession,
                            onRevertChanges = onRevertAgentChanges,
                            onOpenChangedFile = onOpenFileByPath,
                            onOpenPreview = {
                                onCollapseToEditor()
                                onVisitServer()
                            },
                            onSaveOperatorConfig = onSaveAiOperatorConfig,
                            onAddCustomModel = onAddCustomAiModel,
                            onRemoveCustomModel = onRemoveCustomAiModel,
                            onUpdateAutoSwitch = onUpdateAutoSwitchAi,
                            onTestConnection = onTestAiConnection
                        )
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.3f))

                // Bottom 4-Icon Navigation Bar (matching Android Code Studio video 00:01 - 00:30)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.surface)
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    DrawerBottomIcon(
                        icon = Icons.Default.Folder,
                        contentDescription = "Files",
                        selected = activeDrawerTab == WorkspaceDrawerTab.FILES,
                        onClick = { onSelectDrawerTab(WorkspaceDrawerTab.FILES) },
                        tag = "drawer_tab_files"
                    )
                    DrawerBottomIcon(
                        icon = Icons.Default.Dns,
                        contentDescription = "Server & Export",
                        selected = activeDrawerTab == WorkspaceDrawerTab.SERVER,
                        onClick = { onSelectDrawerTab(WorkspaceDrawerTab.SERVER) },
                        tag = "drawer_tab_server"
                    )
                    DrawerBottomIcon(
                        icon = Icons.Default.AccountTree,
                        contentDescription = "Git Client",
                        selected = activeDrawerTab == WorkspaceDrawerTab.GIT,
                        onClick = { onSelectDrawerTab(WorkspaceDrawerTab.GIT) },
                        tag = "drawer_tab_git"
                    )
                    DrawerBottomIcon(
                        icon = Icons.Default.AutoAwesome,
                        contentDescription = "AI Agent",
                        selected = activeDrawerTab == WorkspaceDrawerTab.AI,
                        isRunning = agentState.isRunning,
                        onClick = { onSelectDrawerTab(WorkspaceDrawerTab.AI) },
                        tag = "drawer_tab_ai"
                    )
                }
            }
        }
    }
}

@Composable
private fun DrawerBottomIcon(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    contentDescription: String,
    selected: Boolean,
    isRunning: Boolean = false,
    onClick: () -> Unit,
    tag: String
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(14.dp),
        color = if (selected) MaterialTheme.colorScheme.primaryContainer else Color.Transparent,
        modifier = Modifier
            .size(width = 58.dp, height = 44.dp)
            .testTag(tag)
    ) {
        Box(contentAlignment = Alignment.Center) {
            if (isRunning) {
                CircularProgressIndicator(
                    strokeWidth = 2.dp,
                    modifier = Modifier.size(20.dp),
                    color = MaterialTheme.colorScheme.primary
                )
            } else {
                Icon(
                    imageVector = icon,
                    contentDescription = contentDescription,
                    tint = if (selected) MaterialTheme.colorScheme.onPrimaryContainer
                    else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(22.dp)
                )
            }
        }
    }
}

@Composable
private fun FilesDrawerContent(
    project: WebProject,
    currentSubPath: String,
    projectFiles: List<ProjectFileItem>,
    onCollapseDrawer: () -> Unit,
    onExitProject: () -> Unit,
    onNavigateSubPath: (String) -> Unit,
    onNavigateUpDir: () -> Unit,
    onSearchFiles: suspend (String) -> List<ProjectFileItem>,
    onCreateFileOrFolder: (String, Boolean) -> Unit,
    onRequestImportFile: () -> Unit,
    onRenameFile: (String, String) -> Unit,
    onDeleteFile: (String) -> Unit,
    onOpenFile: (ProjectFileItem) -> Unit
) {
    var showSearchBar by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var searchResults by remember { mutableStateOf<List<ProjectFileItem>>(emptyList()) }
    var createDialogType by remember { mutableStateOf<Boolean?>(null) }
    var renamingItem by remember { mutableStateOf<ProjectFileItem?>(null) }
    var deletingItem by remember { mutableStateOf<ProjectFileItem?>(null) }
    val scope = rememberCoroutineScope()

    LaunchedEffect(searchQuery, showSearchBar) {
        if (showSearchBar && searchQuery.isNotBlank()) {
            searchResults = onSearchFiles(searchQuery)
        } else {
            searchResults = emptyList()
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        // Top Header matching Android Code Studio Frame 00:09
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = project.name,
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            IconButton(onClick = { showSearchBar = !showSearchBar }) {
                Icon(Icons.Default.Search, contentDescription = "Search Files")
            }
            IconButton(onClick = { createDialogType = false }, modifier = Modifier.testTag("new_file_button")) {
                Icon(Icons.Default.NoteAdd, contentDescription = "New File")
            }
            IconButton(onClick = { createDialogType = true }, modifier = Modifier.testTag("new_folder_button")) {
                Icon(Icons.Default.CreateNewFolder, contentDescription = "New Folder")
            }
            IconButton(onClick = onCollapseDrawer) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Collapse Drawer")
            }
        }

        AnimatedVisibility(visible = showSearchBar) {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text("Search files in project...") },
                singleLine = true,
                trailingIcon = {
                    IconButton(onClick = { searchQuery = ""; showSearchBar = false }) {
                        Icon(Icons.Default.Close, contentDescription = "Close Search")
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 6.dp)
            )
        }

        // Subpath + Import + Exit Row
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (currentSubPath.isNotBlank()) {
                IconButton(onClick = onNavigateUpDir, modifier = Modifier.size(32.dp)) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Up", modifier = Modifier.size(16.dp))
                }
                Spacer(modifier = Modifier.width(4.dp))
            }
            Text(
                text = if (currentSubPath.isBlank()) "/${project.folderName}" else "/$currentSubPath",
                fontFamily = JetBrainsMono,
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            IconButton(onClick = onRequestImportFile, modifier = Modifier.size(34.dp)) {
                Icon(Icons.Default.UploadFile, contentDescription = "Import File", modifier = Modifier.size(18.dp))
            }
            IconButton(
                onClick = onExitProject,
                modifier = Modifier
                    .size(34.dp)
                    .testTag("exit_project_button")
            ) {
                Icon(Icons.AutoMirrored.Filled.ExitToApp, contentDescription = "Exit to Home", modifier = Modifier.size(18.dp))
            }
        }

        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))

        val displayedFiles = if (showSearchBar && searchQuery.isNotBlank()) searchResults else projectFiles
        LazyColumn(
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(vertical = 6.dp)
        ) {
            items(displayedFiles, key = { it.relativePath }) { item ->
                FileRowItem(
                    item = item,
                    onClick = {
                        if (item.isDirectory) onNavigateSubPath(item.relativePath)
                        else onOpenFile(item)
                    },
                    onRename = { renamingItem = item },
                    onDelete = { deletingItem = item }
                )
            }
        }
    }

    createDialogType?.let { isDir ->
        var itemName by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { createDialogType = null },
            title = { Text(if (isDir) "Create New Folder" else "Create New File") },
            text = {
                OutlinedTextField(
                    value = itemName,
                    onValueChange = { itemName = it },
                    placeholder = { Text(if (isDir) "assets" else "app.js") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                TextButton(
                    enabled = itemName.isNotBlank(),
                    onClick = {
                        onCreateFileOrFolder(itemName, isDir)
                        createDialogType = null
                    }
                ) { Text("CREATE") }
            },
            dismissButton = {
                TextButton(onClick = { createDialogType = null }) { Text("CANCEL") }
            }
        )
    }

    renamingItem?.let { target ->
        var newName by remember(target.relativePath) { mutableStateOf(target.name) }
        AlertDialog(
            onDismissRequest = { renamingItem = null },
            title = { Text("Rename") },
            text = {
                OutlinedTextField(
                    value = newName,
                    onValueChange = { newName = it },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    scope.launch { onRenameFile(target.relativePath, newName) }
                    renamingItem = null
                }) { Text("SAVE") }
            },
            dismissButton = {
                TextButton(onClick = { renamingItem = null }) { Text("CANCEL") }
            }
        )
    }

    deletingItem?.let { target ->
        AlertDialog(
            onDismissRequest = { deletingItem = null },
            title = { Text("Delete '${target.name}'?") },
            text = { Text("This file will be permanently deleted.") },
            confirmButton = {
                TextButton(onClick = {
                    onDeleteFile(target.relativePath)
                    deletingItem = null
                }) { Text("DELETE", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = {
                TextButton(onClick = { deletingItem = null }) { Text("CANCEL") }
            }
        )
    }
}

@Composable
private fun ServerAndExportDrawerContent(
    project: WebProject,
    serverState: ServerState,
    onCollapseDrawer: () -> Unit,
    onStartServer: () -> Unit,
    onVisitServer: () -> Unit,
    onInitializeDatabase: () -> Unit,
    onSaveZip: () -> Unit,
    onShareZip: () -> Unit,
    onCopyUrl: (String) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Runtime & Export",
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.weight(1f)
            )
            IconButton(onClick = onCollapseDrawer) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Collapse Drawer")
            }
        }

        // Local PHP & Web Server Card (Android Code Studio Build variants style)
        Card(
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f))
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Dns, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Local Web & PHP Server", style = MaterialTheme.typography.titleMedium)
                }
                Text(
                    text = if (serverState.isRunning) "Live at ${serverState.localUrl}" else "Server offline (Port ${serverState.port})",
                    fontFamily = JetBrainsMono,
                    fontSize = 12.sp,
                    color = if (serverState.isRunning) GitUntrackedSage else MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (serverState.isRunning) {
                    Surface(
                        onClick = { onCopyUrl(serverState.localUrl) },
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.background
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = serverState.lanUrl,
                                fontFamily = JetBrainsMono,
                                fontSize = 11.sp,
                                modifier = Modifier.weight(1f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Icon(Icons.Default.ContentCopy, contentDescription = "Copy URL", modifier = Modifier.size(16.dp))
                        }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedButton(
                        onClick = onStartServer,
                        shape = CircleShape,
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(if (serverState.isRunning) "Restart" else "Start")
                    }
                    Button(
                        onClick = onVisitServer,
                        shape = CircleShape,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("visit_server_button")
                    ) {
                        Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Preview")
                    }
                }
            }
        }

        // SQLite Database Bridge Card
        Card(
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f))
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Storage, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("SQLite Database", style = MaterialTheme.typography.titleMedium)
                }
                Text(
                    text = if (project.databaseInitialized) "db/database.sqlite & db_config.php initialized"
                    else "Create local SQLite DB + PHP PDO bridge",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Button(
                    onClick = onInitializeDatabase,
                    shape = CircleShape,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.secondaryContainer,
                        contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    if (project.databaseInitialized) {
                        Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Re-verify Database")
                    } else {
                        Text("Initialize SQLite DB")
                    }
                }
            }
        }

        // Export ZIP Card (No APK builder — ZIP only as requested)
        Card(
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f))
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.FolderZip, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Export Website ZIP", style = MaterialTheme.typography.titleMedium)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedButton(
                        onClick = onSaveZip,
                        shape = CircleShape,
                        modifier = Modifier.weight(1f)
                    ) { Text("Save ZIP") }
                    Button(
                        onClick = onShareZip,
                        shape = CircleShape,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.secondaryContainer,
                            contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                        ),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(15.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Share")
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun FileRowItem(
    item: ProjectFileItem,
    onClick: () -> Unit,
    onRename: () -> Unit,
    onDelete: () -> Unit
) {
    var menuOpen by remember { mutableStateOf(false) }

    Box {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .combinedClickable(
                    onClick = onClick,
                    onLongClick = { menuOpen = true }
                )
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            when {
                item.isDirectory -> Icon(
                    imageVector = Icons.Default.FolderOpen,
                    contentDescription = "Folder",
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(22.dp)
                )
                item.extension in setOf("png", "jpg", "jpeg", "webp", "gif") -> AsyncImage(
                    model = File(item.absolutePath),
                    contentDescription = item.name,
                    modifier = Modifier
                        .size(22.dp)
                        .clip(RoundedCornerShape(5.dp)),
                    contentScale = ContentScale.Crop
                )
                item.extension in setOf("php", "html", "htm", "js", "css", "json") -> Icon(
                    imageVector = Icons.Default.Code,
                    contentDescription = "Code file",
                    tint = MaterialTheme.colorScheme.secondary,
                    modifier = Modifier.size(22.dp)
                )
                else -> Icon(
                    imageVector = Icons.Default.Description,
                    contentDescription = "File",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(22.dp)
                )
            }

            Spacer(modifier = Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = item.name,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = item.lastModifiedFormatted,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
            DropdownMenuItem(
                text = { Text("Rename") },
                leadingIcon = { Icon(Icons.Default.DriveFileRenameOutline, contentDescription = null) },
                onClick = { menuOpen = false; onRename() }
            )
            DropdownMenuItem(
                text = { Text("Delete", color = MaterialTheme.colorScheme.error) },
                leadingIcon = {
                    Icon(Icons.Default.Delete, contentDescription = null, tint = MaterialTheme.colorScheme.error)
                },
                onClick = { menuOpen = false; onDelete() }
            )
        }
    }
}
