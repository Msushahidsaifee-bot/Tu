package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.CleaningServices
import androidx.compose.material.icons.filled.Dns
import androidx.compose.material.icons.filled.Keyboard
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.model.AiOperator
import com.example.model.AppLanguage
import com.example.model.AppSettings
import com.example.model.DarkThemeMode
import com.example.model.DebugConsoleMode

@Composable
fun SettingsScreen(
    settings: AppSettings,
    onBack: () -> Unit,
    onUpdateSymbolsBar: (String) -> Unit,
    onUpdateDebugConsoleMode: (DebugConsoleMode) -> Unit,
    onClearWebViewCache: () -> Unit,
    onUpdatePhpServerConfig: (Boolean, Int, Boolean) -> Unit,
    onUpdateDarkThemeMode: (DarkThemeMode) -> Unit,
    onUpdateLanguage: (AppLanguage) -> Unit,
    onUpdateAiOperatorConfig: (AiOperator, String, String, String) -> Unit,
    onAddCustomAiModel: (AiOperator, String) -> Unit = { _, _ -> },
    onRemoveCustomAiModel: (AiOperator, String) -> Unit = { _, _ -> },
    onUpdateAutoSwitchAiProvider: (Boolean) -> Unit,
    onTestAiConnection: (AiOperator, String, String, String, (Result<String>) -> Unit) -> Unit
) {
    var showAiOperatorDialog by remember { mutableStateOf(false) }
    var showSymbolsDialog by remember { mutableStateOf(false) }
    var showConsoleDialog by remember { mutableStateOf(false) }
    var showPhpDialog by remember { mutableStateOf(false) }
    var showDarkModeDialog by remember { mutableStateOf(false) }
    var showLanguageDialog by remember { mutableStateOf(false) }

    Scaffold(
        contentWindowInsets = WindowInsets.safeDrawing,
        containerColor = MaterialTheme.colorScheme.background
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack, modifier = Modifier.testTag("settings_back_button")) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                }
                Spacer(modifier = Modifier.width(6.dp))
                Icon(
                    imageVector = Icons.Default.Settings,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(28.dp)
                )
            }

            Text(
                text = "Settings Panel",
                style = MaterialTheme.typography.displayLarge,
                color = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.padding(bottom = 6.dp)
            )

            val aiKeyStatus = if (settings.activeAiProfile.apiKey.isNotBlank()) "Key configured" else "Key needed"
            SettingsTileCard(
                icon = Icons.Default.AutoAwesome,
                title = "AI Operator & Model (Antigravity)",
                subtitle = "${settings.selectedAiOperator.displayName} • ${settings.activeAiProfile.model} ($aiKeyStatus)",
                tag = "setting_ai_operator",
                onClick = { showAiOperatorDialog = true }
            )

            SettingsTileCard(
                icon = Icons.Default.Keyboard,
                title = "Configuration of Symbols Bar",
                subtitle = "Use whitespace to split characters.",
                tag = "setting_symbols_bar",
                onClick = { showSymbolsDialog = true }
            )

            SettingsTileCard(
                icon = Icons.Default.Build,
                title = "Switch Debug Console",
                subtitle = "Eruda / vConsole / None (${settings.debugConsoleMode.label})",
                tag = "setting_debug_console",
                onClick = { showConsoleDialog = true }
            )

            SettingsTileCard(
                icon = Icons.Default.CleaningServices,
                title = "Clear Cache of WebView",
                subtitle = "Clear cache of media, Cookies and data.",
                tag = "setting_clear_cache",
                onClick = onClearWebViewCache
            )

            SettingsTileCard(
                icon = Icons.Default.Dns,
                title = "Configuration of PHP Server",
                subtitle = "When you open project, WebForge will start PHP Web Server automatically. (Port ${settings.serverPort})",
                tag = "setting_php_server",
                onClick = { showPhpDialog = true }
            )

            SettingsTileCard(
                icon = Icons.Default.Palette,
                title = "Dark Mode Settings",
                subtitle = "The dark theme will be applied in UI and editor style. (${settings.darkThemeMode.label})",
                tag = "setting_dark_mode",
                onClick = { showDarkModeDialog = true }
            )

            SettingsTileCard(
                icon = Icons.Default.Language,
                title = "Display Language",
                subtitle = "Configure display language of App. (${settings.language.label})",
                tag = "setting_language",
                onClick = { showLanguageDialog = true }
            )

            Spacer(modifier = Modifier.height(16.dp))
        }
    }

    if (showSymbolsDialog) {
        var value by remember(settings.symbolsBar) { mutableStateOf(settings.symbolsBar) }
        AlertDialog(
            onDismissRequest = { showSymbolsDialog = false },
            title = { Text("Configuration of Symbols Bar") },
            text = {
                Column {
                    Text(
                        "Separate symbols with spaces:",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedTextField(
                        value = value,
                        onValueChange = { value = it },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    onUpdateSymbolsBar(value)
                    showSymbolsDialog = false
                }) { Text("SAVE") }
            },
            dismissButton = {
                Row {
                    TextButton(onClick = { value = AppSettings.DEFAULT_SYMBOLS }) { Text("RESET") }
                    TextButton(onClick = { showSymbolsDialog = false }) { Text("CANCEL") }
                }
            }
        )
    }

    if (showConsoleDialog) {
        AlertDialog(
            onDismissRequest = { showConsoleDialog = false },
            title = { Text("Switch Debug Console") },
            text = {
                Column {
                    DebugConsoleMode.entries.forEach { mode ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(
                                selected = settings.debugConsoleMode == mode,
                                onClick = {
                                    onUpdateDebugConsoleMode(mode)
                                    showConsoleDialog = false
                                }
                            )
                            Text(mode.label, modifier = Modifier.padding(start = 8.dp))
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showConsoleDialog = false }) { Text("CLOSE") }
            }
        )
    }

    if (showPhpDialog) {
        var autoStart by remember(settings.autoStartPhpServer) { mutableStateOf(settings.autoStartPhpServer) }
        var portText by remember(settings.serverPort) { mutableStateOf(settings.serverPort.toString()) }
        var allowLan by remember(settings.allowLanAccess) { mutableStateOf(settings.allowLanAccess) }

        AlertDialog(
            onDismissRequest = { showPhpDialog = false },
            title = { Text("Configuration of PHP Server") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("Auto-start on project open", modifier = Modifier.weight(1f))
                        Switch(checked = autoStart, onCheckedChange = { autoStart = it })
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("Allow LAN access", modifier = Modifier.weight(1f))
                        Switch(checked = allowLan, onCheckedChange = { allowLan = it })
                    }
                    OutlinedTextField(
                        value = portText,
                        onValueChange = { if (it.all { ch -> ch.isDigit() }) portText = it },
                        label = { Text("Preferred Port (1024 - 65535)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val p = portText.toIntOrNull()?.coerceIn(1024, 65535) ?: 8080
                    onUpdatePhpServerConfig(autoStart, p, allowLan)
                    showPhpDialog = false
                }) { Text("SAVE") }
            },
            dismissButton = {
                TextButton(onClick = { showPhpDialog = false }) { Text("CANCEL") }
            }
        )
    }

    if (showDarkModeDialog) {
        AlertDialog(
            onDismissRequest = { showDarkModeDialog = false },
            title = { Text("Dark Mode Settings") },
            text = {
                Column {
                    DarkThemeMode.entries.forEach { mode ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(
                                selected = settings.darkThemeMode == mode,
                                onClick = {
                                    onUpdateDarkThemeMode(mode)
                                    showDarkModeDialog = false
                                }
                            )
                            Text(mode.label, modifier = Modifier.padding(start = 8.dp))
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showDarkModeDialog = false }) { Text("CLOSE") }
            }
        )
    }

    if (showLanguageDialog) {
        AlertDialog(
            onDismissRequest = { showLanguageDialog = false },
            title = { Text("Display Language") },
            text = {
                Column {
                    AppLanguage.entries.forEach { lang ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(
                                selected = settings.language == lang,
                                onClick = {
                                    onUpdateLanguage(lang)
                                    showLanguageDialog = false
                                }
                            )
                            Text(lang.label, modifier = Modifier.padding(start = 8.dp))
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showLanguageDialog = false }) { Text("CLOSE") }
            }
        )
    }

    if (showAiOperatorDialog) {
        AiOperatorConfigDialog(
            settings = settings,
            onDismiss = { showAiOperatorDialog = false },
            onSave = { op, key, model, url ->
                onUpdateAiOperatorConfig(op, key, model, url)
                showAiOperatorDialog = false
            },
            onAddCustomModel = onAddCustomAiModel,
            onRemoveCustomModel = onRemoveCustomAiModel,
            onUpdateAutoSwitch = onUpdateAutoSwitchAiProvider,
            onTestConnection = onTestAiConnection
        )
    }
}

@Composable
private fun SettingsTileCard(
    icon: ImageVector,
    title: String,
    subtitle: String,
    tag: String,
    onClick: () -> Unit
) {
    Card(
        onClick = onClick,
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
        modifier = Modifier
            .fillMaxWidth()
            .testTag(tag)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 20.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.size(30.dp)
            )
            Spacer(modifier = Modifier.width(18.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}
