package com.vibemusic.desktop.core

import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json
import java.io.File

@Serializable
data class DesktopSettings(
    val supabaseUrl: String = "",
    val supabaseAnonKey: String = "",
    val shellPreset: String = ShellPreset.VIBEMUSIC.name,
    val accent: Long = 0xFF1ED760,
    val bg: Long = 0xFF121212,
    val surface: Long = 0xFF181818,
    val card: Long = 0xFF212121,
    val text: Long = 0xFFFFFFFF,
    val radius: Int = 12,
    val cardRadius: Int = 16,
    val fontScale: Float = 1f,
    val buttonScale: Float = 1f,
    val playerLayout: String = PlayerLayoutStyle.CLASSIC.name,
    val visualizer: String = VisualizerStyle.BARS.name,
    val visualizerStudioJson: String = "",
    val visualizerPresetsJson: String = "",
    val savedThemePresetsJson: String = "",
    val seekbar: String = SeekbarStyle.SLIDER.name,
    val dockActions: List<String> = listOf("LYRICS", "SPEED", "EQUALIZER", "OUTPUT", "SLEEP", "MORE"),
    val hudLayoutsJson: String = "",
    val volume: Int = 80,
    val crossfadeSeconds: Int = 0,
    val audioOutputDeviceId: String = "",
    val eqBands: List<Float> = List(10) { 0f },
    val eqEnabled: Boolean = false,
    val downloadDir: String = "",
    val musicFolders: List<String> = emptyList(),
    val minTrackDurationSec: Int = 35,
    val hiddenTrackPaths: List<String> = emptyList(),
    val excludeProductionFolders: Boolean = true,
    val excludedFolders: List<String> = emptyList(),
    val lastScreen: String = "home",
    val shareListening: Boolean = true,
    val reducedMotion: Boolean = false,
    val homeLayoutConfig: String = "",
    val waveMood: String = "ANY",
    val waveCharacter: String = "MIX",
    val waveLanguage: String = "ALL",
    val waveHistoryKeys: List<String> = emptyList(),
    val waveDislikedKeys: List<String> = emptyList(),
    val recentSearches: List<String> = emptyList()
)

class DesktopPrefs {
    private val json = Json { ignoreUnknownKeys = true; prettyPrint = true; encodeDefaults = true }
    private val dir: File = DesktopAppPaths.appDataDir
    private val file: File = File(dir, "desktop-settings.json")

    var settings: DesktopSettings = load()
        private set

    private fun load(): DesktopSettings {
        val loaded = runCatching {
            if (file.exists()) json.decodeFromString<DesktopSettings>(file.readText()) else null
        }.getOrNull() ?: DesktopSettings()
        val defaultDownload = DesktopAppPaths.defaultDownloadDir.absolutePath
        return loaded.copy(
            supabaseUrl = loaded.supabaseUrl.ifBlank { AppBuildInfo.supabaseUrl },
            supabaseAnonKey = loaded.supabaseAnonKey.ifBlank { AppBuildInfo.supabaseAnonKey },
            downloadDir = loaded.downloadDir.ifBlank { defaultDownload }
        )
    }

    fun save(next: DesktopSettings): DesktopSettings {
        settings = next
        runCatching {
            file.parentFile?.mkdirs()
            file.writeText(json.encodeToString(DesktopSettings.serializer(), next))
        }
        return settings
    }

    fun update(block: (DesktopSettings) -> DesktopSettings): DesktopSettings = save(block(settings))

    fun palette(): VibePalette {
        val s = settings
        val hud = runCatching {
            if (s.hudLayoutsJson.isBlank()) emptyMap()
            else json.decodeFromString<Map<String, HudLayoutPayload>>(s.hudLayoutsJson)
        }.getOrDefault(emptyMap())
        return VibePalette(
            preset = runCatching { ShellPreset.valueOf(s.shellPreset) }.getOrDefault(ShellPreset.VIBEMUSIC),
            accent = s.accent,
            bg = s.bg,
            surface = s.surface,
            card = s.card,
            text = s.text,
            radius = s.radius,
            cardRadius = s.cardRadius,
            fontScale = s.fontScale,
            buttonScale = s.buttonScale,
            playerLayout = runCatching { PlayerLayoutStyle.valueOf(s.playerLayout) }.getOrDefault(PlayerLayoutStyle.CLASSIC),
            visualizer = runCatching { VisualizerStyle.valueOf(s.visualizer) }.getOrDefault(VisualizerStyle.BARS),
            seekbar = runCatching { SeekbarStyle.valueOf(s.seekbar) }.getOrDefault(SeekbarStyle.SLIDER),
            dockActions = s.dockActions,
            hudLayouts = hud
        )
    }

    fun applyPalette(palette: VibePalette): DesktopSettings = update { s ->
        s.copy(
            shellPreset = palette.preset.name,
            accent = palette.accent,
            bg = palette.bg,
            surface = palette.surface,
            card = palette.card,
            text = palette.text,
            radius = palette.radius,
            cardRadius = palette.cardRadius,
            fontScale = palette.fontScale,
            buttonScale = palette.buttonScale,
            playerLayout = palette.playerLayout.name,
            visualizer = palette.visualizer.name,
            seekbar = palette.seekbar.name,
            dockActions = palette.dockActions,
            hudLayoutsJson = if (palette.hudLayouts.isEmpty()) s.hudLayoutsJson
            else json.encodeToString(
                MapSerializer(String.serializer(), HudLayoutPayload.serializer()),
                palette.hudLayouts
            )
        )
    }

    fun supabaseConfig(): SupabaseConfig = SupabaseConfig(settings.supabaseUrl, settings.supabaseAnonKey)

    fun saveSession(session: AuthSession?) {
        val sessionFile = File(dir, "session.json")
        runCatching {
            if (session == null) sessionFile.delete()
            else sessionFile.writeText(json.encodeToString(AuthSession.serializer(), session))
        }
    }

    fun loadSession(): AuthSession? = runCatching {
        val f = File(dir, "session.json")
        if (!f.exists()) null else json.decodeFromString<AuthSession>(f.readText())
    }.getOrNull()
}
