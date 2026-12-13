package com.example.viewmodel

import android.app.Application
import android.net.Uri
import android.webkit.CookieManager
import android.webkit.WebStorage
import android.webkit.WebView
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.ai.AiProviderClient
import com.example.ai.AntigravityAgent
import com.example.ai.HeadlessBrowserTester
import com.example.data.GitRepositoryManager
import com.example.data.ProjectRepository
import com.example.data.SettingsRepository
import com.example.editor.CodeFormatter
import com.example.model.AgentSessionState
import com.example.model.AiOperator
import com.example.model.AiProviderProfile
import com.example.model.AppLanguage
import com.example.model.AppSettings
import com.example.model.DarkThemeMode
import com.example.model.DebugConsoleMode
import com.example.model.EditorSnapshot
import com.example.model.GitCloneProgress
import com.example.model.GitStatusInfo
import com.example.model.NetworkLogEntry
import com.example.model.OpenFileTab
import com.example.model.ProjectFileItem
import com.example.model.ProjectTemplate
import com.example.model.WebProject
import com.example.server.LocalWebServer
import com.example.server.ServerState
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.io.File

class WebForgeViewModel(application: Application) : AndroidViewModel(application) {

    private val projectRepo = ProjectRepository(application)
    private val settingsRepo = SettingsRepository(application)
    private val gitManager = GitRepositoryManager()
    val webServer = LocalWebServer()

    private val aiClient = AiProviderClient()
    private val browserTester = HeadlessBrowserTester(application)
    private val antigravityAgent = AntigravityAgent(projectRepo, aiClient, browserTester)
    private var agentJob: Job? = null

