package com.vibemusic.app.data.local

import java.util.Calendar
import kotlin.random.Random

data class DailyMix(
    val id: String,
    val title: String,
    val subtitle: String,
    val accentHex: Long,
    val secondaryHex: Long,
    val tracks: List<TrackEntity>
)

object DailyMixGenerator {

    fun generate(
        allTracks: List<TrackEntity>,
        nowMs: Long = System.currentTimeMillis(),
        hourOfDay: Int = Calendar.getInstance().apply { timeInMillis = nowMs }.get(Calendar.HOUR_OF_DAY),
        random: Random = Random.Default
    ): List<DailyMix> {
        if (allTracks.isEmpty()) return emptyList()

        val mixes = mutableListOf<DailyMix>()
        val monthAgo = nowMs - 30L * 24 * 60 * 60 * 1000L

        // 1. Artist spotlight mix (split collaborations so A feat. B / A & B count individually)
        val artistBuckets = linkedMapOf<String, MutableList<TrackEntity>>()
        for (track in allTracks) {
            val artists = TrackMetadataCleaner.splitArtists(track.artist, track.title)
                .ifEmpty { listOf(track.artist.trim().ifBlank { "Разные артисты" }) }
            for (artist in artists) {
                val key = artistBuckets.keys.firstOrNull { it.equals(artist, ignoreCase = true) } ?: artist
                artistBuckets.getOrPut(key) { mutableListOf() }.add(track)
            }
        }
        val topArtists = artistBuckets.entries
            .sortedByDescending { e -> e.value.sumOf { it.playCount + 1 } }
            .take(3)
        val spotlightTracks = topArtists.flatMap { it.value }.distinctBy { it.id }.shuffled(random).take(25)
        if (spotlightTracks.isNotEmpty()) {
            val artistsLabel = topArtists.take(2).joinToString(" • ") { it.key }
            mixes += DailyMix(
                id = "mix_artist",
                title = "Микс дня #1",
                subtitle = artistsLabel,
                accentHex = 0xFF1ED760,
                secondaryHex = 0xFF0F3D24,
                tracks = spotlightTracks
            )
        }

        // 2. Time-of-day vibe mix
        val (timeTitle, timeSub, c1, c2, keywords) = when (hourOfDay) {
            in 5..11 -> Quint("Утренний заряд", "Бодрое начало дня", 0xFFF59E0B, 0xFF451A03, listOf("кач", "зал", "energy", "pop"))
            in 12..17 -> Quint("Дневной фокус", "Ровный ритм для дел", 0xFF06B6D4, 0xFF083344, listOf("фокус", "chill", "lofi"))
            in 18..22 -> Quint("Вечерний вайб", "Тёплая подборка на вечер", 0xFFA855F7, 0xFF2E1065, listOf("ночь", "грусть", "chill"))
            else -> Quint("Ночной драйв", "Для поздних дорог и мыслей", 0xFF6366F1, 0xFF1E1B4B, listOf("ночь", "фонк", "машина"))
        }
        val matchingMood = allTracks.filter { t ->
            keywords.any { k ->
                t.moodTags.contains(k, ignoreCase = true) ||
                    t.title.contains(k, ignoreCase = true) ||
                    t.artist.contains(k, ignoreCase = true)
            }
        }
        val timeTracks = (matchingMood + allTracks.sortedByDescending { it.playCount })
            .distinctBy { it.id }
            .shuffled(random)
            .take(25)
        if (timeTracks.isNotEmpty()) {
            mixes += DailyMix(
                id = "mix_time",
                title = timeTitle,
                subtitle = timeSub,
                accentHex = c1,
                secondaryHex = c2,
                tracks = timeTracks
            )
        }

        // 3. Forgotten gems
        val forgotten = allTracks
            .filter { it.playCount >= 1 && it.lastPlayedAt in 1 until monthAgo }
            .sortedBy { it.lastPlayedAt }
            .ifEmpty { allTracks.filter { it.playCount == 0 }.shuffled(random) }
            .take(25)
        if (forgotten.isNotEmpty()) {
            mixes += DailyMix(
                id = "mix_gems",
                title = "Забытые жемчужины",
                subtitle = "Давно не включали • ${forgotten.size} треков",
                accentHex = 0xFFEC4899,
                secondaryHex = 0xFF500724,
                tracks = forgotten
            )
        }

        // 4. Energy & Offline Favorites
        val favDownloaded = (allTracks.filter { it.isFavorite } + allTracks.filter { it.source == TrackSource.DOWNLOADED })
            .distinctBy { it.id }
            .shuffled(random)
            .take(25)
        if (favDownloaded.isNotEmpty()) {
            mixes += DailyMix(
                id = "mix_energy",
                title = "Золотой запас",
                subtitle = "Любимые и офлайн • ${favDownloaded.size} треков",
                accentHex = 0xFF3B82F6,
                secondaryHex = 0xFF172554,
                tracks = favDownloaded
            )
        }

        return mixes
    }

    private data class Quint(
        val title: String,
        val sub: String,
        val c1: Long,
        val c2: Long,
        val keys: List<String>
    )
}
