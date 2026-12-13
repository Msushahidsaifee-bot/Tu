package com.example.server

import com.example.model.NetworkLogEntry
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.net.Inet4Address
import java.net.InetAddress
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket
import java.net.URLDecoder
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.atomic.AtomicLong

data class ServerState(
    val isRunning: Boolean = false,
    val port: Int = 8080,
    val lanIp: String = "127.0.0.1",
    val activeProjectDir: String? = null
) {
    val localUrl: String get() = "http://127.0.0.1:$port/"
    val lanUrl: String get() = "http://$lanIp:$port/"
}

class LocalWebServer {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var serverSocket: ServerSocket? = null
    private var acceptJob: Job? = null
    private var projectRoot: File? = null
    private val requestId = AtomicLong(1)
    private val timeFmt = SimpleDateFormat("HH:mm:ss", Locale.getDefault())

    private val _state = MutableStateFlow(ServerState())
    val state: StateFlow<ServerState> = _state.asStateFlow()

    private val _networkLogs = MutableSharedFlow<NetworkLogEntry>(extraBufferCapacity = 64)
    val networkLogs: SharedFlow<NetworkLogEntry> = _networkLogs.asSharedFlow()

    @Synchronized
    fun start(rootDir: File, preferredPort: Int, allowLan: Boolean): ServerState {
        if (_state.value.isRunning &&
            projectRoot?.absolutePath == rootDir.absolutePath &&
            _state.value.port == preferredPort
        ) {
            return _state.value
        }
        stop()
        projectRoot = rootDir

        val bindAddr = if (allowLan) InetAddress.getByName("0.0.0.0") else InetAddress.getByName("127.0.0.1")
        val socket = runCatching {
            ServerSocket(preferredPort, 50, bindAddr)
        }.getOrElse {
            ServerSocket(0, 50, bindAddr)
        }
        serverSocket = socket
        val boundPort = socket.localPort
        val lanIp = if (allowLan) resolveLanIpAddress() else "127.0.0.1"
        val newState = ServerState(
            isRunning = true,
            port = boundPort,
            lanIp = lanIp,
            activeProjectDir = rootDir.absolutePath
        )
        _state.value = newState

        acceptJob = scope.launch {
            while (!socket.isClosed) {
                val client = runCatching { socket.accept() }.getOrNull() ?: break
                launch { handleClient(client, rootDir, boundPort, lanIp) }
            }
        }
        return newState
    }

    @Synchronized
    fun stop() {
        acceptJob?.cancel()
        acceptJob = null
        runCatching { serverSocket?.close() }
        serverSocket = null
        _state.value = _state.value.copy(isRunning = false)
    }

    private fun handleClient(socket: Socket, rootDir: File, port: Int, hostIp: String) {
        val started = System.currentTimeMillis()
        var reqMethod = "GET"
        var reqPath = "/"
        var status = 200
        try {
            socket.soTimeout = 10_000
            val input = BufferedInputStream(socket.getInputStream())
            val output = socket.getOutputStream()

            val requestLine = readLine(input) ?: return
            val parts = requestLine.split(" ")
            if (parts.size < 2) return
            reqMethod = parts[0].uppercase(Locale.ROOT)
            val rawTarget = parts[1]
            reqPath = rawTarget.substringBefore("?")
            val rawQuery = rawTarget.substringAfter("?", "")

            val reqHeaders = linkedMapOf<String, String>()
            while (true) {
                val line = readLine(input) ?: break
                if (line.isEmpty()) break
                val colon = line.indexOf(':')
                if (colon > 0) {
                    reqHeaders[line.substring(0, colon).trim().lowercase(Locale.ROOT)] =
                        line.substring(colon + 1).trim()
                }
            }

            val contentLength = reqHeaders["content-length"]?.toIntOrNull() ?: 0
            val bodyBytes = if (contentLength > 0) readFixedBytes(input, contentLength) else ByteArray(0)
            val bodyStr = String(bodyBytes, Charsets.UTF_8)

            val getParams = parseFormParams(rawQuery)
            val postParams = if (reqMethod == "POST") parseFormParams(bodyStr) else emptyMap()

            val decodedPath = URLDecoder.decode(reqPath, "UTF-8").trimStart('/')
            var targetFile = File(rootDir, decodedPath).canonicalFile
            val canonicalRoot = rootDir.canonicalPath

            if (!targetFile.path.startsWith(canonicalRoot)) {
                status = 403
                writeTextResponse(output, 403, "text/plain", "403 Forbidden")
                return
            }

            if (targetFile.isDirectory) {
                val phpIndex = File(targetFile, "index.php")
                val htmlIndex = File(targetFile, "index.html")
                targetFile = when {
                    phpIndex.exists() -> phpIndex
                    htmlIndex.exists() -> htmlIndex
                    else -> {
                        val listing = buildDirectoryListing(targetFile, reqPath)
                        writeTextResponse(output, 200, "text/html; charset=UTF-8", listing)
                        return
                    }
                }
            }

            if (!targetFile.exists() || !targetFile.isFile) {
                status = 404
                writeTextResponse(
                    output,
                    404,
                    "text/html; charset=UTF-8",
                    "<h1>404 Not Found</h1><p>File <code>$reqPath</code> was not found in project.</p>"
                )
                return
            }

            if (targetFile.extension.equals("php", ignoreCase = true)) {
                val serverMeta = mapOf(
                    "REQUEST_METHOD" to reqMethod,
                    "REQUEST_URI" to rawTarget,
                    "SERVER_PORT" to port.toString(),
                    "SERVER_ADDR" to hostIp,
                    "DOCUMENT_ROOT" to rootDir.absolutePath
                )
                val result = PhpInterpreter(rootDir, getParams, postParams, serverMeta)
                    .executeFile(targetFile)
                status = result.statusCode
                writeResponse(
                    output = output,
                    statusCode = result.statusCode,
                    headers = result.headers,
                    body = result.body.toByteArray(Charsets.UTF_8)
                )
            } else {
                val mime = mimeTypeFor(targetFile.extension)
                val bytes = targetFile.readBytes()
                writeResponse(
                    output = output,
                    statusCode = 200,
                    headers = mapOf("Content-Type" to mime),
                    body = bytes
                )
            }
        } catch (_: Throwable) {
            status = 500
        } finally {
            runCatching { socket.close() }
            val duration = System.currentTimeMillis() - started
            _networkLogs.tryEmit(
                NetworkLogEntry(
                    id = requestId.getAndIncrement(),
                    method = reqMethod,
                    url = reqPath,
                    status = status,
                    durationMs = duration,
                    timestamp = timeFmt.format(Date())
                )
            )
        }
    }

