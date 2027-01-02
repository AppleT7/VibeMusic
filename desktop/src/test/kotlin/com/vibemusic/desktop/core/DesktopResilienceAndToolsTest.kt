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

        // 5. DesktopSleepTimerPolicy cycle, end-of-track consume, stale expiry guard & fade math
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
        expect(DesktopSleepTimerPolicy.fadeFactor(0, 16) == 1f, "Step 0 fadeFactor must be 1.0")
        expect(DesktopSleepTimerPolicy.fadeFactor(8, 16) == 0.5f, "Mid fadeFactor must be 0.5")
        expect(DesktopSleepTimerPolicy.fadeFactor(16, 16) == 0f, "Final fadeFactor must be 0.0")
        expect(DesktopSleepTimerPolicy.applyFadeToVolume(80, 0.5f) == 40, "Fade must multiply crossfade volume cleanly")
        expect(DesktopSleepTimerPolicy.applyFadeToVolume(80, 1f) == 80, "Restored factor 1.0 must restore full volume")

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

        // 10. DesktopAudioFxMode lookup, rates and 10-band EQ curves
        expect(DesktopAudioFxMode.fromId("slowed") == DesktopAudioFxMode.SLOWED_REVERB, "slowed resolves cleanly")
        expect(DesktopAudioFxMode.fromId("nightcore").rate > 1.15f, "nightcore speeds up playback")
        expect(DesktopAudioFxMode.fromId("unknown") == DesktopAudioFxMode.NORMAL, "unknown falls back to NORMAL")
        DesktopAudioFxMode.entries.forEach { fx ->
            expect(fx.rate in 0.5f..2.0f, "FX rate out of range: ${fx.name}")
            if (fx.eqBands != null) expect(fx.eqBands.size == 10, "FX EQ bands must have 10 entries: ${fx.name}")
        }

        // 11. DesktopCrossfadeCurve smooth fade-in, mid steady, and fade-out
        expect(DesktopCrossfadeCurve.effectiveVolume(80, 0L, 180_000L, 0) == 80, "0s crossfade keeps full volume")
        expect(DesktopCrossfadeCurve.effectiveVolume(80, 0L, 180_000L, 4) < 30, "4s crossfade starts soft")
        expect(DesktopCrossfadeCurve.effectiveVolume(80, 90_000L, 180_000L, 4) == 80, "mid track stays full volume")
        expect(DesktopCrossfadeCurve.effectiveVolume(80, 179_000L, 180_000L, 4) < 35, "final second fades smoothly")

        // 12. DesktopSearchHistory dedup, ordering, cap, remove
        var hist = emptyList<String>()
        hist = DesktopSearchHistory.record(hist, "  5opka  ")
        hist = DesktopSearchHistory.record(hist, "Phonk")
        hist = DesktopSearchHistory.record(hist, "5OPKA")
        expect(hist == listOf("5OPKA", "Phonk"), "Search history must dedup case-insensitively and move latest first: $hist")
        hist = DesktopSearchHistory.remove(hist, "phonk")
        expect(hist == listOf("5OPKA"), "Search history remove failed: $hist")

        // 13. DesktopQueuePersistence save/load roundtrip and missing local-file filtering
        val qFile = File(tempDir, "queue-state.json")
        val existingTrack = File(tempDir, "ok.mp3").apply { writeBytes(ByteArray(32)) }
        val savedOk = DesktopQueuePersistence.save(
            qFile,
            DesktopQueueSnapshot(
                queueIndex = 1,
                shuffle = true,
                repeatMode = "ALL",
                tracks = listOf(
                    DesktopQueueTrackSnapshot("t1", "Missing Local", "Art", localPath = File(tempDir, "gone.mp3").absolutePath),
                    DesktopQueueTrackSnapshot("t2", "Good Local", "Art", localPath = existingTrack.absolutePath),
                    DesktopQueueTrackSnapshot("t3", "Cloud Stream", "Art", streamUrl = "https://example.com/a.mp3")
                )
            )
        )
        expect(savedOk, "Queue snapshot save must succeed")
        val loadedQ = DesktopQueuePersistence.load(qFile)
        expect(
            loadedQ != null && loadedQ.tracks.size == 2 && loadedQ.tracks[0].id == "t2" && loadedQ.queueIndex == 0 && loadedQ.shuffle,
            "Loaded queue must skip missing local files and remap queueIndex to original current track t2 (got index=${loadedQ?.queueIndex})"
        )

        // Missing current track at index 1 should advance to the next surviving track (t3 at remapped index 1)
        val qFile2 = File(tempDir, "queue-state-missing-current.json")
        DesktopQueuePersistence.save(
            qFile2,
            DesktopQueueSnapshot(
                queueIndex = 1,
                tracks = listOf(
                    DesktopQueueTrackSnapshot("t1", "Good Local", "Art", localPath = existingTrack.absolutePath),
                    DesktopQueueTrackSnapshot("t2", "Missing Current", "Art", localPath = File(tempDir, "gone2.mp3").absolutePath),
                    DesktopQueueTrackSnapshot("t3", "Cloud Stream", "Art", streamUrl = "https://example.com/b.mp3")
                )
            )
        )
        val loadedQ2 = DesktopQueuePersistence.load(qFile2)
        expect(
            loadedQ2 != null && loadedQ2.tracks.map { it.id } == listOf("t1", "t3") && loadedQ2.queueIndex == 1,
            "Missing current track must remap to next surviving track t3 (got index=${loadedQ2?.queueIndex})"
        )

        // 14. EmailDomainValidator offline parity (mail.com allowed, typos & disposable roots blocked)
        expect(com.vibemusic.desktop.net.EmailDomainValidator.validateSyntaxAndDomain("user@mail.com") == null, "mail.com must be allowed")
        expect(com.vibemusic.desktop.net.EmailDomainValidator.validateSyntaxAndDomain("user@gmail.com") == null, "gmail.com must be allowed")
        expect(com.vibemusic.desktop.net.EmailDomainValidator.validateSyntaxAndDomain("user@gmial.com") != null, "gmial.com typo must be rejected")
        expect(com.vibemusic.desktop.net.EmailDomainValidator.validateSyntaxAndDomain("user@tempmail.org") != null, "tempmail.org disposable root must be rejected")
        expect(com.vibemusic.desktop.net.EmailDomainValidator.validateSyntaxAndDomain("user@mailinator-test.net") != null, "disposable prefix must be rejected")

        // 15. DesktopVersionComparator strict semver parity
        expect(DesktopVersionComparator.isNewerVersion("1.4.2", "1.4.1"), "1.4.2 > 1.4.1")
        expect(DesktopVersionComparator.isNewerVersion("v1.4.10", "1.4.2"), "v1.4.10 > 1.4.2")
        expect(DesktopVersionComparator.isNewerVersion("1.5", "1.4.9"), "1.5 > 1.4.9")
        expect(!DesktopVersionComparator.isNewerVersion("1.4.2-beta.1", "1.4.2"), "prerelease must not beat release")
        expect(!DesktopVersionComparator.isNewerVersion("1.4.1", "1.4.1"), "equal versions must not be newer")

        println("DESKTOP_RESILIENCE_AND_TOOLS_TEST_OK (15 suites)")
    } finally {
        tempDir.deleteRecursively()
    }
}
