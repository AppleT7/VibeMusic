package com.vibemusic.app.data.remote

import android.content.Context
import android.os.Environment
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.net.Inet4Address
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket

class WifiTransferServer(
    private val context: Context,
    private val scope: CoroutineScope,
    private val onTrackUploaded: suspend (File) -> Unit
) {
    private var serverSocket: ServerSocket? = null
    private var serverJob: Job? = null

    private val _isRunning = MutableStateFlow(false)
    val isRunning: StateFlow<Boolean> = _isRunning.asStateFlow()

    private val _serverUrl = MutableStateFlow("")
    val serverUrl: StateFlow<String> = _serverUrl.asStateFlow()

    private val _uploadedCount = MutableStateFlow(0)
    val uploadedCount: StateFlow<Int> = _uploadedCount.asStateFlow()

    fun start(port: Int = 8765) {
        if (_isRunning.value) return
        _uploadedCount.value = 0
        serverJob = scope.launch(Dispatchers.IO) {
            runCatching {
                val ss = ServerSocket(port)
                serverSocket = ss
                val ip = getLocalIpAddress() ?: "127.0.0.1"
                _serverUrl.value = "http://$ip:$port"
                _isRunning.value = true

                while (isActive && !ss.isClosed) {
                    val client = runCatching { ss.accept() }.getOrNull() ?: break
                    launch(Dispatchers.IO) { handleClient(client) }
                }
            }.onFailure {
                stop()
            }
        }
    }

    fun stop() {
        runCatching { serverSocket?.close() }
        serverSocket = null
        serverJob?.cancel()
        serverJob = null
        _isRunning.value = false
    }

    private suspend fun handleClient(socket: Socket) {
        socket.use { s ->
            val input = s.getInputStream()
            val headerBytes = readUntilDoubleCrlf(input) ?: return
            val headerText = String(headerBytes, Charsets.ISO_8859_1)
            val lines = headerText.split("\r\n")
            val requestLine = lines.firstOrNull().orEmpty()

            if (requestLine.startsWith("GET ")) {
                val html = buildUploadHtml()
                val body = html.toByteArray(Charsets.UTF_8)
                val resp = buildString {
                    append("HTTP/1.1 200 OK\r\n")
                    append("Content-Type: text/html; charset=utf-8\r\n")
                    append("Content-Length: ${body.size}\r\n")
                    append("Connection: close\r\n\r\n")
                }
                s.getOutputStream().apply {
                    write(resp.toByteArray(Charsets.ISO_8859_1))
                    write(body)
                    flush()
                }
                return
            }

            if (requestLine.startsWith("POST /upload")) {
                val contentLen = lines.firstOrNull { it.lowercase().startsWith("content-length:") }
                    ?.substringAfter(":")?.trim()?.toIntOrNull() ?: 0
                val contentType = lines.firstOrNull { it.lowercase().startsWith("content-type:") }
                    ?.substringAfter(":")?.trim().orEmpty()
                val boundary = contentType.substringAfter("boundary=", "").trim()

                if (contentLen <= 0 || contentLen > 120 * 1024 * 1024 || boundary.isBlank()) {
                    sendText(s, "400 Bad Request", "Invalid upload")
                    return
                }

                val body = ByteArray(contentLen)
                var read = 0
                while (read < contentLen) {
                    val n = input.read(body, read, contentLen - read)
                    if (n <= 0) break
                    read += n
                }

                val saved = extractAndSaveMultipartFile(body, boundary)
                if (saved != null) {
                    onTrackUploaded(saved)
                    _uploadedCount.value += 1
                    sendText(s, "200 OK", "OK: ${saved.name}")
                } else {
                    sendText(s, "400 Bad Request", "Could not parse audio file")
                }
            } else {
                sendText(s, "404 Not Found", "Not found")
            }
        }
    }

    private fun extractAndSaveMultipartFile(body: ByteArray, boundary: String): File? {
        val boundaryBytes = "--$boundary".toByteArray(Charsets.ISO_8859_1)
        val headerEndMarker = "\r\n\r\n".toByteArray(Charsets.ISO_8859_1)
        val partHeaderEnd = indexOfBytes(body, headerEndMarker, 0)
        if (partHeaderEnd < 0) return null

        val partHeaders = String(body, 0, partHeaderEnd, Charsets.UTF_8)
        val filename = Regex("""filename="([^"]+)"""").find(partHeaders)?.groupValues?.getOrNull(1)
            ?.substringAfterLast("/")?.substringAfterLast("\\")?.trim()
            ?.takeIf { it.isNotBlank() } ?: "track_${System.currentTimeMillis()}.mp3"

        val dataStart = partHeaderEnd + 4
        val nextBoundary = indexOfBytes(body, boundaryBytes, dataStart)
        if (nextBoundary <= dataStart) return null
        var dataEnd = nextBoundary
        if (dataEnd >= 2 && body[dataEnd - 2] == '\r'.code.toByte() && body[dataEnd - 1] == '\n'.code.toByte()) {
            dataEnd -= 2
        }
        if (dataEnd <= dataStart) return null

        val musicDir = File(
            context.getExternalFilesDir(Environment.DIRECTORY_MUSIC) ?: context.filesDir,
            "downloads"
        ).apply { mkdirs() }
        val safeName = filename.replace(Regex("[\\\\/:*?\"<>|]"), "_")
        val dest = File(musicDir, safeName)
        FileOutputStream(dest).use { out ->
            out.write(body, dataStart, dataEnd - dataStart)
        }
        return dest
    }

    private fun readUntilDoubleCrlf(input: InputStream): ByteArray? {
        val buf = ByteArrayOutputStream()
        var state = 0
        while (buf.size() < 32 * 1024) {
            val b = input.read()
            if (b < 0) return null
            buf.write(b)
            state = when {
                (state == 0 || state == 2) && b == '\r'.code -> state + 1
                state == 1 && b == '\n'.code -> 2
                state == 3 && b == '\n'.code -> return buf.toByteArray()
                else -> 0
            }
        }
        return null
    }

    private fun indexOfBytes(haystack: ByteArray, needle: ByteArray, fromIndex: Int): Int {
        outer@ for (i in fromIndex..(haystack.size - needle.size)) {
            for (j in needle.indices) {
                if (haystack[i + j] != needle[j]) continue@outer
            }
            return i
        }
        return -1
    }

    private fun sendText(socket: Socket, status: String, msg: String) {
        val b = msg.toByteArray(Charsets.UTF_8)
        val resp = "HTTP/1.1 $status\r\nContent-Type: text/plain; charset=utf-8\r\nContent-Length: ${b.size}\r\nConnection: close\r\n\r\n"
        socket.getOutputStream().apply {
            write(resp.toByteArray(Charsets.ISO_8859_1))
            write(b)
            flush()
        }
    }

    private fun getLocalIpAddress(): String? {
        val interfaces = NetworkInterface.getNetworkInterfaces() ?: return null
        for (intf in interfaces) {
            if (!intf.isUp || intf.isLoopback) continue
            for (addr in intf.inetAddresses) {
                if (addr is Inet4Address && !addr.isLoopbackAddress) {
                    return addr.hostAddress
                }
            }
        }
        return null
    }

    private fun buildUploadHtml(): String = """
        <!doctype html>
        <html lang="ru">
        <head>
          <meta charset="utf-8" />
          <meta name="viewport" content="width=device-width,initial-scale=1" />
          <title>VibeMusic — Wi-Fi передача</title>
          <style>
            body { background:#121212; color:#fff; font-family:system-ui,sans-serif; max-width:560px; margin:40px auto; padding:20px; }
            .card { background:#1e1e1e; border-radius:16px; padding:24px; border:1px solid #2e2e2e; }
            h1 { color:#1ed760; margin-top:0; }
            .drop { border:2px dashed #1ed760; border-radius:12px; padding:32px; text-align:center; cursor:pointer; margin:16px 0; }
            button { background:#1ed760; color:#000; border:0; padding:12px 24px; border-radius:24px; font-weight:700; cursor:pointer; width:100%; font-size:16px; }
            #log { margin-top:14px; color:#b3b3b3; font-size:14px; white-space:pre-line; }
          </style>
        </head>
        <body>
          <div class="card">
            <h1>VibeMusic Wi-Fi</h1>
            <p>Выберите MP3, M4A, FLAC или WAV файлы с компьютера — они сразу появятся на телефоне без проводов и интернета.</p>
            <div class="drop" onclick="document.getElementById('files').click()">
              Нажмите сюда, чтобы выбрать аудиофайлы
              <input id="files" type="file" multiple accept="audio/*" style="display:none" />
            </div>
            <button onclick="uploadAll()">Отправить на телефон</button>
            <div id="log"></div>
          </div>
          <script>
            async function uploadAll() {
              const input = document.getElementById('files');
              const log = document.getElementById('log');
              if (!input.files.length) { log.textContent = 'Сначала выберите файлы.'; return; }
              log.textContent = 'Загрузка ' + input.files.length + ' файлов...';
              let ok = 0;
              for (const f of input.files) {
                const fd = new FormData();
                fd.append('file', f);
                const r = await fetch('/upload', { method:'POST', body: fd });
                if (r.ok) { ok++; log.textContent += '\n✓ ' + f.name; }
                else { log.textContent += '\n✗ ' + f.name; }
              }
              log.textContent += '\nГотово: ' + ok + ' из ' + input.files.length;
            }
          </script>
        </body>
        </html>
    """.trimIndent()
}
