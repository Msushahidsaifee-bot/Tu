package com.example.ai

import com.example.data.ProjectRepository
import com.example.model.AgentChangeType
import com.example.model.AgentFileChange
import com.example.model.AgentSessionState
import com.example.model.AgentStepLog
import com.example.model.AgentStepStatus
import com.example.model.AiOperator
import com.example.model.AiProviderProfile
import com.example.model.BrowserTestReport
import com.example.model.WebProject
import com.example.server.ServerState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONObject
import java.io.File
import java.util.concurrent.atomic.AtomicLong

class AntigravityAgent(
    private val projectRepo: ProjectRepository,
    private val providerClient: AiProviderClient,
    private val browserTester: HeadlessBrowserTester
) {
    private val stepIdGen = AtomicLong(1)
    private val _state = MutableStateFlow(AgentSessionState())
    val state: StateFlow<AgentSessionState> = _state.asStateFlow()

    // Snapshot of text files before last run: relativePath -> original text (null = didn't exist)
    private var preRunSnapshot: Map<String, String?> = emptyMap()
    private var snapshotProjectId: String? = null

    fun clearSession() {
        preRunSnapshot = emptyMap()
        snapshotProjectId = null
        _state.value = AgentSessionState()
    }

    suspend fun runTask(
        project: WebProject,
        userPrompt: String,
        activeFilePath: String?,
        activeFileContent: String?,
        recentErrors: List<String>,
        operator: AiOperator,
        profile: AiProviderProfile,
        onEnsureServerStarted: () -> ServerState?,
        onSyncOpenFile: suspend (relativePath: String, newContent: String?) -> Unit,
        onProjectMutated: suspend () -> Unit
    ) {
        val projectDir = projectRepo.getProjectDir(project)
        val snapshot = captureTextSnapshot(projectDir)
        preRunSnapshot = snapshot
        snapshotProjectId = project.id

        val steps = mutableListOf<AgentStepLog>()
        val changes = linkedMapOf<String, AgentFileChange>()
        var hostedUrl: String? = null
        var lastReport: BrowserTestReport? = null
        var hadErrorPreviously = false

        fun updateUi(
            running: Boolean = true,
            label: String = "",
            summary: String? = null,
            error: String? = null
        ) {
            _state.value = AgentSessionState(
                isRunning = running,
                userPrompt = userPrompt,
                activeStatusLabel = label,
                steps = steps.toList(),
                changedFiles = changes.values.toList(),
                hostedUrl = hostedUrl,
                lastTestReport = lastReport,
                finalSummary = summary,
                errorMessage = error,
                canRevert = preRunSnapshot.isNotEmpty() && changes.isNotEmpty()
            )
        }

        fun addStep(tool: String, title: String, detail: String = "", status: AgentStepStatus = AgentStepStatus.RUNNING): Long {
            val id = stepIdGen.getAndIncrement()
            steps.add(AgentStepLog(id, tool, title, detail, status))
            updateUi(running = true, label = title)
            return id
        }

        fun finishStep(id: Long, status: AgentStepStatus, detail: String? = null) {
            val idx = steps.indexOfFirst { it.id == id }
            if (idx >= 0) {
                val old = steps[idx]
                steps[idx] = old.copy(status = status, detail = detail ?: old.detail)
                updateUi(running = true, label = old.title)
            }
        }

        updateUi(running = true, label = "Analyzing project with ${operator.displayName}...")

        val initialTree = listAllRelativeFiles(projectDir)
        val initialContext = buildString {
            appendLine("Project Name: ${project.name}")
            appendLine("Files in project: ${if (initialTree.isEmpty()) "(empty)" else initialTree.joinToString(", ")}")
            if (!activeFilePath.isNullOrBlank()) {
                appendLine("Currently open editor file: $activeFilePath")
                appendLine("--- BEGIN $activeFilePath ---")
                appendLine(activeFileContent.orEmpty().take(6000))
                appendLine("--- END $activeFilePath ---")
            }
            if (recentErrors.isNotEmpty()) {
                appendLine("Captured runtime/console errors to fix:")
                recentErrors.forEach { appendLine("- $it") }
            }
            appendLine("\nUser Goal: $userPrompt")
        }

        val history = mutableListOf(AiChatMessage("user", initialContext))

        try {
            val maxIterations = 12
            for (turn in 1..maxIterations) {
                val thinkId = addStep("think", "Thinking (${operator.displayName} • ${profile.model})", "")
                val rawResponse = providerClient.complete(
                    operator = operator,
                    profile = profile,
                    systemPrompt = SYSTEM_PROMPT,
                    messages = history
                ).getOrElse { err ->
                    finishStep(thinkId, AgentStepStatus.ERROR, err.message)
                    updateUi(running = false, label = "Failed", error = err.message ?: "AI call failed")
                    return
                }
                finishStep(thinkId, AgentStepStatus.DONE)

                history.add(AiChatMessage("assistant", rawResponse))
                val cmd = parseActionJson(rawResponse)
                if (cmd == null) {
                    val errMsg = "Model returned non-JSON output. Retrying structured action..."
                    history.add(AiChatMessage("user", "ERROR: Return ONLY a single valid JSON object matching the schema."))
                    continue
                }

                val action = cmd.optString("action").lowercase()
                val relPath = cmd.optString("path").trimStart('/').replace("..", "")

                when (action) {
                    "list_files" -> {
                        val sId = addStep("list_files", "List project files")
                        val tree = listAllRelativeFiles(projectDir)
                        val result = if (tree.isEmpty()) "(empty project)" else tree.joinToString("\n")
                        finishStep(sId, AgentStepStatus.DONE, "${tree.size} files")
                        history.add(AiChatMessage("user", "TOOL_RESULT list_files:\n$result"))
                    }

                    "read_file" -> {
                        val sId = addStep("read_file", "Read $relPath")
                        val file = File(projectDir, relPath)
                        val result = if (file.exists() && file.isFile) {
                            file.readText().take(12_000)
                        } else {
                            "ERROR: File not found: $relPath"
                        }
                        val status = if (result.startsWith("ERROR:")) AgentStepStatus.ERROR else AgentStepStatus.DONE
                        finishStep(sId, status, "${result.lines().size} lines")
                        history.add(AiChatMessage("user", "TOOL_RESULT read_file ($relPath):\n$result"))
                    }

                    "write_file" -> {
                        val content = cmd.optString("content")
                        val file = File(projectDir, relPath)
                        val existed = file.exists()
                        val sId = addStep("write_file", if (existed) "Update $relPath" else "Create $relPath")
                        file.parentFile?.mkdirs()
                        file.writeText(content)
                        changes[relPath] = AgentFileChange(
                            path = relPath,
                            type = if (existed) AgentChangeType.EDITED else AgentChangeType.CREATED,
                            summary = "${content.lines().size} lines"
                        )
                        onSyncOpenFile(relPath, content)
                        onProjectMutated()
                        finishStep(
                            sId,
                            if (hadErrorPreviously) AgentStepStatus.FIXED else AgentStepStatus.DONE,
                            "${content.lines().size} lines written"
                        )
                        history.add(AiChatMessage("user", "TOOL_RESULT write_file: Successfully wrote $relPath (${content.length} chars)."))
                    }

                    "edit_file" -> {
                        val find = cmd.optString("find")
                        val replace = cmd.optString("replace")
                        val sId = addStep("edit_file", "Edit $relPath")
                        val file = File(projectDir, relPath)
                        if (!file.exists() || !file.isFile) {
                            finishStep(sId, AgentStepStatus.ERROR, "File not found")
                            history.add(AiChatMessage("user", "TOOL_RESULT edit_file ERROR: $relPath does not exist. Use write_file instead."))
                        } else {
                            val current = file.readText()
                            if (find.isNotEmpty() && current.contains(find)) {
                                val updated = current.replaceFirst(find, replace)
                                file.writeText(updated)
                                changes[relPath] = AgentFileChange(
                                    path = relPath,
                                    type = AgentChangeType.EDITED,
                                    summary = "Patched code section"
                                )
                                onSyncOpenFile(relPath, updated)
                                onProjectMutated()
                                finishStep(
                                    sId,
                                    if (hadErrorPreviously) AgentStepStatus.FIXED else AgentStepStatus.DONE,
                                    "Patched $relPath"
                                )
                                history.add(AiChatMessage("user", "TOOL_RESULT edit_file: Successfully patched $relPath."))
                            } else {
                                finishStep(sId, AgentStepStatus.ERROR, "Target snippet not matched")
                                history.add(
                                    AiChatMessage(
                                        "user",
                                        "TOOL_RESULT edit_file ERROR: 'find' text not found in $relPath. Read the file or use write_file."
                                    )
                                )
                            }
                        }
                    }

                    "delete_file" -> {
                        val sId = addStep("delete_file", "Delete $relPath")
                        val file = File(projectDir, relPath)
                        if (file.exists()) {
                            file.deleteRecursively()
                            changes[relPath] = AgentFileChange(relPath, AgentChangeType.DELETED, "Removed")
                            onSyncOpenFile(relPath, null)
                            onProjectMutated()
                            finishStep(sId, AgentStepStatus.DONE)
                            history.add(AiChatMessage("user", "TOOL_RESULT delete_file: Deleted $relPath."))
                        } else {
                            finishStep(sId, AgentStepStatus.ERROR, "Not found")
                            history.add(AiChatMessage("user", "TOOL_RESULT delete_file ERROR: $relPath not found."))
                        }
                    }

                    "init_database" -> {
                        val sId = addStep("init_database", "Initialize SQLite Database")
                        val res = projectRepo.initializeDatabase(project.id)
                        onProjectMutated()
                        if (res.isSuccess) {
                            finishStep(sId, AgentStepStatus.DONE, "db/database.sqlite ready")
                            history.add(AiChatMessage("user", "TOOL_RESULT init_database: SQLite database db/database.sqlite and db_config.php initialized with sample 'items' table."))
                        } else {
                            finishStep(sId, AgentStepStatus.ERROR, res.exceptionOrNull()?.message)
                            history.add(AiChatMessage("user", "TOOL_RESULT init_database ERROR: ${res.exceptionOrNull()?.message}"))
                        }
                    }

                    "start_host_server" -> {
                        val sId = addStep("start_host_server", "Start Local Web & PHP Server")
                        val srv = onEnsureServerStarted()
                        if (srv != null && srv.isRunning) {
                            hostedUrl = srv.localUrl
                            finishStep(sId, AgentStepStatus.DONE, "${srv.localUrl} (LAN: ${srv.lanUrl})")
                            history.add(
                                AiChatMessage(
                                    "user",
                                    "TOOL_RESULT start_host_server: Server is live at ${srv.localUrl} and LAN ${srv.lanUrl}."
                                )
                            )
                        } else {
                            finishStep(sId, AgentStepStatus.ERROR, "Could not start server")
                            history.add(AiChatMessage("user", "TOOL_RESULT start_host_server ERROR: Failed to start server."))
                        }
                    }

                    "run_browser_test" -> {
                        val testPath = cmd.optString("test_path").ifBlank {
                            if (File(projectDir, "index.php").exists()) "index.php" else "index.html"
                        }.trimStart('/')
                        val sId = addStep("run_browser_test", "Run Browser & Error Test ($testPath)")
                        val srv = onEnsureServerStarted()
                        if (srv == null || !srv.isRunning) {
                            finishStep(sId, AgentStepStatus.ERROR, "Server unavailable")
                            history.add(AiChatMessage("user", "TOOL_RESULT run_browser_test ERROR: Local server is not running."))
                        } else {
                            hostedUrl = srv.localUrl
                            val fullUrl = "${srv.localUrl}$testPath"
                            val report = browserTester.testUrl(fullUrl)
                            lastReport = report
                            if (report.passed) {
                                finishStep(
                                    sId,
                                    AgentStepStatus.DONE,
                                    "HTTP ${report.httpStatus} • 0 console errors • Title: ${report.pageTitle}"
                                )
                            } else {
                                hadErrorPreviously = true
                                val errSummary = report.consoleErrors.firstOrNull() ?: "HTTP ${report.httpStatus}"
                                finishStep(sId, AgentStepStatus.ERROR, errSummary)
                            }
                            val reportMsg = buildString {
                                appendLine("TOOL_RESULT run_browser_test ($fullUrl):")
                                appendLine("passed: ${report.passed}")
                                appendLine("http_status: ${report.httpStatus}")
                                appendLine("php_error_detected: ${report.phpErrorDetected}")
                                appendLine("page_title: ${report.pageTitle}")
                                appendLine("console_errors (${report.consoleErrors.size}): ${report.consoleErrors.joinToString(" | ")}")
                                appendLine("console_logs: ${report.consoleLogs.take(5).joinToString(" | ")}")
                                appendLine("dom_text_preview: ${report.domPreview.take(400)}")
                                if (!report.passed) {
                                    appendLine("INSTRUCTION: Errors were detected! Fix the bug in the affected file(s) and run run_browser_test again to verify.")
                                }
                            }
                            history.add(AiChatMessage("user", reportMsg))
                        }
                    }

                    "finish" -> {
                        val summary = cmd.optString("summary").ifBlank { "Completed requested changes." }
                        val sId = addStep("finish", "Verified & Summarized Changes", status = AgentStepStatus.DONE)
                        finishStep(sId, AgentStepStatus.DONE, "${changes.size} file(s) changed")
                        updateUi(running = false, label = "Completed", summary = summary)
                        return
                    }

                    else -> {
                        history.add(AiChatMessage("user", "Unknown action '$action'. Use one of: list_files, read_file, write_file, edit_file, delete_file, init_database, start_host_server, run_browser_test, finish."))
                    }
                }
            }

            updateUi(
                running = false,
                label = "Completed",
                summary = buildFallbackSummary(changes.values.toList(), lastReport)
            )
        } catch (e: CancellationException) {
            updateUi(running = false, label = "Stopped", error = "Execution stopped by user")
            throw e
        } catch (t: Throwable) {
            updateUi(running = false, label = "Error", error = t.message ?: "Agent execution interrupted")
        }
    }

    suspend fun revertLastRun(
        project: WebProject,
        onSyncOpenFile: suspend (relativePath: String, newContent: String?) -> Unit,
        onProjectMutated: suspend () -> Unit
    ) {
        if (snapshotProjectId != project.id || preRunSnapshot.isEmpty()) return
        val projectDir = projectRepo.getProjectDir(project)

        // Delete any files created during the run
        val currentFiles = listAllRelativeFiles(projectDir)
        for (rel in currentFiles) {
            if (!preRunSnapshot.containsKey(rel)) {
                File(projectDir, rel).delete()
                onSyncOpenFile(rel, null)
            }
        }
        // Restore original files
        for ((rel, origText) in preRunSnapshot) {
            if (origText != null) {
                val f = File(projectDir, rel)
                f.parentFile?.mkdirs()
                f.writeText(origText)
                onSyncOpenFile(rel, origText)
            }
        }
        onProjectMutated()
        preRunSnapshot = emptyMap()
        _state.value = _state.value.copy(
            canRevert = false,
            finalSummary = (_state.value.finalSummary ?: "") + "\n\n(Changes reverted to pre-run snapshot.)"
        )
    }

    private fun captureTextSnapshot(root: File): Map<String, String?> {
        val map = linkedMapOf<String, String?>()
        root.walkTopDown()
            .onEnter { it.name != ".git" && it.name != "db" }
            .filter { it.isFile && it.length() < 256_000 }
            .forEach { f ->
                val ext = f.extension.lowercase()
                if (ext in setOf("html", "htm", "css", "js", "php", "json", "xml", "svg", "md", "txt", "sql")) {
                    val rel = f.relativeTo(root).path.replace(File.separatorChar, '/')
                    map[rel] = runCatching { f.readText() }.getOrNull()
                }
            }
        return map
    }

    private fun listAllRelativeFiles(root: File): List<String> {
        return root.walkTopDown()
            .onEnter { it.name != ".git" }
            .filter { it.isFile }
            .map { it.relativeTo(root).path.replace(File.separatorChar, '/') }
            .sorted()
            .toList()
    }

    private fun parseActionJson(raw: String): JSONObject? {
        val trimmed = raw.trim()
        runCatching { return JSONObject(trimmed) }
        val start = trimmed.indexOf('{')
        val end = trimmed.lastIndexOf('}')
        if (start >= 0 && end > start) {
            runCatching { return JSONObject(trimmed.substring(start, end + 1)) }
        }
        return null
    }

    private fun buildFallbackSummary(changes: List<AgentFileChange>, report: BrowserTestReport?): String {
        return buildString {
            appendLine("Completed agent workflow across ${changes.size} file(s):")
            changes.forEach { appendLine("• [${it.type.name}] ${it.path}") }
            if (report != null) {
                appendLine("\nBrowser Verification: HTTP ${report.httpStatus}, Console Errors: ${report.consoleErrors.size}")
            }
        }
    }

    companion object {
        private val SYSTEM_PROMPT = """
You are WebForge Antigravity AI, an autonomous full-stack web engineering agent running inside an Android mobile web IDE.
You can autonomously read, write, edit, and delete HTML/CSS/JS/PHP files, initialize a local SQLite database (with PDO support in PHP), start and host the local web/PHP server, run live headless browser tests to inspect HTTP status, PHP output, DOM, and JavaScript console errors, and automatically fix any bugs before summarizing your changes.

CRITICAL OUTPUT CONTRACT:
Respond with ONLY a single valid JSON object (no markdown fences, no commentary outside JSON):
{
  "thought": "short internal reasoning",
  "action": "list_files | read_file | write_file | edit_file | delete_file | init_database | start_host_server | run_browser_test | finish",
  "path": "relative/path/to/file.ext",
  "content": "full file content when action=write_file",
  "find": "exact substring to replace when action=edit_file",
  "replace": "replacement substring when action=edit_file",
  "test_path": "index.html or index.php when action=run_browser_test",
  "summary": "clear bulleted summary of everything built, tested, and fixed when action=finish"
}

WORKFLOW RULES:
1. Inspect existing files (`list_files` / `read_file`) before editing unfamiliar code.
2. When building or editing features, write clean, responsive, self-contained HTML/CSS/JS/PHP (do not rely on external CDNs unless necessary).
3. For PHP + Database apps, call `init_database` first and use `new PDO('sqlite:db/database.sqlite')`.
4. After making code edits, ALWAYS call `start_host_server` and `run_browser_test` to verify your changes live!
5. If `run_browser_test` reports any HTTP error, PHP error, or JS console error, immediately fix the root cause with `edit_file` or `write_file` and re-run `run_browser_test` until `passed: true`.
6. Only emit `finish` once tested and verified, with a concise summary of all changed files, fixes, and test results.
""".trimIndent()
    }
}
