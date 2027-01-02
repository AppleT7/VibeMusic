package com.vibemusic.desktop.core

import org.jaudiotagger.audio.AudioFileIO
import org.jaudiotagger.tag.FieldKey
import java.io.File
import java.util.UUID
import kotlin.math.abs

object DesktopM3uCodec {

    fun exportM3u8(playlistName: String, tracks: List<DesktopTrackRecord>): String = buildString {
        appendLine("#EXTM3U")
        appendLine("#PLAYLIST:${playlistName.replace('\n', ' ').trim()}")
        for (track in tracks) {
            val location = track.localPath?.takeIf { it.isNotBlank() }
                ?: track.webpageUrl?.takeIf { it.isNotBlank() }
                ?: continue
            val durationSec = if (track.durationMs > 0L) track.durationMs / 1000L else -1L
            val label = listOf(track.artist.trim(), track.title.trim())
                .filter { it.isNotBlank() }
                .joinToString(" - ")
                .ifBlank { "Без названия" }
            appendLine("#EXTINF:$durationSec,$label")
            appendLine(location)
        }
    }

    fun importM3u8(raw: String, fallbackName: String, baseDir: File? = null): DesktopPlaylist {
        val cleanedRaw = raw.removePrefix("\uFEFF")
        val lines = cleanedRaw.lineSequence().map { it.trim().removePrefix("\uFEFF") }.filter { it.isNotBlank() }.toList()
        var playlistName = fallbackName.trim().ifBlank { "Импортированный плейлист" }
        var pendingDurationMs = 0L
        var pendingArtist = ""
        var pendingTitle = ""
        val tracks = mutableListOf<DesktopTrackRecord>()

        for (line in lines) {
            when {
                line.startsWith("#PLAYLIST:", ignoreCase = true) -> {
                    val name = line.substringAfter(':').trim()
                    if (name.isNotBlank()) playlistName = name.take(80)
                }
                line.startsWith("#EXTINF:", ignoreCase = true) -> {
                    val body = line.substringAfter(':')
                    val secPart = body.substringBefore(',').trim().toLongOrNull() ?: -1L
                    pendingDurationMs = if (secPart > 0L) secPart * 1000L else 0L
                    val meta = body.substringAfter(',', "").trim()
                    if (meta.contains(" - ")) {
                        pendingArtist = meta.substringBefore(" - ").trim()
                        pendingTitle = meta.substringAfter(" - ").trim()
                    } else {
                        pendingArtist = "Неизвестный исполнитель"
                        pendingTitle = meta
                    }
                }
                line.startsWith("#") -> Unit
                else -> {
                    val isUrl = line.startsWith("http://", ignoreCase = true) ||
                        line.startsWith("https://", ignoreCase = true)
                    val resolvedFile = if (!isUrl) {
                        val candidate = File(line)
                        val resolved = if (!candidate.isAbsolute && baseDir != null) {
                            File(baseDir, line)
                        } else candidate
                        runCatching { resolved.canonicalFile }.getOrElse { resolved.absoluteFile }
                    } else null
                    val fileName = if (!isUrl) resolvedFile!!.nameWithoutExtension else line.substringAfterLast('/').ifBlank { "Трек" }
                    val title = pendingTitle.ifBlank {
                        if (fileName.contains(" - ")) fileName.substringAfter(" - ").trim() else fileName
                    }
                    val artist = pendingArtist.ifBlank {
                        if (fileName.contains(" - ")) fileName.substringBefore(" - ").trim() else "Неизвестный исполнитель"
                    }
                    tracks += DesktopTrackRecord(
                        id = if (isUrl) "m3u:${line.hashCode()}" else "local:${resolvedFile!!.absolutePath}",
                        title = title.ifBlank { "Без названия" },
                        artist = artist.ifBlank { "Неизвестный исполнитель" },
                        durationMs = pendingDurationMs,
                        localPath = if (isUrl) null else resolvedFile!!.path,
                        webpageUrl = if (isUrl) line else null,
                        source = "M3U8",
                        membershipId = UUID.randomUUID().toString(),
                        position = tracks.size.toLong()
                    )
                    pendingDurationMs = 0L
                    pendingArtist = ""
                    pendingTitle = ""
                }
            }
        }

        return DesktopPlaylist(
            id = DesktopLibraryIds.newUuid(),
            name = playlistName,
            tracks = tracks
        )
    }
}

/**
 * Pure JVM importer for Exportify/Spotify CSV playlists (UTF-8 BOM + RFC-4180 quotes)
 * and numbered plain-text track lists, mirroring Android's PlaylistImporter.
 */
object DesktopPlaylistTextImporter {
    private val LEADING_NUMBER = Regex("""^\d+\s*[.)\-:]\s*""")
    private val DASH_SPLIT = Regex("""\s[-–—]\s""")

