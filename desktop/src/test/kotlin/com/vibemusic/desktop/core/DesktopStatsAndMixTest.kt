package com.vibemusic.desktop.core

import java.time.LocalDate
import java.time.ZoneOffset

private fun assertTrue(cond: Boolean, msg: String) {
    if (!cond) error("ASSERTION FAILED: $msg")
}

private fun assertEquals(expected: Any?, actual: Any?, msg: String) {
    if (expected != actual) error("ASSERTION FAILED: $msg (expected=$expected, actual=$actual)")
}

fun main() {
    // 1. splitArtists deduplicates collaborations across separators
    val split1 = DesktopStatsAggregator.splitArtists("5opka, MellSher")
    assertEquals(listOf("5opka", "MellSher"), split1, "comma split")

    val split2 = DesktopStatsAggregator.splitArtists("Artist A feat. Artist B & Artist C")
    assertEquals(listOf("Artist A", "Artist B", "Artist C"), split2, "feat and ampersand split")

    val split3 = DesktopStatsAggregator.splitArtists("Баста x Гуф", "Трек (feat. Пятёрка)")
    assertEquals(listOf("Баста", "Гуф", "Пятёрка"), split3, "x collab and title feat split")

    // 2. Period filtering, deduplicated Top Artists, hourly counts, streak
    val zone = ZoneOffset.UTC
    val today = LocalDate.of(2026, 12, 20)
    val nowMs = today.atTime(15, 0).toInstant(zone).toEpochMilli()
    val oneDayMs = 86_400_000L

    val history = listOf(
        DesktopTrackRecord("1", "Алмазы", "5opka", durationMs = 150_000L, playedAt = nowMs - 3_600_000L), // today 14:00
        DesktopTrackRecord("2", "XXL", "5opka, MellSher", durationMs = 140_000L, playedAt = nowMs - 2_000_000L), // today 14:26
        DesktopTrackRecord("3", "XXL", "5opka, MellSher", durationMs = 140_000L, playedAt = nowMs - oneDayMs), // yesterday 15:00
        DesktopTrackRecord("4", "Old Track", "Retro Artist", durationMs = 200_000L, playedAt = nowMs - 40L * oneDayMs) // 40 days ago
    )

    val monthStats = DesktopStatsAggregator.compute(history, StatsPeriod.DAYS_30, nowMs, zone)
    assertEquals(3, monthStats.totalPlays, "30-day total plays")
    assertEquals(2, monthStats.uniqueTracks, "30-day unique tracks")
    assertEquals(2, monthStats.uniqueArtists, "30-day deduplicated unique artists")
    assertEquals(2, monthStats.streakDays, "2-day streak")
    assertEquals(2, monthStats.hourlyCounts[14], "2 plays at 14:00 UTC")
    assertEquals(1, monthStats.hourlyCounts[15], "1 play at 15:00 UTC")
    assertEquals("5opka", monthStats.topArtists.first().artist, "top artist is 5opka")
    assertEquals(3, monthStats.topArtists.first().plays, "5opka counted in solo + collab")
    assertEquals("MellSher", monthStats.topArtists[1].artist, "second artist is MellSher")
    assertEquals(2, monthStats.topArtists[1].plays, "MellSher counted twice")
    assertTrue(monthStats.topArtists.none { it.artist.contains(",") }, "no comma-joined artist entries")

    val allStats = DesktopStatsAggregator.compute(history, StatsPeriod.ALL, nowMs, zone)
    assertEquals(4, allStats.totalPlays, "all-time total plays")
    assertEquals(3, allStats.uniqueArtists, "all-time unique artists")

    // 3. Daily Mix Generator
    val library = listOf(
        LocalTrack("l1", "/tmp/a.mp3", "Song A", "5opka", durationMs = 150_000L),
        LocalTrack("l2", "/tmp/b.mp3", "Song B", "MellSher", durationMs = 160_000L),
        LocalTrack("l3", "/tmp/c.mp3", "Song C", "Artist X", durationMs = 170_000L)
    )
    val charts = listOf(
        ChartEntry(1, "Chart Hit 1", "New Star"),
        ChartEntry(2, "Chart Hit 2", "5opka"),
        ChartEntry(3, "Chart Hit 3", "Other")
    )
    val mixes = DesktopDailyMixGenerator.generate(
        library = library,
        favorites = listOf(history.first()),
        history = history.take(2),
        charts = charts,
        seedDay = 20000L
    )
    assertTrue(mixes.size >= 3, "at least 3 daily mixes generated")
    val discovery = mixes.firstOrNull { it.id == "mix_discovery" }
    assertTrue(discovery != null && discovery.tracks.isNotEmpty(), "discovery mix present")
    assertTrue(discovery!!.tracks.none { it.title == "Алмазы" }, "known track excluded from discovery mix")

    // 4. Cross-provider duplicate history merging & RU/EN artist alias canonicalization
    assertEquals(
        DesktopStatsAggregator.normalizeArtistKey("5opka"),
        DesktopStatsAggregator.normalizeArtistKey("Пятёрка"),
        "5opka and Пятёрка normalize to same key"
    )
    val crossProviderHistory = listOf(
        DesktopTrackRecord("ytm:gDGF0SE0aVk@100@200", "Алмазы", "5opka", durationMs = 150_000L, playedAt = nowMs - 1_000L),
        DesktopTrackRecord("ytm:gDGF0SE0aVk@100", "5opka - Алмазы (Official Audio)", "5opka", durationMs = 150_000L, playedAt = nowMs - 2_000L),
        DesktopTrackRecord("sc:1738443048@50", "Алмазы", "Пятёрка", durationMs = 150_000L, playedAt = nowMs - 3_000L, artworkSource = "https://img.example/cover.jpg"),
        DesktopTrackRecord("sc:999@10", "XXL", "MellSher, 5opka", durationMs = 140_000L, playedAt = nowMs - 4_000L),
        DesktopTrackRecord("yt:abc12345678@20", "XXL", "5opka", durationMs = 140_000L, playedAt = nowMs - 5_000L)
    )
    val dedupHistory = DesktopStatsAggregator.deduplicateHistory(crossProviderHistory)
    assertEquals(2, dedupHistory.size, "cross-provider history deduplicates to 2 unique songs")
    assertEquals(3, dedupHistory.first().playCount, "Алмазы merged 3 plays across YT/SC/alias")
    assertEquals("https://img.example/cover.jpg", dedupHistory.first().record.artworkSource, "best artwork preserved")
    val dedupStats = DesktopStatsAggregator.compute(crossProviderHistory, StatsPeriod.DAYS_30, nowMs, zone)
    assertEquals(2, dedupStats.uniqueTracks, "unique tracks merges YT+SC+prefix+alias")
    assertEquals(2, dedupStats.uniqueArtists, "unique artists merges 5opka/Пятёрка + MellSher")
    assertEquals(5, dedupStats.topArtists.first().plays, "5opka total plays across all 5 events")
    assertEquals("5opka", dedupStats.topArtists.first().artist, "display prefers canonical 5opka")

    // 5. Ampersand splitting without spaces + single-band whitelist + artwork noise cleanup
    assertEquals(listOf("ArtistA", "ArtistB"), DesktopStatsAggregator.splitArtists("ArtistA&ArtistB"), "no-space ampersand split")
    assertEquals(listOf("Король и Шут"), DesktopStatsAggregator.splitArtists("Король и Шут"), "single-band whitelist preserved")
    assertEquals("Ебанутый", DesktopArtworkEnricher.cleanQueryPart("Ебанутый (hitmo.net)"), "hitmo.net noise stripped")
    assertEquals("Night Drive", DesktopArtworkEnricher.cleanQueryPart("Night Drive (Official Audio)"), "official audio noise stripped")

    println("STATS_AND_MIX_TEST_OK")
}
