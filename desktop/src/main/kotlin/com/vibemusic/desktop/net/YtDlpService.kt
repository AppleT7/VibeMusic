package com.vibemusic.desktop.net

import com.vibemusic.desktop.core.AppBuildInfo
import com.vibemusic.desktop.core.DesktopAppPaths
import com.vibemusic.desktop.core.OnlineTrack
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runInterruptible
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import java.io.File
import java.util.concurrent.TimeUnit

class YtDlpService {
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    private fun isWindows(): Boolean = System.getProperty("os.name").lowercase().contains("win")

    fun findYtDlp(): File? {
        val exe = if (isWindows()) "yt-dlp.exe" else "yt-dlp"
        val candidates = buildList {
            System.getenv("VIBEMUSIC_YTDLP")?.let { add(File(it)) }
            AppBuildInfo.appResourcesDir?.let {
                add(File(it, "bin/$exe"))
                add(File(it, exe))
            }
            add(File("resources/bin/$exe"))
            add(File(DesktopAppPaths.toolsDir, "bin/$exe"))
            add(File("resources/$exe"))
            // Dev convenience: repo-level tools
            add(File("../tools/$exe"))
        }
        candidates.firstOrNull { it.exists() && it.canExecute() }?.let { return it }
        candidates.firstOrNull { it.exists() }?.let { return it }
        val pathName = System.getenv("PATH").orEmpty()
        pathName.split(File.pathSeparatorChar).forEach { dir ->
            val f = File(dir, exe)
            if (f.exists()) return f
        }
        return null
    }

    fun findFfmpeg(): File? {
        val exe = if (isWindows()) "ffmpeg.exe" else "ffmpeg"
        val candidates = buildList {
            System.getenv("VIBEMUSIC_FFMPEG")?.let { add(File(it)) }
            AppBuildInfo.appResourcesDir?.let {
                add(File(it, "bin/$exe"))
                add(File(it, exe))
            }
            add(File("resources/bin/$exe"))
            add(File(DesktopAppPaths.toolsDir, "bin/$exe"))
        }
        candidates.firstOrNull { it.exists() }?.let { return it }
        System.getenv("PATH").orEmpty().split(File.pathSeparatorChar).forEach { dir ->
            val f = File(dir, exe)
            if (f.exists()) return f
        }
        return null
    }

    fun toolsStatus(): String {
        val yt = findYtDlp()?.let { "yt-dlp: ${it.name}" } ?: "yt-dlp: установится автоматически при первом использовании"
        val ff = findFfmpeg()?.let { "ffmpeg: ${it.name}" } ?: "ffmpeg: не нужен для исходных форматов; установится для MP3"
        return "$yt • $ff"
    }

    suspend fun search(query: String, limit: Int = 12): Result<List<OnlineTrack>> = withContext(Dispatchers.IO) {
        runCatching {
            val tool = findYtDlp() ?: RuntimeToolInstaller.ensureYtDlp()
            val args = listOf(
                tool.absolutePath,
                "ytsearch${limit.coerceIn(1, 25)}:${query.trim()}",
                "--flat-playlist",
                "--dump-single-json",
                "--no-warnings",
                "--skip-download",
                "--socket-timeout", "15"
            )
            val out = runInterruptible { run(args, 60) }
            val jsonLine = out.lineSequence().firstOrNull { it.trimStart().startsWith("{") } ?: out.trim()
            val root = json.parseToJsonElement(jsonLine).jsonObject
            val entries = root["entries"]?.jsonArray ?: return@runCatching emptyList()
            entries.mapNotNull { el ->
                val o = runCatching { el.jsonObject }.getOrNull() ?: return@mapNotNull null
                val id = o["id"]?.jsonPrimitive?.contentOrNull.orEmpty()
                val title = o["title"]?.jsonPrimitive?.contentOrNull.orEmpty()
                val artist = o["channel"]?.jsonPrimitive?.contentOrNull
                    ?: o["uploader"]?.jsonPrimitive?.contentOrNull
                    ?: "YouTube"
                val durationSec = o["duration"]?.jsonPrimitive?.longOrNull ?: 0L
                val url = o["webpage_url"]?.jsonPrimitive?.contentOrNull
                    ?: o["url"]?.jsonPrimitive?.contentOrNull
                    ?: (if (id.isNotBlank()) "https://www.youtube.com/watch?v=$id" else "")
                if (title.isBlank() || url.isBlank()) return@mapNotNull null
                val thumb = o["thumbnails"]?.jsonArray?.lastOrNull()?.jsonObject?.get("url")
                    ?.jsonPrimitive?.contentOrNull
                    ?: (if (id.isNotBlank()) "https://i.ytimg.com/vi/$id/hqdefault.jpg" else null)
                val stableVideoId = id.takeIf { it.matches(Regex("^[A-Za-z0-9_-]{11}$")) }
                OnlineTrack(
                    id = "yt:${id.ifBlank { url.hashCode().toString() }}",
                    title = title,
                    artist = artist,
                    artworkUrl = thumb,
                    durationMs = durationSec * 1000L,
                    source = "YouTube",
                    webpageUrl = url,
                    provider = stableVideoId?.let { "youtube" },
                    providerTrackId = stableVideoId
                )
            }
        }
    }

