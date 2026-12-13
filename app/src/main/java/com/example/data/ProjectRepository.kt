package com.example.data

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.provider.OpenableColumns
import com.example.R
import com.example.model.ProjectFileItem
import com.example.model.ProjectTemplate
import com.example.model.WebProject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

class ProjectRepository(private val context: Context) {

    private val json = Json { ignoreUnknownKeys = true; prettyPrint = true }
    private val dateFormatter = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault())

    val projectsRootDir: File
        get() = File(context.filesDir, "projects").apply { if (!exists()) mkdirs() }

    private val indexFile: File
        get() = File(context.filesDir, "projects_index.json")

    private val exportsDir: File
        get() = File(context.cacheDir, "exports").apply { if (!exists()) mkdirs() }

    suspend fun loadProjects(): List<WebProject> = withContext(Dispatchers.IO) {
        if (!indexFile.exists()) return@withContext emptyList()
        runCatching {
            val list = json.decodeFromString<List<WebProject>>(indexFile.readText())
            list.filter { File(projectsRootDir, it.folderName).exists() }
                .sortedByDescending { it.updatedAt }
        }.getOrElse { emptyList() }
    }

    private fun saveIndex(projects: List<WebProject>) {
        indexFile.writeText(json.encodeToString(projects))
    }

    suspend fun getProject(projectId: String): WebProject? = withContext(Dispatchers.IO) {
        loadProjects().firstOrNull { it.id == projectId }
    }

    fun getProjectDir(project: WebProject): File = File(projectsRootDir, project.folderName)

    suspend fun createProject(
        name: String,
        template: ProjectTemplate,
        customIconUri: Uri? = null
    ): WebProject = withContext(Dispatchers.IO) {
        val cleanName = name.trim().ifBlank { "My Website" }
        val folderName = uniqueFolderName(cleanName)
        val dir = File(projectsRootDir, folderName).apply { mkdirs() }

        val files = ProjectTemplates.filesForTemplate(template, cleanName)
        files.forEach { (relPath, content) ->
            val outFile = File(dir, relPath)
            outFile.parentFile?.mkdirs()
            outFile.writeText(content)
        }

        val iconFile = File(dir, "favicon.png")
        writeProjectIcon(iconFile, customIconUri)

        val now = dateFormatter.format(Date())
        val project = WebProject(
            id = UUID.randomUUID().toString(),
            name = cleanName,
            folderName = folderName,
            iconPath = iconFile.absolutePath,
            createdAt = now,
            updatedAt = now,
            templateName = template.title,
            databaseInitialized = false
        )
        val current = loadProjects().toMutableList()
        current.add(0, project)
        saveIndex(current)
        project
    }

    suspend fun registerClonedProject(
        name: String,
        projectDir: File
    ): WebProject = withContext(Dispatchers.IO) {
        val iconFile = File(projectDir, "favicon.png")
        if (!iconFile.exists()) {
            writeProjectIcon(iconFile, null)
        }
        val now = dateFormatter.format(Date())
        val project = WebProject(
            id = UUID.randomUUID().toString(),
            name = name,
            folderName = projectDir.name,
            iconPath = if (iconFile.exists()) iconFile.absolutePath else null,
            createdAt = now,
            updatedAt = now,
            templateName = "Git Repository",
            databaseInitialized = false
        )
        val current = loadProjects().toMutableList()
        current.add(0, project)
        saveIndex(current)
        project
    }

    suspend fun importZipProject(zipUri: Uri, preferredName: String?): Result<WebProject> =
        withContext(Dispatchers.IO) {
            runCatching {
                val rawName = preferredName?.takeIf { it.isNotBlank() }
                    ?: queryFileName(zipUri)?.substringBeforeLast(".")
                    ?: "Imported Site"
                val folderName = uniqueFolderName(rawName)
                val targetDir = File(projectsRootDir, folderName).apply { mkdirs() }
                val canonicalTarget = targetDir.canonicalPath

                context.contentResolver.openInputStream(zipUri)?.use { input ->
                    ZipInputStream(BufferedInputStream(input)).use { zis ->
                        var entry: ZipEntry? = zis.nextEntry
                        while (entry != null) {
                            val outFile = File(targetDir, entry.name)
                            val canonicalOut = outFile.canonicalPath
                            if (!canonicalOut.startsWith(canonicalTarget + File.separator) &&
                                canonicalOut != canonicalTarget
                            ) {
                                throw SecurityException("Unsafe zip entry: ${entry.name}")
                            }
                            if (entry.isDirectory) {
                                outFile.mkdirs()
                            } else {
                                outFile.parentFile?.mkdirs()
                                FileOutputStream(outFile).use { fos ->
                                    zis.copyTo(fos)
                                }
                            }
                            zis.closeEntry()
                            entry = zis.nextEntry
                        }
                    }
                } ?: error("Cannot open selected archive")

                // If zip contained a single top-level directory, flatten if root has no index
                val topChildren = targetDir.listFiles() ?: emptyArray()
                if (topChildren.size == 1 && topChildren[0].isDirectory &&
                    !File(targetDir, "index.html").exists() &&
                    !File(targetDir, "index.php").exists()
                ) {
                    val inner = topChildren[0]
                    inner.listFiles()?.forEach { child ->
                        child.renameTo(File(targetDir, child.name))
                    }
                    inner.delete()
                }

                val favicon = File(targetDir, "favicon.png")
                if (!favicon.exists()) writeProjectIcon(favicon, null)

                val now = dateFormatter.format(Date())
                val project = WebProject(
                    id = UUID.randomUUID().toString(),
                    name = rawName,
                    folderName = folderName,
                    iconPath = favicon.absolutePath,
                    createdAt = now,
                    updatedAt = now,
                    templateName = "Imported ZIP"
                )
                val list = loadProjects().toMutableList()
                list.add(0, project)
                saveIndex(list)
                project
            }
        }

    suspend fun deleteProject(projectId: String) = withContext(Dispatchers.IO) {
        val list = loadProjects().toMutableList()
        val target = list.firstOrNull { it.id == projectId } ?: return@withContext
        getProjectDir(target).deleteRecursively()
        list.removeAll { it.id == projectId }
        saveIndex(list)
    }

    suspend fun renameProject(projectId: String, newName: String) = withContext(Dispatchers.IO) {
        val clean = newName.trim()
        if (clean.isEmpty()) return@withContext
        val list = loadProjects().map {
            if (it.id == projectId) it.copy(name = clean, updatedAt = dateFormatter.format(Date())) else it
        }
        saveIndex(list)
    }

    suspend fun initializeDatabase(projectId: String): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            val project = getProject(projectId) ?: error("Project not found")
            val projectDir = getProjectDir(project)
            val dbDir = File(projectDir, "db").apply { mkdirs() }
            val dbFile = File(dbDir, "database.sqlite")

            val db = SQLiteDatabase.openOrCreateDatabase(dbFile, null)
            db.use {
                it.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS items (
                        id INTEGER PRIMARY KEY AUTOINCREMENT,
                        title TEXT NOT NULL,
                        description TEXT,
                        created_at TEXT DEFAULT CURRENT_TIMESTAMP
                    );
                    """.trimIndent()
                )
                val cursor = it.rawQuery("SELECT COUNT(*) FROM items", null)
                val count = cursor.use { c -> if (c.moveToFirst()) c.getInt(0) else 0 }
                if (count == 0) {
                    it.execSQL(
                        "INSERT INTO items (title, description) VALUES ('Sample Record', 'Initialized with WebForge SQLite/MariaDB bridge');"
                    )
                }
            }

            val configFile = File(projectDir, "db_config.php")
            if (!configFile.exists()) {
                configFile.writeText(
                    """<?php
// Auto-generated database connection helper for ${project.name}
${'$'}pdo = new PDO('sqlite:db/database.sqlite');
?>
"""
                )
            }

            val updated = loadProjects().map {
                if (it.id == projectId) it.copy(databaseInitialized = true, updatedAt = dateFormatter.format(Date())) else it
            }
            saveIndex(updated)
            dbFile
        }
    }

    suspend fun listFiles(project: WebProject, subPath: String = ""): List<ProjectFileItem> =
        withContext(Dispatchers.IO) {
            val root = getProjectDir(project)
            val target = if (subPath.isBlank()) root else File(root, subPath)
            if (!target.exists() || !target.isDirectory) return@withContext emptyList()
            val items = target.listFiles()
                ?.filter { it.name != ".git" }
                ?.map { file ->
                    val rel = file.relativeTo(root).path.replace(File.separatorChar, '/')
                    ProjectFileItem(
                        name = file.name,
                        relativePath = rel,
                        absolutePath = file.absolutePath,
                        isDirectory = file.isDirectory,
                        sizeBytes = if (file.isDirectory) 0L else file.length(),
                        lastModifiedFormatted = dateFormatter.format(Date(file.lastModified())),
                        extension = file.extension.lowercase(Locale.ROOT)
                    )
                }
                ?.sortedWith(compareByDescending<ProjectFileItem> { it.isDirectory }.thenBy { it.name.lowercase() })
                ?: emptyList()
            items
        }

    suspend fun searchFiles(project: WebProject, query: String): List<ProjectFileItem> =
        withContext(Dispatchers.IO) {
            val root = getProjectDir(project)
            val q = query.trim().lowercase(Locale.ROOT)
            if (q.isEmpty()) return@withContext emptyList()
            root.walkTopDown()
                .onEnter { it.name != ".git" }
                .filter { it != root && it.name.lowercase(Locale.ROOT).contains(q) }
                .map { file ->
                    val rel = file.relativeTo(root).path.replace(File.separatorChar, '/')
                    ProjectFileItem(
                        name = file.name,
                        relativePath = rel,
                        absolutePath = file.absolutePath,
                        isDirectory = file.isDirectory,
                        sizeBytes = if (file.isDirectory) 0L else file.length(),
                        lastModifiedFormatted = dateFormatter.format(Date(file.lastModified())),
                        extension = file.extension.lowercase(Locale.ROOT)
                    )
                }
                .toList()
        }

    suspend fun readTextFile(project: WebProject, relativePath: String): String =
        withContext(Dispatchers.IO) {
            val file = File(getProjectDir(project), relativePath)
            if (file.exists() && file.isFile) file.readText() else ""
        }

    suspend fun writeTextFile(project: WebProject, relativePath: String, content: String) =
        withContext(Dispatchers.IO) {
            val file = File(getProjectDir(project), relativePath)
            file.parentFile?.mkdirs()
            file.writeText(content)
            touchProjectTimestamp(project.id)
        }

    suspend fun createFileOrFolder(
        project: WebProject,
        parentSubPath: String,
        name: String,
        isDirectory: Boolean
    ): Result<ProjectFileItem> = withContext(Dispatchers.IO) {
        runCatching {
            val clean = name.trim()
            require(clean.isNotBlank() && !clean.contains("..")) { "Invalid name" }
            val root = getProjectDir(project)
            val parent = if (parentSubPath.isBlank()) root else File(root, parentSubPath)
            val target = File(parent, clean)
            require(!target.exists()) { "$clean already exists" }
            if (isDirectory) {
                target.mkdirs()
            } else {
                target.parentFile?.mkdirs()
                target.writeText(defaultContentForExtension(target.extension))
            }
            touchProjectTimestamp(project.id)
            ProjectFileItem(
                name = target.name,
                relativePath = target.relativeTo(root).path.replace(File.separatorChar, '/'),
                absolutePath = target.absolutePath,
                isDirectory = target.isDirectory,
                sizeBytes = target.length(),
                lastModifiedFormatted = dateFormatter.format(Date(target.lastModified())),
                extension = target.extension.lowercase(Locale.ROOT)
            )
        }
    }

    suspend fun importFileIntoProject(
        project: WebProject,
        parentSubPath: String,
        uri: Uri
    ): Result<ProjectFileItem> = withContext(Dispatchers.IO) {
        runCatching {
            val root = getProjectDir(project)
            val parent = if (parentSubPath.isBlank()) root else File(root, parentSubPath)
            val fileName = queryFileName(uri) ?: "imported_${System.currentTimeMillis()}"
            val target = File(parent, fileName)
            context.contentResolver.openInputStream(uri)?.use { input ->
                FileOutputStream(target).use { output -> input.copyTo(output) }
            } ?: error("Unable to read selected file")
            touchProjectTimestamp(project.id)
            ProjectFileItem(
                name = target.name,
                relativePath = target.relativeTo(root).path.replace(File.separatorChar, '/'),
                absolutePath = target.absolutePath,
                isDirectory = false,
                sizeBytes = target.length(),
                lastModifiedFormatted = dateFormatter.format(Date(target.lastModified())),
                extension = target.extension.lowercase(Locale.ROOT)
            )
        }
    }

    suspend fun renameFile(project: WebProject, relativePath: String, newName: String): Result<Unit> =
        withContext(Dispatchers.IO) {
            runCatching {
                val clean = newName.trim()
                require(clean.isNotBlank() && !clean.contains("/") && !clean.contains("..")) { "Invalid name" }
                val file = File(getProjectDir(project), relativePath)
                val dest = File(file.parentFile, clean)
                require(!dest.exists()) { "Target already exists" }
                check(file.renameTo(dest)) { "Rename failed" }
                touchProjectTimestamp(project.id)
            }
        }

    suspend fun deleteFile(project: WebProject, relativePath: String) = withContext(Dispatchers.IO) {
        val file = File(getProjectDir(project), relativePath)
        file.deleteRecursively()
        touchProjectTimestamp(project.id)
    }

    suspend fun exportProjectToZip(project: WebProject): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            val root = getProjectDir(project)
            val safeName = project.folderName.replace(Regex("[^a-zA-Z0-9_-]"), "_")
            val outZip = File(exportsDir, "${safeName}.zip")
            if (outZip.exists()) outZip.delete()
            ZipOutputStream(BufferedOutputStream(FileOutputStream(outZip))).use { zos ->
                root.walkTopDown()
                    .onEnter { it.name != ".git" }
                    .filter { it.isFile }
                    .forEach { file ->
                        val entryName = file.relativeTo(root).path.replace(File.separatorChar, '/')
                        zos.putNextEntry(ZipEntry(entryName))
                        FileInputStream(file).use { fis -> fis.copyTo(zos) }
                        zos.closeEntry()
                    }
            }
            outZip
        }
    }

    suspend fun exportProjectToUri(project: WebProject, destUri: Uri): Result<Unit> =
        withContext(Dispatchers.IO) {
            runCatching {
                val zipFile = exportProjectToZip(project).getOrThrow()
                context.contentResolver.openOutputStream(destUri)?.use { out ->
                    FileInputStream(zipFile).use { input -> input.copyTo(out) }
                } ?: error("Cannot write to destination")
                Unit
            }
        }

    fun uniqueFolderName(baseName: String): String {
        val sanitized = baseName.lowercase(Locale.ROOT)
            .replace(Regex("[^a-z0-9_-]+"), "_")
            .trim('_')
            .ifBlank { "project" }
        var candidate = sanitized
        var counter = 1
        while (File(projectsRootDir, candidate).exists()) {
            candidate = "${sanitized}_${counter++}"
        }
        return candidate
    }

    private suspend fun touchProjectTimestamp(projectId: String) {
        val now = dateFormatter.format(Date())
        val updated = loadProjects().map {
            if (it.id == projectId) it.copy(updatedAt = now) else it
        }
        saveIndex(updated)
    }

    private fun writeProjectIcon(destFile: File, customIconUri: Uri?) {
        if (customIconUri != null) {
            runCatching {
                context.contentResolver.openInputStream(customIconUri)?.use { input ->
                    val bmp = BitmapFactory.decodeStream(input)
                    if (bmp != null) {
                        val scaled = Bitmap.createScaledBitmap(bmp, 192, 192, true)
                        FileOutputStream(destFile).use { fos ->
                            scaled.compress(Bitmap.CompressFormat.PNG, 100, fos)
                        }
                        return
                    }
                }
            }
        }
        val defaultBmp = BitmapFactory.decodeResource(context.resources, R.drawable.ic_launcher_art)
        if (defaultBmp != null) {
            val scaled = Bitmap.createScaledBitmap(defaultBmp, 192, 192, true)
            FileOutputStream(destFile).use { fos ->
                scaled.compress(Bitmap.CompressFormat.PNG, 100, fos)
            }
        }
    }

    private fun queryFileName(uri: Uri): String? {
        return context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
            val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            if (idx >= 0 && cursor.moveToFirst()) cursor.getString(idx) else null
        } ?: uri.lastPathSegment?.substringAfterLast('/')
    }

    private fun defaultContentForExtension(ext: String): String = when (ext.lowercase(Locale.ROOT)) {
        "html", "htm" -> """<!doctype html>
<html lang="en">
<head>
    <meta charset="UTF-8">
    <meta name="viewport" content="width=device-width, initial-scale=1.0">
    <title>Document</title>
</head>
<body>
    
</body>
</html>
"""
        "css" -> "/* Stylesheet */\nbody {\n    margin: 0;\n    padding: 0;\n}\n"
        "js" -> "// JavaScript\nconsole.log('Ready');\n"
        "php" -> "<?php\necho 'Hello from PHP!';\n?>\n"
        "json" -> "{\n    \"name\": \"project\"\n}\n"
        else -> ""
    }
}
