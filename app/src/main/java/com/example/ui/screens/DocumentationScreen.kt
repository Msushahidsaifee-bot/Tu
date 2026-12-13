package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.ui.theme.JetBrainsMono

private data class DocSection(
    val title: String,
    val description: String,
    val example: String
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DocumentationScreen(onBack: () -> Unit) {
    val sections = listOf(
        DocSection(
            "HTML5 Document Structure",
            "Standard responsive HTML5 skeleton with UTF-8 encoding and mobile viewport.",
            "<!doctype html>\n<html lang=\"en\">\n<head>\n  <meta charset=\"UTF-8\">\n  <meta name=\"viewport\" content=\"width=device-width, initial-scale=1.0\">\n  <title>My Site</title>\n</head>\n<body>\n  <h1>Hello World</h1>\n</body>\n</html>"
        ),
        DocSection(
            "PHP & Superglobals",
            "Process GET/POST query parameters and output dynamic HTML via local PHP server.",
            "<?php\n\$name = \$_GET['name'] ?? 'Guest';\necho 'Hello, ' . htmlspecialchars(\$name);\n?>"
        ),
        DocSection(
            "SQLite PDO Database",
            "Initialize database from Server Ready panel and query db/database.sqlite directly in PHP.",
            "<?php\n\$pdo = new PDO('sqlite:db/database.sqlite');\n\$rows = \$pdo->query('SELECT * FROM items')->fetchAll();\nforeach (\$rows as \$r) {\n  echo '<p>' . \$r['title'] . '</p>';\n}\n?>"
        ),
        DocSection(
            "CSS Flexbox Layout",
            "Responsive centered layout container.",
            ".container {\n  display: flex;\n  flex-wrap: wrap;\n  gap: 16px;\n  justify-content: center;\n}"
        ),
        DocSection(
            "JavaScript Console & Fetch",
            "Use console.log and fetch() and inspect output in the DevTools gear button during preview.",
            "fetch('api.php')\n  .then(res => res.json())\n  .then(data => console.log(data));"
        )
    )

    Scaffold(
        contentWindowInsets = WindowInsets.safeDrawing,
        topBar = {
            TopAppBar(
                title = { Text("Web Reference Documentation") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                }
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            items(sections) { section ->
                Card(
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text(section.title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(section.description, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(modifier = Modifier.height(10.dp))
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surface
                        ) {
                            Text(
                                text = section.example,
                                fontFamily = JetBrainsMono,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}
