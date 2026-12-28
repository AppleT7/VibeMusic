package com.vibemusic.desktop.core

import com.vibemusic.desktop.ui.ArtworkCache
import java.io.File
import java.nio.file.Files
import javax.imageio.ImageIO

private fun expect(cond: Boolean, msg: String) {
    if (!cond) throw AssertionError("FAIL: $msg")
}

fun main() {
    // 1. M3U8 UTF-8 BOM + CRLF + relative path resolution
    val tempDir = Files.createTempDirectory("vm-m3u-test").toFile()
    try {
        val m3u = "\uFEFF#EXTM3U\r\n" +
            "#PLAYLIST:Мой Плейлист\r\n" +
            "#EXTINF:180,5opka - Алмазы\r\n" +
            "sub/track1.mp3\r\n" +
            "#EXTINF:-1,NoSeparator\r\n" +
            "https://example.com/stream.mp3\r\n"
        val playlist = DesktopM3uCodec.importM3u8(m3u, "fallback", baseDir = tempDir)
        expect(playlist.name == "Мой Плейлист", "BOM must not corrupt #PLAYLIST name: '${playlist.name}'")
        expect(playlist.tracks.size == 2, "Expected 2 M3U8 tracks")
        val resolvedFirst = File(playlist.tracks[0].localPath!!)
        expect(resolvedFirst.isAbsolute && resolvedFirst.path.contains(tempDir.name), "Relative path must resolve against baseDir: ${resolvedFirst.path}")
        expect(playlist.tracks[1].durationMs == 0L, "#EXTINF:-1 must map to 0ms")

        // 2. Duplicate Finder chained duration window (100s / 104s / 108s) + unknown
        val tracks = listOf(
            LocalTrack("a", "/m/a.mp3", "Song", "Artist", durationMs = 100_000L),
            LocalTrack("b", "/m/b.mp3", "Song", "Artist", durationMs = 104_000L),
            LocalTrack("c", "/m/c.mp3", "Song", "Artist", durationMs = 108_000L),
            LocalTrack("d", "/m/d.mp3", "Song", "Artist", durationMs = 0L)
        )
        val groups = DesktopDuplicateFinder.findDuplicateGroups(tracks)
        expect(groups.size == 1 && groups[0].size == 4, "Chained durations 100/104/108 + unknown must group together, got ${groups.map { it.size }}")

        // 3. SavedThemePresetStore.duplicate preserves closing paren at 48-char cap
        val longName = "А".repeat(48)
        val base = DesktopSavedThemePresetStore.save(emptyList(), longName, "VM2:test", id = "p1")
        val duped = DesktopSavedThemePresetStore.duplicate(base, "p1", newId = "p2")
        val copyName = duped.first { it.id == "p2" }.name
        expect(copyName.length <= 48 && copyName.endsWith(" (копия)"), "Duplicate name must preserve ' (копия)' within 48 chars: '$copyName'")

        // 4. DesktopDailyMixGenerator dedup normalization (alias + Official Audio)
        val mixes = DesktopDailyMixGenerator.generate(
            library = listOf(
                LocalTrack("l1", "/m/1.mp3", "Алмазы (Official Audio)", "Пятёрка", durationMs = 150_000L),
                LocalTrack("l2", "/m/2.mp3", "Алмазы", "5opka", durationMs = 150_000L)
            ),
            favorites = emptyList(),
            history = emptyList(),
            charts = emptyList(),
            seedDay = 100L
        )
        val day1 = mixes.first { it.id == "mix_day_1" }
        expect(day1.tracks.size == 1, "Normalized duplicate should collapse in DailyMix #1, got ${day1.tracks.size}")

        // 5. DesktopSleepTimerPolicy cycle, end-of-track consume, stale expiry guard
        var st = DesktopSleepTimerState()
        val cycle = mutableListOf<DesktopSleepTimerState>()
        repeat(5) {
            st = DesktopSleepTimerPolicy.nextCycle(st)
            cycle += st
        }
        expect(cycle.map { it.minutes } == listOf(15, 30, 60, 0, 0), "Unexpected cycle minutes: $cycle")
        expect(cycle[3].stopAtEndOfTrack && !cycle[4].stopAtEndOfTrack, "4th step must be stopAtEndOfTrack, 5th off")
        val (stop1, afterStop) = DesktopSleepTimerPolicy.consumeEndOfTrack(cycle[3])
        val (stop2, _) = DesktopSleepTimerPolicy.consumeEndOfTrack(afterStop)
        expect(stop1 && !stop2, "End-of-track must fire once")
        expect(!DesktopSleepTimerPolicy.shouldPauseOnCountdownExpiry(DesktopSleepTimerState(minutes = 30), 15), "Stale countdown must not pause")
        expect(DesktopSleepTimerPolicy.shouldPauseOnCountdownExpiry(DesktopSleepTimerState(minutes = 15), 15), "Matching countdown must pause")

        // 6. DesktopShortcutRouter blocks Ctrl shortcuts while typing
        expect(!DesktopShortcutRouter.shouldHandleCtrlShortcut("LEFT", true, true), "Text focus must block Ctrl+Left")
        expect(DesktopShortcutRouter.shouldHandleCtrlShortcut("LEFT", true, false), "Non-text focus must allow Ctrl+Left")
        expect(!DesktopShortcutRouter.shouldHandleCtrlShortcut("M", false, false), "No Ctrl must block M")

        // 7. Quote Card PNG export (1080x1350 headless)
        val quoteFile = File(tempDir, "quote.png")
        DesktopQuoteCardRenderer.exportPng(quoteFile, "Музыка звучит лучше вместе", "Алмазы", "5opka")
        val img = ImageIO.read(quoteFile)
        expect(img != null && img.width == 1080 && img.height == 1350, "Quote card must be valid 1080x1350 PNG")

        // 8. ArtworkCache null/blank safety (no ConcurrentHashMap NPE)
        expect(ArtworkCache.peek("") == null, "Blank artwork key must return null safely")
        expect(ArtworkCache.peek(null) == null, "Null artwork key must return null safely")

        // 9. DesktopAudioOutputSelector dedup and fallback
        val outputs = DesktopAudioOutputSelector.normalize(
            listOf("" to "ignored", "alsa_1" to "Динамики", "alsa_1" to "Duplicate", "pulse_2" to "Наушники")
        )
        expect(outputs.size == 3 && outputs[0].isDefault, "Audio output list must include default + deduped entries")
        expect(DesktopAudioOutputSelector.resolveSelectedId("pulse_2", outputs) == "pulse_2", "Available device stays selected")
        expect(DesktopAudioOutputSelector.resolveSelectedId("missing", outputs) == "", "Missing device falls back to default")

        println("DESKTOP_RESILIENCE_AND_TOOLS_TEST_OK (9 suites)")
    } finally {
        tempDir.deleteRecursively()
    }
}
