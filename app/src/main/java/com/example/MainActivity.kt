package com.example

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.example.model.ScreenRoute
import com.example.ui.screens.AboutScreen
import com.example.ui.screens.DocumentationScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.PreviewScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.WorkspaceScreen
import com.example.ui.theme.WebForgeTheme
import com.example.viewmodel.WebForgeViewModel
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            WebForgeApp()
        }
    }
}

@Composable
fun WebForgeApp(vm: WebForgeViewModel = viewModel()) {
    val settings by vm.settings.collectAsStateWithLifecycle()
    val projects by vm.projects.collectAsStateWithLifecycle()
    val activeProject by vm.activeProject.collectAsStateWithLifecycle()
    val currentSubPath by vm.currentSubPath.collectAsStateWithLifecycle()
    val projectFiles by vm.projectFiles.collectAsStateWithLifecycle()
    val openTabs by vm.openTabs.collectAsStateWithLifecycle()
    val activeTabPath by vm.activeTabPath.collectAsStateWithLifecycle()
    val serverState by vm.serverState.collectAsStateWithLifecycle()
    val gitStatus by vm.gitStatus.collectAsStateWithLifecycle()
    val networkLogs by vm.networkLogs.collectAsStateWithLifecycle()
    val agentState by vm.agentState.collectAsStateWithLifecycle()
    val openAgentSheetSignal by vm.openAgentSheetSignal.collectAsStateWithLifecycle()
    val cloneProgress by vm.cloneProgress.collectAsStateWithLifecycle()

    val navController = rememberNavController()
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val context = androidx.compose.ui.platform.LocalContext.current

    LaunchedEffect(Unit) {
        vm.toastEvents.collect { msg ->
            snackbarHostState.showSnackbar(msg)
        }
    }

    WebForgeTheme(darkThemeMode = settings.darkThemeMode) {
        Box(modifier = Modifier.fillMaxSize()) {
            NavHost(
                navController = navController,
                startDestination = ScreenRoute.Home
            ) {
                composable<ScreenRoute.Home> {
                    HomeScreen(
                        projects = projects,
                        language = settings.language,
                        githubUsername = settings.githubUsername,
                        githubToken = settings.githubToken,
                        cloneProgress = cloneProgress,
                        onOpenProject = { proj ->
                            vm.openProject(proj.id)
                            navController.navigate(ScreenRoute.Workspace(proj.id, openManagerOnStart = true))
                        },
                        onCreateProject = { name, template, iconUri ->
                            vm.createProject(name, template, iconUri) { created ->
                                vm.openProject(created.id)
                                navController.navigate(ScreenRoute.Workspace(created.id, openManagerOnStart = true))
                            }
                        },
                        onCreateProjectWithAi = { name, template, iconUri, aiPrompt ->
                            vm.createProjectWithAi(name, template, iconUri, aiPrompt) { created ->
                                navController.navigate(
                                    ScreenRoute.Workspace(
                                        projectId = created.id,
                                        openManagerOnStart = false,
                                        openAgentOnStart = true
                                    )
                                )
                            }
                        },
                        onImportZip = { uri, name ->
                            vm.importZipProject(uri, name) { imported ->
                                vm.openProject(imported.id)
                                navController.navigate(ScreenRoute.Workspace(imported.id, openManagerOnStart = true))
                            }
                        },
                        onCloneGit = { remote, dir, branch, user, pass ->
                            vm.cloneGitRepository(remote, dir, branch, user, pass) { cloned ->
                                vm.openProject(cloned.id)
                                navController.navigate(ScreenRoute.Workspace(cloned.id, openManagerOnStart = true))
                            }
                        },
                        onSaveGitHubCredentials = vm::saveGitHubCredentials,
                        onRenameProject = vm::renameProject,
                        onDeleteProject = vm::deleteProject,
                        onNavigateSettings = { navController.navigate(ScreenRoute.Settings) },
                        onNavigateAbout = { navController.navigate(ScreenRoute.About) }
                    )
                }

                composable<ScreenRoute.Workspace> { backStackEntry ->
                    val route = backStackEntry.toRoute<ScreenRoute.Workspace>()
                    val project = activeProject
                    LaunchedEffect(route.projectId) {
                        if (activeProject?.id != route.projectId) {
                            vm.openProject(route.projectId)
                        }
                    }
                    if (project != null) {
                        WorkspaceScreen(
                            project = project,
                            settings = settings,
                            serverState = serverState,
                            currentSubPath = currentSubPath,
                            projectFiles = projectFiles,
                            openTabs = openTabs,
                            activeTabPath = activeTabPath,
                            gitStatus = gitStatus,
                            agentState = agentState,
                            openAgentSheetSignal = openAgentSheetSignal || route.openAgentOnStart,
                            initialShowManager = route.openManagerOnStart,
                            onConsumeOpenAgentSheetSignal = vm::consumeOpenAgentSheetSignal,
                            onRunAgentTask = { prompt -> vm.runAntigravityTask(prompt) },
                            onStopAgentTask = vm::stopAntigravityTask,
                            onClearAgentSession = vm::clearAgentSession,
                            onRevertAgentChanges = vm::revertAgentChanges,
                            onOpenFileByPath = vm::openFileByRelativePath,
                            onSaveAiOperatorConfig = vm::updateAiOperatorConfig,
                            onAddCustomAiModel = vm::addCustomAiModel,
                            onRemoveCustomAiModel = vm::removeCustomAiModel,
                            onUpdateAutoSwitchAi = vm::updateAutoSwitchAiProvider,
                            onTestAiConnection = vm::testAiOperatorConnection,
                            onExitProject = {
                                vm.closeProject()
                                navController.popBackStack(ScreenRoute.Home, inclusive = false)
                            },
                            onRunPreview = {
                                vm.saveAllOpenFiles {
                                    val srv = vm.startServerForActiveProject() ?: serverState
                                    val activeName = openTabs.firstOrNull { it.relativePath == activeTabPath }?.relativePath
                                    val targetPath = if (activeName != null && (activeName.endsWith(".html") || activeName.endsWith(".php"))) {
                                        activeName
                                    } else {
                                        ""
                                    }
                                    val previewUrl = "${srv.localUrl}$targetPath"
                                    navController.navigate(
                                        ScreenRoute.Preview(
                                            projectId = project.id,
                                            url = previewUrl,
                                            title = project.name
                                        )
                                    )
                                }
                            },
                            onStartServer = { vm.startServerForActiveProject() },
                            onInitializeDatabase = vm::initializeDatabase,
                            onSelectTab = vm::selectTab,
                            onCloseTab = vm::closeTab,
                            onCloseOtherTabs = vm::closeOtherTabs,
                            onCloseAllTabs = vm::closeAllTabs,
                            onTextChange = vm::updateActiveTabText,
                            onCursorChange = vm::updateActiveCursorOnly,
                            onUndo = vm::undoActiveTab,
                            onRedo = vm::redoActiveTab,
                            onSave = { vm.saveActiveFile() },
                            onFormat = vm::formatActiveFile,
                            onJumpToLine = vm::jumpToLine,
                            onReplaceAll = vm::replaceAllInActiveTab,
                            onInsertSnippet = vm::insertAtCursor,
                            onOpenDocs = { navController.navigate(ScreenRoute.Documentation) },
                            onNavigateSubPath = vm::navigateToSubPath,
                            onNavigateUpDir = vm::navigateUpDirectory,
                            onSearchFiles = vm::searchProjectFiles,
                            onCreateFileOrFolder = vm::createFileOrFolder,
                            onImportFile = vm::importFileIntoCurrentDir,
                            onRenameFile = vm::renameProjectFile,
                            onDeleteFile = vm::deleteProjectFile,
                            onOpenFile = vm::openFileInEditor,
                            onShareZip = {
                                vm.exportProjectZipForShare { zipFile ->
                                    val uri = FileProvider.getUriForFile(
                                        context,
                                        "${context.packageName}.fileprovider",
                                        zipFile
                                    )
                                    val intent = Intent(Intent.ACTION_SEND).apply {
                                        type = "application/zip"
                                        putExtra(Intent.EXTRA_STREAM, uri)
                                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                    }
                                    context.startActivity(Intent.createChooser(intent, "Share ${project.name}.zip"))
                                }
                            },
                            onSaveZipToUri = vm::exportProjectZipToUri,
                            onInitGit = vm::initGitRepo,
                            onCommitGit = vm::commitGitChanges,
                            onCreateGitBranch = vm::createGitBranch,
                            onPullGit = vm::pullGit,
                            onPushGit = vm::pushGit,
                            onRefreshGit = vm::refreshGitStatus,
                            onDiscardGitFile = vm::discardGitFile,
                            onSaveGitHubCredentials = vm::saveGitHubCredentials,
                            onShowMessage = { msg ->
                                scope.launch { snackbarHostState.showSnackbar(msg) }
                            }
                        )
                    }
                }

                composable<ScreenRoute.Preview> { backStackEntry ->
                    val route = backStackEntry.toRoute<ScreenRoute.Preview>()
                    PreviewScreen(
                        initialTitle = route.title,
                        initialUrl = route.url,
                        projectIconPath = activeProject?.iconPath,
                        debugConsoleMode = settings.debugConsoleMode,
                        networkLogs = networkLogs,
                        onClearNetworkLogs = vm::clearNetworkLogs,
                        onAutoFixWithAi = { capturedErrors ->
                            vm.requestOpenAgentSheet()
                            navController.popBackStack()
                            val fixPrompt = if (capturedErrors.isNotEmpty()) {
                                "Fix all captured runtime console/HTTP errors, host the updated app, and run browser tests until 0 errors remain."
                            } else {
                                "Inspect the hosted page for any layout, console, or PHP issues, fix them if any, and verify via browser test."
                            }
                            vm.runAntigravityTask(fixPrompt, capturedErrors)
                        },
                        onClose = { navController.popBackStack() }
                    )
                }

                composable<ScreenRoute.Settings> {
                    SettingsScreen(
                        settings = settings,
                        onBack = { navController.popBackStack() },
                        onUpdateSymbolsBar = vm::updateSymbolsBar,
                        onUpdateDebugConsoleMode = vm::updateDebugConsoleMode,
                        onClearWebViewCache = vm::clearWebViewCache,
                        onUpdatePhpServerConfig = vm::updatePhpServerConfig,
                        onUpdateDarkThemeMode = vm::updateDarkThemeMode,
                        onUpdateLanguage = vm::updateLanguage,
                        onUpdateAiOperatorConfig = vm::updateAiOperatorConfig,
                        onAddCustomAiModel = vm::addCustomAiModel,
                        onRemoveCustomAiModel = vm::removeCustomAiModel,
                        onUpdateAutoSwitchAiProvider = vm::updateAutoSwitchAiProvider,
                        onTestAiConnection = vm::testAiOperatorConnection
                    )
                }

                composable<ScreenRoute.About> {
                    AboutScreen(
                        onBack = { navController.popBackStack() },
                        onOpenDocs = { navController.navigate(ScreenRoute.Documentation) }
                    )
                }

                composable<ScreenRoute.Documentation> {
                    DocumentationScreen(onBack = { navController.popBackStack() })
                }
            }

            SnackbarHost(
                hostState = snackbarHostState,
                modifier = Modifier
                    .align(androidx.compose.ui.Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(bottom = 16.dp)
            )
        }
    }
}
