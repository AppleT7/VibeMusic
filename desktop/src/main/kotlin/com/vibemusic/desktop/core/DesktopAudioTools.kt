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

    fun importM3u8(raw: String, fallbackName: String): DesktopPlaylist {
        val lines = raw.lineSequence().map { it.trim() }.filter { it.isNotBlank() }.toList()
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
                    val fileName = if (!isUrl) File(line).nameWithoutExtension else line.substringAfterLast('/').ifBlank { "Трек" }
                    val title = pendingTitle.ifBlank {
                        if (fileName.contains(" - ")) fileName.substringAfter(" - ").trim() else fileName
                    }
                    val artist = pendingArtist.ifBlank {
                        if (fileName.contains(" - ")) fileName.substringBefore(" - ").trim() else "Неизвестный исполнитель"
                    }
                    tracks += DesktopTrackRecord(
                        id = if (isUrl) "m3u:${line.hashCode()}" else "local:${File(line).absolutePath}",
                        title = title.ifBlank { "Без названия" },
                        artist = artist.ifBlank { "Неизвестный исполнитель" },
                        durationMs = pendingDurationMs,
                        localPath = if (isUrl) null else line,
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

object DesktopDuplicateFinder {

    private fun norm(raw: String): String =
        raw.lowercase()
            .replace(Regex("""\([^)]*\)|\[[^\]]*]"""), " ")
            .replace(Regex("""[^\p{L}\p{N}]+"""), " ")
            .trim()

    /**
     * Groups local tracks with identical normalized title+artist and duration within 5 seconds.
     * Only groups of size >= 2 are returned.
     */
    fun findDuplicateGroups(tracks: List<LocalTrack>): List<List<LocalTrack>> {
        if (tracks.size < 2) return emptyList()
        val byKey = tracks.groupBy { "${norm(it.title)}|${norm(it.artist)}" }
            .filterKeys { !it.startsWith("|") && !it.endsWith("|") }
        val result = mutableListOf<List<LocalTrack>>()
        for (bucket in byKey.values) {
            if (bucket.size < 2) continue
            val visited = BooleanArray(bucket.size)
            for (i in bucket.indices) {
                if (visited[i]) continue
                val group = mutableListOf(bucket[i])
                visited[i] = true
                for (j in i + 1 until bucket.size) {
                    if (visited[j]) continue
                    val d1 = bucket[i].durationMs
                    val d2 = bucket[j].durationMs
                    val durationClose = d1 <= 0L || d2 <= 0L || abs(d1 - d2) <= 5_000L
                    if (durationClose) {
                        group += bucket[j]
                        visited[j] = true
                    }
                }
                if (group.size >= 2) result += group
            }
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
