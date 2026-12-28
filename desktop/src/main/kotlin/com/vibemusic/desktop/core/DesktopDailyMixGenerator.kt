package com.vibemusic.desktop.core

import com.vibemusic.desktop.ui.PlayItem
import java.io.File
import java.time.LocalDate
import kotlin.random.Random

data class DesktopDailyMix(
    val id: String,
    val title: String,
    val subtitle: String,
    val tracks: List<PlayItem>,
    val accentHex: Long
)

object DesktopDailyMixGenerator {

    private fun LocalTrack.toMixItem() = PlayItem(
        id = id,
        title = title,
        artist = artist,
        localPath = path,
        localArtworkPath = artworkPath,
        source = "Медиатека",
        durationMs = durationMs
    )

    private fun DesktopTrackRecord.toMixItem() = PlayItem(
        id = id,
        title = title,
        artist = artist,
        artworkUrl = artworkSource?.takeIf { it.startsWith("http") },
        localPath = localPath?.takeIf { it.isNotBlank() && File(it).isFile },
        localArtworkPath = artworkSource?.takeIf { it.isNotBlank() && !it.startsWith("http") },
        webpageUrl = webpageUrl,
        source = source.ifBlank { "Моя музыка" },
        durationMs = durationMs,
        provider = provider,
        providerTrackId = providerTrackId
    )

    private fun ChartEntry.toMixItem() = PlayItem(
        id = "chart:$source:$rank:$title:$artist",
        title = title,
        artist = artist,
        artworkUrl = artworkUrl,
        streamUrl = previewUrl,
        webpageUrl = webpageUrl,
        source = source,
        provider = provider,
        providerTrackId = providerTrackId
    )

    private fun dedupKey(item: PlayItem): String {
        val titleKey = DesktopStatsAggregator.cleanTitleForKey(item.title, item.artist)
            .ifBlank { item.title.trim().lowercase() }
        val artistKey = DesktopStatsAggregator.splitArtists(item.artist, item.title)
            .map(DesktopStatsAggregator::normalizeArtistKey)
            .filter { it.isNotBlank() }
            .sorted()
            .joinToString(",")
            .ifBlank { DesktopStatsAggregator.normalizeArtistKey(item.artist) }
        return "$titleKey|$artistKey"
    }

    fun generate(
        library: List<LocalTrack>,
        favorites: List<DesktopTrackRecord>,
        history: List<DesktopTrackRecord>,
        charts: List<ChartEntry>,
        seedDay: Long = LocalDate.now().toEpochDay()
    ): List<DesktopDailyMix> {
        val rng = Random(seedDay * 31L + 7L)
        val mixes = mutableListOf<DesktopDailyMix>()

        val libItems = library.map { it.toMixItem() }
        val favItems = favorites.filter { it.canReplay }.map { it.toMixItem() }
        val histItems = history.filter { it.canReplay }.map { it.toMixItem() }
        val chartItems = charts.map { it.toMixItem() }

        // 1. Daily Mix #1: blended rotation from library + favorites + history
        val combinedPool = (favItems + histItems + libItems + chartItems)
            .distinctBy(::dedupKey)
        if (combinedPool.isNotEmpty()) {
            val picked = combinedPool.shuffled(Random(rng.nextLong())).take(18)
            mixes += DesktopDailyMix(
                id = "mix_day_1",
                title = "Микс дня #1",
                subtitle = "Свежий баланс любимого и нового • ${picked.size} треков",
                tracks = picked,
                accentHex = 0xFF1ED760L
            )
        }

        // 2. Favorite voices: favorites + tracks from favorite artists
        val favArtists = favorites
            .flatMap { DesktopStatsAggregator.splitArtists(it.artist, it.title) }
            .map(DesktopStatsAggregator::normalizeArtistKey)
            .toSet()
        val voicePool = buildList {
            addAll(favItems)
            if (favArtists.isNotEmpty()) {
                addAll(libItems.filter {
                    DesktopStatsAggregator.splitArtists(it.artist, it.title)
                        .any { a -> DesktopStatsAggregator.normalizeArtistKey(a) in favArtists }
                })
                addAll(chartItems.filter {
                    DesktopStatsAggregator.splitArtists(it.artist, it.title)
                        .any { a -> DesktopStatsAggregator.normalizeArtistKey(a) in favArtists }
                })
            }
        }.distinctBy(::dedupKey)
        if (voicePool.size >= 2) {
            val picked = voicePool.shuffled(Random(rng.nextLong())).take(16)
            mixes += DesktopDailyMix(
                id = "mix_favorites",
                title = "Любимые голоса",
                subtitle = "Артисты из вашего избранного • ${picked.size} треков",
                tracks = picked,
                accentHex = 0xFFA855F7L
            )
        }

        // 3. Fresh discoveries: chart tracks not in favorites or history
        val knownKeys = (favItems + histItems).mapTo(mutableSetOf(), ::dedupKey)
        val discoveryPool = chartItems
            .filter { dedupKey(it) !in knownKeys }
            .distinctBy(::dedupKey)
        if (discoveryPool.isNotEmpty()) {
            val picked = discoveryPool.shuffled(Random(rng.nextLong())).take(16)
            mixes += DesktopDailyMix(
                id = "mix_discovery",
                title = "Свежие открытия",
                subtitle = "Новые треки из чартов • ${picked.size} треков",
                tracks = picked,
                accentHex = 0xFF3B82F6L
            )
        }

        // 4. Mood of the day: library/charts evening selection
        val moodPool = (libItems.ifEmpty { chartItems } + histItems)
            .distinctBy(::dedupKey)
        if (moodPool.size >= 3) {
            val picked = moodPool.shuffled(Random(rng.nextLong() xor 0x5A5AL)).take(16)
            mixes += DesktopDailyMix(
                id = "mix_mood",
                title = "Настроение дня",
                subtitle = "Подборка для работы и отдыха • ${picked.size} треков",
                tracks = picked,
                accentHex = 0xFFF97316L
            )
        }

        return mixes.take(4)
    }
}
