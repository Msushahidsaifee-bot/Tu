package com.example.data

import com.example.model.GitCommitItem
import com.example.model.GitStatusInfo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.eclipse.jgit.api.Git
import org.eclipse.jgit.transport.UsernamePasswordCredentialsProvider
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class GitRepositoryManager {

    private val commitDateFormat = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault())

    suspend fun cloneRepository(
        remoteUrl: String,
        targetDir: File,
        branch: String? = null,
        username: String = "",
        password: String = "",
        onProgress: (stage: String, progress: Float?) -> Unit = { _, _ -> }
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val cleanUrl = remoteUrl.trim()
            require(cleanUrl.startsWith("http://") || cleanUrl.startsWith("https://")) {
                "Remote URI must start with https:// or http://"
            }
            if (targetDir.exists()) targetDir.deleteRecursively()
            targetDir.mkdirs()

            onProgress("Connecting to remote...", null)

            val monitor = object : org.eclipse.jgit.lib.ProgressMonitor {
                private var currentTask = "Cloning repository..."
                private var totalWork = 0
                private var completedWork = 0
                private var lastEmitMs = 0L

                override fun start(totalTasks: Int) {}

                override fun beginTask(title: String?, totalWork: Int) {
                    currentTask = title?.takeIf { it.isNotBlank() } ?: "Cloning..."
                    this.totalWork = totalWork
                    this.completedWork = 0
                    val frac = if (totalWork > 0) 0f else null
                    onProgress(currentTask, frac)
                }

                override fun update(completed: Int) {
                    completedWork += completed
                    val now = System.currentTimeMillis()
                    if (now - lastEmitMs > 120L || (totalWork > 0 && completedWork >= totalWork)) {
                        lastEmitMs = now
                        val frac = if (totalWork > 0) {
                            (completedWork.toFloat() / totalWork.toFloat()).coerceIn(0f, 1f)
                        } else null
                        onProgress(currentTask, frac)
                    }
                }

                override fun endTask() {
                    if (totalWork > 0) {
                        onProgress(currentTask, 1f)
                    }
                }

                override fun isCancelled(): Boolean = false
            }

            val cmd = Git.cloneRepository()
                .setURI(cleanUrl)
                .setDirectory(targetDir)
                .setProgressMonitor(monitor)

            if (!branch.isNullOrBlank()) {
                cmd.setBranch(branch.trim())
            }
            if (username.isNotBlank() || password.isNotBlank()) {
                cmd.setCredentialsProvider(
                    UsernamePasswordCredentialsProvider(username.trim(), password.trim())
                )
            }
            cmd.call().use { }
            Unit
        }
    }

    suspend fun initRepository(projectDir: File): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            Git.init().setDirectory(projectDir).call().use { }
            Unit
        }
    }

    suspend fun getStatus(projectDir: File): GitStatusInfo = withContext(Dispatchers.IO) {
        val gitDir = File(projectDir, ".git")
        if (!gitDir.exists()) {
            return@withContext GitStatusInfo(isGitRepo = false)
        }
        runCatching {
            Git.open(projectDir).use { git ->
                val repo = git.repository
                val branch = repo.branch ?: "main"
                val remoteUrl = repo.config.getString("remote", "origin", "url") ?: ""
                val status = git.status().call()
                val commits = runCatching {
                    git.log().setMaxCount(15).call().map { rev ->
                        GitCommitItem(
                            shortHash = rev.id.abbreviate(7).name(),
                            message = rev.shortMessage,
                            author = rev.authorIdent.name,
                            date = commitDateFormat.format(Date(rev.commitTime.toLong() * 1000L))
                        )
                    }
                }.getOrElse { emptyList() }

                GitStatusInfo(
                    isGitRepo = true,
                    branchName = branch,
                    remoteUrl = remoteUrl,
                    modifiedFiles = status.modified.toList().sorted(),
                    untrackedFiles = status.untracked.toList().sorted(),
                    stagedFiles = (status.added + status.changed).toList().sorted(),
                    commits = commits
                )
            }
        }.getOrElse {
            GitStatusInfo(isGitRepo = false)
        }
    }

    suspend fun stageAllAndCommit(
        projectDir: File,
        message: String,
        authorName: String = "WebForge Developer",
        authorEmail: String = "dev@webforge.local"
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            require(message.isNotBlank()) { "Commit message cannot be empty" }
            Git.open(projectDir).use { git ->
                git.add().addFilepattern(".").call()
                git.commit()
                    .setMessage(message.trim())
                    .setAuthor(authorName.ifBlank { "WebForge Developer" }, authorEmail)
                    .call()
            }
            Unit
        }
    }

    suspend fun createBranch(projectDir: File, branchName: String): Result<Unit> =
        withContext(Dispatchers.IO) {
            runCatching {
                val clean = branchName.trim()
                require(clean.isNotBlank()) { "Branch name cannot be empty" }
                Git.open(projectDir).use { git ->
                    git.checkout().setCreateBranch(true).setName(clean).call()
                }
                Unit
            }
        }

    suspend fun pull(projectDir: File, username: String = "", password: String = ""): Result<String> =
        withContext(Dispatchers.IO) {
            runCatching {
                Git.open(projectDir).use { git ->
                    val cmd = git.pull()
                    if (username.isNotBlank() || password.isNotBlank()) {
                        cmd.setCredentialsProvider(
                            UsernamePasswordCredentialsProvider(username.trim(), password.trim())
                        )
                    }
                    val res = cmd.call()
                    if (res.isSuccessful) "Pull successful" else "Pull finished with conflicts"
                }
            }
        }

    suspend fun push(projectDir: File, username: String = "", password: String = ""): Result<String> =
        withContext(Dispatchers.IO) {
            runCatching {
                Git.open(projectDir).use { git ->
                    val cmd = git.push()
                    if (username.isNotBlank() || password.isNotBlank()) {
                        cmd.setCredentialsProvider(
                            UsernamePasswordCredentialsProvider(username.trim(), password.trim())
                        )
                    }
                    cmd.call()
                    "Pushed changes to origin"
                }
            }
        }

    suspend fun discardFileChanges(projectDir: File, relativePath: String): Result<Unit> =
        withContext(Dispatchers.IO) {
            runCatching {
                Git.open(projectDir).use { git ->
                    val status = git.status().addPath(relativePath).call()
                    if (status.untracked.contains(relativePath)) {
                        File(projectDir, relativePath).delete()
                    } else {
                        git.checkout().addPath(relativePath).call()
                    }
                }
                Unit
            }
        }
}
