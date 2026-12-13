package com.example.ui.screens

import android.annotation.SuppressLint
import android.content.Intent
import android.net.Uri
import android.webkit.ConsoleMessage
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import coil.compose.AsyncImage
import com.example.model.ConsoleLevel
import com.example.model.ConsoleLogEntry
import com.example.model.DebugConsoleMode
import com.example.model.NetworkLogEntry
import com.example.ui.theme.JetBrainsMono
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun PreviewScreen(
    initialTitle: String,
    initialUrl: String,
    projectIconPath: String?,
    debugConsoleMode: DebugConsoleMode,
    networkLogs: List<NetworkLogEntry>,
    onClearNetworkLogs: () -> Unit,
    onAutoFixWithAi: (List<String>) -> Unit,
    onClose: () -> Unit
) {
    val context = LocalContext.current
    var pageTitle by remember { mutableStateOf(initialTitle) }
    var currentUrl by remember { mutableStateOf(initialUrl) }
    var menuExpanded by remember { mutableStateOf(false) }
    var pcMode by remember { mutableStateOf(false) }
    var showDevTools by remember { mutableStateOf(false) }
    var activeDevTab by remember { mutableStateOf("Console") }
    var consoleFilter by remember { mutableStateOf<ConsoleLevel?>(null) }
    var jsCommand by remember { mutableStateOf("") }
    var domSnapshot by remember { mutableStateOf("") }
    var storageSnapshot by remember { mutableStateOf("") }

    val consoleLogs = remember { mutableStateListOf<ConsoleLogEntry>() }
    var nextLogId by remember { mutableLongStateOf(1L) }
    val timeFmt = remember { SimpleDateFormat("HH:mm:ss", Locale.getDefault()) }

    var webViewRef by remember { mutableStateOf<WebView?>(null) }

    fun addConsoleLog(level: ConsoleLevel, msg: String) {
        consoleLogs.add(
            ConsoleLogEntry(
                id = nextLogId++,
                level = level,
                message = msg,
                timestamp = timeFmt.format(Date())
            )
        )
    }

    fun gatherDetectedErrors(): List<String> {
        val cErrs = consoleLogs
            .filter { it.level == ConsoleLevel.ERROR || it.level == ConsoleLevel.WARN }
            .map { "[Console ${it.level.name}] ${it.message}" }
        val nErrs = networkLogs
            .filter { it.status >= 400 || it.status == 0 }
            .map { "[Network ${it.status}] ${it.method} ${it.url}" }
        return (cErrs + nErrs).distinct().takeLast(20)
    }

    Scaffold(
        contentWindowInsets = WindowInsets.safeDrawing,
        containerColor = MaterialTheme.colorScheme.background
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            // Preview Top Bar (matching screenshot 1 & 4)
            Surface(
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 2.dp
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val iconFile = projectIconPath?.let { File(it) }?.takeIf { it.exists() }
                    if (iconFile != null) {
                        AsyncImage(
                            model = iconFile,
                            contentDescription = pageTitle,
                            modifier = Modifier
                                .size(30.dp)
                                .clip(RoundedCornerShape(8.dp)),
                            contentScale = ContentScale.Crop
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                    }

                    Text(
                        text = pageTitle,
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )

                    val detectedErrorsCount = consoleLogs.count { it.level == ConsoleLevel.ERROR } +
                        networkLogs.count { it.status >= 400 || it.status == 0 }
                    Surface(
                        onClick = { onAutoFixWithAi(gatherDetectedErrors()) },
                        shape = RoundedCornerShape(12.dp),
                        color = if (detectedErrorsCount > 0) MaterialTheme.colorScheme.errorContainer
                        else MaterialTheme.colorScheme.primaryContainer,
                        modifier = Modifier
                            .padding(end = 6.dp)
                            .testTag("preview_top_ai_fix_button")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Default.AutoAwesome,
                                contentDescription = "AI Fix",
                                tint = if (detectedErrorsCount > 0) MaterialTheme.colorScheme.error
                                else MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(5.dp))
                            Text(
                                text = if (detectedErrorsCount > 0) "AI Fix ($detectedErrorsCount)" else "AI Fix",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = if (detectedErrorsCount > 0) MaterialTheme.colorScheme.error
                                else MaterialTheme.colorScheme.primary
                            )
                        }
                    }

                    Box {
                        IconButton(
                            onClick = { menuExpanded = true },
                            modifier = Modifier.testTag("preview_more_button")
                        ) {
                            Icon(Icons.Default.MoreVert, contentDescription = "Preview Options")
                        }
                        DropdownMenu(
                            expanded = menuExpanded,
                            onDismissRequest = { menuExpanded = false }
                        ) {
                            DropdownMenuItem(
                                text = { Text("Refresh") },
                                onClick = {
                                    menuExpanded = false
                                    webViewRef?.reload()
                                }
                            )
                            DropdownMenuItem(
                                text = {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text("Use PC Mode", modifier = Modifier.weight(1f))
                                        Checkbox(checked = pcMode, onCheckedChange = null)
                                    }
                                },
                                onClick = {
                                    pcMode = !pcMode
                                    menuExpanded = false
                                    webViewRef?.apply {
                                        settings.userAgentString = if (pcMode) {
                                            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Safari/537.36"
                                        } else {
                                            WebSettings.getDefaultUserAgent(context)
                                        }
                                        settings.useWideViewPort = pcMode
                                        settings.loadWithOverviewMode = pcMode
                                        reload()
                                    }
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("Open with Browser") },
                                onClick = {
                                    menuExpanded = false
                                    runCatching {
                                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(currentUrl)))
                                    }
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("Close") },
                                onClick = {
                                    menuExpanded = false
                                    onClose()
                                }
                            )
                        }
                    }
                }
            }

            // Main WebView + Floating DevTools Gear Button
            BoxWithConstraints(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            ) {
                val density = LocalDensity.current
                val maxWidthPx = with(density) { maxWidth.toPx() - 56.dp.toPx() }.coerceAtLeast(100f)
                val maxHeightPx = with(density) { maxHeight.toPx() - 56.dp.toPx() }.coerceAtLeast(100f)
                var fabX by remember { mutableFloatStateOf(maxWidthPx * 0.45f) }
                var fabY by remember { mutableFloatStateOf(maxHeightPx * 0.55f) }

                AndroidView(
                    factory = { ctx ->
                        WebView(ctx).apply {
                            settings.javaScriptEnabled = true
                            settings.domStorageEnabled = true
                            settings.databaseEnabled = true
                            settings.allowFileAccess = true
                            settings.mixedContentMode = WebSettings.MIXED_CONTENT_ALWAYS_ALLOW
                            settings.builtInZoomControls = true
                            settings.displayZoomControls = false

                            webViewClient = object : WebViewClient() {
                                override fun shouldOverrideUrlLoading(
                                    view: WebView?,
                                    request: WebResourceRequest?
                                ): Boolean {
                                    val url = request?.url?.toString() ?: return false
                                    currentUrl = url
                                    return false
                                }

                                override fun onReceivedError(
                                    view: WebView?,
                                    request: WebResourceRequest?,
                                    error: WebResourceError?
                                ) {
                                    addConsoleLog(ConsoleLevel.ERROR, "Load Error: ${error?.description} (${request?.url})")
                                }

                                override fun onReceivedHttpError(
                                    view: WebView?,
                                    request: WebResourceRequest?,
                                    errorResponse: WebResourceResponse?
                                ) {
                                    addConsoleLog(ConsoleLevel.ERROR, "HTTP ${errorResponse?.statusCode} on ${request?.url}")
                                }
                            }
                            webChromeClient = object : WebChromeClient() {
                                override fun onReceivedTitle(view: WebView?, title: String?) {
                                    if (!title.isNullOrBlank()) pageTitle = title
                                }

                                override fun onConsoleMessage(cm: ConsoleMessage?): Boolean {
                                    if (cm != null) {
                                        val lvl = when (cm.messageLevel()) {
                                            ConsoleMessage.MessageLevel.ERROR -> ConsoleLevel.ERROR
                                            ConsoleMessage.MessageLevel.WARNING -> ConsoleLevel.WARN
                                            ConsoleMessage.MessageLevel.LOG -> ConsoleLevel.LOG
                                            else -> ConsoleLevel.INFO
                                        }
                                        addConsoleLog(lvl, "${cm.message()} (line ${cm.lineNumber()})")
                                    }
                                    return true
                                }
                            }
                            loadUrl(initialUrl)
                            webViewRef = this
                        }
                    },
                    modifier = Modifier.fillMaxSize()
                )

                // Draggable Floating DevTools Gear Button (hidden if DebugConsoleMode.NONE)
                if (debugConsoleMode != DebugConsoleMode.NONE) {
                    Surface(
                        onClick = {
                            showDevTools = !showDevTools
                            if (showDevTools) {
                                webViewRef?.evaluateJavascript("document.documentElement.outerHTML") { res ->
                                    domSnapshot = res.trim('"')
                                        .replace("\\u003C", "<")
                                        .replace("\\n", "\n")
                                        .replace("\\\"", "\"")
                                }
                            }
                        },
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.88f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.6f)),
                        shadowElevation = 6.dp,
                        modifier = Modifier
                            .offset { IntOffset(fabX.roundToInt(), fabY.roundToInt()) }
                            .size(48.dp)
                            .pointerInput(Unit) {
                                detectDragGestures { change, dragAmount ->
                                    change.consume()
                                    fabX = (fabX + dragAmount.x).coerceIn(0f, maxWidthPx)
                                    fabY = (fabY + dragAmount.y).coerceIn(0f, maxHeightPx)
                                }
                            }
                            .testTag("devtools_toggle_button")
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Default.Build,
                                contentDescription = "Toggle Debug Console",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }
                }
            }

            // Built-in DevTools Panel (matching screenshot 2)
            AnimatedVisibility(visible = showDevTools && debugConsoleMode != DebugConsoleMode.NONE) {
                val devTabs = listOf("Console", "Elements", "Network", "Resources", "Info")
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    tonalElevation = 8.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(310.dp)
                ) {
                    Column(modifier = Modifier.fillMaxSize()) {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outline)

                        // DevTools Tabs Header
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(MaterialTheme.colorScheme.surfaceVariant)
                                .horizontalScroll(rememberScrollState())
                                .padding(horizontal = 8.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            devTabs.forEach { tab ->
                                val active = tab == activeDevTab
                                Surface(
                                    onClick = {
                                        activeDevTab = tab
                                        if (tab == "Elements") {
                                            webViewRef?.evaluateJavascript("document.documentElement.outerHTML") { res ->
                                                domSnapshot = res.trim('"')
                                                    .replace("\\u003C", "<")
                                                    .replace("\\n", "\n")
                                                    .replace("\\\"", "\"")
                                            }
                                        } else if (tab == "Resources") {
                                            webViewRef?.evaluateJavascript(
                                                "JSON.stringify({localStorage: Object.entries(localStorage), cookies: document.cookie})"
                                            ) { res ->
                                                storageSnapshot = res
                                            }
                                        }
                                    },
                                    shape = RoundedCornerShape(8.dp),
                                    color = if (active) MaterialTheme.colorScheme.primaryContainer else Color.Transparent
                                ) {
                                    Text(
                                        text = tab,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                                        color = if (active) MaterialTheme.colorScheme.primary
                                        else MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            IconButton(onClick = { showDevTools = false }, modifier = Modifier.size(28.dp)) {
                                Icon(Icons.Default.Close, contentDescription = "Close DevTools", modifier = Modifier.size(16.dp))
                            }
                        }

                        when (activeDevTab) {
                            "Console" -> {
                                // Filter bar
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 8.dp, vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    IconButton(
                                        onClick = { consoleLogs.clear() },
                                        modifier = Modifier.size(28.dp)
                                    ) {
                                        Icon(Icons.Default.DeleteSweep, contentDescription = "Clear Console", modifier = Modifier.size(16.dp))
                                    }
                                    listOf(null to "All", ConsoleLevel.ERROR to "Error", ConsoleLevel.WARN to "Warning", ConsoleLevel.INFO to "Info").forEach { (lvl, label) ->
                                        val selected = consoleFilter == lvl
                                        Text(
                                            text = label,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(6.dp))
                                                .clickable { consoleFilter = lvl }
                                                .padding(horizontal = 6.dp, vertical = 4.dp)
                                        )
                                    }
                                    Spacer(modifier = Modifier.weight(1f))
                                    Surface(
                                        onClick = { onAutoFixWithAi(gatherDetectedErrors()) },
                                        shape = RoundedCornerShape(8.dp),
                                        color = MaterialTheme.colorScheme.primaryContainer,
                                        modifier = Modifier.testTag("preview_ai_fix_button")
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.AutoAwesome,
                                                contentDescription = "AI Fix Errors",
                                                tint = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.size(14.dp)
                                            )
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text(
                                                text = "AI Fix",
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.Bold,
                                                color = MaterialTheme.colorScheme.primary
                                            )
                                        }
                                    }
                                }
                                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.2f))

                                val filtered = consoleLogs.filter { consoleFilter == null || it.level == consoleFilter }
                                LazyColumn(
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxWidth()
                                        .padding(horizontal = 10.dp, vertical = 4.dp)
                                ) {
                                    items(filtered, key = { it.id }) { entry ->
                                        val color = when (entry.level) {
                                            ConsoleLevel.ERROR -> MaterialTheme.colorScheme.error
                                            ConsoleLevel.WARN -> MaterialTheme.colorScheme.tertiary
                                            ConsoleLevel.INFO -> MaterialTheme.colorScheme.secondary
                                            ConsoleLevel.LOG -> MaterialTheme.colorScheme.onSurface
                                        }
                                        Text(
                                            text = "[${entry.timestamp}] ${entry.message}",
                                            fontFamily = JetBrainsMono,
                                            fontSize = 12.sp,
                                            color = color,
                                            modifier = Modifier.padding(vertical = 2.dp)
                                        )
                                    }
                                }

                                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.3f))
                                // Interactive JS prompt
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 10.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text("> ", fontFamily = JetBrainsMono, color = MaterialTheme.colorScheme.primary)
                                    BasicTextField(
                                        value = jsCommand,
                                        onValueChange = { jsCommand = it },
                                        singleLine = true,
                                        textStyle = TextStyle(
                                            fontFamily = JetBrainsMono,
                                            fontSize = 13.sp,
                                            color = MaterialTheme.colorScheme.onSurface
                                        ),
                                        cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                                        keyboardActions = KeyboardActions(onSend = {
                                            val cmd = jsCommand.trim()
                                            if (cmd.isNotEmpty()) {
                                                addConsoleLog(ConsoleLevel.LOG, "> $cmd")
                                                webViewRef?.evaluateJavascript(cmd) { result ->
                                                    addConsoleLog(ConsoleLevel.INFO, "< $result")
                                                }
                                                jsCommand = ""
                                            }
                                        }),
                                        modifier = Modifier.weight(1f)
                                    )
                                    IconButton(
                                        onClick = { webViewRef?.reload() },
                                        modifier = Modifier.size(28.dp)
                                    ) {
                                        Icon(Icons.Default.Refresh, contentDescription = "Reload", modifier = Modifier.size(16.dp))
                                    }
                                }
                            }

                            "Elements" -> {
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .verticalScroll(rememberScrollState())
                                        .padding(10.dp)
                                ) {
                                    Text(
                                        text = domSnapshot.ifBlank { "No DOM captured yet." },
                                        fontFamily = JetBrainsMono,
                                        fontSize = 12.sp,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                            }

                            "Network" -> {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 10.dp, vertical = 4.dp),
                                    horizontalArrangement = Arrangement.End
                                ) {
                                    Text(
                                        text = "Clear",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.secondary,
                                        modifier = Modifier.clickable { onClearNetworkLogs() }
                                    )
                                }
                                LazyColumn(
                                    modifier = Modifier
                                        .weight(1f)
                                        .padding(horizontal = 10.dp)
                                ) {
                                    items(networkLogs.reversed(), key = { it.id }) { req ->
                                        Text(
                                            text = "${req.method} ${req.url} -> ${req.status} (${req.durationMs}ms)",
                                            fontFamily = JetBrainsMono,
                                            fontSize = 12.sp,
                                            color = if (req.status >= 400) MaterialTheme.colorScheme.error
                                            else MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.padding(vertical = 3.dp)
                                        )
                                    }
                                }
                            }

                            "Resources" -> {
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .verticalScroll(rememberScrollState())
                                        .padding(10.dp)
                                ) {
                                    Text(
                                        text = storageSnapshot.ifBlank { "Tap Resources tab to inspect storage." },
                                        fontFamily = JetBrainsMono,
                                        fontSize = 12.sp,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                            }

                            else -> {
                                Column(
                                    modifier = Modifier
                                        .weight(1f)
                                        .padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text("Engine: ${debugConsoleMode.label} Inspector", style = MaterialTheme.typography.titleMedium)
                                    Text("URL: $currentUrl", fontFamily = JetBrainsMono, fontSize = 12.sp)
                                    Text("Mode: ${if (pcMode) "Desktop (PC Mode)" else "Mobile"}", fontFamily = JetBrainsMono, fontSize = 12.sp)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
