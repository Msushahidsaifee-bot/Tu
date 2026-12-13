package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AccountTree
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.CheckCircleOutline
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.DriveFileRenameOutline
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.FolderZip
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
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
import androidx.compose.ui.window.Dialog
import coil.compose.AsyncImage
import com.example.model.GitStatusInfo
import com.example.model.ProjectFileItem
import com.example.model.WebProject
import com.example.server.ServerState
import com.example.ui.theme.ExportSiteBgDark
import com.example.ui.theme.ExportSiteBgLight
import com.example.ui.theme.LocalIsDarkTheme
import com.example.ui.theme.ServerReadyBgDark
import com.example.ui.theme.ServerReadyBgLight
import kotlinx.coroutines.launch
import java.io.File

@Composable
fun ProjectWorkspaceSheet(
    project: WebProject,
    serverState: ServerState,
    currentSubPath: String,
    projectFiles: List<ProjectFileItem>,
    gitStatus: GitStatusInfo,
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
    onShareZip: () -> Unit,
    onSaveZipToUri: (Uri) -> Unit,
    onInitGit: () -> Unit,
    onCommitGit: (String) -> Unit,
    onCreateGitBranch: (String) -> Unit,
    onPullGit: () -> Unit,
    onPushGit: () -> Unit,
    onRefreshGit: () -> Unit,
    onShowMessage: (String) -> Unit
) {
    val isDark = LocalIsDarkTheme.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var showServerDialog by remember { mutableStateOf(false) }
    var showExportDialog by remember { mutableStateOf(false) }
    var showNewItemDialog by remember { mutableStateOf(false) }
    var showSearchDialog by remember { mutableStateOf(false) }
    var showGitDialog by remember { mutableStateOf(false) }
    var imagePreviewItem by remember { mutableStateOf<ProjectFileItem?>(null) }
    var renamingItem by remember { mutableStateOf<ProjectFileItem?>(null) }
    var deletingItem by remember { mutableStateOf<ProjectFileItem?>(null) }

    val fileImporter = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) onImportFile(uri)
    }

    val zipSaver = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/zip")
    ) { uri ->
        if (uri != null) onSaveZipToUri(uri)
    }

    val serverCardColor = if (isDark) ServerReadyBgDark else ServerReadyBgLight
    val exportCardColor = if (isDark) ExportSiteBgDark else ExportSiteBgLight

    Surface(
        color = MaterialTheme.colorScheme.background.copy(alpha = 0.98f),
        modifier = Modifier.fillMaxSize()
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 18.dp, vertical = 14.dp)
        ) {
            // Header row: Project name on left, Back-to-editor & Close project (X) on right
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = project.name,
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onBackground,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                TextButton(
                    onClick = onCollapseToEditor,
                    modifier = Modifier.testTag("back_to_editor_button")
                ) {
                    Text("Editor", color = MaterialTheme.colorScheme.primary)
                }
                IconButton(
                    onClick = onExitProject,
                    modifier = Modifier.testTag("close_project_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "Close Project",
                        tint = MaterialTheme.colorScheme.onBackground
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            // Two Top Action Cards: PHP Server Ready & Export Your Website (NO APK build, NO ideaSky!)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Surface(
                    onClick = {
                        if (!serverState.isRunning) onStartServer()
                        showServerDialog = true
                    },
                    shape = RoundedCornerShape(18.dp),
                    color = serverCardColor,
                    modifier = Modifier
                        .weight(1f)
                        .height(86.dp)
                        .testTag("php_server_card")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.CheckCircleOutline,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(30.dp)
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            text = if (serverState.isRunning) "PHP Server\nReady" else "Start PHP\nServer",
                            style = MaterialTheme.typography.titleMedium,
                            color = Color.White
                        )
                    }
                }

                Surface(
                    onClick = { showExportDialog = true },
                    shape = RoundedCornerShape(18.dp),
                    color = exportCardColor,
                    modifier = Modifier
                        .weight(1f)
                        .height(86.dp)
                        .testTag("export_website_card")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.Archive,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(30.dp)
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            text = "Export Your\nWebsite",
                            style = MaterialTheme.typography.titleMedium,
                            color = Color.White
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(22.dp))

            // Files Toolbar: "Website" + Search, Git, New File/Folder, Import File
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (currentSubPath.isNotEmpty()) {
                    IconButton(onClick = onNavigateUpDir) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Up directory")
                    }
                }
                Text(
                    text = if (currentSubPath.isEmpty()) "Website" else "Website/$currentSubPath",
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onBackground,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )

                IconButton(
                    onClick = { showSearchDialog = true },
                    modifier = Modifier.testTag("search_files_button")
                ) {
                    Icon(Icons.Default.Search, contentDescription = "Search Files")
                }
                IconButton(
                    onClick = {
                        onRefreshGit()
                        showGitDialog = true
                    },
                    modifier = Modifier.testTag("git_control_button")
                ) {
                    Icon(Icons.Default.AccountTree, contentDescription = "Git Control")
                }
                IconButton(
                    onClick = { showNewItemDialog = true },
                    modifier = Modifier.testTag("new_file_button")
                ) {
                    Icon(Icons.Default.Add, contentDescription = "New File or Folder")
                }
                IconButton(
                    onClick = { fileImporter.launch(arrayOf("*/*")) },
                    modifier = Modifier.testTag("import_file_button")
                ) {
                    Icon(Icons.Default.UploadFile, contentDescription = "Import File")
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            // File List Card
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
            ) {
                if (projectFiles.isEmpty()) {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text(
                            text = "This folder is empty",
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(vertical = 8.dp)
                    ) {
                        items(projectFiles, key = { it.relativePath }) { item ->
                            FileRowItem(
                                item = item,
                                onClick = {
                                    if (!item.isDirectory && item.extension in setOf("png", "jpg", "jpeg", "webp", "gif")) {
                                        imagePreviewItem = item
                                    } else {
                                        onOpenFile(item)
                                    }
                                },
                                onRename = { renamingItem = item },
                                onDelete = { deletingItem = item }
                            )
                        }
                    }
                }
            }
        }
    }

    // PHP Server Ready Dialog (matching screenshot 17)
    if (showServerDialog) {
        Dialog(onDismissRequest = { showServerDialog = false }) {
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = MaterialTheme.colorScheme.surface,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(24.dp)) {
                    Text(
                        text = "PHP Server Ready",
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        text = "This website has been deployed to local PHP Web Server. You can visit it in LAN devices via ${serverState.lanUrl}",
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(16.dp))

                    Surface(
                        onClick = onInitializeDatabase,
                        shape = RoundedCornerShape(18.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("init_database_button")
                    ) {
                        Row(
                            modifier = Modifier.padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Surface(
                                shape = RoundedCornerShape(50),
                                border = BorderStroke(2.dp, MaterialTheme.colorScheme.primary),
                                color = Color.Transparent,
                                modifier = Modifier.size(38.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Default.PlayArrow,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.width(14.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = if (project.databaseInitialized) "Database Initialized" else "Initialize Database",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = "Setup SQLite/MariaDB-compatible environment with one click for your project.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(18.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End
                    ) {
                        TextButton(onClick = {
                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                            cm.setPrimaryClip(ClipData.newPlainText("Server URL", serverState.lanUrl))
                            onShowMessage("Copied ${serverState.lanUrl}")
                        }) {
                            Text("COPY ADDRESS", color = MaterialTheme.colorScheme.secondary)
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        TextButton(onClick = {
                            showServerDialog = false
                            onVisitServer()
                        }) {
                            Text("VISIT", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }

    // Export / Publish Dialog (ONLY Pack to Compressed File — NO APK build, NO ideaSky!)
    if (showExportDialog) {
        Dialog(onDismissRequest = { showExportDialog = false }) {
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = MaterialTheme.colorScheme.surface,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(24.dp)) {
                    Text(
                        text = "How to export?",
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(modifier = Modifier.height(16.dp))

                    Surface(
                        onClick = {
                            showExportDialog = false
                            zipSaver.launch("${project.folderName}.zip")
                        },
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("pack_zip_save_button")
                    ) {
                        Row(
                            modifier = Modifier.padding(18.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Default.FolderZip,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(30.dp)
                            )
                            Spacer(modifier = Modifier.width(14.dp))
                            Text(
                                text = "Pack to Compressed File (Save ZIP)",
                                style = MaterialTheme.typography.titleMedium
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    Surface(
                        onClick = {
                            showExportDialog = false
                            onShareZip()
                        },
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("pack_zip_share_button")
                    ) {
                        Row(
                            modifier = Modifier.padding(18.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Default.Share,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.secondary,
                                modifier = Modifier.size(30.dp)
                            )
                            Spacer(modifier = Modifier.width(14.dp))
                            Text(
                                text = "Share Compressed ZIP",
                                style = MaterialTheme.typography.titleMedium
                            )
                        }
                    }
                }
            }
        }
    }

    // New File or Folder Dialog
    if (showNewItemDialog) {
        var name by remember { mutableStateOf("") }
        var isDir by remember { mutableStateOf(false) }
        AlertDialog(
            onDismissRequest = { showNewItemDialog = false },
            title = { Text("Create New Item") },
            text = {
                Column {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = { isDir = false },
                            border = BorderStroke(
                                if (!isDir) 2.dp else 1.dp,
                                if (!isDir) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline
                            )
                        ) { Text("File") }
                        OutlinedButton(
                            onClick = { isDir = true },
                            border = BorderStroke(
                                if (isDir) 2.dp else 1.dp,
                                if (isDir) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline
                            )
                        ) {
                            Icon(Icons.Default.CreateNewFolder, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Folder")
                        }
                    }
                    Spacer(modifier = Modifier.height(12.dp))
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it },
                        label = { Text(if (isDir) "Folder Name" else "File Name (e.g. style.css, api.php)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                TextButton(
                    enabled = name.isNotBlank(),
                    onClick = {
                        onCreateFileOrFolder(name, isDir)
                        showNewItemDialog = false
                    }
                ) { Text("CREATE") }
            },
            dismissButton = {
                TextButton(onClick = { showNewItemDialog = false }) { Text("CANCEL") }
            }
        )
    }

    // Search Files Dialog
    if (showSearchDialog) {
        var query by remember { mutableStateOf("") }
        var results by remember { mutableStateOf<List<ProjectFileItem>>(emptyList()) }
        LaunchedEffect(query) {
            results = if (query.isBlank()) emptyList() else onSearchFiles(query)
        }
        Dialog(onDismissRequest = { showSearchDialog = false }) {
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = MaterialTheme.colorScheme.surface,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(20.dp)) {
                    Text("Search Files", style = MaterialTheme.typography.titleLarge)
                    Spacer(modifier = Modifier.height(10.dp))
                    OutlinedTextField(
                        value = query,
                        onValueChange = { query = it },
                        placeholder = { Text("Search filename...") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    LazyColumn(modifier = Modifier.height(220.dp)) {
                        items(results) { item ->
                            Surface(
                                onClick = {
                                    showSearchDialog = false
                                    onOpenFile(item)
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = item.relativePath,
                                    style = MaterialTheme.typography.bodyLarge,
                                    modifier = Modifier.padding(10.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    // Git Control Dialog
    if (showGitDialog) {
        GitControlDialog(
            gitStatus = gitStatus,
            onDismiss = { showGitDialog = false },
            onInitGit = onInitGit,
            onCommit = onCommitGit,
            onCreateBranch = onCreateGitBranch,
            onPull = onPullGit,
            onPush = onPushGit
        )
    }

    // Image Preview Dialog
    imagePreviewItem?.let { imgItem ->
        Dialog(onDismissRequest = { imagePreviewItem = null }) {
            Surface(shape = RoundedCornerShape(20.dp), color = MaterialTheme.colorScheme.surface) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(imgItem.name, style = MaterialTheme.typography.titleMedium)
                    Spacer(modifier = Modifier.height(12.dp))
                    AsyncImage(
                        model = File(imgItem.absolutePath),
                        contentDescription = imgItem.name,
                        modifier = Modifier
                            .size(220.dp)
                            .clip(RoundedCornerShape(12.dp)),
                        contentScale = ContentScale.Fit
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    TextButton(onClick = { imagePreviewItem = null }) { Text("CLOSE") }
                }
            }
        }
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
                    onRenameFile(target.relativePath, newName)
                    renamingItem = null
                }) { Text("RENAME") }
            },
            dismissButton = {
                TextButton(onClick = { renamingItem = null }) { Text("CANCEL") }
            }
        )
    }

    deletingItem?.let { target ->
        AlertDialog(
            onDismissRequest = { deletingItem = null },
            title = { Text("Delete ${target.name}?") },
            text = { Text("This cannot be undone.") },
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
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            when {
                item.isDirectory -> Icon(
                    imageVector = Icons.Default.Folder,
                    contentDescription = "Folder",
                    tint = MaterialTheme.colorScheme.tertiary,
                    modifier = Modifier.size(30.dp)
                )
                item.extension in setOf("png", "jpg", "jpeg", "webp", "gif") -> AsyncImage(
                    model = File(item.absolutePath),
                    contentDescription = item.name,
                    modifier = Modifier
                        .size(30.dp)
                        .clip(RoundedCornerShape(6.dp)),
                    contentScale = ContentScale.Crop
                )
                item.extension in setOf("php", "html", "htm", "js", "css", "json") -> Icon(
                    imageVector = Icons.Default.Code,
                    contentDescription = "Code file",
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(28.dp)
                )
                else -> Icon(
                    imageVector = Icons.Default.Description,
                    contentDescription = "File",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(28.dp)
                )
            }

            Spacer(modifier = Modifier.width(14.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = item.name,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = item.lastModifiedFormatted,
                    style = MaterialTheme.typography.bodyMedium,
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

@Composable
private fun GitControlDialog(
    gitStatus: GitStatusInfo,
    onDismiss: () -> Unit,
    onInitGit: () -> Unit,
    onCommit: (String) -> Unit,
    onCreateBranch: (String) -> Unit,
    onPull: () -> Unit,
    onPush: () -> Unit
) {
    var commitMessage by remember { mutableStateOf("") }
    var branchName by remember { mutableStateOf("") }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surface,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier
                    .padding(22.dp)
                    .verticalScroll(rememberScrollState())
            ) {
                Text("Git Control", style = MaterialTheme.typography.titleLarge)
                Spacer(modifier = Modifier.height(10.dp))

                if (!gitStatus.isGitRepo) {
                    Text(
                        "This project is not yet initialized as a Git repository.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(14.dp))
                    Button(onClick = onInitGit, modifier = Modifier.fillMaxWidth()) {
                        Text("Initialize Git Repository")
                    }
                } else {
                    Text(
                        "Branch: ${gitStatus.branchName}",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                    if (gitStatus.remoteUrl.isNotBlank()) {
                        Text(
                            "Origin: ${gitStatus.remoteUrl}",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        "Modified: ${gitStatus.modifiedFiles.size}  |  Untracked: ${gitStatus.untrackedFiles.size}",
                        style = MaterialTheme.typography.bodyMedium
                    )

                    Spacer(modifier = Modifier.height(12.dp))
                    OutlinedTextField(
                        value = commitMessage,
                        onValueChange = { commitMessage = it },
                        label = { Text("Commit Message") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            enabled = commitMessage.isNotBlank(),
                            onClick = {
                                onCommit(commitMessage)
                                commitMessage = ""
                            },
                            modifier = Modifier.weight(1f)
                        ) { Text("Stage & Commit") }
                    }

                    Spacer(modifier = Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = onPull, modifier = Modifier.weight(1f)) { Text("Pull") }
                        OutlinedButton(onClick = onPush, modifier = Modifier.weight(1f)) { Text("Push") }
                    }

                    Spacer(modifier = Modifier.height(10.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(
                            value = branchName,
                            onValueChange = { branchName = it },
                            label = { Text("New Branch") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        TextButton(
                            enabled = branchName.isNotBlank(),
                            onClick = {
                                onCreateBranch(branchName)
                                branchName = ""
                            }
                        ) { Text("CREATE") }
                    }

                    if (gitStatus.commits.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(14.dp))
                        HorizontalDivider()
                        Spacer(modifier = Modifier.height(8.dp))
                        Text("Recent Commits", style = MaterialTheme.typography.titleMedium)
                        Spacer(modifier = Modifier.height(6.dp))
                        gitStatus.commits.take(5).forEach { c ->
                            Text(
                                text = "${c.shortHash} • ${c.message}",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "${c.author} (${c.date})",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    TextButton(onClick = onDismiss) { Text("CLOSE") }
                }
            }
        }
    }
}
