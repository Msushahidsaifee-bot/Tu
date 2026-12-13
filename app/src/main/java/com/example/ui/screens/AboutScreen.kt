package com.example.ui.screens

import androidx.compose.foundation.Image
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Copyright
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Lightbulb
import androidx.compose.material.icons.filled.Public
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.example.R

@Composable
fun AboutScreen(
    onBack: () -> Unit,
    onOpenDocs: () -> Unit
) {
    var dialogInfo by remember { mutableStateOf<Pair<String, String>?>(null) }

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
                IconButton(onClick = onBack, modifier = Modifier.testTag("about_back_button")) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                }
                Spacer(modifier = Modifier.width(6.dp))
                Image(
                    painter = painterResource(id = R.drawable.ic_launcher_art),
                    contentDescription = "WebForge Icon",
                    modifier = Modifier
                        .size(34.dp)
                        .clip(RoundedCornerShape(8.dp)),
                    contentScale = ContentScale.Crop
                )
            }

            Text(
                text = "WebForge",
                style = MaterialTheme.typography.displayLarge,
                color = MaterialTheme.colorScheme.onBackground
            )
            Text(
                text = "1.0.0",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(bottom = 6.dp)
            )

            AboutItemCard(Icons.Default.Public, "Support Website") {
                onOpenDocs()
            }
            AboutItemCard(Icons.Default.History, "Check Update") {
                dialogInfo = "Check Update" to "You are running WebForge v1.0.0 — the latest build."
            }
            AboutItemCard(Icons.Default.Lightbulb, "Update Log") {
                dialogInfo = "Update Log (v1.0.0)" to
                    "• Multi-language code editor with syntax highlighting & customizable symbols bar\n" +
                    "• Embedded HTTP & PHP local server with LAN access & SQLite PDO bridge\n" +
                    "• Real Git client (Clone, Init, Branch, Commit, Pull, Push)\n" +
                    "• Live WebView preview with PC Mode and DevTools Console\n" +
                    "• ZIP project import and export"
            }
            AboutItemCard(Icons.Default.FavoriteBorder, "Donate Us") {
                dialogInfo = "Support WebForge" to "Thank you for building with WebForge! Share your feedback and web creations with fellow developers."
            }
            AboutItemCard(Icons.Default.Groups, "Join Chat Group") {
                dialogInfo = "Developer Community" to "Tip: Tap the Func button in the editor toolbar to insert HTML5, PHP, SQLite, or JS snippets instantly."
            }
            AboutItemCard(Icons.Default.Copyright, "Copyright Information") {
                dialogInfo = "Copyright & Open Source" to
                    "WebForge Mobile Web IDE.\n\nIncludes open-source components: Eclipse JGit, JetBrains Mono, Plus Jakarta Sans, and Jetpack Compose."
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp, bottom = 16.dp),
                horizontalArrangement = Arrangement.Center
            ) {
                TextButton(onClick = {
                    dialogInfo = "User Agreement" to
                        "WebForge stores all projects locally on your device. You retain full ownership of all HTML, CSS, JS, PHP, and media files you create."
                }) {
                    Text("USER-AGREEMENT", color = MaterialTheme.colorScheme.primary)
                }
                Spacer(modifier = Modifier.width(12.dp))
                TextButton(onClick = {
                    dialogInfo = "Privacy Policy" to
                        "WebForge operates locally on-device. No personal code or project files are uploaded to external cloud servers unless you explicitly push to a Git remote you configure."
                }) {
                    Text("PRIVACY-POLICY", color = MaterialTheme.colorScheme.primary)
                }
            }
        }
    }

    dialogInfo?.let { (title, body) ->
        AlertDialog(
            onDismissRequest = { dialogInfo = null },
            title = { Text(title) },
            text = { Text(body) },
            confirmButton = {
                TextButton(onClick = { dialogInfo = null }) { Text("OK") }
            }
        )
    }
}

@Composable
private fun AboutItemCard(
    icon: ImageVector,
    title: String,
    onClick: () -> Unit
) {
    Card(
        onClick = onClick,
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 18.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(28.dp)
            )
            Spacer(modifier = Modifier.width(18.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}