    suspend fun resolveStreamUrl(webpageUrl: String): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val tool = findYtDlp() ?: RuntimeToolInstaller.ensureYtDlp()
            val args = listOf(
                tool.absolutePath,
                "--no-warnings",
                "--no-playlist",
                "--socket-timeout", "15",
                "--retries", "2",
                "--extractor-retries", "1",
                "-f", "bestaudio[ext=m4a]/bestaudio[ext=mp4]/bestaudio/best",
                "-g",
                webpageUrl
            )
            val out = runInterruptible { run(args, 45) }
            out.lineSequence().map { it.trim() }.firstOrNull { it.startsWith("http") }
                ?: error("yt-dlp не вернул поток")
        }
    }

    suspend fun downloadAudio(
        webpageUrl: String,
        outputDir: File,
        format: String = "best",
        titleHint: String = "",
        timeoutSeconds: Long = 240
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            val tool = findYtDlp() ?: RuntimeToolInstaller.ensureYtDlp()
            outputDir.mkdirs()
            val requestedFormat = format.trim().lowercase()
            val convertFormat = requestedFormat in setOf("mp3", "m4a", "aac", "wav", "flac", "opus")
            // Original source audio does not require FFmpeg; install it only for conversion.
            val ffmpeg = if (convertFormat) findFfmpeg() ?: RuntimeToolInstaller.ensureFfmpeg() else null
            val safeHint = titleHint.replace(Regex("[\\\\/:*?\"<>|]"), "_").take(60).ifBlank { "track" }
            val template = File(outputDir, "$safeHint [%(id)s].%(ext)s").absolutePath
            val args = buildList {
                add(tool.absolutePath)
                add("--no-warnings")
                add("--no-playlist")
                add("--socket-timeout"); add("15")
                add("--retries"); add("2")
                add("--fragment-retries"); add("2")
                add("--extractor-retries"); add("1")
                if (convertFormat) {
                    add("-x")
                    add("--audio-format"); add(requestedFormat)
                    add("--audio-quality"); add("0")
                } else {
                    add("-f"); add("bestaudio[ext=m4a]/bestaudio/best")
                }
                add("-o"); add(template)
                add("--print"); add("after_move:filepath")
                if (ffmpeg != null) {
                    add("--ffmpeg-location"); add(ffmpeg.absolutePath)
                }
                add(webpageUrl)
            }
            val out = runInterruptible { run(args, timeoutSeconds) }
            val path = out.lineSequence().map { it.trim() }.lastOrNull { it.isNotBlank() && File(it).exists() }
                ?: error("yt-dlp завершился, но файл не найден: ${out.takeLast(300)}")
            File(path)
        }
    }

    private fun run(args: List<String>, timeoutSeconds: Long): String {
        val pb = ProcessBuilder(args).redirectErrorStream(true)
        pb.environment()["PYTHONIOENCODING"] = "utf-8"
        pb.environment()["PYTHONUTF8"] = "1"
        val proc = pb.start()
        val buf = StringBuilder()
        val drain = Thread {
            runCatching {
                proc.inputStream.bufferedReader(Charsets.UTF_8).use { reader ->
                    val chunk = CharArray(4096)
                    while (true) {
                        val n = reader.read(chunk)
                        if (n < 0) break
                        buf.append(chunk, 0, n)
                        if (buf.length > 8_000_000) buf.delete(0, buf.length - 8_000_000)
                    }
                }
            }
        }
        drain.isDaemon = true
        drain.start()
        val finished = try {
            proc.waitFor(timeoutSeconds, TimeUnit.SECONDS)
        } catch (e: InterruptedException) {
            proc.destroyForcibly()
            drain.join(500)
            throw e
        }
        if (!finished) {
            proc.destroyForcibly()
            drain.join(1500)
            error("Превышено время ожидания (${timeoutSeconds}с)")
        }
        drain.join(2500)
        val out = buf.toString()
        if (proc.exitValue() != 0) {
            error(out.lineSequence().lastOrNull { it.isNotBlank() }?.take(300) ?: "Ошибка yt-dlp")
        }
        return out
    }
}
