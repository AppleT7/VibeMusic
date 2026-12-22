package com.vibemusic.desktop.net

import com.vibemusic.desktop.core.DESKTOP_HUD_ELEMENT_IDS
import com.vibemusic.desktop.core.DesktopHudConfig
import com.vibemusic.desktop.core.DesktopTrackInspector
import com.vibemusic.desktop.core.DesktopWaveCharacter
import com.vibemusic.desktop.core.DesktopWaveFilterPolicy
import com.vibemusic.desktop.core.DesktopWaveLanguage
import com.vibemusic.desktop.core.DesktopWaveMood
import com.vibemusic.desktop.core.HudLayoutPayload
import java.io.File
import kotlin.random.Random

private fun assertTrue(cond: Boolean, msg: String) {
    if (!cond) error("ASSERTION FAILED: $msg")
}

private fun assertEquals(expected: Any?, actual: Any?, msg: String) {
    if (expected != actual) error("ASSERTION FAILED: $msg (expected=$expected, actual=$actual)")
}

fun main() {
    // 1. Stream URL classification
    assertTrue(
        DesktopStreamResolver.isEncryptedStreamUrl("https://playback.media-streaming.soundcloud.cloud/cbcs/abc/playlist.m3u8"),
        "detects /cbcs/ DRM"
    )
    assertTrue(
        !DesktopStreamResolver.isEncryptedStreamUrl("https://playback.media-streaming.soundcloud.cloud/clear/playlist.m3u8"),
        "allows unencrypted HLS"
    )
    assertTrue(
        DesktopStreamResolver.isHlsPlaylistUrl("https://cdn.example.com/audio/playlist.m3u8?expires=123"),
        "detects .m3u8 URL"
    )
    assertTrue(
        !DesktopStreamResolver.isHlsPlaylistUrl("https://cdn.example.com/audio/song.mp3"),
        "does not flag direct mp3 as HLS"
    )
    assertTrue(
        DesktopStreamResolver.isPreviewStreamUrl("https://audio-ssl.itunes.apple.com/itunes-assets/preview.m4a"),
        "detects iTunes preview URL"
    )
    assertTrue(
        !DesktopStreamResolver.isPreviewStreamUrl("https://playback.media-streaming.soundcloud.cloud/clear/playlist.m3u8"),
        "does not flag full SoundCloud URL as preview"
    )

    // 2. HLS playlist parsing (valid fMP4 + encrypted rejection)
    val validM3u8 = """
        #EXTM3U
        #EXT-X-VERSION:7
        #EXT-X-MAP:URI="init.mp4?t=1"
        #EXTINF:10.0,
        seg0.m4s?t=1
        #EXTINF:10.0,
        https://other.example.com/seg1.m4s?t=2
    """.trimIndent()
    val parsed = DesktopStreamResolver.parseHlsPlaylist(validM3u8, "https://cdn.example.com/track/playlist.m3u8")
    assertTrue(!parsed.encrypted, "valid playlist not encrypted")
    assertEquals("https://cdn.example.com/track/init.mp4?t=1", parsed.initUrl, "resolved initUrl")
    assertEquals(
        listOf(
            "https://cdn.example.com/track/seg0.m4s?t=1",
            "https://other.example.com/seg1.m4s?t=2"
        ),
        parsed.segments,
        "resolved segment URLs"
    )
    assertEquals(20.0, parsed.totalDurationSec, "total duration summed from #EXTINF")

    val previewM3u8 = """
        #EXTM3U
        #EXTINF:10.0,
        seg0.m4s
        #EXTINF:10.0,
        seg1.m4s
        #EXTINF:9.97,
        seg2.m4s
        #EXT-X-ENDLIST
    """.trimIndent()
    val parsedPreview = DesktopStreamResolver.parseHlsPlaylist(previewM3u8, "https://cdn.example.com/preview.m3u8")
    assertTrue(parsedPreview.totalDurationSec in 29.0..30.5, "detects 30s Go+ preview HLS duration")

    val encryptedM3u8 = """
        #EXTM3U
        #EXT-X-KEY:METHOD=SAMPLE-AES,URI="skd://key"
        seg0.m4s
    """.trimIndent()
    assertTrue(
        DesktopStreamResolver.parseHlsPlaylist(encryptedM3u8, "https://cdn.example.com/a.m3u8").encrypted,
        "detects SAMPLE-AES encrypted playlist"
    )

    // 3. SoundCloud swapped title/artist normalization
    val (t1, a1) = DesktopStreamResolver.normalizeSwappedSoundCloudMeta("Алмазы - 5opka", "whiterr33")
    assertEquals("Алмазы", t1, "swapped title extracted")
    assertEquals("5opka", a1, "swapped artist normalized")

    val (t2, a2) = DesktopStreamResolver.normalizeSwappedSoundCloudMeta("5opka - XXL", "5opka")
    assertEquals("XXL", t2, "redundant artist prefix stripped")
    assertEquals("5opka", a2, "artist preserved")

    val (t3, a3) = DesktopStreamResolver.normalizeSwappedSoundCloudMeta("Хайп — 5opka", "RandomUser")
    assertEquals("Хайп", t3, "em-dash cyrillic title extracted")
    assertEquals("5opka", a3, "em-dash latin artist extracted")

    // 4. Desktop HUD config defaults, clamping & presets
    val defaults = DesktopHudConfig.defaultLayouts()
    assertEquals(DESKTOP_HUD_ELEMENT_IDS.toSet(), defaults.keys, "all default HUD elements present")
    val clamped = DesktopHudConfig.normalize(
        mapOf("PLAY_PAUSE" to HudLayoutPayload(x = -2f, y = 5f, scale = 9f, alpha = 0.01f, visible = true))
    )["PLAY_PAUSE"]!!
    assertEquals(0.06f, clamped.x, "x clamped min")
    assertEquals(0.94f, clamped.y, "y clamped max")
    assertEquals(2.0f, clamped.scale, "scale clamped max")
    assertEquals(0.2f, clamped.alpha, "alpha clamped min")
    assertEquals(4, DesktopHudConfig.presets.size, "4 built-in HUD presets")

    // 5. Seed tracks prioritized in DesktopWaveFilterPolicy.buildQueries
    val queries = DesktopWaveFilterPolicy.buildQueries(
        library = emptyList(),
        favorites = emptyList(),
        mood = DesktopWaveMood.ANY,
        character = DesktopWaveCharacter.MIX,
        language = DesktopWaveLanguage.ALL,
        batchIndex = 0,
        random = Random(1),
        seedTracks = listOf("5opka" to "Алмазы (Official Audio)")
    )
    assertTrue(
        queries.first().contains("5opka", ignoreCase = true) && queries.first().contains("алмазы", ignoreCase = true),
        "seed track drives first query"
    )

    // 6. DesktopTrackInspector gracefully handles missing file
    val info = DesktopTrackInspector.inspect(File("/tmp/does_not_exist_vm_12345.mp3"))
    assertEquals("MP3", info.format, "missing file keeps extension")
    assertEquals(0L, info.fileSizeBytes, "missing file has zero size")

    // 7. scoreStreamMatch ranks full tracks above snippets/remixes and handles artist-in-title
    val fullScore = DesktopStreamResolver.scoreStreamMatch(
        targetTitle = "Алмазы",
        targetArtist = "5opka",
        candidateTitle = "Алмазы - 5opka",
        candidateArtist = "whiterr33",
        candidateDurationMs = 145_000L
    )
    val snippetScore = DesktopStreamResolver.scoreStreamMatch(
        targetTitle = "Без названия 2",
        targetArtist = "MACAN",
        candidateTitle = "MACAN – Без названия 2 (snippet)",
        candidateArtist = "alexkov229",
        candidateDurationMs = 42_000L
    )
    val remixScore = DesktopStreamResolver.scoreStreamMatch(
        targetTitle = "Алмазы",
        targetArtist = "5opka",
        candidateTitle = "5opka - Алмазы [Remix]",
        candidateArtist = "DJ",
        candidateDurationMs = 160_000L
    )
    val fullExact = DesktopStreamResolver.scoreStreamMatch(
        targetTitle = "Алмазы",
        targetArtist = "5opka",
        candidateTitle = "Алмазы",
        candidateArtist = "5opka",
        candidateDurationMs = 150_000L
    )
    val unrelated = DesktopStreamResolver.scoreStreamMatch(
        targetTitle = "Алмазы",
        targetArtist = "5opka",
        candidateTitle = "Totally Different Song",
        candidateArtist = "5opka",
        candidateDurationMs = 180_000L
    )
    assertTrue(fullScore >= 16, "full artist-in-title match scores >= 16 (got $fullScore)")
    assertTrue(snippetScore < 0, "short snippet penalized strongly (got $snippetScore)")
    assertTrue(fullExact > remixScore, "exact full track outranks unrequested remix")
    assertEquals(-1, unrelated, "unrelated title rejected")

    println("DESKTOP_STREAM_AND_HUD_TEST_OK")
}