    val settings: StateFlow<AppSettings> = settingsRepo.settingsFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, AppSettings())

    private val _projects = MutableStateFlow<List<WebProject>>(emptyList())
    val projects: StateFlow<List<WebProject>> = _projects.asStateFlow()

    private val _activeProject = MutableStateFlow<WebProject?>(null)
    val activeProject: StateFlow<WebProject?> = _activeProject.asStateFlow()

    private val _currentSubPath = MutableStateFlow("")
    val currentSubPath: StateFlow<String> = _currentSubPath.asStateFlow()

    private val _projectFiles = MutableStateFlow<List<ProjectFileItem>>(emptyList())
    val projectFiles: StateFlow<List<ProjectFileItem>> = _projectFiles.asStateFlow()

    private val _openTabs = MutableStateFlow<List<OpenFileTab>>(emptyList())
    val openTabs: StateFlow<List<OpenFileTab>> = _openTabs.asStateFlow()

    private val _activeTabPath = MutableStateFlow<String?>(null)
    val activeTabPath: StateFlow<String?> = _activeTabPath.asStateFlow()

    private val _gitStatus = MutableStateFlow(GitStatusInfo())
    val gitStatus: StateFlow<GitStatusInfo> = _gitStatus.asStateFlow()

    private val _isBusy = MutableStateFlow(false)
    val isBusy: StateFlow<Boolean> = _isBusy.asStateFlow()

    private val _cloneProgress = MutableStateFlow(GitCloneProgress())
    val cloneProgress: StateFlow<GitCloneProgress> = _cloneProgress.asStateFlow()

    private val _networkLogs = MutableStateFlow<List<NetworkLogEntry>>(emptyList())
    val networkLogs: StateFlow<List<NetworkLogEntry>> = _networkLogs.asStateFlow()

    private val _toastEvents = MutableSharedFlow<String>(extraBufferCapacity = 16)
    val toastEvents: SharedFlow<String> = _toastEvents.asSharedFlow()

    val serverState: StateFlow<ServerState> = webServer.state
    val agentState: StateFlow<AgentSessionState> = antigravityAgent.state

    private val _openAgentSheetSignal = MutableStateFlow(false)
    val openAgentSheetSignal: StateFlow<Boolean> = _openAgentSheetSignal.asStateFlow()

    init {
        refreshProjects()
        viewModelScope.launch {
            webServer.networkLogs.collect { entry ->
                _networkLogs.value = (_networkLogs.value + entry).takeLast(100)
            }
        }
    }

    fun refreshProjects() {
        viewModelScope.launch {
            _projects.value = projectRepo.loadProjects()
        }
    }

    fun createProject(
        name: String,
        template: ProjectTemplate,
        iconUri: Uri?,
        onCreated: (WebProject) -> Unit
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            val created = projectRepo.createProject(name, template, iconUri)
            _projects.value = projectRepo.loadProjects()
            _isBusy.value = false
            onCreated(created)
        }
    }

    fun createProjectWithAi(
        name: String,
        template: ProjectTemplate,
        iconUri: Uri?,
        aiPrompt: String,
        onCreated: (WebProject) -> Unit
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            val created = projectRepo.createProject(name, template, iconUri)
            _projects.value = projectRepo.loadProjects()
            _activeProject.value = created
            _currentSubPath.value = ""
            _openTabs.value = emptyList()
            _activeTabPath.value = null
            val files = projectRepo.listFiles(created, "")
            _projectFiles.value = files
            if (settings.value.autoStartPhpServer) {
                startServerForActiveProject()
            }
            refreshGitStatus()
            val entryFile = files.firstOrNull { !it.isDirectory && it.name == "index.php" }
                ?: files.firstOrNull { !it.isDirectory && it.name == "index.html" }
            if (entryFile != null) {
                val text = projectRepo.readTextFile(created, entryFile.relativePath)
                val tab = OpenFileTab(
                    relativePath = entryFile.relativePath,
                    name = entryFile.name,
                    content = text,
                    savedContent = text
                )
                _openTabs.value = listOf(tab)
                _activeTabPath.value = tab.relativePath
            }
            _isBusy.value = false
            _openAgentSheetSignal.value = true
            onCreated(created)
            runAntigravityTask(aiPrompt)
        }
    }

    fun importZipProject(uri: Uri, name: String?, onImported: (WebProject) -> Unit) {
        viewModelScope.launch {
            _isBusy.value = true
            val res = projectRepo.importZipProject(uri, name)
            _isBusy.value = false
            res.onSuccess {
                _projects.value = projectRepo.loadProjects()
                _toastEvents.tryEmit("Imported ${it.name}")
                onImported(it)
            }.onFailure {
                _toastEvents.tryEmit("Import failed: ${it.message}")
            }
        }
    }

    fun cloneGitRepository(
        remoteUri: String,
        localName: String,
        branch: String,
        username: String,
        password: String,
        onCloned: (WebProject) -> Unit
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            val repoDisplay = localName.ifBlank {
                remoteUri.trim().substringAfterLast('/').removeSuffix(".git").ifBlank { "Repository" }
            }
            _cloneProgress.value = GitCloneProgress(
                isCloning = true,
                repoName = repoDisplay,
                stageTitle = "Connecting to remote...",
                progress = null
            )
            val dirName = projectRepo.uniqueFolderName(repoDisplay)
            val targetDir = File(projectRepo.projectsRootDir, dirName)
            val result = gitManager.cloneRepository(
                remoteUrl = remoteUri,
                targetDir = targetDir,
                branch = branch,
                username = username,
                password = password,
                onProgress = { stage, frac ->
                    _cloneProgress.value = GitCloneProgress(
                        isCloning = true,
                        repoName = repoDisplay,
                        stageTitle = stage,
                        progress = frac
                    )
                }
            )
            _cloneProgress.value = GitCloneProgress()
            _isBusy.value = false
            result.onSuccess {
                val project = projectRepo.registerClonedProject(
                    localName.ifBlank { dirName },
                    targetDir
                )
                _projects.value = projectRepo.loadProjects()
                _toastEvents.tryEmit("Repository cloned!")
                onCloned(project)
            }.onFailure {
                targetDir.deleteRecursively()
                _toastEvents.tryEmit("Clone failed: ${it.message}")
            }
        }
    }

    fun renameProject(projectId: String, newName: String) {
        viewModelScope.launch {
            projectRepo.renameProject(projectId, newName)
            _projects.value = projectRepo.loadProjects()
            if (_activeProject.value?.id == projectId) {
                _activeProject.value = projectRepo.getProject(projectId)
            }
        }
    }

    fun deleteProject(projectId: String) {
        viewModelScope.launch {
            if (_activeProject.value?.id == projectId) {
                webServer.stop()
                _activeProject.value = null
                _openTabs.value = emptyList()
                _activeTabPath.value = null
            }
            projectRepo.deleteProject(projectId)
            _projects.value = projectRepo.loadProjects()
            _toastEvents.tryEmit("Project deleted")
        }
    }

    fun openProject(projectId: String) {
        viewModelScope.launch {
            val project = projectRepo.getProject(projectId) ?: return@launch
            _activeProject.value = project
            _currentSubPath.value = ""
            _openTabs.value = emptyList()
            _activeTabPath.value = null
            val files = projectRepo.listFiles(project, "")
            _projectFiles.value = files
            if (settings.value.autoStartPhpServer) {
                startServerForActiveProject()
            }
            refreshGitStatus()
            val entryFile = files.firstOrNull { !it.isDirectory && it.name == "index.php" }
                ?: files.firstOrNull { !it.isDirectory && it.name == "index.html" }
                ?: files.firstOrNull { !it.isDirectory && isTextEditable(it.extension) }
            if (entryFile != null) {
                openFileInEditor(entryFile)
            }
        }
    }

    fun startServerForActiveProject(): ServerState? {
        val project = _activeProject.value ?: return null
        val dir = projectRepo.getProjectDir(project)
        val cfg = settings.value
        return webServer.start(dir, cfg.serverPort, cfg.allowLanAccess)
    }

    fun closeProject() {
        webServer.stop()
        _activeProject.value = null
        _openTabs.value = emptyList()
        _activeTabPath.value = null
    }

    fun navigateToSubPath(subPath: String) {
        val project = _activeProject.value ?: return
        viewModelScope.launch {
            _currentSubPath.value = subPath
            _projectFiles.value = projectRepo.listFiles(project, subPath)
        }
    }

    fun navigateUpDirectory() {
        val cur = _currentSubPath.value
        if (cur.isBlank()) return
        val parent = cur.substringBeforeLast('/', "")
        navigateToSubPath(parent)
    }

    suspend fun searchProjectFiles(query: String): List<ProjectFileItem> {
        val project = _activeProject.value ?: return emptyList()
        return projectRepo.searchFiles(project, query)
    }

    fun createFileOrFolder(name: String, isDirectory: Boolean) {
        val project = _activeProject.value ?: return
        viewModelScope.launch {
            val res = projectRepo.createFileOrFolder(project, _currentSubPath.value, name, isDirectory)
            res.onSuccess { item ->
                _projectFiles.value = projectRepo.listFiles(project, _currentSubPath.value)
                if (!item.isDirectory && isTextEditable(item.extension)) {
                    openFileInEditor(item)
                }
            }.onFailure {
                _toastEvents.tryEmit(it.message ?: "Failed to create item")
            }
        }
    }

    fun importFileIntoCurrentDir(uri: Uri) {
        val project = _activeProject.value ?: return
        viewModelScope.launch {
            val res = projectRepo.importFileIntoProject(project, _currentSubPath.value, uri)
            res.onSuccess {
                _projectFiles.value = projectRepo.listFiles(project, _currentSubPath.value)
                _toastEvents.tryEmit("Imported ${it.name}")
            }.onFailure {
                _toastEvents.tryEmit("Import failed: ${it.message}")
            }
        }
    }

    fun renameProjectFile(relativePath: String, newName: String) {
        val project = _activeProject.value ?: return
        viewModelScope.launch {
            projectRepo.renameFile(project, relativePath, newName)
                .onSuccess {
                    _projectFiles.value = projectRepo.listFiles(project, _currentSubPath.value)
                    val newRel = if (relativePath.contains('/')) {
                        relativePath.substringBeforeLast('/') + "/" + newName.trim()
                    } else newName.trim()
                    _openTabs.value = _openTabs.value.map {
                        if (it.relativePath == relativePath) it.copy(relativePath = newRel, name = newName.trim()) else it
                    }
                    if (_activeTabPath.value == relativePath) _activeTabPath.value = newRel
                }
                .onFailure { _toastEvents.tryEmit(it.message ?: "Rename failed") }
        }
    }

    fun deleteProjectFile(relativePath: String) {
        val project = _activeProject.value ?: return
        viewModelScope.launch {
            projectRepo.deleteFile(project, relativePath)
            closeTab(relativePath)
            _projectFiles.value = projectRepo.listFiles(project, _currentSubPath.value)
        }
    }

    fun openFileInEditor(item: ProjectFileItem) {
        if (item.isDirectory) {
            navigateToSubPath(item.relativePath)
            return
        }
        val project = _activeProject.value ?: return
        val existing = _openTabs.value.firstOrNull { it.relativePath == item.relativePath }
        if (existing != null) {
            _activeTabPath.value = existing.relativePath
            return
        }
        viewModelScope.launch {
            val text = projectRepo.readTextFile(project, item.relativePath)
            val tab = OpenFileTab(
                relativePath = item.relativePath,
                name = item.name,
                content = text,
                savedContent = text
            )
            _openTabs.value = _openTabs.value + tab
            _activeTabPath.value = tab.relativePath
        }
    }

    fun selectTab(relativePath: String) {
        _activeTabPath.value = relativePath
    }

    fun closeTab(relativePath: String) {
        val remaining = _openTabs.value.filterNot { it.relativePath == relativePath }
        _openTabs.value = remaining
        if (_activeTabPath.value == relativePath) {
            _activeTabPath.value = remaining.lastOrNull()?.relativePath
        }
    }

    fun closeOtherTabs(keepPath: String) {
        _openTabs.value = _openTabs.value.filter { it.relativePath == keepPath }
        _activeTabPath.value = keepPath
    }

    fun closeAllTabs() {
        _openTabs.value = emptyList()
        _activeTabPath.value = null
    }

    fun updateActiveTabText(newText: String, newCursor: Int) {
        val activePath = _activeTabPath.value ?: return
        _openTabs.value = _openTabs.value.map { tab ->
            if (tab.relativePath != activePath) return@map tab
            val (line, col) = computeLineCol(newText, newCursor)
            val shouldPushUndo = newText != tab.content
            val nextUndo = if (shouldPushUndo) {
                (tab.undoStack + EditorSnapshot(tab.content, tab.cursorIndex)).takeLast(40)
            } else tab.undoStack
            val nextRedo = if (shouldPushUndo) emptyList() else tab.redoStack
            tab.copy(
                content = newText,
                cursorIndex = newCursor.coerceIn(0, newText.length),
                cursorLine = line,
                cursorColumn = col,
                undoStack = nextUndo,
                redoStack = nextRedo
            )
        }
    }

    fun updateActiveCursorOnly(cursorIndex: Int) {
        val activePath = _activeTabPath.value ?: return
        _openTabs.value = _openTabs.value.map { tab ->
            if (tab.relativePath != activePath) return@map tab
            val clamped = cursorIndex.coerceIn(0, tab.content.length)
            val (line, col) = computeLineCol(tab.content, clamped)
            tab.copy(cursorIndex = clamped, cursorLine = line, cursorColumn = col)
        }
    }

    fun undoActiveTab() {
        val activePath = _activeTabPath.value ?: return
        _openTabs.value = _openTabs.value.map { tab ->
            if (tab.relativePath != activePath || tab.undoStack.isEmpty()) return@map tab
            val prev = tab.undoStack.last()
            val (line, col) = computeLineCol(prev.text, prev.cursorIndex)
            tab.copy(
                content = prev.text,
                cursorIndex = prev.cursorIndex.coerceIn(0, prev.text.length),
                cursorLine = line,
                cursorColumn = col,
                undoStack = tab.undoStack.dropLast(1),
                redoStack = (tab.redoStack + EditorSnapshot(tab.content, tab.cursorIndex)).takeLast(40)
            )
        }
    }

    fun redoActiveTab() {
        val activePath = _activeTabPath.value ?: return
        _openTabs.value = _openTabs.value.map { tab ->
            if (tab.relativePath != activePath || tab.redoStack.isEmpty()) return@map tab
            val next = tab.redoStack.last()
            val (line, col) = computeLineCol(next.text, next.cursorIndex)
            tab.copy(
                content = next.text,
                cursorIndex = next.cursorIndex.coerceIn(0, next.text.length),
                cursorLine = line,
                cursorColumn = col,
                undoStack = (tab.undoStack + EditorSnapshot(tab.content, tab.cursorIndex)).takeLast(40),
                redoStack = tab.redoStack.dropLast(1)
            )
        }
    }

    fun saveActiveFile(onSaved: (() -> Unit)? = null) {
        val project = _activeProject.value ?: return
        val active = _openTabs.value.firstOrNull { it.relativePath == _activeTabPath.value } ?: return
        viewModelScope.launch {
            projectRepo.writeTextFile(project, active.relativePath, active.content)
            _openTabs.value = _openTabs.value.map {
                if (it.relativePath == active.relativePath) it.copy(savedContent = it.content) else it
            }
            _toastEvents.tryEmit("Saved ${active.name}")
            onSaved?.invoke()
        }
    }

    fun saveAllOpenFiles(onComplete: () -> Unit = {}) {
        val project = _activeProject.value ?: return
        viewModelScope.launch {
            _openTabs.value.filter { it.isDirty }.forEach { tab ->
                projectRepo.writeTextFile(project, tab.relativePath, tab.content)
            }
            _openTabs.value = _openTabs.value.map { it.copy(savedContent = it.content) }
            onComplete()
        }
    }

    fun formatActiveFile() {
        val active = _openTabs.value.firstOrNull { it.relativePath == _activeTabPath.value } ?: return
        val ext = active.name.substringAfterLast('.', "")
        val formatted = CodeFormatter.format(active.content, ext)
        if (formatted != active.content) {
            updateActiveTabText(formatted, 0)
        }
    }

    fun jumpToLine(lineNumber: Int) {
        val active = _openTabs.value.firstOrNull { it.relativePath == _activeTabPath.value } ?: return
        val lines = active.content.lines()
        val targetLine = lineNumber.coerceIn(1, lines.size.coerceAtLeast(1))
        var offset = 0
        for (i in 0 until targetLine - 1) {
            offset += lines[i].length + 1
        }
        updateActiveCursorOnly(offset)
    }

    fun replaceAllInActiveTab(find: String, replaceWith: String) {
        if (find.isEmpty()) return
        val active = _openTabs.value.firstOrNull { it.relativePath == _activeTabPath.value } ?: return
        val replaced = active.content.replace(find, replaceWith, ignoreCase = false)
        if (replaced != active.content) {
            updateActiveTabText(replaced, 0)
            _toastEvents.tryEmit("Replaced all occurrences")
        } else {
            _toastEvents.tryEmit("No matches found")
        }
    }

    fun insertAtCursor(snippet: String) {
        val active = _openTabs.value.firstOrNull { it.relativePath == _activeTabPath.value } ?: return
        val pos = active.cursorIndex.coerceIn(0, active.content.length)
        val nextText = active.content.substring(0, pos) + snippet + active.content.substring(pos)
        updateActiveTabText(nextText, pos + snippet.length)
    }

    fun initializeDatabase() {
        val project = _activeProject.value ?: return
        viewModelScope.launch {
            projectRepo.initializeDatabase(project.id)
                .onSuccess {
                    _activeProject.value = projectRepo.getProject(project.id)
                    _projectFiles.value = projectRepo.listFiles(project, _currentSubPath.value)
                    _toastEvents.tryEmit("SQLite database & db_config.php initialized!")
                }
                .onFailure {
                    _toastEvents.tryEmit("Database init failed: ${it.message}")
                }
        }
    }

    fun refreshGitStatus() {
        val project = _activeProject.value ?: return
        viewModelScope.launch {
            _gitStatus.value = gitManager.getStatus(projectRepo.getProjectDir(project))
        }
    }

    fun initGitRepo() {
        val project = _activeProject.value ?: return
        viewModelScope.launch {
            gitManager.initRepository(projectRepo.getProjectDir(project))
                .onSuccess {
                    refreshGitStatus()
                    _toastEvents.tryEmit("Git repository initialized")
                }
                .onFailure { _toastEvents.tryEmit("Git init failed: ${it.message}") }
        }
    }

    fun commitGitChanges(message: String) {
        val project = _activeProject.value ?: return
        viewModelScope.launch {
            val user = settings.value.githubUsername.ifBlank { "WebForge Developer" }
            gitManager.stageAllAndCommit(projectRepo.getProjectDir(project), message, user)
                .onSuccess {
                    refreshGitStatus()
                    _toastEvents.tryEmit("Committed changes")
                }
                .onFailure { _toastEvents.tryEmit("Commit failed: ${it.message}") }
        }
    }

    fun createGitBranch(branch: String) {
        val project = _activeProject.value ?: return
        viewModelScope.launch {
            gitManager.createBranch(projectRepo.getProjectDir(project), branch)
                .onSuccess {
                    refreshGitStatus()
                    _toastEvents.tryEmit("Switched to branch $branch")
                }
                .onFailure { _toastEvents.tryEmit("Branch failed: ${it.message}") }
        }
    }

    fun pullGit() {
        val project = _activeProject.value ?: return
        viewModelScope.launch {
            val s = settings.value
            gitManager.pull(projectRepo.getProjectDir(project), s.githubUsername, s.githubToken)
                .onSuccess { msg ->
                    _projectFiles.value = projectRepo.listFiles(project, _currentSubPath.value)
                    refreshGitStatus()
                    _toastEvents.tryEmit(msg)
                }
                .onFailure { _toastEvents.tryEmit("Pull failed: ${it.message}") }
        }
    }

    fun pushGit() {
        val project = _activeProject.value ?: return
        viewModelScope.launch {
            val s = settings.value
            gitManager.push(projectRepo.getProjectDir(project), s.githubUsername, s.githubToken)
                .onSuccess { msg ->
                    refreshGitStatus()
                    _toastEvents.tryEmit(msg)
                }
                .onFailure { _toastEvents.tryEmit("Push failed: ${it.message}") }
        }
    }

    fun exportProjectZipForShare(onReady: (File) -> Unit) {
        val project = _activeProject.value ?: return
        viewModelScope.launch {
            saveAllOpenFiles()
            projectRepo.exportProjectToZip(project)
                .onSuccess { file -> onReady(file) }
                .onFailure { _toastEvents.tryEmit("Export failed: ${it.message}") }
        }
    }

    fun exportProjectZipToUri(uri: Uri) {
        val project = _activeProject.value ?: return
        viewModelScope.launch {
            saveAllOpenFiles()
            projectRepo.exportProjectToUri(project, uri)
                .onSuccess { _toastEvents.tryEmit("Saved compressed ZIP successfully!") }
                .onFailure { _toastEvents.tryEmit("Save failed: ${it.message}") }
        }
    }

    fun updateSymbolsBar(symbols: String) {
        viewModelScope.launch { settingsRepo.updateSymbolsBar(symbols) }
    }

    fun updateDebugConsoleMode(mode: DebugConsoleMode) {
        viewModelScope.launch { settingsRepo.updateDebugConsoleMode(mode) }
    }

    fun updatePhpServerConfig(autoStart: Boolean, port: Int, allowLan: Boolean) {
        viewModelScope.launch { settingsRepo.updatePhpServerConfig(autoStart, port, allowLan) }
    }

    fun updateDarkThemeMode(mode: DarkThemeMode) {
        viewModelScope.launch { settingsRepo.updateDarkThemeMode(mode) }
    }

    fun updateLanguage(language: AppLanguage) {
        viewModelScope.launch { settingsRepo.updateLanguage(language) }
    }

    fun updateAiOperatorConfig(operator: AiOperator, apiKey: String, model: String, baseUrl: String) {
        viewModelScope.launch {
            settingsRepo.updateAiOperatorConfig(operator, apiKey, model, baseUrl)
            _toastEvents.tryEmit("${operator.displayName} configuration saved")
        }
    }

    fun addCustomAiModel(operator: AiOperator, modelId: String) {
        val clean = modelId.trim()
        if (clean.isEmpty()) return
        viewModelScope.launch {
            settingsRepo.addCustomAiModel(operator, clean, selectNow = true)
            _toastEvents.tryEmit("Custom model '$clean' selected")
        }
    }

    fun removeCustomAiModel(operator: AiOperator, modelId: String) {
        viewModelScope.launch {
            settingsRepo.removeCustomAiModel(operator, modelId)
            _toastEvents.tryEmit("Removed custom model '$modelId'")
        }
    }

    fun updateAutoSwitchAiProvider(enabled: Boolean) {
        viewModelScope.launch {
            settingsRepo.updateAutoSwitchAiProvider(enabled)
        }
    }

    fun testAiOperatorConnection(
        operator: AiOperator,
        apiKey: String,
        model: String,
        baseUrl: String,
        onResult: (Result<String>) -> Unit
    ) {
        viewModelScope.launch {
            val profile = AiProviderProfile(
                apiKey = apiKey.trim(),
                model = model.trim().ifBlank { operator.defaultModel },
                baseUrl = baseUrl.trim().ifBlank { operator.defaultBaseUrl }
            )
            val res = aiClient.testConnection(operator, profile)
            onResult(res)
        }
    }

    fun discardGitFile(relativePath: String) {
        val project = _activeProject.value ?: return
        viewModelScope.launch {
            gitManager.discardFileChanges(projectRepo.getProjectDir(project), relativePath)
                .onSuccess {
                    val file = File(projectRepo.getProjectDir(project), relativePath)
                    if (file.exists()) {
                        syncOpenFileFromAgent(relativePath, file.readText())
                    } else {
                        closeTab(relativePath)
                    }
                    _projectFiles.value = projectRepo.listFiles(project, _currentSubPath.value)
                    refreshGitStatus()
                    _toastEvents.tryEmit("Discarded changes in $relativePath")
                }
                .onFailure {
                    _toastEvents.tryEmit("Discard failed: ${it.message}")
                }
        }
    }

    fun requestOpenAgentSheet() {
        _openAgentSheetSignal.value = true
    }

    fun consumeOpenAgentSheetSignal() {
        _openAgentSheetSignal.value = false
    }

    fun runAntigravityTask(prompt: String, recentErrors: List<String> = emptyList()) {
        val project = _activeProject.value ?: return
        val cleanPrompt = prompt.trim()
        if (cleanPrompt.isBlank()) return
        val currentSettings = settings.value
        val activeTab = _openTabs.value.firstOrNull { it.relativePath == _activeTabPath.value }

        agentJob?.cancel()
        agentJob = viewModelScope.launch {
            saveAllOpenFiles()
            antigravityAgent.runTask(
                project = project,
                userPrompt = cleanPrompt,
                activeFilePath = activeTab?.relativePath,
                activeFileContent = activeTab?.content,
                recentErrors = recentErrors,
                operator = currentSettings.selectedAiOperator,
                profile = currentSettings.activeAiProfile,
                allProfiles = currentSettings.aiProfiles,
                autoSwitchProvider = currentSettings.autoSwitchAiProvider,
                onEnsureServerStarted = { startServerForActiveProject() },
                onSyncOpenFile = { relPath, newContent ->
                    syncOpenFileFromAgent(relPath, newContent)
                },
                onProjectMutated = {
                    val refreshed = projectRepo.getProject(project.id)
                    if (refreshed != null && _activeProject.value?.id == project.id) {
                        _activeProject.value = refreshed
                    }
                    _projectFiles.value = projectRepo.listFiles(project, _currentSubPath.value)
                    refreshGitStatus()
                }
            )
        }
    }

    fun stopAntigravityTask() {
        agentJob?.cancel()
        agentJob = null
        _toastEvents.tryEmit("Antigravity AI stopped")
    }

    fun revertAgentChanges() {
        val project = _activeProject.value ?: return
        viewModelScope.launch {
            antigravityAgent.revertLastRun(
                project = project,
                onSyncOpenFile = { relPath, newContent ->
                    syncOpenFileFromAgent(relPath, newContent)
                },
                onProjectMutated = {
                    _projectFiles.value = projectRepo.listFiles(project, _currentSubPath.value)
                }
            )
            _toastEvents.tryEmit("Reverted changes to pre-run snapshot")
        }
    }

    fun clearAgentSession() {
        agentJob?.cancel()
        antigravityAgent.clearSession()
    }

    fun openFileByRelativePath(relativePath: String) {
        val project = _activeProject.value ?: return
        val cleanPath = relativePath.trimStart('/')
        val existing = _openTabs.value.firstOrNull { it.relativePath == cleanPath }
        if (existing != null) {
            _activeTabPath.value = existing.relativePath
            return
        }
        viewModelScope.launch {
            val file = File(projectRepo.getProjectDir(project), cleanPath)
            if (file.exists() && file.isFile) {
                val text = projectRepo.readTextFile(project, cleanPath)
                val tab = OpenFileTab(
                    relativePath = cleanPath,
                    name = file.name,
                    content = text,
                    savedContent = text
                )
                _openTabs.value = _openTabs.value + tab
                _activeTabPath.value = tab.relativePath
            }
        }
    }

    private fun syncOpenFileFromAgent(relativePath: String, newContent: String?) {
        if (newContent == null) {
            closeTab(relativePath)
            return
        }
        val existsInTabs = _openTabs.value.any { it.relativePath == relativePath }
        if (existsInTabs) {
            _openTabs.value = _openTabs.value.map { tab ->
                if (tab.relativePath == relativePath) {
                    tab.copy(
                        content = newContent,
                        savedContent = newContent,
                        cursorIndex = 0,
                        cursorLine = 1,
                        cursorColumn = 1
                    )
                } else tab
            }
            _activeTabPath.value = relativePath
        } else {
            val name = relativePath.substringAfterLast('/')
            if (isTextEditable(name.substringAfterLast('.', ""))) {
                val tab = OpenFileTab(
                    relativePath = relativePath,
                    name = name,
                    content = newContent,
                    savedContent = newContent
                )
                _openTabs.value = _openTabs.value + tab
                _activeTabPath.value = tab.relativePath
            }
        }
    }

    fun saveGitHubCredentials(username: String, token: String) {
        viewModelScope.launch {
            settingsRepo.updateGitHubCredentials(username, token)
            _toastEvents.tryEmit("GitHub credentials saved")
        }
    }

    fun clearWebViewCache() {
        runCatching {
            WebView(getApplication()).apply {
                clearCache(true)
                clearHistory()
                destroy()
            }
            CookieManager.getInstance().removeAllCookies(null)
            WebStorage.getInstance().deleteAllData()
        }
        _networkLogs.value = emptyList()
        _toastEvents.tryEmit("WebView cache, cookies, and storage cleared")
    }

    fun clearNetworkLogs() {
        _networkLogs.value = emptyList()
    }

    fun isTextEditable(ext: String): Boolean = ext.lowercase() in setOf(
        "html", "htm", "css", "js", "mjs", "ts", "php", "json", "xml", "svg", "md", "txt", "sql", "env", "htaccess", ""
    )

    private fun computeLineCol(text: String, cursor: Int): Pair<Int, Int> {
        val safeCursor = cursor.coerceIn(0, text.length)
        var line = 1
        var col = 1
        for (i in 0 until safeCursor) {
            if (text[i] == '\n') {
                line++
                col = 1
            } else {
                col++
            }
        }
        return line to col
    }

    override fun onCleared() {
        super.onCleared()
        agentJob?.cancel()
        webServer.stop()
    }
}
