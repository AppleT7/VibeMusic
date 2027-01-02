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

    companion object {
        private val ILLEGAL_FILENAME_CHARS = Regex("[\\\\/:*?\"<>|]")
        private val LEGACY_BRACKET_ID = Regex("""\s*\[[A-Za-z0-9_-]{6,}\]\s*$""")
        private val MULTI_SPACE = Regex("""\s+""")
        private val YOUTUBE_ID_PARAM = Regex("""[?&]v=([A-Za-z0-9_-]{11})(?:&|$)""")
        private val YOUTU_BE_PATH = Regex("""youtu\.be/([A-Za-z0-9_-]{11})(?:[?&/]|$)""")
        private val COOKIE_FLAG_TEXT = Regex("""(?i)(?:use\s+)?--cookies(?:-from-browser)?\s*\S*""")
        private val YT_CLIENT_CHAINS: List<String?> = listOf(
            "youtube:player_client=ios_producer,android_vr,tv_embedded",
            "youtube:player_client=tv,web_embedded,mweb",
            null
        )

        fun cleanDownloadBaseName(titleHint: String, maxLen: Int = 80): String {
            var cleaned = titleHint
                .replace(LEGACY_BRACKET_ID, "")
                .replace(ILLEGAL_FILENAME_CHARS, " ")
                .replace(MULTI_SPACE, " ")
                .trim()
                .trimEnd('.', ' ')
            cleaned = cleaned.replace(LEGACY_BRACKET_ID, "").trim().trimEnd('.', ' ')
            if (cleaned.length > maxLen) {
                cleaned = cleaned.take(maxLen).trim().trimEnd('.', ' ')
            }
            return cleaned.ifBlank { "track" }
        }

        fun resolveUniqueTargetFile(outputDir: File, baseName: String, ext: String): File {
            val cleanBase = cleanDownloadBaseName(baseName)
            val cleanExt = ext.trim().trimStart('.').lowercase().ifBlank { "m4a" }
            val primary = File(outputDir, "$cleanBase.$cleanExt")
            if (!primary.exists()) return primary
            for (index in 2..999) {
                val candidate = File(outputDir, "$cleanBase ($index).$cleanExt")
                if (!candidate.exists()) return candidate
            }
            return File(outputDir, "$cleanBase (${System.currentTimeMillis() % 10000}).$cleanExt")
        }

        fun normalizeYouTubeUrl(url: String): String {
            val trimmed = url.trim()
            return trimmed
                .replace(Regex("^https?://music\\.youtube\\.com/", RegexOption.IGNORE_CASE), "https://www.youtube.com/")
                .replace(Regex("^https?://m\\.youtube\\.com/", RegexOption.IGNORE_CASE), "https://www.youtube.com/")
        }

        private fun hostOf(url: String?): String {
            val raw = url?.trim().orEmpty()
            if (raw.isBlank()) return ""
            return runCatching {
                java.net.URI(raw).host?.lowercase().orEmpty()
            }.getOrDefault("")
        }

        fun isYouTubeUrl(url: String?): Boolean {
            val host = hostOf(url)
            return host == "youtube.com" || host.endsWith(".youtube.com") || host == "youtu.be"
        }

        fun isSoundCloudUrl(url: String?): Boolean {
            val host = hostOf(url)
            return host == "soundcloud.com" || host.endsWith(".soundcloud.com")
        }

        fun isSupportedDirectYtDlpUrl(url: String?): Boolean =
            isYouTubeUrl(url) || isSoundCloudUrl(url)

        fun extractYouTubeVideoId(url: String?): String? {
            val raw = url?.trim().orEmpty()
            if (raw.isBlank()) return null
            YOUTUBE_ID_PARAM.find(raw)?.let { return it.groupValues[1] }
            YOUTU_BE_PATH.find(raw)?.let { return it.groupValues[1] }
            return null
        }

        private val VALID_YT_ID = Regex("^[A-Za-z0-9_-]{11}$")
        private val searchJson = Json { ignoreUnknownKeys = true; isLenient = true }

        /**
         * Pure parser for yt-dlp `--flat-playlist --dump-single-json` output.
         * Tolerates warning lines before JSON, UTF-8 Cyrillic metadata, malformed entries,
         * non-11-char video IDs, and missing `entries`.
         */
        fun parseSearchJson(rawOutput: String, limit: Int = 25): List<OnlineTrack> {
            val start = rawOutput.indexOf('{')
            val end = rawOutput.lastIndexOf('}')
            val spanCandidate = if (start >= 0 && end > start) rawOutput.substring(start, end + 1) else ""
            val root = runCatching {
                if (spanCandidate.isNotBlank()) searchJson.parseToJsonElement(spanCandidate).jsonObject else null
            }.getOrNull() ?: rawOutput.lineSequence()
                .map { it.trim() }
                .filter { it.startsWith("{") && it.endsWith("}") }
                .mapNotNull { line -> runCatching { searchJson.parseToJsonElement(line).jsonObject }.getOrNull() }
                .firstOrNull { it.containsKey("entries") }
                ?: return emptyList()
            val entries = runCatching { root["entries"]?.jsonArray }.getOrNull() ?: return emptyList()
            return entries.mapNotNull { el ->
                val o = runCatching { el.jsonObject }.getOrNull() ?: return@mapNotNull null
                val id = o["id"]?.jsonPrimitive?.contentOrNull.orEmpty().trim()
                val title = o["title"]?.jsonPrimitive?.contentOrNull.orEmpty().trim()
                val artist = o["channel"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
                    ?: o["uploader"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
                    ?: "YouTube"
                val durationSec = o["duration"]?.jsonPrimitive?.longOrNull?.coerceAtLeast(0L) ?: 0L
                val url = o["webpage_url"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
                    ?: o["url"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
                    ?: (if (id.isNotBlank()) "https://www.youtube.com/watch?v=$id" else "")
                if (title.isBlank() || url.isBlank()) return@mapNotNull null
                val thumb = runCatching {
                    o["thumbnails"]?.jsonArray?.lastOrNull()?.jsonObject?.get("url")?.jsonPrimitive?.contentOrNull
                }.getOrNull() ?: (if (VALID_YT_ID.matches(id)) "https://i.ytimg.com/vi/$id/hqdefault.jpg" else null)
                val stableVideoId = id.takeIf { VALID_YT_ID.matches(it) }
                OnlineTrack(
                    id = "yt:${id.ifBlank { url.hashCode().toString() }}",
                    title = title,
                    artist = artist.trim(),
                    artworkUrl = thumb,
                    durationMs = durationSec * 1000L,
                    source = "YouTube",
                    webpageUrl = url,
                    provider = stableVideoId?.let { "youtube" },
                    providerTrackId = stableVideoId
                )
            }.take(limit.coerceIn(1, 50))
        }

        fun isAuthOrCookieError(raw: String): Boolean {
            val low = raw.lowercase()
            return listOf(
                "cookies",
                "--cookies-from-browser",
                "sign in to confirm",
                "not a bot",
                "confirm your age",
                "login required",
                "http error 403",
                "requested format is not available"
            ).any { low.contains(it) }
        }

        fun friendlyErrorMessage(raw: String): String {
            val trimmed = raw.trim()
            val low = trimmed.lowercase()
            return when {
                isAuthOrCookieError(trimmed) ->
                    "YouTube временно ограничил этот ролик. Попробуйте другой вариант трека из поиска."
                low.contains("unsupported url") ->
                    "Источник не поддерживает прямую загрузку."
                low.contains("превышено время ожидания") || low.contains("timed out") ->
                    "Превышено время ожидания загрузки."
                else -> {
                    val sanitized = trimmed
                        .lineSequence()
                        .lastOrNull { it.isNotBlank() }
                        .orEmpty()
                        .replace(COOKIE_FLAG_TEXT, "")
                        .replace(MULTI_SPACE, " ")
                        .trim()
                        .removePrefix("ERROR:")
                        .trim()
                    if (sanitized.isBlank() || isAuthOrCookieError(sanitized)) {
                        "Не удалось скачать трек."
                    } else {
                        sanitized.take(180)
                    }
                }
            }
        }
    }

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
            parseSearchJson(out, limit)
        }
    }

    suspend fun resolveStreamUrl(webpageUrl: String): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val tool = findYtDlp() ?: RuntimeToolInstaller.ensureYtDlp()
            val normalizedUrl = normalizeYouTubeUrl(webpageUrl)
            val clientChain = if (isYouTubeUrl(normalizedUrl)) YT_CLIENT_CHAINS else listOf(null)
            var lastError: Throwable? = null
            for (extractorArgs in clientChain) {
                val args = buildList {
                    add(tool.absolutePath)
                    add("--no-warnings")
                    add("--no-playlist")
                    add("--socket-timeout"); add("15")
                    add("--retries"); add("2")
                    add("--extractor-retries"); add("1")
                    if (extractorArgs != null) {
                        add("--extractor-args"); add(extractorArgs)
                    }
                    add("-f"); add("bestaudio[ext=m4a]/bestaudio[ext=mp4]/bestaudio/best")
                    add("-g")
                    add(normalizedUrl)
                }
                val attempt = runCatching {
                    val out = runInterruptible { run(args, 45) }
                    out.lineSequence().map { it.trim() }.firstOrNull { it.startsWith("http") }
                        ?: error("yt-dlp не вернул поток")
                }
                if (attempt.isSuccess) return@runCatching attempt.getOrThrow()
                lastError = attempt.exceptionOrNull()
                if (lastError is InterruptedException) throw lastError
            }
            throw (lastError ?: IllegalStateException("yt-dlp не вернул поток"))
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
            val normalizedUrl = normalizeYouTubeUrl(webpageUrl)
            val requestedFormat = format.trim().lowercase()
            val convertFormat = requestedFormat in setOf("mp3", "m4a", "aac", "wav", "flac", "opus")
            // Original source audio does not require FFmpeg; install it only for conversion.
            val ffmpeg = if (convertFormat) findFfmpeg() ?: RuntimeToolInstaller.ensureFfmpeg() else null
            val availableFfmpeg = ffmpeg ?: findFfmpeg()
            val cleanBase = cleanDownloadBaseName(titleHint)
            val tmpPrefix = ".vm_dl_${java.util.UUID.randomUUID().toString().take(8)}"
            val template = File(outputDir, "$tmpPrefix.%(ext)s").absolutePath
            val ignoredTempExts = setOf("part", "ytdl", "webp", "jpg", "jpeg", "png", "json", "description", "temp")
            val clientChain = if (isYouTubeUrl(normalizedUrl)) YT_CLIENT_CHAINS else listOf(null)
            try {
                var producedFile: File? = null
                var lastError: Throwable? = null
                for (extractorArgs in clientChain) {
                    outputDir.listFiles { f -> f.isFile && f.name.startsWith("$tmpPrefix.") }
                        ?.forEach { runCatching { it.delete() } }
                    val args = buildList {
                        add(tool.absolutePath)
                        add("--no-warnings")
                        add("--no-playlist")
                        add("--socket-timeout"); add("15")
                        add("--retries"); add("2")
                        add("--fragment-retries"); add("2")
                        add("--extractor-retries"); add("1")
                        if (extractorArgs != null) {
                            add("--extractor-args"); add(extractorArgs)
                        }
                        if (convertFormat) {
                            add("-x")
                            add("--audio-format"); add(requestedFormat)
                            add("--audio-quality"); add("0")
                        } else {
                            add("-f"); add("bestaudio[ext=m4a]/bestaudio/best")
                        }
                        add("-o"); add(template)
                        add("--print"); add("after_move:filepath")
                        if (availableFfmpeg != null) {
                            add("--ffmpeg-location"); add(availableFfmpeg.absolutePath)
                            add("--add-metadata")
                        }
                        add(normalizedUrl)
                    }
                    val attempt = runCatching {
                        val out = runInterruptible { run(args, timeoutSeconds) }
                        val printedPath = out.lineSequence().map { it.trim() }
                            .lastOrNull { it.isNotBlank() && File(it).exists() }
                        val candidate = printedPath?.let(::File)
                            ?: outputDir.listFiles { f ->
                                f.isFile && f.length() > 0L &&
                                    f.name.startsWith("$tmpPrefix.") &&
                                    f.extension.lowercase() !in ignoredTempExts
                            }?.maxByOrNull { it.length() }
                        candidate ?: error("yt-dlp завершился, но файл не найден: ${out.takeLast(300)}")
                    }
                    if (attempt.isSuccess) {
                        producedFile = attempt.getOrThrow()
                        break
                    }
                    lastError = attempt.exceptionOrNull()
                    if (lastError is InterruptedException) throw lastError
                }
                val tempFile = producedFile ?: throw (lastError ?: IllegalStateException("Не удалось скачать трек"))
                val targetFile = resolveUniqueTargetFile(outputDir, cleanBase, tempFile.extension.ifBlank { "m4a" })
                if (!tempFile.renameTo(targetFile)) {
                    tempFile.copyTo(targetFile, overwrite = true)
                    runCatching { tempFile.delete() }
                }
                targetFile
            } finally {
                outputDir.listFiles { f -> f.isFile && f.name.startsWith("$tmpPrefix.") }
                    ?.forEach { runCatching { it.delete() } }
            }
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