    private fun parseCsvRow(line: String): List<String> {
        val cells = mutableListOf<String>()
        val cur = StringBuilder()
        var inQuotes = false
        var i = 0
        while (i < line.length) {
            val ch = line[i]
            when {
                ch == '"' -> {
                    if (inQuotes && i + 1 < line.length && line[i + 1] == '"') {
                        cur.append('"')
                        i++
                    } else {
                        inQuotes = !inQuotes
                    }
                }
                ch == ',' && !inQuotes -> {
                    cells += cur.toString().trim()
                    cur.clear()
                }
                else -> cur.append(ch)
            }
            i++
        }
        cells += cur.toString().trim()
        return cells
    }

    fun parseTextOrCsv(raw: String, fallbackName: String): DesktopPlaylist {
        val cleaned = raw.removePrefix("\uFEFF")
        val lines = cleaned.lineSequence().map { it.trim().removePrefix("\uFEFF") }.filter { it.isNotBlank() }.toList()
        val playlistName = fallbackName.trim().ifBlank { "Импортированный плейлист" }.take(80)
        if (lines.isEmpty()) return DesktopPlaylist(id = DesktopLibraryIds.newUuid(), name = playlistName, tracks = emptyList())
        if (lines.first().startsWith("#EXTM3U", ignoreCase = true)) {
            return DesktopM3uCodec.importM3u8(cleaned, playlistName)
        }

        val header = parseCsvRow(lines.first()).map { it.lowercase() }
        val titleIdx = header.indexOfFirst { it in setOf("track name", "title", "song", "название") }
        val artistIdx = header.indexOfFirst { it in setOf("artist name(s)", "artist", "artists", "исполнитель") }
        val durationIdx = header.indexOfFirst { it in setOf("duration (ms)", "duration_ms") }
        val isCsv = titleIdx >= 0 && artistIdx >= 0
        val start = if (isCsv) 1 else 0

        val seen = HashSet<String>()
        val tracks = mutableListOf<DesktopTrackRecord>()
        for (i in start until lines.size) {
            var title = ""
            var artist = ""
            var durationMs = 0L
            if (isCsv) {
                val row = parseCsvRow(lines[i])
                title = row.getOrNull(titleIdx).orEmpty().trim()
                artist = row.getOrNull(artistIdx).orEmpty().trim().replace(";", ", ")
                durationMs = row.getOrNull(durationIdx)?.toLongOrNull()?.coerceAtLeast(0L) ?: 0L
            } else {
                val stripped = LEADING_NUMBER.replace(lines[i], "").trim()
                if (stripped.isBlank() || stripped.startsWith("#")) continue
                val sep = DASH_SPLIT.find(stripped)
                if (sep != null && sep.range.first > 0) {
                    artist = stripped.substring(0, sep.range.first).trim()
                    title = stripped.substring(sep.range.last + 1).trim()
                } else {
                    artist = "Неизвестный исполнитель"
                    title = stripped
                }
            }
            if (title.isBlank()) continue
            val cleanArtist = artist.ifBlank { "Неизвестный исполнитель" }
            val key = "${cleanArtist.lowercase()}|${title.lowercase()}"
            if (!seen.add(key)) continue
            tracks += DesktopTrackRecord(
                id = "import:${UUID.randomUUID()}",
                title = title.take(300),
                artist = cleanArtist.take(300),
                durationMs = durationMs,
                source = if (isCsv) "Импорт CSV" else "Импорт текста",
                membershipId = UUID.randomUUID().toString(),
                position = tracks.size.toLong()
            )
        }
        return DesktopPlaylist(id = DesktopLibraryIds.newUuid(), name = playlistName, tracks = tracks)
    }
}

object DesktopDuplicateFinder {

    private val samplePathMarkers = listOf(
        "soundpack", "sample pack", "samples", "drumkit", "drum kit",
        "one-shot", "oneshot", "sfx", "/fx/", "\\fx\\", "cymatics"
    )

    private fun isSamplePackPath(path: String): Boolean {
        val low = path.lowercase()
        return samplePathMarkers.any { marker -> low.contains(marker) }
    }

    private fun norm(raw: String): String =
        raw.lowercase()
            .replace(Regex("""\([^)]*\)|\[[^\]]*]"""), " ")
            .replace(Regex("""[^\p{L}\p{N}]+"""), " ")
            .trim()

    /**
     * Groups local tracks with identical normalized title+artist and duration within 5 seconds.
     * Short audio clips (< minDurationMs) and sample/SFX packs are excluded so user sound kits
     * are never suggested for deletion.
     */
    fun findDuplicateGroups(
        tracks: List<LocalTrack>,
        minDurationMs: Long = 35_000L
    ): List<List<LocalTrack>> {
        val eligible = tracks.filter { track ->
            if (isSamplePackPath(track.path)) return@filter false
            if (minDurationMs > 0L && track.durationMs in 1L until minDurationMs) return@filter false
            true
        }
        if (eligible.size < 2) return emptyList()
        val byKey = eligible.groupBy { "${norm(it.title)}|${norm(it.artist)}" }
            .filterKeys { !it.startsWith("|") && !it.endsWith("|") }
        val result = mutableListOf<List<LocalTrack>>()
        for (bucket in byKey.values) {
            if (bucket.size < 2) continue
            val unknown = bucket.filter { it.durationMs <= 0L }
            val known = bucket.filter { it.durationMs > 0L }.sortedBy { it.durationMs }
            if (known.isEmpty()) {
                if (unknown.size >= 2) result += unknown
                continue
            }
            var currentGroup = mutableListOf(known.first())
            var prevDur = known.first().durationMs
            for (idx in 1 until known.size) {
                val track = known[idx]
                if (abs(track.durationMs - prevDur) <= 5_000L) {
                    currentGroup += track
                } else {
                    if (currentGroup.size >= 2) result += currentGroup
                    currentGroup = mutableListOf(track)
                }
                prevDur = track.durationMs
            }
            if (unknown.isNotEmpty()) {
                currentGroup += unknown
            }
            if (currentGroup.size >= 2) result += currentGroup
        }
        return result.sortedByDescending { it.size }
    }
}

