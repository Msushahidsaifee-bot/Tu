package com.example.model

import kotlinx.serialization.Serializable

@Serializable
data class WebProject(
    val id: String,
    val name: String,
    val folderName: String,
    val iconPath: String? = null,
    val createdAt: String,
    val updatedAt: String,
    val templateName: String = "Base Template",
    val databaseInitialized: Boolean = false
)

enum class ProjectTemplate(
    val title: String,
    val badge: String,
    val description: String,
    val isMoreCard: Boolean = false
) {
    BASE_HTML("Base Template", "HTML5", "Clean HTML5, CSS & JS starter"),
    PHP("PHP Template", "PHP", "Dynamic PHP server starter"),
    MORE("More Templates", "+", "Online & framework starters", isMoreCard = true),
    BOOTSTRAP("Bootstrap Template", "B", "Responsive Bootstrap-style grid & UI"),
    MDUI("Material UI Template", "MD", "Material Design web components"),
    VUE3("Vue 3 Template", "V", "Reactive Vue-style SPA template"),
    THREE_JS("Three.js Template", "3D", "Interactive 3D WebGL canvas starter")
}

data class ProjectFileItem(
    val name: String,
    val relativePath: String,
    val absolutePath: String,
    val isDirectory: Boolean,
    val sizeBytes: Long,
    val lastModifiedFormatted: String,
    val extension: String
)

data class EditorSnapshot(
    val text: String,
    val cursorIndex: Int
)

data class OpenFileTab(
    val relativePath: String,
    val name: String,
    val content: String,
    val savedContent: String,
    val cursorIndex: Int = 0,
    val cursorLine: Int = 1,
    val cursorColumn: Int = 1,
    val undoStack: List<EditorSnapshot> = emptyList(),
    val redoStack: List<EditorSnapshot> = emptyList()
) {
    val isDirty: Boolean get() = content != savedContent
}

enum class DebugConsoleMode(val label: String) {
    ERUDA("Eruda"),
    VCONSOLE("vConsole"),
    NONE("None")
}

enum class DarkThemeMode(val label: String) {
    FOLLOW_SYSTEM("Follow System"),
    DARK("Dark Mode"),
    LIGHT("Light Mode")
}

enum class AppLanguage(val label: String, val code: String) {
    ENGLISH("English", "en"),
    HINDI("हिन्दी (Hindi)", "hi")
}

enum class AiOperator(
    val displayName: String,
    val protocol: String,
    val defaultBaseUrl: String,
    val defaultModel: String,
    val suggestedModels: List<String>,
    val keyHint: String
) {
    GEMINI(
        displayName = "Google Gemini",
        protocol = "GEMINI",
        defaultBaseUrl = "https://generativelanguage.googleapis.com/v1beta",
        defaultModel = "gemini-2.5-flash",
        suggestedModels = listOf("gemini-2.5-flash", "gemini-2.5-pro", "gemini-2.0-flash"),
        keyHint = "AIza..."
    ),
    OPENAI(
        displayName = "OpenAI (ChatGPT)",
        protocol = "OPENAI",
        defaultBaseUrl = "https://api.openai.com/v1",
        defaultModel = "gpt-4o",
        suggestedModels = listOf("gpt-4o", "gpt-4o-mini", "gpt-4.1", "o3-mini"),
        keyHint = "sk-..."
    ),
    ANTHROPIC(
        displayName = "Anthropic (Claude)",
        protocol = "ANTHROPIC",
        defaultBaseUrl = "https://api.anthropic.com/v1",
        defaultModel = "claude-sonnet-4-20250514",
        suggestedModels = listOf("claude-sonnet-4-20250514", "claude-3-7-sonnet-latest", "claude-3-5-haiku-latest"),
        keyHint = "sk-ant-..."
    ),
    OPENROUTER(
        displayName = "OpenRouter",
        protocol = "OPENAI",
        defaultBaseUrl = "https://openrouter.ai/api/v1",
        defaultModel = "openai/gpt-4o-mini",
        suggestedModels = listOf(
            "openai/gpt-4o-mini",
            "google/gemini-2.0-flash-001",
            "deepseek/deepseek-chat-v3-0324:free",
            "qwen/qwen-2.5-coder-32b-instruct:free",
            "anthropic/claude-3.5-sonnet",
            "anthropic/claude-sonnet-4"
        ),
        keyHint = "sk-or-v1-..."
    ),
    AGENTROUTER(
        displayName = "AgentRouter",
        protocol = "OPENAI",
        defaultBaseUrl = "https://api.agentrouter.org/v1",
        defaultModel = "gpt-4o",
        suggestedModels = listOf("gpt-4o", "claude-sonnet-4-20250514", "gemini-2.5-pro", "deepseek-chat"),
        keyHint = "ar-..."
    ),
    HUGGINGFACE(
        displayName = "Hugging Face",
        protocol = "OPENAI",
        defaultBaseUrl = "https://router.huggingface.co/v1",
        defaultModel = "Qwen/Qwen2.5-Coder-32B-Instruct",
        suggestedModels = listOf("Qwen/Qwen2.5-Coder-32B-Instruct", "meta-llama/Llama-3.3-70B-Instruct", "deepseek-ai/DeepSeek-V3"),
        keyHint = "hf_..."
    ),
    GROQ(
        displayName = "Groq",
        protocol = "OPENAI",
        defaultBaseUrl = "https://api.groq.com/openai/v1",
        defaultModel = "llama-3.3-70b-versatile",
        suggestedModels = listOf("llama-3.3-70b-versatile", "qwen-qwq-32b", "deepseek-r1-distill-llama-70b"),
        keyHint = "gsk_..."
    ),
    DEEPSEEK(
        displayName = "DeepSeek",
        protocol = "OPENAI",
        defaultBaseUrl = "https://api.deepseek.com/v1",
        defaultModel = "deepseek-chat",
        suggestedModels = listOf("deepseek-chat", "deepseek-reasoner"),
        keyHint = "sk-..."
    ),
    CUSTOM(
        displayName = "Custom (OpenAI-Compatible)",
        protocol = "OPENAI",
        defaultBaseUrl = "https://api.example.com/v1",
        defaultModel = "my-model",
        suggestedModels = emptyList(),
        keyHint = "API Key / Bearer Token"
    )
}

