package com.vibemusic.app.data.remote

import com.vibemusic.app.data.local.TrackEntity
import com.vibemusic.app.player.PlaybackUiState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.Inet4Address
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket

class VibeJamServer(
    private val scope: CoroutineScope,
    private val tracksProvider: () -> List<TrackEntity>,
    private val playbackProvider: () -> PlaybackUiState,
    private val onGuestAddToQueue: (TrackEntity) -> Unit
) {
    private var serverSocket: ServerSocket? = null
    private var job: Job? = null

    private val _isRunning = MutableStateFlow(false)
    val isRunning: StateFlow<Boolean> = _isRunning.asStateFlow()

    private val _jamUrl = MutableStateFlow("")
    val jamUrl: StateFlow<String> = _jamUrl.asStateFlow()

    private val _guestRequestsCount = MutableStateFlow(0)
    val guestRequestsCount: StateFlow<Int> = _guestRequestsCount.asStateFlow()

    fun start(port: Int = 8766) {
        if (_isRunning.value) return
        _guestRequestsCount.value = 0
        job = scope.launch(Dispatchers.IO) {
            runCatching {
                val ss = ServerSocket(port)
                serverSocket = ss
                val ip = getLocalIpAddress() ?: "127.0.0.1"
                _jamUrl.value = "http://$ip:$port"
                _isRunning.value = true

                while (isActive && !ss.isClosed) {
                    val sock = runCatching { ss.accept() }.getOrNull() ?: break
                    launch(Dispatchers.IO) { handleSocket(sock) }
                }
            }.onFailure { stop() }
        }
    }

    fun stop() {
        runCatching { serverSocket?.close() }
        serverSocket = null
        job?.cancel()
        job = null
        _isRunning.value = false
    }

    private fun handleSocket(socket: Socket) {
        socket.use { s ->
            val reader = BufferedReader(InputStreamReader(s.getInputStream(), Charsets.UTF_8))
            val requestLine = reader.readLine() ?: return
            while (true) {
                val line = reader.readLine() ?: break
                if (line.isEmpty()) break
            }

            when {
                requestLine.startsWith("GET /api/state") -> {
                    val st = playbackProvider()
                    val all = tracksProvider()
                    val tracksJson = JSONArray()
                    all.take(250).forEach { t ->
                        tracksJson.put(JSONObject().apply {
                            put("id", t.id)
                            put("title", t.title)
                            put("artist", t.artist)
                        })
                    }
                    val queueJson = JSONArray()
                    st.queue.take(25).forEach { t ->
                        queueJson.put("${t.artist} — ${t.title}")
                    }
                    val payload = JSONObject().apply {
                        put("nowTitle", st.currentTrack?.title ?: "Очередь пуста")
                        put("nowArtist", st.currentTrack?.artist ?: "Vibe Jam")
                        put("queue", queueJson)
                        put("tracks", tracksJson)
                    }.toString()
                    sendResponse(s, "200 OK", "application/json; charset=utf-8", payload)
                }

                requestLine.startsWith("POST /api/queue") -> {
                    val idStr = Regex("""id=(\d+)""").find(requestLine)?.groupValues?.getOrNull(1)
                    val trackId = idStr?.toLongOrNull()
                    val track = trackId?.let { id -> tracksProvider().firstOrNull { it.id == id } }
                    if (track != null) {
                        scope.launch(Dispatchers.Main) { onGuestAddToQueue(track) }
                        _guestRequestsCount.value += 1
                        sendResponse(s, "200 OK", "application/json; charset=utf-8", """{"ok":true}""")
                    } else {
                        sendResponse(s, "404 Not Found", "text/plain", "Not found")
                    }
                }

                else -> {
                    sendResponse(s, "200 OK", "text/html; charset=utf-8", buildJamHtml())
                }
            }
        }
    }

    private fun sendResponse(socket: Socket, status: String, contentType: String, body: String) {
        val bytes = body.toByteArray(Charsets.UTF_8)
        val headers = "HTTP/1.1 $status\r\nContent-Type: $contentType\r\nContent-Length: ${bytes.size}\r\nConnection: close\r\n\r\n"
        socket.getOutputStream().apply {
            write(headers.toByteArray(Charsets.ISO_8859_1))
            write(bytes)
            flush()
        }
    }

    private fun getLocalIpAddress(): String? {
        val interfaces = NetworkInterface.getNetworkInterfaces() ?: return null
        for (intf in interfaces) {
            if (!intf.isUp || intf.isLoopback) continue
            for (addr in intf.inetAddresses) {
                if (addr is Inet4Address && !addr.isLoopbackAddress) return addr.hostAddress
            }
        }
        return null
    }

    private fun buildJamHtml(): String = """
        <!doctype html>
        <html lang="ru">
        <head>
          <meta charset="utf-8" />
          <meta name="viewport" content="width=device-width,initial-scale=1" />
          <title>Vibe Jam — Общая очередь</title>
          <style>
            body { background:#101010; color:#fff; font-family:system-ui,sans-serif; max-width:600px; margin:0 auto; padding:16px; }
            h1 { color:#1ed760; margin:8px 0; font-size:22px; }
            .card { background:#1c1c1c; border-radius:14px; padding:14px; margin-bottom:14px; }
            input { width:100%; box-sizing:border-box; padding:10px 12px; border-radius:10px; border:0; background:#282828; color:#fff; margin-bottom:10px; }
            .row { display:flex; justify-content:space-between; align-items:center; padding:8px 0; border-bottom:1px solid #2a2a2a; }
            button { background:#1ed760; color:#000; border:0; padding:7px 14px; border-radius:20px; font-weight:700; cursor:pointer; }
            .muted { color:#b3b3b3; font-size:13px; }
          </style>
        </head>
        <body>
          <h1>Vibe Jam • Общая очередь</h1>
          <div class="card">
            <div class="muted">Сейчас играет</div>
            <div id="now" style="font-size:18px;font-weight:700;margin-top:4px;">Загрузка...</div>
          </div>
          <div class="card">
            <input id="q" placeholder="Поиск трека в библиотеке..." oninput="renderTracks()" />
            <div id="list"></div>
          </div>
          <script>
            let allTracks = [];
            async function loadState() {
              const r = await fetch('/api/state');
              const d = await r.json();
              document.getElementById('now').textContent = d.nowArtist + ' — ' + d.nowTitle;
              allTracks = d.tracks || [];
              renderTracks();
            }
            function renderTracks() {
              const q = (document.getElementById('q').value || '').toLowerCase();
              const filtered = allTracks.filter(t => (t.title + ' ' + t.artist).toLowerCase().includes(q)).slice(0, 60);
              document.getElementById('list').innerHTML = filtered.map(t =>
                '<div class="row"><div><div><b>' + t.title + '</b></div><div class="muted">' + t.artist + '</div></div>' +
                '<button onclick="add(' + t.id + ', this)">+ В очередь</button></div>'
              ).join('');
            }
            async function add(id, btn) {
              btn.disabled = true; btn.textContent = 'Добавлено';
              await fetch('/api/queue?id=' + id, { method:'POST' });
            }
            loadState();
            setInterval(loadState, 4000);
          </script>
        </body>
        </html>
    """.trimIndent()
}