object DesktopTagEditor {

    fun updateLocalTrackTags(
        file: File,
        title: String,
        artist: String,
        album: String
    ): Result<Unit> = runCatching {
        require(file.exists() && file.isFile) { "Файл не найден: ${file.name}" }
        val audioFile = AudioFileIO.read(file)
        val tag = audioFile.tagOrCreateAndSetDefault
        if (title.isNotBlank()) tag.setField(FieldKey.TITLE, title.trim())
        if (artist.isNotBlank()) tag.setField(FieldKey.ARTIST, artist.trim())
        tag.setField(FieldKey.ALBUM, album.trim())
        audioFile.commit()
    }
}

data class DesktopTrackTechInfo(
    val format: String,
    val bitrateKbps: Int,
    val sampleRateHz: Int,
    val channels: String,
    val fileSizeBytes: Long,
    val path: String
)

object DesktopTrackInspector {
    fun inspect(file: File): DesktopTrackTechInfo {
        if (!file.exists() || !file.isFile) {
            return DesktopTrackTechInfo(
                format = file.extension.uppercase().ifBlank { "—" },
                bitrateKbps = 0,
                sampleRateHz = 0,
                channels = "—",
                fileSizeBytes = 0L,
                path = file.absolutePath
            )
        }
        return runCatching {
            val header = AudioFileIO.read(file).audioHeader
            DesktopTrackTechInfo(
                format = header.format?.ifBlank { file.extension.uppercase() } ?: file.extension.uppercase(),
                bitrateKbps = header.bitRateAsNumber.toInt().coerceAtLeast(0),
                sampleRateHz = header.sampleRateAsNumber.coerceAtLeast(0),
                channels = header.channels?.ifBlank { "—" } ?: "—",
                fileSizeBytes = file.length(),
                path = file.absolutePath
            )
        }.getOrElse {
            DesktopTrackTechInfo(
                format = file.extension.uppercase().ifBlank { "AUDIO" },
                bitrateKbps = 0,
                sampleRateHz = 0,
                channels = "—",
                fileSizeBytes = file.length(),
                path = file.absolutePath
            )
        }
    }
}

object DesktopAudioTrimmer {
    fun trim(
        ffmpeg: File,
        input: File,
        startSec: Float,
        endSec: Float,
        outputDir: File
    ): Result<File> = runCatching {
        require(input.exists() && input.isFile) { "Файл не найден" }
        require(endSec > startSec + 0.5f) { "Конец фрагмента должен быть позже начала" }
        outputDir.mkdirs()
        val safeBase = input.nameWithoutExtension.replace(Regex("[\\\\/:*?\"<>|]"), "_").take(64).ifBlank { "clip" }
        val output = File(outputDir, "${safeBase}_cut_${startSec.toInt()}-${endSec.toInt()}.mp3")
        val durationSec = (endSec - startSec).coerceAtLeast(0.5f)
        val proc = ProcessBuilder(
            ffmpeg.absolutePath, "-y",
            "-ss", "%.2f".format(java.util.Locale.US, startSec.coerceAtLeast(0f)),
            "-i", input.absolutePath,
            "-t", "%.2f".format(java.util.Locale.US, durationSec),
            "-vn", "-acodec", "libmp3lame", "-q:a", "2",
            output.absolutePath
        ).redirectErrorStream(true).start()
        val log = StringBuilder()
        val drain = Thread {
            runCatching {
                proc.inputStream.bufferedReader(Charsets.UTF_8).use { reader ->
                    val chunk = CharArray(4096)
                    while (true) {
                        val n = reader.read(chunk)
                        if (n < 0) break
                        log.append(chunk, 0, n)
                        if (log.length > 64_000) log.delete(0, log.length - 64_000)
                    }
                }
            }
        }.apply { isDaemon = true; start() }
        val finished = proc.waitFor(120, java.util.concurrent.TimeUnit.SECONDS)
        if (!finished) {
            proc.destroyForcibly()
            drain.join(1500)
            error("Превышено время обрезки аудио")
        }
        drain.join(2000)
        check(proc.exitValue() == 0 && output.isFile && output.length() > 1024L) {
            "Ошибка ffmpeg: ${log.toString().takeLast(240)}"
        }
        output
    }
}