@Serializable
data class AiProviderProfile(
    val apiKey: String = "",
    val model: String = "",
    val baseUrl: String = "",
    val customModels: List<String> = emptyList()
)

data class AppSettings(
    val symbolsBar: String = DEFAULT_SYMBOLS,
    val debugConsoleMode: DebugConsoleMode = DebugConsoleMode.ERUDA,
    val autoStartPhpServer: Boolean = true,
    val serverPort: Int = 8080,
    val allowLanAccess: Boolean = true,
    val darkThemeMode: DarkThemeMode = DarkThemeMode.DARK,
    val language: AppLanguage = AppLanguage.ENGLISH,
    val githubUsername: String = "",
    val githubToken: String = "",
    val selectedAiOperator: AiOperator = AiOperator.GEMINI,
    val aiProfiles: Map<String, AiProviderProfile> = emptyMap(),
    val autoSwitchAiProvider: Boolean = true
) {
    val symbolTokens: List<String>
        get() = symbolsBar.trim().split(Regex("\\s+")).filter { it.isNotBlank() }

    val activeAiProfile: AiProviderProfile
        get() {
            val saved = aiProfiles[selectedAiOperator.name]
            return AiProviderProfile(
                apiKey = saved?.apiKey ?: "",
                model = saved?.model?.takeIf { it.isNotBlank() } ?: selectedAiOperator.defaultModel,
                baseUrl = saved?.baseUrl?.takeIf { it.isNotBlank() } ?: selectedAiOperator.defaultBaseUrl
            )
        }

    companion object {
        const val DEFAULT_SYMBOLS = "< > { } [ ] ( ) ; , . : ` & = + # \" ' ! ? % * - _ / | $ @ ~ \\"
    }
}

enum class ConsoleLevel { LOG, INFO, WARN, ERROR }

data class ConsoleLogEntry(
    val id: Long,
    val level: ConsoleLevel,
    val message: String,
    val timestamp: String
)

data class NetworkLogEntry(
    val id: Long,
    val method: String,
    val url: String,
    val status: Int,
    val durationMs: Long,
    val timestamp: String
)

data class GitCommitItem(
    val shortHash: String,
    val message: String,
    val author: String,
    val date: String
)

data class GitStatusInfo(
    val isGitRepo: Boolean = false,
    val branchName: String = "main",
    val remoteUrl: String = "",
    val modifiedFiles: List<String> = emptyList(),
    val untrackedFiles: List<String> = emptyList(),
    val stagedFiles: List<String> = emptyList(),
    val commits: List<GitCommitItem> = emptyList()
)

data class GitCloneProgress(
    val isCloning: Boolean = false,
    val repoName: String = "",
    val stageTitle: String = "Connecting to repository...",
    val progress: Float? = null
)

enum class AgentStepStatus { RUNNING, DONE, ERROR, FIXED }

data class AgentStepLog(
    val id: Long,
    val toolName: String,
    val title: String,
    val detail: String = "",
    val status: AgentStepStatus = AgentStepStatus.RUNNING
)

enum class AgentChangeType { CREATED, EDITED, DELETED }

data class AgentFileChange(
    val path: String,
    val type: AgentChangeType,
    val summary: String = "",
    val liveSnippet: String = "",
    val addedLines: Int = 0,
    val removedLines: Int = 0
)

data class AgentHistoryEntry(
    val id: Long,
    val prompt: String,
    val operatorName: String,
    val modelName: String,
    val summary: String,
    val changedFilesCount: Int,
    val timestamp: String
)

data class BrowserTestReport(
    val url: String,
    val httpStatus: Int,
    val pageTitle: String,
    val consoleErrors: List<String>,
    val consoleLogs: List<String>,
    val domPreview: String,
    val phpErrorDetected: Boolean,
    val passed: Boolean
)

data class AgentSessionState(
    val isRunning: Boolean = false,
    val userPrompt: String = "",
    val activeStatusLabel: String = "",
    val liveWritingPath: String? = null,
    val steps: List<AgentStepLog> = emptyList(),
    val changedFiles: List<AgentFileChange> = emptyList(),
    val history: List<AgentHistoryEntry> = emptyList(),
    val hostedUrl: String? = null,
    val lastTestReport: BrowserTestReport? = null,
    val finalSummary: String? = null,
    val errorMessage: String? = null,
    val canRevert: Boolean = false
)

sealed interface ScreenRoute {
    @Serializable data object Home : ScreenRoute
    @Serializable data class Workspace(
        val projectId: String,
        val openManagerOnStart: Boolean = true,
        val openAgentOnStart: Boolean = false
    ) : ScreenRoute
    @Serializable data class Preview(val projectId: String, val url: String, val title: String) : ScreenRoute
    @Serializable data object Settings : ScreenRoute
    @Serializable data object About : ScreenRoute
    @Serializable data object Documentation : ScreenRoute
}
