package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.model.AiOperator
import com.example.model.AiProviderProfile
import com.example.model.AppLanguage
import com.example.model.AppSettings
import com.example.model.DarkThemeMode
import com.example.model.DebugConsoleMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "webforge_settings")

class SettingsRepository(private val context: Context) {

    private val json = Json { ignoreUnknownKeys = true }

    private object Keys {
        val SYMBOLS_BAR = stringPreferencesKey("symbols_bar")
        val DEBUG_CONSOLE_MODE = stringPreferencesKey("debug_console_mode")
        val AUTO_START_PHP = booleanPreferencesKey("auto_start_php")
        val SERVER_PORT = intPreferencesKey("server_port")
        val ALLOW_LAN = booleanPreferencesKey("allow_lan")
        val DARK_THEME_MODE = stringPreferencesKey("dark_theme_mode")
        val LANGUAGE = stringPreferencesKey("language")
        val GITHUB_USERNAME = stringPreferencesKey("github_username")
        val GITHUB_TOKEN = stringPreferencesKey("github_token")
        val AI_OPERATOR = stringPreferencesKey("ai_operator")
        val AI_PROFILES_JSON = stringPreferencesKey("ai_profiles_json")
        val AUTO_SWITCH_AI = booleanPreferencesKey("auto_switch_ai")
    }

    val settingsFlow: Flow<AppSettings> = context.dataStore.data.map { prefs ->
        val profiles = prefs[Keys.AI_PROFILES_JSON]?.let { raw ->
            runCatching { json.decodeFromString<Map<String, AiProviderProfile>>(raw) }.getOrNull()
        } ?: emptyMap()

        AppSettings(
            symbolsBar = prefs[Keys.SYMBOLS_BAR] ?: AppSettings.DEFAULT_SYMBOLS,
            debugConsoleMode = prefs[Keys.DEBUG_CONSOLE_MODE]
                ?.let { runCatching { DebugConsoleMode.valueOf(it) }.getOrNull() }
                ?: DebugConsoleMode.ERUDA,
            autoStartPhpServer = prefs[Keys.AUTO_START_PHP] ?: true,
            serverPort = prefs[Keys.SERVER_PORT] ?: 8080,
            allowLanAccess = prefs[Keys.ALLOW_LAN] ?: true,
            darkThemeMode = prefs[Keys.DARK_THEME_MODE]
                ?.let { runCatching { DarkThemeMode.valueOf(it) }.getOrNull() }
                ?: DarkThemeMode.DARK,
            language = prefs[Keys.LANGUAGE]
                ?.let { runCatching { AppLanguage.valueOf(it) }.getOrNull() }
                ?: AppLanguage.ENGLISH,
            githubUsername = prefs[Keys.GITHUB_USERNAME] ?: "",
            githubToken = prefs[Keys.GITHUB_TOKEN] ?: "",
            selectedAiOperator = prefs[Keys.AI_OPERATOR]
                ?.let { runCatching { AiOperator.valueOf(it) }.getOrNull() }
                ?: AiOperator.GEMINI,
            aiProfiles = profiles,
            autoSwitchAiProvider = prefs[Keys.AUTO_SWITCH_AI] ?: true
        )
    }

    suspend fun updateSymbolsBar(symbols: String) {
        context.dataStore.edit { it[Keys.SYMBOLS_BAR] = symbols }
    }

    suspend fun updateDebugConsoleMode(mode: DebugConsoleMode) {
        context.dataStore.edit { it[Keys.DEBUG_CONSOLE_MODE] = mode.name }
    }

    suspend fun updatePhpServerConfig(autoStart: Boolean, port: Int, allowLan: Boolean) {
        context.dataStore.edit {
            it[Keys.AUTO_START_PHP] = autoStart
            it[Keys.SERVER_PORT] = port
            it[Keys.ALLOW_LAN] = allowLan
        }
    }

    suspend fun updateDarkThemeMode(mode: DarkThemeMode) {
        context.dataStore.edit { it[Keys.DARK_THEME_MODE] = mode.name }
    }

    suspend fun updateLanguage(language: AppLanguage) {
        context.dataStore.edit { it[Keys.LANGUAGE] = language.name }
    }

    suspend fun updateGitHubCredentials(username: String, token: String) {
        context.dataStore.edit {
            it[Keys.GITHUB_USERNAME] = username
            it[Keys.GITHUB_TOKEN] = token
        }
    }

    suspend fun updateAiOperatorConfig(
        operator: AiOperator,
        apiKey: String,
        model: String,
        baseUrl: String
    ) {
        val current = settingsFlow.first().aiProfiles.toMutableMap()
        val existing = current[operator.name]
        val cleanModel = model.trim().ifBlank { operator.defaultModel }
        val updatedCustom = existing?.customModels.orEmpty().toMutableList()
        if (cleanModel !in operator.suggestedModels && cleanModel !in updatedCustom) {
            updatedCustom.add(0, cleanModel)
        }
        current[operator.name] = AiProviderProfile(
            apiKey = apiKey.trim(),
            model = cleanModel,
            baseUrl = baseUrl.trim().ifBlank { operator.defaultBaseUrl },
            customModels = updatedCustom
        )
        context.dataStore.edit {
            it[Keys.AI_OPERATOR] = operator.name
            it[Keys.AI_PROFILES_JSON] = json.encodeToString(current)
        }
    }

    suspend fun addCustomAiModel(
        operator: AiOperator,
        modelId: String,
        selectNow: Boolean = true
    ) {
        val cleanModel = modelId.trim()
        if (cleanModel.isEmpty()) return
        val current = settingsFlow.first().aiProfiles.toMutableMap()
        val existing = current[operator.name] ?: AiProviderProfile(
            model = operator.defaultModel,
            baseUrl = operator.defaultBaseUrl
        )
        val updatedCustom = existing.customModels.toMutableList()
        if (cleanModel !in updatedCustom && cleanModel !in operator.suggestedModels) {
            updatedCustom.add(0, cleanModel)
        }
        current[operator.name] = existing.copy(
            model = if (selectNow) cleanModel else existing.model.ifBlank { operator.defaultModel },
            customModels = updatedCustom
        )
        context.dataStore.edit {
            if (selectNow) it[Keys.AI_OPERATOR] = operator.name
            it[Keys.AI_PROFILES_JSON] = json.encodeToString(current)
        }
    }

    suspend fun removeCustomAiModel(operator: AiOperator, modelId: String) {
        val current = settingsFlow.first().aiProfiles.toMutableMap()
        val existing = current[operator.name] ?: return
        val updatedCustom = existing.customModels.filterNot { it == modelId }
        val nextModel = if (existing.model == modelId) operator.defaultModel else existing.model
        current[operator.name] = existing.copy(
            model = nextModel,
            customModels = updatedCustom
        )
        context.dataStore.edit {
            it[Keys.AI_PROFILES_JSON] = json.encodeToString(current)
        }
    }

    suspend fun updateAutoSwitchAiProvider(enabled: Boolean) {
        context.dataStore.edit { it[Keys.AUTO_SWITCH_AI] = enabled }
    }
}
