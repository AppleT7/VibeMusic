package com.vibemusic.desktop.core

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File

/**
 * Pure JVM helper for managing recent search queries (case-insensitive dedup, bounded cap).
 */
object DesktopSearchHistory {
    const val MAX_ENTRIES = 10

    fun record(existing: List<String>, rawQuery: String): List<String> {
        val clean = rawQuery.trim().replace(Regex("\\s+"), " ").take(80)
        if (clean.length < 2) return existing.take(MAX_ENTRIES)
        val filtered = existing.filterNot { it.equals(clean, ignoreCase = true) }
        return (listOf(clean) + filtered).take(MAX_ENTRIES)
    }

    fun remove(existing: List<String>, query: String): List<String> =
        existing.filterNot { it.equals(query.trim(), ignoreCase = true) }
}

@Serializable
data class DesktopQueueTrackSnapshot(
    val id: String,
    val title: String,
    val artist: String,
    val artworkUrl: String? = null,
    val localPath: String? = null,
    val localArtworkPath: String? = null,
    val streamUrl: String? = null,
    val webpageUrl: String? = null,
    val source: String = "",
    val durationMs: Long = 0L,
    val provider: String? = null,
    val providerTrackId: String? = null
)

@Serializable
data class DesktopQueueSnapshot(
    val version: Int = 1,
    val queueIndex: Int = -1,
    val shuffle: Boolean = false,
    val repeatMode: String = "OFF",
    val tracks: List<DesktopQueueTrackSnapshot> = emptyList()
)

/**
 * Persists and restores the Desktop playback queue safely across app restarts.
 */
object DesktopQueuePersistence {
    const val MAX_TRACKS = 80
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    fun save(file: File, snapshot: DesktopQueueSnapshot): Boolean {
        val cappedTracks = snapshot.tracks.take(MAX_TRACKS)
        val bounded = snapshot.copy(
            tracks = cappedTracks,
            queueIndex = if (cappedTracks.isEmpty()) -1 else snapshot.queueIndex.coerceIn(0, cappedTracks.lastIndex)
        )
        return runCatching {
            file.parentFile?.mkdirs()
            val tmp = File(file.parentFile, "${file.name}.tmp")
            tmp.writeText(json.encodeToString(DesktopQueueSnapshot.serializer(), bounded))
            if (!tmp.renameTo(file)) {
                file.writeText(tmp.readText())
                tmp.delete()
            }
            true
        }.getOrDefault(false)
    }

    fun load(file: File): DesktopQueueSnapshot? {
        if (!file.isFile) return null
        return runCatching {
            val parsed = json.decodeFromString(DesktopQueueSnapshot.serializer(), file.readText())
            val validIndexed = parsed.tracks.withIndex().filter { (_, tr) ->
                tr.title.isNotBlank() && (tr.localPath.isNullOrBlank() || File(tr.localPath).isFile)
            }.take(MAX_TRACKS)
            if (validIndexed.isEmpty()) return null
            val targetOrigIdx = parsed.queueIndex
            val remappedIdx = if (targetOrigIdx < 0) {
                0
            } else {
                val exact = validIndexed.indexOfFirst { it.index == targetOrigIdx }
                if (exact >= 0) exact
                else {
                    val nextAfter = validIndexed.indexOfFirst { it.index > targetOrigIdx }
                    if (nextAfter >= 0) nextAfter else validIndexed.lastIndex
                }
            }
            parsed.copy(
                tracks = validIndexed.map { it.value },
                queueIndex = remappedIdx.coerceIn(0, validIndexed.lastIndex)
            )
        }.getOrNull()
    }
}
