package com.vibemusic.desktop.net

private fun expect(cond: Boolean, msg: String) {
    if (!cond) throw AssertionError("FAIL: $msg")
}

fun main() {
    // 1. Hard artist guard rejects different artist even with identical title & duration
    val wrongArtist = DesktopCatalogMatcher.pickBestMatch(
        trackTitle = "Домой",
        trackArtist = "5opka",
        trackDurationMs = 155_000L,
        candidates = listOf(
            DesktopCatalogMatcher.MatchCandidate(
                provider = "youtube_music",
                providerTrackId = "AAAAAAAAAAA",
                title = "Домой",
                artist = "Another Band",
                durationMs = 155_000L
            )
        )
    )
    expect(wrongArtist == null, "Hard artist guard must reject different artist")

    // 2. Short title substring trap rejected ("Сон" != "Персона")
    val shortSub = DesktopCatalogMatcher.pickBestMatch(
        trackTitle = "Сон",
        trackArtist = "ArtistA",
        trackDurationMs = 180_000L,
        candidates = listOf(
            DesktopCatalogMatcher.MatchCandidate(
                provider = "youtube_music",
                providerTrackId = "BBBBBBBBBBB",
                title = "Персона",
                artist = "ArtistA",
                durationMs = 180_000L
            )
        )
    )
    expect(shortSub == null, "Short substring trap must be rejected")

    // 3. Duration mismatch > 45s rejected
    val badDur = DesktopCatalogMatcher.pickBestMatch(
        trackTitle = "Звезда",
        trackArtist = "ArtistB",
        trackDurationMs = 180_000L,
        candidates = listOf(
            DesktopCatalogMatcher.MatchCandidate(
                provider = "youtube_music",
                providerTrackId = "CCCCCCCCCCC",
                title = "Звезда",
                artist = "ArtistB",
                durationMs = 260_000L
            )
        )
    )
    expect(badDur == null, "Duration diff > 45s must be rejected")

    // 4. Valid artist alias match accepted
    val aliasOk = DesktopCatalogMatcher.pickBestMatch(
        trackTitle = "Алмазы",
        trackArtist = "Пятёрка",
        trackDurationMs = 150_000L,
        candidates = listOf(
            DesktopCatalogMatcher.MatchCandidate(
                provider = "youtube_music",
                providerTrackId = "DDDDDDDDDDD",
                title = "Алмазы",
                artist = "5opka",
                durationMs = 151_000L
            )
        )
    )
    expect(aliasOk?.providerTrackId == "DDDDDDDDDDD", "Alias match Пятёрка -> 5opka must succeed")

    // 5. Unknown artist requires exact title + close duration
    val unknownClose = DesktopCatalogMatcher.pickBestMatch(
        trackTitle = "Падаю вниз",
        trackArtist = "Неизвестный исполнитель",
        trackDurationMs = 122_000L,
        candidates = listOf(
            DesktopCatalogMatcher.MatchCandidate("youtube_music", "EEEEEEEEEEE", "Падаю вниз", "passmurny", 122_500L),
            DesktopCatalogMatcher.MatchCandidate("youtube_music", "FFFFFFFFFFF", "Падаю вниз", "other", 190_000L)
        )
    )
    expect(unknownClose?.providerTrackId == "EEEEEEEEEEE", "Unknown artist must pick close duration match")

    // 6. Cache schemaVersion default is 3
    expect(SyncIdentityCache().schemaVersion == 3, "SyncIdentityCache schemaVersion must be 3")

    println("DESKTOP_SYNC_MATCHER_TEST_OK (6 assertions)")
}
