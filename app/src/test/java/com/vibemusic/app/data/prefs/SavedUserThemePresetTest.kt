package com.vibemusic.app.data.prefs

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class SavedUserThemePresetTest {
    private fun snapshot(): SavedUserThemeSnapshot = SavedUserThemeSnapshot(
        stylePreset = AppStylePreset.SOUNDCLOUD,
        accentColorHex = 0xFFFF5500,
        bgColorHex = 0xFF101010,
        surfaceColorHex = 0xFF181818,
        cardColorHex = 0xFF242424,
        textColorHex = 0xFFFFFFFF,
        bgPreset = AppBgPreset.SPOTIFY_DARK,
        fontStyle = AppFontStyle.SANS,
        fontScale = 1.12f,
        cornerRadiusDp = 14,
        cardCornerRadiusDp = 18,
        compactMode = false,
        playerLayout = PlayerLayoutStyle.FULLSCREEN,
        nowPlayingVisualMode = NowPlayingVisualMode.LYRICS,
        visualizerStyle = VisualizerStyle.WAVE,
        seekbarStyle = SeekbarStyle.WAVEFORM,
        showPlayerLyricsPill = false,
        keepScreenOnLyricsVideo = false,
        homeShowWave = true,
        homeShowMixes = false,
        homeShowRecent = true,
        homeShowCharts = false,
        meshGradientBg = false,
        materialYouDynamic = true,
        hapticsEnabled = false,
        customLogoShape = LogoShape.ROUNDED,
        customLogoBorderWidthDp = 4,
        hideAiTracks = true,
        navBarStyle = NavBarStyle.TOP_LINE,
        miniPlayerStyle = MiniPlayerStyle.DEEZER_TOP,
        playButtonStyle = PlayButtonStyle.ACCENT_CIRCLE,
        playerButtonScale = 1.2f,
        playerSwipeRightNext = false,
        playerDockActions = listOf(PlayerDockAction.LYRICS, PlayerDockAction.DOWNLOAD),
        hudLayouts = mapOf(
            HudElements.SEEKBAR to HudElementLayout(0.4f, 0.72f, 1.3f, 0.8f, true),
            HudElements.ARTWORK to HudElementLayout(0.5f, 0.25f, 0.9f, 1f, false)
        )
    )

    private fun store() = SavedUserThemePresetStore(
        idFactory = { "preset-" + System.nanoTime() },
        clock = { 123456L }
    )

    @Test
    fun saveRenameDuplicateDeleteSupportsFullLifecycle() {
        val store = store()
        val saved = store.save("  Моя  тема  ", snapshot())

        assertEquals("Моя тема", saved.name)
        assertEquals(snapshot(), saved.snapshot)
        assertEquals(123456L, saved.createdAtEpochMillis)
        assertEquals("Новая тема", store.rename(saved.id, "Новая тема")?.name)

        val copy = store.duplicate(saved.id, "Копия")
        assertNotNull(copy)
        assertNotEquals(saved.id, copy?.id)
        assertEquals("Копия", copy?.name)
        assertEquals(saved.snapshot, copy?.snapshot)

        assertTrue(store.delete(saved.id))
        assertFalse(store.delete(saved.id))
        assertNull(store.find(saved.id))
        assertEquals(listOf("Копия"), store.all().map { it.name })
    }

    @Test
    fun duplicateWithoutNameCreatesUniqueRussianCopyName() {
        val store = store()
        val source = store.save("Вечер", snapshot())

        assertEquals("Вечер (копия)", store.duplicate(source.id)?.name)
        assertEquals("Вечер (копия 2)", store.duplicate(source.id)?.name)
    }

    @Test
    fun storedJsonRoundTripPreservesAllThemeAndHudFields() {
        val store = store()
        store.save("Ночной SoundCloud", snapshot())

        val restored = SavedUserThemePresetStore(store.toJson())
        assertEquals(store.all(), restored.all())
        assertEquals(snapshot(), restored.all().single().snapshot)
    }

    @Test
    fun storedJsonSupportsManyFullHudSnapshots() {
        var nextId = 0
        val largeStore = SavedUserThemePresetStore(
            idFactory = { "large-" + (++nextId) },
            clock = { 1L }
        )
        val fullHud = HudElements.allIds.associateWith { HudElements.defaultLayouts.getValue(it) }
        val fullSnapshot = snapshot().copy(hudLayouts = fullHud)

        repeat(60) { index ->
            largeStore.save("Тема " + index, fullSnapshot)
        }

        val encoded = largeStore.toJson()
        assertTrue(encoded.length > 64 * 1024)
        assertEquals(60, SavedUserThemePresetStore(encoded).all().size)
    }

    @Test
    fun vm2ExportImportRoundTripPreservesSnapshotAndRussianName() {
        val sourceStore = store()
        val source = sourceStore.save("Тёплый звук", snapshot())
        val code = sourceStore.exportVm2Code(source.id)

        assertNotNull(code)
        assertTrue(code!!.startsWith("VM2:"))

        val targetStore = store()
        val imported = targetStore.importVm2Code(code)

        assertEquals("Тёплый звук", imported.name)
        assertEquals(source.snapshot, imported.snapshot)
    }

    @Test
    fun vm2ImportCanOverrideNameAndRejectsDuplicateNames() {
        val source = store()
        val saved = source.save("Общий стиль", snapshot())
        val code = source.exportVm2Code(saved.id)!!

        val target = store()
        assertEquals("Мой вариант", target.importVm2Code(code, "Мой вариант").name)
        assertThrows(IllegalArgumentException::class.java) {
            target.importVm2Code(code, "мой вариант")
        }
    }

    @Test
    fun vm2ImportRejectsMalformedUnsupportedAndOversizedPayloads() {
        val store = store()

        assertThrows(IllegalArgumentException::class.java) {
            store.importVm2Code("{\"version\":2}")
        }
        assertThrows(IllegalArgumentException::class.java) {
            store.importVm2Code("VM2:%%%")
        }
        assertThrows(IllegalArgumentException::class.java) {
            store.importVm2Code("VM2:" + java.util.Base64.getEncoder().encodeToString("{\"version\":3}".toByteArray()))
        }
        assertThrows(IllegalArgumentException::class.java) {
            store.importVm2Code("VM2:" + "A".repeat(100_000))
        }
    }

    @Test
    fun vm2ImportClampsHudValuesAndIgnoresUnknownHudWidgets() {
        val json = """{"version":2,"name":"Безопасная тема","hudLayouts":{"SEEKBAR":{"x":4.0,"y":-2.0,"scale":20.0,"alpha":0.0,"visible":true},"UNKNOWN":{"x":0.2}}}"""
        val code = "VM2:" + java.util.Base64.getEncoder().encodeToString(json.toByteArray())

        val imported = store().importVm2Code(code)
        val seekbar = imported.snapshot.hudLayouts.getValue(HudElements.SEEKBAR)

        assertEquals(1f, seekbar.xFraction)
        assertEquals(0f, seekbar.yFraction)
        assertEquals(2.5f, seekbar.scale)
        assertEquals(0.05f, seekbar.alpha)
        assertFalse(imported.snapshot.hudLayouts.containsKey("UNKNOWN"))
    }

    @Test
    fun invalidNamesAndDuplicateNamesAreRejected() {
        val store = store()
        store.save("Обычная тема", snapshot())

        assertThrows(IllegalArgumentException::class.java) { store.save("   ", snapshot()) }
        assertThrows(IllegalArgumentException::class.java) { store.save("обычная тема", snapshot()) }
        assertThrows(IllegalArgumentException::class.java) {
            store.save("а".repeat(SavedUserThemePresetStore.MAX_NAME_LENGTH + 1), snapshot())
        }
    }

    @Test
    fun missingIdsDoNotMutateTheStore() {
        val store = store()

        assertNull(store.rename("missing", "Название"))
        assertNull(store.duplicate("missing"))
        assertFalse(store.delete("missing"))
        assertNull(store.exportVm2Code("missing"))
        assertTrue(store.all().isEmpty())
    }

    @Test
    fun applyingSnapshotChangesOnlyThemeRelatedState() {
        val original = UserPreferencesState(
            audioFormat = "flac",
            crossfadeSeconds = 7,
            accentColorHex = 0xFF00FF00
        )
        val applied = snapshot().applyTo(original)

        assertEquals(snapshot().accentColorHex, applied.accentColorHex)
        assertEquals(snapshot().hudLayouts, applied.hudLayouts)
        assertEquals("flac", applied.audioFormat)
        assertEquals(7, applied.crossfadeSeconds)
    }
}
