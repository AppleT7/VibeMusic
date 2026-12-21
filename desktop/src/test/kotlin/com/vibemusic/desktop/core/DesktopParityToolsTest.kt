package com.vibemusic.desktop.core

import com.vibemusic.desktop.audio.AmbientSound
import com.vibemusic.desktop.audio.DesktopAmbientMixer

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

    // 4. Procedural Ambient Mixer offline PCM check
    val (silentL, silentR) = DesktopAmbientMixer.generateStereoFrame(256, emptyMap())
    assertTrue(silentL.all { it == 0f } && silentR.all { it == 0f }, "silent when all volumes zero")
    val (rainL, rainR) = DesktopAmbientMixer.generateStereoFrame(
        512,
        mapOf(
            AmbientSound.RAIN to 0.7f,
            AmbientSound.VINYL to 0.4f,
            AmbientSound.FIREPLACE to 0.5f,
            AmbientSound.WIND to 0.6f
        )
    )
    assertTrue(rainL.any { it != 0f } && rainR.any { it != 0f }, "non-silent synthesized audio")
    assertTrue(rainL.all { it in -1f..1f } && rainR.all { it in -1f..1f }, "clamped within [-1, 1]")

    println("DESKTOP_PARITY_TOOLS_TEST_OK")
}