    private fun readLine(input: InputStream): String? {
        val buf = ByteArrayOutputStream()
        var prev = -1
        while (true) {
            val b = input.read()
            if (b == -1) return if (buf.size() == 0) null else buf.toString("UTF-8")
            if (b == '\n'.code) {
                val str = buf.toString("UTF-8")
                return if (prev == '\r'.code && str.isNotEmpty()) str.dropLast(1) else str
            }
            buf.write(b)
            prev = b
        }
    }

    private fun readFixedBytes(input: InputStream, length: Int): ByteArray {
        val out = ByteArray(length)
        var readTotal = 0
        while (readTotal < length) {
            val n = input.read(out, readTotal, length - readTotal)
            if (n <= 0) break
            readTotal += n
        }
        return out
    }

    private fun parseFormParams(raw: String): Map<String, String> {
        if (raw.isBlank()) return emptyMap()
        val map = linkedMapOf<String, String>()
        raw.split("&").forEach { pair ->
            val eq = pair.indexOf('=')
            if (eq > 0) {
                val k = runCatching { URLDecoder.decode(pair.substring(0, eq), "UTF-8") }.getOrDefault("")
                val v = runCatching { URLDecoder.decode(pair.substring(eq + 1), "UTF-8") }.getOrDefault("")
                if (k.isNotEmpty()) map[k] = v
            }
        }
        return map
    }

    private fun buildDirectoryListing(dir: File, reqPath: String): String {
        val items = dir.listFiles()?.filter { it.name != ".git" }?.sortedBy { it.name } ?: emptyList()
        val links = items.joinToString("") {
            val slash = if (it.isDirectory) "/" else ""
            val prefix = if (reqPath.endsWith("/")) reqPath else "$reqPath/"
            "<li><a href=\"$prefix${it.name}$slash\">${it.name}$slash</a></li>"
        }
        return "<html><body style='font-family:sans-serif;padding:24px'><h2>Index of $reqPath</h2><ul>$links</ul></body></html>"
    }

    private fun writeTextResponse(output: OutputStream, code: Int, contentType: String, text: String) {
        writeResponse(output, code, mapOf("Content-Type" to contentType), text.toByteArray(Charsets.UTF_8))
    }

    private fun writeResponse(
        output: OutputStream,
        statusCode: Int,
        headers: Map<String, String>,
        body: ByteArray
    ) {
        val reason = when (statusCode) {
            200 -> "OK"
            403 -> "Forbidden"
            404 -> "Not Found"
            500 -> "Internal Server Error"
            else -> "OK"
        }
        val sb = StringBuilder()
        sb.append("HTTP/1.1 $statusCode $reason\r\n")
        sb.append("Content-Length: ${body.size}\r\n")
        sb.append("Cache-Control: no-cache, no-store, must-revalidate\r\n")
        sb.append("Access-Control-Allow-Origin: *\r\n")
        sb.append("Connection: close\r\n")
        headers.forEach { (k, v) -> sb.append("$k: $v\r\n") }
        sb.append("\r\n")
        output.write(sb.toString().toByteArray(Charsets.UTF_8))
        output.write(body)
        output.flush()
    }

    private fun mimeTypeFor(ext: String): String = when (ext.lowercase(Locale.ROOT)) {
        "html", "htm" -> "text/html; charset=UTF-8"
        "css" -> "text/css; charset=UTF-8"
        "js", "mjs" -> "application/javascript; charset=UTF-8"
        "json" -> "application/json; charset=UTF-8"
        "svg" -> "image/svg+xml"
        "png" -> "image/png"
        "jpg", "jpeg" -> "image/jpeg"
        "gif" -> "image/gif"
        "webp" -> "image/webp"
        "ico" -> "image/x-icon"
        "woff" -> "font/woff"
        "woff2" -> "font/woff2"
        "ttf" -> "font/ttf"
        "xml" -> "application/xml; charset=UTF-8"
        "txt", "md" -> "text/plain; charset=UTF-8"
        else -> "application/octet-stream"
    }

    private fun resolveLanIpAddress(): String {
        return runCatching {
            val interfaces = NetworkInterface.getNetworkInterfaces() ?: return@runCatching "127.0.0.1"
            for (iface in interfaces) {
                if (!iface.isUp || iface.isLoopback) continue
                for (addr in iface.inetAddresses) {
                    if (addr is Inet4Address && !addr.isLoopbackAddress) {
                        return@runCatching addr.hostAddress ?: "127.0.0.1"
                    }
                }
            }
            "127.0.0.1"
        }.getOrElse { "127.0.0.1" }
    }
}
