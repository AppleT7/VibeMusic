package com.vibemusic.app.data.local

/**
 * Splits collaboration strings ("5opka, MellSher", "A & B", "A feat. B", "A и B")
 * into individual deduplicated artists for Top Artists statistics.
 */
object StatsArtistAggregator {

    private data class MutableArtistAgg(
        var totalMs: Long = 0L,
        var plays: Int = 0,
        val displayCounts: MutableMap<String, Int> = HashMap()
    )

    fun aggregateTopArtists(events: List<PlayEventEntity>, limit: Int = 10): List<ArtistStatRow> {
        if (events.isEmpty() || limit <= 0) return emptyList()

        val aggregated = HashMap<String, MutableArtistAgg>()

        for (ev in events) {
            if (ev.artist.isBlank()) continue
            if (ev.listenedMs < 15_000L && !ev.completed) continue

            val split = TrackMetadataCleaner.splitArtists(ev.artist, ev.title)
                .ifEmpty { listOf(ev.artist.trim()) }

            val seenInEvent = HashSet<String>()
            for (rawName in split) {
                val display = rawName.trim()
                if (display.isBlank()) continue
                val normKey = normalizeArtistKey(display)
                if (!seenInEvent.add(normKey)) continue

                val agg = aggregated.getOrPut(normKey) { MutableArtistAgg() }
                agg.totalMs += ev.listenedMs.coerceAtLeast(0L)
                agg.plays += 1
                agg.displayCounts[display] = (agg.displayCounts[display] ?: 0) + 1
            }
        }

        return aggregated.values
            .map { agg ->
                val bestDisplay = agg.displayCounts.entries
                    .maxByOrNull { (name, count) ->
                        count * 10 + if (name != name.lowercase()) 1 else 0
                    }?.key.orEmpty()
                ArtistStatRow(
                    artist = bestDisplay,
                    totalMs = agg.totalMs,
                    plays = agg.plays
                )
            }
            .filter { it.artist.isNotBlank() }
            .sortedWith(
                compareByDescending<ArtistStatRow> { it.totalMs }
                    .thenByDescending { it.plays }
                    .thenBy { it.artist.lowercase() }
            )
            .take(limit)
    }

    private val extraAliases = mapOf(
        "pyatyorka" to "5opka",
        "pyaterka" to "5opka",
        "5orka" to "5opka",
        "pyaterka5opka" to "5opka",
        "mellsher" to "mellsher",
        "melsher" to "mellsher",
        "morgenstern" to "morgenshtern",
        "kizary" to "kizaru"
    )

    internal fun normalizeArtistKey(name: String): String {
        val low = name.trim().lowercase()
        val key = TrackMetadataCleaner.transliterateRuToEn(low)
            .replace(Regex("[^a-z0-9]+"), "")
        return extraAliases[key] ?: key.ifBlank { low }
    }
}
