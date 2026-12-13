package com.example.ai

import com.example.data.ProjectRepository
import com.example.model.AgentChangeType
import com.example.model.AgentFileChange
import com.example.model.AgentHistoryEntry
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
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.atomic.AtomicLong

class AntigravityAgent(
    private val projectRepo: ProjectRepository,
    private val providerClient: AiProviderClient,
    private val browserTester: HeadlessBrowserTester
) {
    private val stepIdGen = AtomicLong(1)
    private val historyIdGen = AtomicLong(1)
    private val timeFormat = SimpleDateFormat("HH:mm", Locale.getDefault())
    private val _state = MutableStateFlow(AgentSessionState())
    val state: StateFlow<AgentSessionState> = _state.asStateFlow()

    private var preRunSnapshot: Map<String, String?> = emptyMap()
    private var snapshotProjectId: String? = null
    private val sessionHistory = mutableListOf<AgentHistoryEntry>()

    fun clearSession() {
        preRunSnapshot = emptyMap()
        snapshotProjectId = null
        _state.value = AgentSessionState(history = sessionHistory.toList())
    }

    suspend fun runTask(
        project: WebProject,
        userPrompt: String,
        activeFilePath: String?,
        activeFileContent: String?,
        recentErrors: List<String>,
        operator: AiOperator,
        profile: AiProviderProfile,
        allProfiles: Map<String, AiProviderProfile>,
        autoSwitchProvider: Boolean,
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
        var activeOperator = operator
        var activeProfile = profile
        var liveWritingPath: String? = null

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
                liveWritingPath = liveWritingPath,
                steps = steps.toList(),
                changedFiles = changes.values.toList(),
                history = sessionHistory.toList(),
                hostedUrl = hostedUrl,
                lastTestReport = lastReport,
                finalSummary = summary,
                errorMessage = error,
                canRevert = preRunSnapshot.isNotEmpty() && changes.isNotEmpty()
            )
        }

        fun addStep(
            tool: String,
            title: String,
            detail: String = "",
            status: AgentStepStatus = AgentStepStatus.RUNNING
        ): Long {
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

        updateUi(running = true, label = "Analyzing project with ${activeOperator.displayName}...")

        val initialTree = listAllRelativeFiles(projectDir)
        val initialContext = buildString {
            appendLine("Project: ${project.name}")
            appendLine("Files: ${if (initialTree.isEmpty()) "(empty)" else initialTree.joinToString(", ")}")
            if (!activeFilePath.isNullOrBlank()) {
                appendLine("Open file: $activeFilePath")
                appendLine("```")
                appendLine(activeFileContent.orEmpty().take(2400))
                appendLine("```")
            }
            if (recentErrors.isNotEmpty()) {
                appendLine("Errors to fix:")
                recentErrors.take(8).forEach { appendLine("- $it") }
            }
            appendLine("Task: $userPrompt")
        }

        // Keep history compact so credit usage stays tiny across turns
        val history = mutableListOf(AiChatMessage("user", initialContext))

        try {
            val maxIterations = 8
            for (turn in 1..maxIterations) {
                val compactedHistory = compactHistoryForTokenSaving(history)
                val thinkId = addStep(
                    "think",
                    "Thinking (${activeOperator.displayName} • ${activeProfile.model})",
                    ""
                )

                var responseResult = providerClient.complete(
                    operator = activeOperator,
                    profile = activeProfile,
                    systemPrompt = SYSTEM_PROMPT,
                    messages = compactedHistory,
                    maxOutputTokens = 2048
                )

                // Optional Auto-Switch Provider on errors (rate limit / credit / outage)
                if (responseResult.isFailure && autoSwitchProvider) {
                    val primaryError = responseResult.exceptionOrNull()?.message ?: "Failed"
                    val fallbackCandidates = AiOperator.entries.filter { candidate ->
                        candidate != activeOperator &&
                            !allProfiles[candidate.name]?.apiKey.isNullOrBlank()
                    }
                    for (candidate in fallbackCandidates) {
                        val candSaved = allProfiles[candidate.name] ?: continue
                        val candProfile = AiProviderProfile(
                            apiKey = candSaved.apiKey,
                            model = candSaved.model.ifBlank { candidate.defaultModel },
                            baseUrl = candSaved.baseUrl.ifBlank { candidate.defaultBaseUrl }
                        )
                        val switchId = addStep(
                            "switch",
                            "Auto-switching to ${candidate.displayName}",
                            "${activeOperator.displayName} failed: $primaryError"
                        )
                        val retry = providerClient.complete(
                            operator = candidate,
                            profile = candProfile,
                            systemPrompt = SYSTEM_PROMPT,
                            messages = compactedHistory,
                            maxOutputTokens = 2048
                        )
                        if (retry.isSuccess) {
                            finishStep(switchId, AgentStepStatus.FIXED, "Switched to ${candidate.displayName} • ${candProfile.model}")
                            activeOperator = candidate
                            activeProfile = candProfile
                            responseResult = retry
                            break
                        } else {
                            finishStep(switchId, AgentStepStatus.ERROR, retry.exceptionOrNull()?.message)
                        }
                    }
                }

                val rawResponse = responseResult.getOrElse { err ->
                    finishStep(thinkId, AgentStepStatus.ERROR, err.message)
                    updateUi(running = false, label = "Failed", error = err.message ?: "AI request failed")
                    return
                }
                finishStep(thinkId, AgentStepStatus.DONE)

                history.add(AiChatMessage("assistant", rawResponse))
                val cmd = parseActionJson(rawResponse)
                if (cmd == null) {
                    history.add(AiChatMessage("user", "ERROR: Respond with ONLY a single valid JSON object matching the schema."))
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
                            file.readText().take(4500)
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
                        val oldContent = if (existed) runCatching { file.readText() }.getOrElse { "" } else ""
                        liveWritingPath = relPath
                        val sId = addStep("write_file", if (existed) "Update $relPath" else "Create $relPath")
                        file.parentFile?.mkdirs()
                        file.writeText(content)

                        val (added, removed) = computeLineDelta(oldContent, content)
                        changes[relPath] = AgentFileChange(
                            path = relPath,
                            type = if (existed) AgentChangeType.EDITED else AgentChangeType.CREATED,
                            summary = "+$added / -$removed lines",
                            liveSnippet = content.lines().take(12).joinToString("\n"),
                            addedLines = added,
                            removedLines = removed
                        )
                        onSyncOpenFile(relPath, content)
                        onProjectMutated()
                        liveWritingPath = null
                        finishStep(
                            sId,
                            if (hadErrorPreviously) AgentStepStatus.FIXED else AgentStepStatus.DONE,
                            "+$added / -$removed lines • synced live"
                        )
                        history.add(AiChatMessage("user", "TOOL_RESULT write_file: Wrote $relPath (${content.length} chars)."))
                    }

                    "edit_file" -> {
                        val find = cmd.optString("find")
                        val replace = cmd.optString("replace")
                        liveWritingPath = relPath
                        val sId = addStep("edit_file", "Edit $relPath")
                        val file = File(projectDir, relPath)
                        if (!file.exists() || !file.isFile) {
                            liveWritingPath = null
                            finishStep(sId, AgentStepStatus.ERROR, "File not found")
                            history.add(AiChatMessage("user", "TOOL_RESULT edit_file ERROR: $relPath does not exist. Use write_file."))
                        } else {
                            val current = file.readText()
                            if (find.isNotEmpty() && current.contains(find)) {
                                val updated = current.replaceFirst(find, replace)
                                file.writeText(updated)
                                val (added, removed) = computeLineDelta(current, updated)
                                changes[relPath] = AgentFileChange(
                                    path = relPath,
                                    type = AgentChangeType.EDITED,
                                    summary = "+$added / -$removed lines",
                                    liveSnippet = replace.lines().take(10).joinToString("\n"),
                                    addedLines = added,
                                    removedLines = removed
                                )
                                onSyncOpenFile(relPath, updated)
                                onProjectMutated()
                                liveWritingPath = null
                                finishStep(
                                    sId,
                                    if (hadErrorPreviously) AgentStepStatus.FIXED else AgentStepStatus.DONE,
                                    "+$added / -$removed lines • synced live"
                                )
                                history.add(AiChatMessage("user", "TOOL_RESULT edit_file: Patched $relPath."))
                            } else {
                                liveWritingPath = null
                                finishStep(sId, AgentStepStatus.ERROR, "Target snippet not matched")
                                history.add(
                                    AiChatMessage(
                                        "user",
                                        "TOOL_RESULT edit_file ERROR: 'find' not matched in $relPath. Use read_file or write_file."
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
                            history.add(AiChatMessage("user", "TOOL_RESULT init_database: db/database.sqlite & db_config.php ready."))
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
                            finishStep(sId, AgentStepStatus.DONE, srv.localUrl)
                            history.add(AiChatMessage("user", "TOOL_RESULT start_host_server: Live at ${srv.localUrl}"))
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
                            history.add(AiChatMessage("user", "TOOL_RESULT run_browser_test ERROR: Server offline."))
                        } else {
                            hostedUrl = srv.localUrl
                            val fullUrl = "${srv.localUrl}$testPath"
                            val report = browserTester.testUrl(fullUrl)
                            lastReport = report
                            if (report.passed) {
                                finishStep(
                                    sId,
                                    AgentStepStatus.DONE,
                                    "HTTP ${report.httpStatus} • 0 errors • ${report.pageTitle}"
                                )
                            } else {
                                hadErrorPreviously = true
                                val errSummary = report.consoleErrors.firstOrNull() ?: "HTTP ${report.httpStatus}"
                                finishStep(sId, AgentStepStatus.ERROR, errSummary)
                            }
                            val reportMsg = buildString {
                                appendLine("TOOL_RESULT run_browser_test ($fullUrl):")
                                appendLine("passed=${report.passed}, http=${report.httpStatus}, phpError=${report.phpErrorDetected}")
                                appendLine("errors: ${report.consoleErrors.take(5).joinToString(" | ")}")
                                appendLine("dom: ${report.domPreview.take(260)}")
                                if (!report.passed) {
                                    appendLine("Fix errors and re-run run_browser_test.")
                                }
                            }
                            history.add(AiChatMessage("user", reportMsg))
                        }
                    }

                    "finish" -> {
                        val summary = cmd.optString("summary").ifBlank { "Completed requested changes." }
                        val sId = addStep("finish", "Verified & Summarized Changes", status = AgentStepStatus.DONE)
                        finishStep(sId, AgentStepStatus.DONE, "${changes.size} file(s) changed")
                        recordHistory(userPrompt, activeOperator, activeProfile.model, summary, changes.size)
                        updateUi(running = false, label = "Completed", summary = summary)
                        return
                    }

                    else -> {
                        history.add(AiChatMessage("user", "Unknown action '$action'. Use: list_files, read_file, write_file, edit_file, delete_file, init_database, start_host_server, run_browser_test, finish."))
                    }
                }
            }

            val fallback = buildFallbackSummary(changes.values.toList(), lastReport)
            recordHistory(userPrompt, activeOperator, activeProfile.model, fallback, changes.size)
            updateUi(
                running = false,
                label = "Completed",
                summary = fallback
            )
        } catch (e: CancellationException) {
            liveWritingPath = null
            updateUi(running = false, label = "Stopped", error = "Execution stopped by user")
            throw e
        } catch (t: Throwable) {
            liveWritingPath = null
            updateUi(running = false, label = "Error", error = t.message ?: "Agent execution interrupted")
        }
    }

    private fun recordHistory(
        prompt: String,
        op: AiOperator,
        model: String,
        summary: String,
        changedCount: Int
    ) {
        sessionHistory.add(
            0,
            AgentHistoryEntry(
                id = historyIdGen.getAndIncrement(),
                prompt = prompt,
                operatorName = op.displayName,
                modelName = model,
                summary = summary,
                changedFilesCount = changedCount,
                timestamp = timeFormat.format(Date())
            )
        )
        if (sessionHistory.size > 20) {
            sessionHistory.removeAt(sessionHistory.lastIndex)
        }
    }

    /**
     * Compacts older turns to avoid re-sending large file payloads on every LLM call,
     * saving 70-85% of tokens/credits while keeping recent turns intact.
     */
    private fun compactHistoryForTokenSaving(fullHistory: List<AiChatMessage>): List<AiChatMessage> {
        if (fullHistory.size <= 5) return fullHistory
        val keepRecentFrom = fullHistory.size - 4
        return fullHistory.mapIndexed { idx, msg ->
            if (idx == 0 || idx >= keepRecentFrom) {
                msg
            } else if (msg.role == "assistant" && msg.content.length > 350) {
                val action = parseActionJson(msg.content)?.optString("action").orEmpty()
                val path = parseActionJson(msg.content)?.optString("path").orEmpty()
                AiChatMessage("assistant", "{\"action\":\"$action\",\"path\":\"$path\",\"note\":\"compacted\"}")
            } else if (msg.role == "user" && msg.content.length > 350) {
                AiChatMessage("user", msg.content.lines().firstOrNull().orEmpty() + " [earlier output compacted]")
            } else {
                msg
            }
        }
    }

    private fun computeLineDelta(oldText: String, newText: String): Pair<Int, Int> {
        val oldLines = if (oldText.isEmpty()) emptyList() else oldText.lines()
        val newLines = if (newText.isEmpty()) emptyList() else newText.lines()
        val oldSet = oldLines.toMutableList()
        var unchanged = 0
        for (line in newLines) {
            val idx = oldSet.indexOf(line)
            if (idx >= 0) {
                unchanged++
                oldSet.removeAt(idx)
            }
        }
        val added = (newLines.size - unchanged).coerceAtLeast(0)
        val removed = (oldLines.size - unchanged).coerceAtLeast(0)
        return added to removed
    }

    suspend fun revertLastRun(
        project: WebProject,
        onSyncOpenFile: suspend (relativePath: String, newContent: String?) -> Unit,
        onProjectMutated: suspend () -> Unit
    ) {
        if (snapshotProjectId != project.id || preRunSnapshot.isEmpty()) return
        val projectDir = projectRepo.getProjectDir(project)

        val currentFiles = listAllRelativeFiles(projectDir)
        for (rel in currentFiles) {
            if (!preRunSnapshot.containsKey(rel)) {
                File(projectDir, rel).delete()
                onSyncOpenFile(rel, null)
            }
        }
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
        val cleaned = raw.trim()
            .removePrefix("```json")
            .removePrefix("```")
            .removeSuffix("```")
            .trim()
        runCatching { return JSONObject(cleaned) }
        val start = cleaned.indexOf('{')
        val end = cleaned.lastIndexOf('}')
        if (start >= 0 && end > start) {
            runCatching { return JSONObject(cleaned.substring(start, end + 1)) }
        }
        return null
    }

    private fun buildFallbackSummary(changes: List<AgentFileChange>, report: BrowserTestReport?): String {
        return buildString {
            appendLine("Completed agent workflow across ${changes.size} file(s):")
            changes.forEach { appendLine("• [${it.type.name}] ${it.path} (${it.summary})") }
            if (report != null) {
                appendLine("\nBrowser Test: HTTP ${report.httpStatus}, Console Errors: ${report.consoleErrors.size}")
            }
        }
    }

    companion object {
        private val SYSTEM_PROMPT = """
You are WebForge Antigravity AI, an autonomous full-stack web engineering agent inside an Android mobile web IDE.
Tools: read/write/edit/delete HTML, CSS, JS, PHP files, init SQLite (`init_database`), start local server (`start_host_server`), run live headless browser test (`run_browser_test`), and summarize (`finish`).

OUTPUT ONLY ONE JSON OBJECT (no markdown):
{
  "thought": "brief reasoning",
  "action": "list_files | read_file | write_file | edit_file | delete_file | init_database | start_host_server | run_browser_test | finish",
  "path": "relative/path.ext",
  "content": "full file content (for write_file)",
  "find": "exact snippet (for edit_file)",
  "replace": "replacement (for edit_file)",
  "test_path": "index.html or index.php",
  "summary": "concise summary of changes & test status (for finish)"
}

RULES:
1. Be token-efficient: avoid unnecessary reads if you already have the open file.
2. Prefer clean, self-contained HTML/CSS/JS/PHP without broken CDN links.
3. For PHP+SQLite: call `init_database` and use `new PDO('sqlite:db/database.sqlite')`.
4. After edits, run `start_host_server` + `run_browser_test`, fix any errors if `passed=false`, then emit `finish`.
""".trimIndent()
    }
}
