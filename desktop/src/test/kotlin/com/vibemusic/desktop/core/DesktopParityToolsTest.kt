package com.vibemusic.desktop.core

import com.vibemusic.desktop.audio.AmbientSound
import com.vibemusic.desktop.audio.DesktopAmbientMixer
import com.vibemusic.desktop.net.YtDlpService

private fun assertTrue(cond: Boolean, msg: String) {
    if (!cond) error("ASSERTION FAILED: $msg")
}

private fun assertEquals(expected: Any?, actual: Any?, msg: String) {
    if (expected != actual) error("ASSERTION FAILED: $msg (expected=$expected, actual=$actual)")
}

fun main() {
    // 1. Saved Theme Presets CRUD + JSON roundtrip
    var presets = emptyList<DesktopSavedThemePreset>()
    presets = DesktopSavedThemePresetStore.save(
        presets = presets,
        name = "Ночной неон",
        vm2Code = "VM2:abc123",
        homeLayoutConfig = "hl1|test",
        visualizerStudioJson = "{}",
        id = "p1",
        nowMs = 100L
    )
    assertEquals(1, presets.size, "saved 1 preset")
    presets = DesktopSavedThemePresetStore.rename(presets, "p1", "Киберпанк")
    assertEquals("Киберпанк", presets.first().name, "renamed preset")
    presets = DesktopSavedThemePresetStore.duplicate(presets, "p1", newId = "p2", nowMs = 200L)
    assertEquals(2, presets.size, "duplicated preset")
    assertTrue(presets.first().name.contains("копия"), "duplicate suffix")
    val encoded = DesktopSavedThemePresetStore.encode(presets)
    val decoded = DesktopSavedThemePresetStore.parse(encoded)
    assertEquals(2, decoded.size, "roundtrip count")
    assertEquals("p2", decoded.first().id, "roundtrip order")
    val afterDelete = DesktopSavedThemePresetStore.delete(decoded, "p1")
    assertEquals(1, afterDelete.size, "deleted preset")

    // 2. M3U8 export/import roundtrip
    val sampleTracks = listOf(
        DesktopTrackRecord(
            id = "t1",
            title = "Алмазы",
            artist = "5opka",
            durationMs = 150_000L,
            localPath = "/music/5opka - Almaz.mp3"
        ),
        DesktopTrackRecord(
            id = "t2",
            title = "Night Drive",
            artist = "Synthwave",
            durationMs = 210_000L,
            webpageUrl = "https://soundcloud.com/example/night-drive"
        )
    )
    val m3u = DesktopM3uCodec.exportM3u8("Мой микс", sampleTracks)
    assertTrue(m3u.startsWith("#EXTM3U"), "m3u header")
    assertTrue(m3u.contains("#PLAYLIST:Мой микс"), "playlist name header")
    val imported = DesktopM3uCodec.importM3u8(m3u, "Fallback")
    assertEquals("Мой микс", imported.name, "imported playlist name")
    assertEquals(2, imported.tracks.size, "imported track count")
    assertEquals("5opka", imported.tracks[0].artist, "first artist")
    assertEquals("Алмазы", imported.tracks[0].title, "first title")
    assertEquals(150_000L, imported.tracks[0].durationMs, "first duration")
    assertEquals("/music/5opka - Almaz.mp3", imported.tracks[0].localPath, "first localPath")
    assertEquals("https://soundcloud.com/example/night-drive", imported.tracks[1].webpageUrl, "second url")

    // 3. Duplicate Finder
    val dupTracks = listOf(
        LocalTrack("1", "/a/1.mp3", "Track One (Clean)", "Artist A", durationMs = 180_000L),
        LocalTrack("2", "/b/1_copy.mp3", "track one", "Artist A", durationMs = 182_000L),
        LocalTrack("3", "/c/1_live.mp3", "Track One", "Artist A", durationMs = 240_000L), // different duration
        LocalTrack("4", "/d/2.mp3", "Track Two", "Artist B", durationMs = 180_000L)
    )
    val groups = DesktopDuplicateFinder.findDuplicateGroups(dupTracks)
    assertEquals(1, groups.size, "one duplicate group")
    assertEquals(2, groups.first().size, "two tracks in duplicate group")

    // 3b. Sample-pack & short-clip protection in Duplicate Finder + WAV duration parser
    val protectedTracks = listOf(
        LocalTrack("s1", "/mnt/data/SOUNDPACK/FX/Rain.wav", "Rain", "Cymatics", durationMs = 12_000L),
        LocalTrack("s2", "/mnt/data/SOUNDPACK/FX/Rain_copy.wav", "Rain", "Cymatics", durationMs = 12_000L),
        LocalTrack("s3", "/music/Loop.wav", "Loop", "Artist", durationMs = 8_000L),
        LocalTrack("s4", "/music/Loop_2.wav", "Loop", "Artist", durationMs = 8_000L)
    )
    assertEquals(0, DesktopDuplicateFinder.findDuplicateGroups(protectedTracks).size, "short clips and sample packs excluded")

    val tmpDir = java.nio.file.Files.createTempDirectory("vm-scanner-test").toFile()
    try {
        fun writePcmWav(file: java.io.File, seconds: Int, sampleRate: Int = 8000) {
            val dataLen = sampleRate * 2 * seconds
            val buf = java.nio.ByteBuffer.allocate(44 + dataLen).order(java.nio.ByteOrder.LITTLE_ENDIAN)
            buf.put("RIFF".toByteArray(Charsets.US_ASCII))
            buf.putInt(36 + dataLen)
            buf.put("WAVE".toByteArray(Charsets.US_ASCII))
            buf.put("fmt ".toByteArray(Charsets.US_ASCII))
            buf.putInt(16)
            buf.putShort(1) // PCM
            buf.putShort(1) // mono
            buf.putInt(sampleRate)
            buf.putInt(sampleRate * 2) // byteRate
            buf.putShort(2) // blockAlign
            buf.putShort(16) // bitsPerSample
            buf.put("data".toByteArray(Charsets.US_ASCII))
            buf.putInt(dataLen)
            file.writeBytes(buf.array())
        }
        val shortWav = java.io.File(tmpDir, "fx_8s.wav")
        val longWav = java.io.File(tmpDir, "song_40s.wav")
        writePcmWav(shortWav, 8)
        writePcmWav(longWav, 40)
        assertTrue(LibraryScanner.readWavDurationMs(shortWav) in 7_900L..8_100L, "8s WAV parsed accurately")
        val nistWav = java.io.File(tmpDir, "nist_openhat_2s.wav")
        val nistHeader = (
            "NIST_1A\n   1024\n" +
                "channel_count -i 2\n" +
                "sample_count -i 88200\n" +
                "sample_rate -i 44100\n" +
                "sample_n_bytes -i 2\n" +
                "end_head\n"
            ).toByteArray(Charsets.US_ASCII)
        val nistBytes = ByteArray(1024 + 400_000)
        System.arraycopy(nistHeader, 0, nistBytes, 0, nistHeader.size)
        nistWav.writeBytes(nistBytes)
        assertTrue(LibraryScanner.readWavDurationMs(nistWav) in 1_900L..2_100L, "NIST_1A 2s WAV parsed accurately")
        val filtered = LibraryScanner.scan(listOf(tmpDir.absolutePath), minDurationMs = 35_000L)
        assertEquals(listOf("song_40s"), filtered.map { it.title }, "short 8s RIFF and 2s NIST clips skipped at 35s threshold")
        val unfiltered = LibraryScanner.scan(listOf(tmpDir.absolutePath), minDurationMs = 0L)
        assertEquals(3, unfiltered.size, "threshold 0 keeps all clips")
        val hidden = LibraryScanner.scan(
            listOf(tmpDir.absolutePath),
            minDurationMs = 0L,
            hiddenPaths = setOf(longWav.absolutePath)
        )
        assertEquals(listOf("fx_8s", "nist_openhat_2s"), hidden.map { it.title }.sorted(), "hidden paths skipped")

        // Production / DAW / kits / beats folders must be skipped automatically
        val prodRoot = java.io.File(tmpDir, "MusicRoot").apply { mkdirs() }
        writePcmWav(java.io.File(prodRoot, "Artist - Real Song.wav"), 40)
        listOf(
            "Биты/RELAXA",
            "Звуки/! @icceplugg ALI3N KIT",
            "FL Studio/Sliced Audio",
            "MyCustomBeat"
        ).forEach { rel ->
            val d = java.io.File(prodRoot, rel).apply { mkdirs() }
            writePcmWav(java.io.File(d, "long_stem_50s.wav"), 50)
        }
        java.io.File(prodRoot, "MyCustomBeat/beat.flp").writeBytes(ByteArray(16))
        val customExcluded = java.io.File(prodRoot, "VoiceMemos").apply { mkdirs() }
        writePcmWav(java.io.File(customExcluded, "memo_50s.wav"), 50)

        val prodFiltered = LibraryScanner.scan(
            folders = listOf(prodRoot.absolutePath),
            minDurationMs = 35_000L,
            excludeProductionFolders = true,
            excludedFolders = setOf(customExcluded.absolutePath)
        )
        assertEquals(
            listOf("Real Song"),
            prodFiltered.map { it.title },
            "beats, kits, DAW, .flp project folders and excludedFolders must be skipped"
        )
    } finally {
        tmpDir.deleteRecursively()
    }

    // 4. Procedural Ambient Mixer offline PCM check (every preset independently + edge cases)
    val (silentL, silentR) = DesktopAmbientMixer.generateStereoFrame(256, emptyMap())
    assertTrue(silentL.all { it == 0f } && silentR.all { it == 0f }, "silent when all volumes zero")
    for (sound in AmbientSound.entries) {
        val (sl, sr) = DesktopAmbientMixer.generateStereoFrame(1024, mapOf(sound to 0.7f))
        assertTrue(sl.any { it != 0f } && sr.any { it != 0f }, "${sound.name} must produce non-silent stereo PCM")
        assertTrue(sl.all { it in -1f..1f } && sr.all { it in -1f..1f }, "${sound.name} must stay bounded in [-1, 1]")
        val (subThreshL, subThreshR) = DesktopAmbientMixer.generateStereoFrame(256, mapOf(sound to 0.01f))
        assertTrue(subThreshL.all { it == 0f } && subThreshR.all { it == 0f }, "${sound.name} at <=0.01 must remain silent")
    }
    val mixerInst = DesktopAmbientMixer()
    mixerInst.setVolume(AmbientSound.RAIN, 2.5f)
    assertEquals(1.0f, mixerInst.getVolume(AmbientSound.RAIN), "volume clamped to 1.0")
    mixerInst.setVolume(AmbientSound.RAIN, -0.5f)
    assertEquals(0.0f, mixerInst.getVolume(AmbientSound.RAIN), "volume clamped to 0.0")
    mixerInst.setVolume(AmbientSound.WIND, 0.5f)
    assertTrue(mixerInst.isActive(), "mixer active when volume > 0.01")
    mixerInst.stopAll()
    assertTrue(!mixerInst.isActive(), "stopAll silences mixer")
    mixerInst.release()
    mixerInst.setVolume(AmbientSound.RAIN, 0.8f)
    assertTrue(!mixerInst.isActive(), "release prevents restart")

    // 4b. Exportify BOM CSV & plain-text playlist import
    val csv = "\uFEFFTrack Name,Artist Name(s),Duration (ms)\r\n" +
        "\"Blinding Lights\",\"The Weeknd\",200040\r\n" +
        "\"Hello, World\",\"Artist A;Artist B\",180000\r\n" +
        "\"blinding lights\",\"the weeknd\",200040\r\n"
    val csvPl = DesktopPlaylistTextImporter.parseTextOrCsv(csv, "Exportify Mix")
    assertEquals("Exportify Mix", csvPl.name, "CSV playlist name")
    assertEquals(2, csvPl.tracks.size, "CSV deduplicates case-insensitively")
    assertEquals("Artist A, Artist B", csvPl.tracks[1].artist, "CSV normalizes semicolon artists")
    val txtPl = DesktopPlaylistTextImporter.parseTextOrCsv("1. Кино — Группа крови\n2) 5opka - Алмазы\n", "Txt Mix")
    assertEquals(2, txtPl.tracks.size, "Plain-text playlist track count")
    assertEquals("Кино", txtPl.tracks[0].artist, "Plain-text strips leading numbering")

    // 5. Clean download filenames, URL guards & yt-dlp friendly error messages
    assertEquals(
        "5opka - Косарь",
        YtDlpService.cleanDownloadBaseName("5opka - Косарь [hbf1NKnQQlc]"),
        "strips YouTube bracket ID"
    )
    assertEquals(
        "5opka - Косарь",
        YtDlpService.cleanDownloadBaseName("5opka - Косарь [1738444890]"),
        "strips numeric SoundCloud bracket ID"
    )
    assertEquals(
        "Artist Title",
        YtDlpService.cleanDownloadBaseName("Artist: / Title?*..."),
        "strips forbidden filename chars and trailing dots"
    )
    assertEquals(
        "https://www.youtube.com/watch?v=hbf1NKnQQlc",
        YtDlpService.normalizeYouTubeUrl("https://music.youtube.com/watch?v=hbf1NKnQQlc"),
        "normalizes music.youtube.com"
    )
    assertTrue(YtDlpService.isSupportedDirectYtDlpUrl("https://www.youtube.com/watch?v=hbf1NKnQQlc"), "supports youtube")
    assertTrue(YtDlpService.isSupportedDirectYtDlpUrl("https://music.youtube.com/watch?v=hbf1NKnQQlc"), "supports yt music")
    assertTrue(YtDlpService.isSupportedDirectYtDlpUrl("https://soundcloud.com/5opka-sc/kosar"), "supports soundcloud")
    assertTrue(!YtDlpService.isSupportedDirectYtDlpUrl("https://music.apple.com/us/album/kosar/123?i=456"), "rejects apple music")
    assertEquals("hbf1NKnQQlc", YtDlpService.extractYouTubeVideoId("https://www.youtube.com/watch?v=hbf1NKnQQlc"), "extracts v param")
    assertEquals("hbf1NKnQQlc", YtDlpService.extractYouTubeVideoId("https://youtu.be/hbf1NKnQQlc?si=abc"), "extracts youtu.be id")

    assertTrue(YtDlpService.isAuthOrCookieError("ERROR: [youtube] Use --cookies-from-browser or --cookies"), "detects cookies error")
    val friendly = YtDlpService.friendlyErrorMessage("ERROR: Sign in to confirm you're not a bot. Use --cookies-from-browser firefox")
    assertTrue(!friendly.contains("--cookies"), "friendly error never leaks cookies flag")
    assertTrue(friendly.contains("YouTube временно ограничил"), "friendly Russian message")

    assertEquals("5opka - Косарь", LibraryScanner.cleanFallbackFileName("5opka - Косарь [1738444890]"), "cleans legacy bracket digits")
    assertEquals("5opka - Алмазы", LibraryScanner.cleanFallbackFileName("5opka - Алмазы [gDGF0SE0aVk]"), "cleans legacy bracket yt id")
    assertEquals("5opka - Алмазы", LibraryScanner.cleanFallbackFileName("5opka - Алмазы_gDGF0SE0aVk"), "cleans legacy underscore yt id")
    assertEquals("5opka - Косарь", LibraryScanner.cleanFallbackFileName("5opka - Косарь_sc_1738444890"), "cleans legacy sc id")
    assertEquals("5opka - Косарь", LibraryScanner.cleanFallbackFileName("5opka - Косарь_itunes_1600459512"), "cleans legacy itunes id")

    val dlDir = java.nio.file.Files.createTempDirectory("vm-dl-name-test").toFile()
    try {
        val f1 = YtDlpService.resolveUniqueTargetFile(dlDir, "5opka - Косарь", "m4a")
        assertEquals("5opka - Косарь.m4a", f1.name, "clean primary name")
        f1.writeBytes(byteArrayOf(1))
        val f2 = YtDlpService.resolveUniqueTargetFile(dlDir, "5opka - Косарь", "m4a")
        assertEquals("5opka - Косарь (2).m4a", f2.name, "clean collision suffix")
    } finally {
        dlDir.deleteRecursively()
    }

    println("DESKTOP_PARITY_TOOLS_TEST_OK")
}
