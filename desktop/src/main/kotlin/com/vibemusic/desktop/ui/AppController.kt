package com.vibemusic.desktop.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.vibemusic.desktop.audio.AmbientSound
import com.vibemusic.desktop.audio.DesktopAmbientMixer
import com.vibemusic.desktop.audio.DesktopAudioEngine
import com.vibemusic.desktop.audio.cleanupPreviousPreparedFile
import com.vibemusic.desktop.audio.deleteStreamCacheFile
import com.vibemusic.desktop.audio.needsMp3Conversion
import com.vibemusic.desktop.audio.purgeStreamCacheDir
import com.vibemusic.desktop.core.AppBuildInfo
import com.vibemusic.desktop.core.AuthSession
import com.vibemusic.desktop.core.ChartEntry
import com.vibemusic.desktop.core.ChatMessage
import com.vibemusic.desktop.core.CommunityTrack
import com.vibemusic.desktop.core.DesktopAudioFxMode
import com.vibemusic.desktop.core.DesktopPrefs
import com.vibemusic.desktop.core.DesktopQueuePersistence
import com.vibemusic.desktop.core.DesktopQueueSnapshot
import com.vibemusic.desktop.core.DesktopQueueTrackSnapshot
import com.vibemusic.desktop.core.DesktopSearchHistory
import com.vibemusic.desktop.core.DesktopAppPaths
import com.vibemusic.desktop.core.DesktopSettings
import com.vibemusic.desktop.core.DesktopSleepTimerPolicy
import com.vibemusic.desktop.core.DesktopSleepTimerState
import com.vibemusic.desktop.core.DesktopPlaybackQueuePolicy
import com.vibemusic.desktop.core.DesktopRepeatMode
import com.vibemusic.desktop.core.DesktopLibraryData
import com.vibemusic.desktop.core.DesktopLibraryDeduplicator
import com.vibemusic.desktop.core.DesktopLibraryStore
import com.vibemusic.desktop.core.DesktopLibraryIds
import com.vibemusic.desktop.core.DesktopLibrarySyncQueue
import com.vibemusic.desktop.core.DesktopLibrarySyncMerge
import com.vibemusic.desktop.core.DesktopSyncMutation
import com.vibemusic.desktop.core.DesktopSyncTrackSnapshot
import com.vibemusic.desktop.core.DesktopPlaylist
import com.vibemusic.desktop.core.DesktopTrackRecord
import com.vibemusic.desktop.core.DesktopAudioTrimmer
import com.vibemusic.desktop.core.DesktopDailyMix
import com.vibemusic.desktop.core.DesktopDailyMixGenerator
import com.vibemusic.desktop.core.DesktopDuplicateFinder
import com.vibemusic.desktop.core.DesktopHomeLayoutConfig
import com.vibemusic.desktop.core.DesktopHomeLayoutPresets
import com.vibemusic.desktop.core.DesktopM3uCodec
import com.vibemusic.desktop.core.DesktopSavedThemePreset
import com.vibemusic.desktop.core.DesktopArtworkEnricher
import com.vibemusic.desktop.core.DesktopSavedThemePresetStore
import com.vibemusic.desktop.core.DesktopStatsAggregator
import com.vibemusic.desktop.core.StatsPeriod
import com.vibemusic.desktop.core.DesktopTagEditor
import com.vibemusic.desktop.core.DesktopTrackInspector
import com.vibemusic.desktop.core.DesktopTrackTechInfo
import com.vibemusic.desktop.core.DesktopWaveFilterPolicy
import com.vibemusic.desktop.core.StudioVisualizerPresets
import com.vibemusic.desktop.core.DesktopWaveMood
import com.vibemusic.desktop.core.DesktopWaveCharacter
import com.vibemusic.desktop.core.DesktopWaveLanguage
import com.vibemusic.desktop.core.FriendProfile
import com.vibemusic.desktop.core.HudLayoutPayload
import com.vibemusic.desktop.core.LibraryScanner
import com.vibemusic.desktop.core.LocalTrack
import com.vibemusic.desktop.core.OnlineTrack
import com.vibemusic.desktop.core.SearchProviders
import com.vibemusic.desktop.core.ShellPreset
import com.vibemusic.desktop.core.StudioVisualizerConfig
import com.vibemusic.desktop.core.StudioVisualizerPreset
import com.vibemusic.desktop.core.StudioVisualizerPresetStore
import com.vibemusic.desktop.core.VibePalette
import com.vibemusic.desktop.core.Vm2ThemeCodec
import com.vibemusic.desktop.core.paletteFor
import com.vibemusic.desktop.net.ChartsClient
import com.vibemusic.desktop.net.DesktopStreamResolver
import com.vibemusic.desktop.net.MusicDiscoveryClient
import com.vibemusic.desktop.net.DesktopLibrarySyncClient
import com.vibemusic.desktop.net.DesktopSyncIdentityBackfill
import com.vibemusic.desktop.net.EmailDomainValidator
import com.vibemusic.desktop.net.LyricsClient
import com.vibemusic.desktop.net.SyncedLyricLine
import com.vibemusic.desktop.net.isTrustedGoogleOAuthCallback
import com.vibemusic.desktop.net.newGoogleOAuthCallbackRoute
import com.vibemusic.desktop.net.SupabaseClient
import com.vibemusic.desktop.net.YtDlpService
import com.vibemusic.desktop.net.RuntimeToolInstaller
import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.decodeFromString
import okhttp3.OkHttpClient
import okhttp3.Request
import java.awt.Desktop
import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.net.InetSocketAddress
import java.net.URI
import java.net.URLDecoder
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64
import java.util.UUID
import java.awt.image.BufferedImage
import java.io.ByteArrayOutputStream
import javax.imageio.ImageIO
import java.util.concurrent.TimeUnit

data class PlayItem(
    val id: String,
    val title: String,
    val artist: String,
    val artworkUrl: String? = null,
    val localPath: String? = null,
    val localArtworkPath: String? = null,
    val streamUrl: String? = null,
    val webpageUrl: String? = null,
    val source: String = "",
    val durationMs: Long = 0L,
    val provider: String? = null,
    val providerTrackId: String? = null
)

data class DesktopUpdateInfo(
    val version: String,
    val assetName: String,
    val downloadUrl: String,
    val sha256: String,
    val releaseNotes: String
)

class AppController {
    @Volatile private var googleOAuthServer: HttpServer? = null
    private val communityUuidRegex = Regex("^[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}$")

    val prefs = DesktopPrefs()
    val supabase = SupabaseClient()
    private val librarySyncClient = DesktopLibrarySyncClient()
    val charts = ChartsClient()
    val discovery = MusicDiscoveryClient()
    private val syncBackfill = DesktopSyncIdentityBackfill(discovery)
    val lyrics = LyricsClient()
    val ytdlp = YtDlpService()
    val audio = DesktopAudioEngine()
    val ambientMixer = DesktopAmbientMixer()
    var ambientVolumes by mutableStateOf(AmbientSound.entries.associateWith { 0f })
    var showAmbientDialog by mutableStateOf(false)
    var activeAudioFxMode by mutableStateOf(DesktopAudioFxMode.NORMAL)
    var waveAdHocSeed by mutableStateOf<Pair<String, String>?>(null)
    val scope = CoroutineScope(
        SupervisorJob() + Dispatchers.Main + CoroutineExceptionHandler { _, throwable ->
            notify("Ошибка: ${throwable.message ?: throwable.javaClass.simpleName}", true)
        }
    )

    val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private val http = OkHttpClient.Builder().connectTimeout(15, TimeUnit.SECONDS).readTimeout(120, TimeUnit.SECONDS).build()

    var settings by mutableStateOf(prefs.settings)
    var session by mutableStateOf(prefs.loadSession())
    var toast by mutableStateOf<String?>(null)
    var toastError by mutableStateOf(false)
    var busy by mutableStateOf(false)
    var busyLabel by mutableStateOf("")
    var librarySyncBusy by mutableStateOf(false)
    var librarySyncStatus by mutableStateOf<String?>(null)
        private set
    private var autoSyncJob: Job? = null
    private val tokenRefreshMutex = Mutex()
    private var authExpiredNotified = false
    var updateInfo by mutableStateOf<DesktopUpdateInfo?>(null)
    var updateBusy by mutableStateOf(false)
    var isCheckingUpdates by mutableStateOf(false)
    var updateCheckMessage by mutableStateOf<String?>(null)

    var library by mutableStateOf<List<LocalTrack>>(emptyList())
    private val libraryStore = DesktopLibraryStore()
    var collection by mutableStateOf(libraryStore.load())
    var chartsRegion by mutableStateOf("Мир")
    var chartsPlatform by mutableStateOf("all")
    var chartList by mutableStateOf<List<ChartEntry>>(emptyList())
    var chartLoading by mutableStateOf(false)

    var onlineResults by mutableStateOf<List<OnlineTrack>>(emptyList())
    var onlineSearching by mutableStateOf(false)
    var onlineQuery by mutableStateOf("")
    var waveRecommendations by mutableStateOf<List<OnlineTrack>>(emptyList())
    var waveLoading by mutableStateOf(false)
    var waveSeedTrackIds by mutableStateOf<List<String>>(emptyList())
    var selectedArtist by mutableStateOf<String?>(null)
    var artistPickerChoices by mutableStateOf<List<String>?>(null)
    var artistOnlineTracks by mutableStateOf<List<OnlineTrack>>(emptyList())
    var artistOnlineLoading by mutableStateOf(false)
    private var artistOnlineJob: Job? = null
    private var artworkEnrichJob: Job? = null
    var showHudEditor by mutableStateOf(false)
    private var waveBatchIndex = 0
    private var waveActive = false
    private var waveSession = 0

    var community by mutableStateOf<List<CommunityTrack>>(emptyList())
    var communityLoading by mutableStateOf(false)
    var communityError by mutableStateOf<String?>(null)
    var communityEndpointHost by mutableStateOf<String?>(null)
    private var communityRequestId = 0L

    var friends by mutableStateOf<List<FriendProfile>>(emptyList())
    var userSearch by mutableStateOf<List<FriendProfile>>(emptyList())
    var selectedPeer by mutableStateOf<FriendProfile?>(null)
    var messages by mutableStateOf<List<ChatMessage>>(emptyList())
    var socialLoading by mutableStateOf(false)

    var queue by mutableStateOf<List<PlayItem>>(emptyList())
    var queueIndex by mutableStateOf(-1)
    var shuffle by mutableStateOf(false)
    var repeatMode by mutableStateOf(DesktopRepeatMode.ALL)
    var resolvingId by mutableStateOf<String?>(null)
    var resolvingStatus by mutableStateOf("")
    var sleepTimerMinutes by mutableStateOf(0)
    var sleepTimerStopAtEndOfTrack by mutableStateOf(false)
    private var sleepTimerJob: Job? = null

    var showLyrics by mutableStateOf(false)
    var lyricsLoading by mutableStateOf(false)
    var lyricsText by mutableStateOf("")
    var lyricsError by mutableStateOf("")
    var lyricsTrackTitle by mutableStateOf("")
    var lyricsTrackArtist by mutableStateOf("")
    var lyricsSyncedLines by mutableStateOf<List<SyncedLyricLine>>(emptyList())
    var lyricsTrackId by mutableStateOf("")
    var lyricsShowTranslation by mutableStateOf(false)
    var lyricsTranslating by mutableStateOf(false)
    var lyricsTranslatedLines by mutableStateOf<List<String>>(emptyList())
    var lyricsTranslationError by mutableStateOf("")
    var currentPeerView by mutableStateOf(emptyList<CommunityTrack>())

    private var toastJob: Job? = null
    private var messagesJob: Job? = null
    private var updateCheckJob: Job? = null
    private var prepareJob: Job? = null
    private var preloadJob: Job? = null
    private var currentPreparedFile: File? = null
    private val preloadedFiles = mutableMapOf<String, File>()

    // One playback attempt begins when a prepared item is handed to VLC.
    // VLC's playing event may repeat after pause/resume; these IDs prevent duplicate
    // history and community play increments for that same attempt.
    private var playbackStartAttempt: Long = 0L
    private var recordedPlaybackAttempt: Long = -1L
    private val communityPlayCountGate = com.vibemusic.desktop.core.CommunityPlayCountGate()
    private var activePlaybackItem: PlayItem? = null
    private val streamCacheDir: File by lazy {
        DesktopAppPaths.streamCacheDir
    }
    var currentScreen by mutableStateOf(prefs.settings.lastScreen.ifBlank { "home" })

    val palette: VibePalette
        get() {
            val s = settings
            val hud: Map<String, HudLayoutPayload> = runCatching {
                if (s.hudLayoutsJson.isBlank()) emptyMap()
                else json.decodeFromString<Map<String, HudLayoutPayload>>(s.hudLayoutsJson)
            }.getOrDefault(emptyMap())
            return VibePalette(
                preset = runCatching { ShellPreset.valueOf(s.shellPreset) }.getOrDefault(ShellPreset.VIBEMUSIC),
                accent = s.accent, bg = s.bg, surface = s.surface, card = s.card, text = s.text,
                radius = s.radius, cardRadius = s.cardRadius,
                fontScale = s.fontScale, buttonScale = s.buttonScale,
                playerLayout = runCatching { com.vibemusic.desktop.core.PlayerLayoutStyle.valueOf(s.playerLayout) }
                    .getOrDefault(com.vibemusic.desktop.core.PlayerLayoutStyle.CLASSIC),
                visualizer = runCatching { com.vibemusic.desktop.core.VisualizerStyle.valueOf(s.visualizer) }
                    .getOrDefault(com.vibemusic.desktop.core.VisualizerStyle.BARS),
                seekbar = runCatching { com.vibemusic.desktop.core.SeekbarStyle.valueOf(s.seekbar) }
                    .getOrDefault(com.vibemusic.desktop.core.SeekbarStyle.SLIDER),
                dockActions = s.dockActions,
                hudLayouts = hud
            )
        }

    init {
        checkForUpdates()
        // Check occasionally while the desktop player remains open. A six-hour
        // interval avoids hammering the public GitHub release API.
        updateCheckJob = scope.launch {
            while (true) {
                delay(6L * 60L * 60L * 1000L)
                checkForUpdates()
            }
        }
        audio.setVolume(settings.volume)
        audio.setCrossfadeSeconds(settings.crossfadeSeconds)
        restoreQueueState()
        audio.setEqualizer(settings.eqBands, 0f, settings.eqEnabled)
        if (settings.audioOutputDeviceId.isNotBlank()) {
            audio.setAudioOutputDevice(settings.audioOutputDeviceId)
        }
        audio.setOnTrackFinished {
            // VLC callbacks can arrive on a native thread; update Compose state on Main.
            scope.launch { handleTrackFinished() }
        }
        audio.setOnTrackStarted {
            scope.launch { handleTrackStarted() }
        }
        scope.launch {
            audio.state.collectLatest { st ->
                st.error?.let { notify(it, true) }
            }
        }
        if (session != null) {
            scope.launch {
                refreshCommunity()
                refreshFriends()
                syncLibrary(silent = true)
            }
        }
        scope.launch {
            while (true) {
                delay(180_000L)
                if (session != null && !librarySyncBusy) {
                    syncLibrary(silent = true)
                }
            }
        }
        if (settings.musicFolders.isNotEmpty()) {
            scanLibrary(silent = true)
        }
    }

    fun checkForUpdates(manual: Boolean = false) {
        if (isCheckingUpdates) return
        if (manual) {
            isCheckingUpdates = true
            updateCheckMessage = null
        }
        scope.launch {
            try {
                var checkFailed = false
                val available = withContext(Dispatchers.IO) {
                    try {
                        val request = Request.Builder()
                            .url("https://api.github.com/repos/AppleT7/VibeMusic/releases/latest")
                            .header("Accept", "application/vnd.github+json")
                            .header("User-Agent", "VibeMusic-Desktop")
                            .build()
                        val root = http.newCall(request).execute().use { response ->
                            if (!response.isSuccessful) {
                                checkFailed = true
                                return@withContext null
                            }
                            json.parseToJsonElement(response.body?.string().orEmpty()).jsonObject
                        }
                        if (root["draft"]?.jsonPrimitive?.contentOrNull == "true" ||
                            root["prerelease"]?.jsonPrimitive?.contentOrNull == "true"
                        ) return@withContext null

                        val version = root["tag_name"]?.jsonPrimitive?.contentOrNull.orEmpty().removePrefix("v")
                        if (!isNewerVersion(version, AppBuildInfo.version)) return@withContext null

                        val os = System.getProperty("os.name").orEmpty().lowercase()
                        val appImage = System.getenv("APPIMAGE").orEmpty().isNotBlank()
                        val expectedAsset = when {
                            os.contains("win") -> "VibeMusic-$version.msi"
                            os.contains("linux") && appImage -> "VibeMusic-$version-x86_64.AppImage"
                            os.contains("linux") -> "vibemusic_${version}_amd64.deb"
                            else -> return@withContext null
                        }

                        val assets = root["assets"]?.jsonArray ?: return@withContext null
                        val asset = assets.firstOrNull { item ->
                            item.jsonObject["name"]?.jsonPrimitive?.contentOrNull == expectedAsset
                        }?.jsonObject ?: return@withContext null
                        val url = asset["browser_download_url"]?.jsonPrimitive?.contentOrNull.orEmpty()
                        val digest = asset["digest"]?.jsonPrimitive?.contentOrNull.orEmpty()
                        val match = Regex("^sha256:([0-9a-fA-F]{64})$").matchEntire(digest)
                        val sha256 = match?.groupValues?.getOrNull(1)?.lowercase().orEmpty()
                        if (!url.startsWith("https://") || sha256.length != 64) return@withContext null

                        DesktopUpdateInfo(
                            version = version,
                            assetName = expectedAsset,
                            downloadUrl = url,
                            sha256 = sha256,
                            releaseNotes = root["body"]?.jsonPrimitive?.contentOrNull.orEmpty().take(1000)
                        )
                    } catch (_: Exception) {
                        checkFailed = true
                        null
                    }
                }
                updateInfo = available
                if (manual) {
                    updateCheckMessage = when {
                        available != null -> "Доступна версия ${available.version}"
                        checkFailed -> "Не удалось проверить обновления"
                        else -> "Установлена последняя версия (${AppBuildInfo.version})"
                    }
                }
            } finally {
                if (manual) isCheckingUpdates = false
            }
        }
    }

    private fun isNewerVersion(candidate: String, current: String): Boolean =
        com.vibemusic.desktop.core.DesktopVersionComparator.isNewerVersion(candidate, current)

    fun dismissUpdateNotice() {
        updateInfo = null
    }

    fun downloadAndInstallUpdate() {
        val update = updateInfo ?: return
        if (updateBusy) return
        updateBusy = true
        scope.launch {
            val downloaded = withContext(Dispatchers.IO) {
                runCatching { downloadUpdateAsset(update) }
            }
            updateBusy = false
            downloaded.onSuccess { file ->
                val os = System.getProperty("os.name").orEmpty().lowercase()
                val isAppImage = System.getenv("APPIMAGE").orEmpty().isNotBlank()
                runCatching {
                    when {
                        os.contains("win") -> {
                            ProcessBuilder("msiexec.exe", "/i", file.absolutePath, "/passive", "/norestart").start()
                            System.exit(0)
                        }
                        os.contains("linux") && isAppImage -> {
                            scheduleAppImageReplacement(file)
                            System.exit(0)
                        }
                        os.contains("linux") -> {
                            ProcessBuilder("xdg-open", file.absolutePath).start()
                            notify("Обновление загружено. Подтвердите установку в системном установщике.")
                        }
                        else -> {
                            if (Desktop.isDesktopSupported()) Desktop.getDesktop().browse(URI(update.downloadUrl))
                            else notify("Не удалось открыть установщик обновления.", true)
                        }
                    }
                }.onFailure { notify("Не удалось запустить установщик: ${it.message ?: "ошибка"}", true) }
            }.onFailure {
                notify("Не удалось скачать или проверить обновление: ${it.message ?: "ошибка"}", true)
            }
        }
    }

    private fun downloadUpdateAsset(update: DesktopUpdateInfo): File {
        val directory = DesktopAppPaths.defaultDownloadDir.apply { mkdirs() }
        val destination = File(directory, update.assetName)
        val partial = File(directory, update.assetName + ".download")
        val request = Request.Builder()
            .url(update.downloadUrl)
            .header("User-Agent", "VibeMusic-Desktop")
            .build()

        http.newCall(request).execute().use { response ->
            if (!response.isSuccessful) error("HTTP ${response.code}")
            val body = response.body ?: error("Пустой ответ сервера")
            body.byteStream().use { input ->
                partial.outputStream().use { output -> input.copyTo(output) }
            }
        }

        val digest = MessageDigest.getInstance("SHA-256")
        partial.inputStream().use { input ->
            val buffer = ByteArray(32 * 1024)
            while (true) {
                val count = input.read(buffer)
                if (count < 0) break
                if (count > 0) digest.update(buffer, 0, count)
            }
        }
        val actual = digest.digest().joinToString("") { "%02x".format(it) }
        if (!actual.equals(update.sha256, ignoreCase = true)) {
            partial.delete()
            error("SHA-256 не совпадает. Установка отменена.")
        }
        Files.move(partial.toPath(), destination.toPath(), StandardCopyOption.REPLACE_EXISTING)
        return destination
    }

    private fun scheduleAppImageReplacement(downloaded: File) {
        val installedPath = System.getenv("APPIMAGE")?.takeIf { it.isNotBlank() }
            ?: error("Путь к текущему AppImage не найден")
        val installed = File(installedPath).canonicalFile
        val parent = installed.parentFile ?: error("Не удалось определить папку AppImage")
        if (!parent.canWrite()) error("Нет прав на замену текущего AppImage. Запустите обновлённый файл вручную: ${downloaded.absolutePath}")

        val script = File(parent, "vibemusic-update-${ProcessHandle.current().pid()}.sh")
        fun quote(value: String) = "'" + value.replace("'", "'\\''") + "'"
        val pid = ProcessHandle.current().pid()
        script.writeText(
            """
            #!/bin/sh
            set -eu
            while kill -0 $pid 2>/dev/null; do sleep 1; done
            mv -f ${quote(downloaded.absolutePath)} ${quote(installed.absolutePath)}
            chmod +x ${quote(installed.absolutePath)}
            rm -f ${quote(script.absolutePath)}
            exec ${quote(installed.absolutePath)}
            """.trimIndent()
        )
        script.setExecutable(true)
        ProcessBuilder("sh", script.absolutePath).start()
    }

    fun notify(message: String, error: Boolean = false) {
        toast = message
        toastError = error
        toastJob?.cancel()
        toastJob = scope.launch {
            delay(if (error) 6000 else 3500)
            if (toast == message) toast = null
        }
    }

    fun navigate(screen: String) {
        currentScreen = screen
        updateSettings { it.copy(lastScreen = screen) }
    }

    fun updateSettings(block: (DesktopSettings) -> DesktopSettings) {
        settings = prefs.update(block)
    }

    val homeLayoutConfig: DesktopHomeLayoutConfig
        get() = DesktopHomeLayoutConfig.decode(
            settings.homeLayoutConfig,
            DesktopHomeLayoutPresets.forStylePreset(palette.preset)
        )

    fun updateHomeLayout(config: DesktopHomeLayoutConfig) {
        val normalized = config.normalized()
        updateSettings { it.copy(homeLayoutConfig = normalized.encode()) }
    }

    fun applyShell(preset: ShellPreset) {
        val p = paletteFor(preset)
        settings = prefs.applyPalette(p)
        updateHomeLayout(DesktopHomeLayoutPresets.forStylePreset(preset))
        StudioVisualizerPresets.builtIns.firstOrNull {
            it.name.equals(preset.label, ignoreCase = true)
        }?.let { applyVisualizerConfig(it.config) }
        notify("Стиль «${preset.label}» применён")
    }

    fun toggleWaveSeedTrack(trackId: String) {
        waveSeedTrackIds = if (trackId in waveSeedTrackIds) {
            waveSeedTrackIds - trackId
        } else {
            waveSeedTrackIds + trackId
        }
    }

    fun openArtist(artistName: String) {
        val parts = DesktopStatsAggregator.splitArtists(artistName)
        if (parts.size > 1) {
            artistPickerChoices = parts
            return
        }
        val target = parts.firstOrNull() ?: artistName.trim()
        if (target.isBlank()) return
        openSingleArtist(target)
    }

    fun openSingleArtist(artistName: String) {
        val clean = artistName.trim()
        if (clean.isBlank()) return
        selectedArtist = clean
        navigate("artist")
        loadArtistOnline(clean)
    }

    fun loadArtistOnline(artistName: String) {
        val clean = artistName.trim()
        if (clean.isBlank()) {
            artistOnlineTracks = emptyList()
            artistOnlineLoading = false
            return
        }
        artistOnlineJob?.cancel()
        artistOnlineLoading = true
        artistOnlineTracks = emptyList()
        val targetKey = DesktopStatsAggregator.normalizeArtistKey(clean)
        artistOnlineJob = scope.launch {
            try {
                val cfg = prefs.supabaseConfig()
                val rawResults = coroutineScope {
                    val jobs = mutableListOf(
                        async(Dispatchers.IO) {
                            if (cfg.isConfigured) discovery.search(cfg, clean, SearchProviders.ALL).getOrDefault(emptyList())
                            else emptyList()
                        },
                        async(Dispatchers.IO) {
                            if (cfg.isConfigured) discovery.search(cfg, clean, "soundcloud").getOrDefault(emptyList())
                            else emptyList()
                        },
                        async(Dispatchers.IO) {
                            if (cfg.isConfigured) discovery.search(cfg, clean, "youtube").getOrDefault(emptyList())
                            else emptyList()
                        }
                    )
                    val combined = jobs.awaitAll().flatten()
                    if (combined.size < 8) {
                        combined + ytdlp.search(clean, 15).getOrDefault(emptyList())
                    } else combined
                }
                val deduped = rawResults
                    .mapNotNull { track ->
                        val artistKeys = DesktopStatsAggregator.splitArtists(track.artist, track.title)
                            .map(DesktopStatsAggregator::normalizeArtistKey)
                            .toSet()
                        val titleContains = track.title.contains(clean, ignoreCase = true)
                        val artistContains = track.artist.contains(clean, ignoreCase = true)
                        val matchScore = when {
                            targetKey in artistKeys -> 3
                            artistContains -> 2
                            titleContains -> 1
                            else -> 0
                        }
                        if (matchScore == 0) null else track to matchScore
                    }
                    .sortedByDescending { it.second }
                    .map { it.first }
                    .distinctBy { DesktopStatsAggregator.canonicalTrackKey(it.title, it.artist) }
                    .take(40)
                if (selectedArtist.equals(clean, ignoreCase = true)) {
                    artistOnlineTracks = deduped
                }
            } finally {
                if (selectedArtist.equals(clean, ignoreCase = true)) {
                    artistOnlineLoading = false
                }
            }
        }
    }

    fun toggleMute(): Boolean = audio.toggleMute()

    fun moveQueueItem(from: Int, to: Int) {
        if (from !in queue.indices || to !in queue.indices || from == to) return
        val currentItem = queue.getOrNull(queueIndex)
        val mutable = queue.toMutableList()
        val moved = mutable.removeAt(from)
        mutable.add(to, moved)
        queue = mutable
        queueIndex = currentItem?.let { cur -> mutable.indexOfFirst { it.id == cur.id } } ?: queueIndex
    }

    fun clearQueue() {
        val current = queue.getOrNull(queueIndex)
        if (current != null && audio.state.value.currentUri != null) {
            queue = listOf(current)
            queueIndex = 0
        } else {
            queue = emptyList()
            queueIndex = -1
        }
        notify("Очередь очищена")
    }

    fun saveQueueAsPlaylist(name: String) {
        if (queue.isEmpty()) {
            notify("Очередь пуста", true)
            return
        }
        val cleanName = name.trim().ifBlank { "Очередь VibeMusic" }.take(60)
        val id = createPlaylist(cleanName) ?: return
        queue.forEach { addTrackToPlaylist(id, it) }
        notify("Плейлист «$cleanName» создан (${queue.size} треков)")
    }

    fun inspectLocalTrack(track: LocalTrack): DesktopTrackTechInfo =
        DesktopTrackInspector.inspect(File(track.path))

    fun trimLocalTrack(track: LocalTrack, startSec: Float, endSec: Float) {
        scope.launch {
            busy = true; busyLabel = "Обрезаем аудио…"
            val res = runCatching {
                val ffmpeg = ytdlp.findFfmpeg() ?: RuntimeToolInstaller.ensureFfmpeg()
                val outDir = File(settings.downloadDir.ifBlank { DesktopAppPaths.defaultDownloadDir.absolutePath })
                DesktopAudioTrimmer.trim(ffmpeg, File(track.path), startSec, endSec, outDir).getOrThrow()
            }
            busy = false
            res.onSuccess { out ->
                notify("Фрагмент сохранён: ${out.name}")
                scanLibrary(silent = true)
            }.onFailure {
                notify("Не удалось обрезать: ${it.message}", true)
            }
        }
    }

    fun updateWaveFilters(
        mood: DesktopWaveMood = enumValueOrDefault(DesktopWaveMood.entries.toTypedArray(), settings.waveMood, DesktopWaveMood.ANY),
        character: DesktopWaveCharacter = enumValueOrDefault(DesktopWaveCharacter.entries.toTypedArray(), settings.waveCharacter, DesktopWaveCharacter.MIX),
        language: DesktopWaveLanguage = enumValueOrDefault(DesktopWaveLanguage.entries.toTypedArray(), settings.waveLanguage, DesktopWaveLanguage.ALL)
    ) {
        updateSettings { it.copy(waveMood = mood.name, waveCharacter = character.name, waveLanguage = language.name) }
        if (waveActive) startMyWave()
    }

    fun startMyWave(keepAdHocSeed: Boolean = false) {
        if (!keepAdHocSeed) waveAdHocSeed = null
        waveSession += 1
        waveLoading = false
        waveActive = true
        waveBatchIndex = 0
        waveRecommendations = emptyList()
        queue = emptyList()
        queueIndex = -1
        shuffle = false
        repeatMode = DesktopRepeatMode.OFF
        loadMoreWave()
    }

    fun startTrackRadio(item: PlayItem) {
        val cleanArtist = item.artist.trim()
        val cleanTitle = item.title.trim()
        if (cleanArtist.isBlank() && cleanTitle.isBlank()) return
        waveAdHocSeed = cleanArtist to cleanTitle
        notify("Радио по треку: $cleanTitle")
        startMyWave(keepAdHocSeed = true)
    }

    fun playNextItem(item: PlayItem) {
        if (queue.isEmpty() || queueIndex !in queue.indices) {
            playQueue(listOf(item), 0)
            return
        }
        val insertAt = (queueIndex + 1).coerceIn(0, queue.size)
        val updated = queue.toMutableList()
        updated.add(insertAt, item)
        queue = updated
        persistQueueState()
        notify("«${item.title}» будет следующим")
    }

    fun addQueueItem(item: PlayItem) {
        if (queue.isEmpty()) {
            playQueue(listOf(item), 0)
            return
        }
        queue = queue + item
        persistQueueState()
        notify("Добавлено в очередь: ${item.title}")
    }

    private fun queueStateFile(): File = File(DesktopAppPaths.appDataDir, "queue-state.json")

    private fun persistQueueState() {
        val snap = DesktopQueueSnapshot(
            queueIndex = queueIndex,
            shuffle = shuffle,
            repeatMode = repeatMode.name,
            tracks = queue.take(DesktopQueuePersistence.MAX_TRACKS).map { it.toQueueSnapshot() }
        )
        runCatching { DesktopQueuePersistence.save(queueStateFile(), snap) }
    }

    private fun restoreQueueState() {
        val snap = DesktopQueuePersistence.load(queueStateFile()) ?: return
        if (snap.tracks.isEmpty()) return
        queue = snap.tracks.map { it.toPlayItem() }
        queueIndex = snap.queueIndex.coerceIn(0, queue.lastIndex)
        shuffle = snap.shuffle
        repeatMode = runCatching { DesktopRepeatMode.valueOf(snap.repeatMode) }.getOrDefault(DesktopRepeatMode.OFF)
    }

    private fun PlayItem.toQueueSnapshot() = DesktopQueueTrackSnapshot(
        id = id, title = title, artist = artist, artworkUrl = artworkUrl,
        localPath = localPath, localArtworkPath = localArtworkPath, streamUrl = streamUrl,
        webpageUrl = webpageUrl, source = source, durationMs = durationMs,
        provider = provider, providerTrackId = providerTrackId
    )

    private fun DesktopQueueTrackSnapshot.toPlayItem() = PlayItem(
        id = id, title = title, artist = artist, artworkUrl = artworkUrl,
        localPath = localPath, localArtworkPath = localArtworkPath, streamUrl = streamUrl,
        webpageUrl = webpageUrl, source = source, durationMs = durationMs,
        provider = provider, providerTrackId = providerTrackId
    )

    fun removeRecentSearch(query: String) {
        updateSettings { it.copy(recentSearches = DesktopSearchHistory.remove(it.recentSearches, query)) }
    }

    fun clearRecentSearches() {
        updateSettings { it.copy(recentSearches = emptyList()) }
    }

    fun waveBasisSummary(): Pair<String, List<String>> {
        if (waveSeedTrackIds.isNotEmpty()) {
            val labels = waveSeedTrackIds.mapNotNull { seedId ->
                library.firstOrNull { it.id == seedId }?.let { "${it.artist} — ${it.title}" }
                    ?: collection.favorites.firstOrNull { it.id == seedId }?.let { "${it.artist} — ${it.title}" }
            }
            if (labels.isNotEmpty()) {
                return "По выбранным трекам (${labels.size})" to labels
            }
        }
        val topFromStats = DesktopStatsAggregator.compute(collection.history, StatsPeriod.DAYS_30, artistLimit = 6).topArtists
        if (topFromStats.isNotEmpty()) {
            return "По вашей истории и статистике" to topFromStats.map { "${it.artist} (${it.plays}×)" }
        }
        val favArtists = collection.favorites.flatMap { DesktopStatsAggregator.splitArtists(it.artist) }
            .distinctBy { DesktopStatsAggregator.normalizeArtistKey(it) }.take(6)
        if (favArtists.isNotEmpty()) {
            return "По избранным трекам" to favArtists
        }
        val libArtists = library.flatMap { DesktopStatsAggregator.splitArtists(it.artist) }
            .distinctBy { DesktopStatsAggregator.normalizeArtistKey(it) }.take(6)
        return if (libArtists.isNotEmpty()) {
            "По вашей медиатеке" to libArtists
        } else {
            "По популярным жанрам" to listOf("Добавьте треки или выберите настроение")
        }
    }

    fun startWaveFromTopTracks(tracks: List<DesktopTrackRecord>) {
        val ids = tracks.mapNotNull { rec ->
            library.firstOrNull {
                it.id == rec.id ||
                    DesktopStatsAggregator.canonicalTrackKey(it.title, it.artist) ==
                    DesktopStatsAggregator.canonicalTrackKey(rec.title, rec.artist)
            }?.id ?: collection.favorites.firstOrNull { it.id == rec.id }?.id
        }.distinct()
        waveSeedTrackIds = ids
        startMyWave()
    }

    fun loadMoreWave() {
        if (waveLoading) return
        if (!waveActive) {
            startMyWave()
            return
        }
        val requestSession = waveSession
        val initial = waveRecommendations.isEmpty()
        val config = prefs.supabaseConfig()
        if (!config.isConfigured) {
            notify("Сервис временно недоступен. Проверьте подключение к интернету.", true)
            if (initial) waveActive = false
            return
        }

        val batch = waveBatchIndex++
        val mood = enumValueOrDefault(DesktopWaveMood.entries.toTypedArray(), settings.waveMood, DesktopWaveMood.ANY)
        val character = enumValueOrDefault(DesktopWaveCharacter.entries.toTypedArray(), settings.waveCharacter, DesktopWaveCharacter.MIX)
        val language = enumValueOrDefault(DesktopWaveLanguage.entries.toTypedArray(), settings.waveLanguage, DesktopWaveLanguage.ALL)
        val seedTracks = buildList {
            waveAdHocSeed?.let { add(it) }
            waveSeedTrackIds.forEach { seedId ->
                library.firstOrNull { it.id == seedId }?.let { add(it.artist to it.title) }
                    ?: collection.favorites.firstOrNull { it.id == seedId }?.let { add(it.artist to it.title) }
            }
        }
        val queries = DesktopWaveFilterPolicy.buildQueries(
            library = library,
            favorites = collection.favorites,
            mood = mood,
            character = character,
            language = language,
            batchIndex = batch,
            seedTracks = seedTracks,
            sessionNonce = requestSession
        )
        val exclusions = DesktopWaveFilterPolicy.buildIndex(
            library = library,
            collection = collection,
            dislikedKeys = settings.waveDislikedKeys.toSet()
        )
        val seenHistory = settings.waveHistoryKeys.toSet()
        val alreadyQueuedIds = (queue + waveRecommendations.map { it.toPlayItem() }).map { it.id }.toSet()
        val alreadyQueuedKeys = (queue + waveRecommendations.map { it.toPlayItem() })
            .map { DesktopWaveFilterPolicy.canonicalKey(it.artist, it.title) }.toSet()

        scope.launch {
            waveLoading = true
            try {
                val providers = listOf(SearchProviders.ALL, "soundcloud", "youtube")
                val pool = coroutineScope {
                    queries.take(4).mapIndexed { idx, query ->
                        val prov = providers[(requestSession + batch + idx) % providers.size]
                        async(Dispatchers.IO) {
                            discovery.search(config, query, prov).getOrDefault(emptyList())
                        }
                    }.awaitAll().flatten().shuffled()
                }
                if (!waveActive || requestSession != waveSession) return@launch

                val accepted = mutableListOf<OnlineTrack>()
                val acceptedKeys = HashSet<String>()
                val artistCounts = HashMap<String, Int>()
                for (candidate in pool) {
                    if (accepted.size >= 12) break
                    val cKey = DesktopWaveFilterPolicy.canonicalKey(candidate.artist, candidate.title)
                    val primaryArtist = DesktopStatsAggregator.splitArtists(candidate.artist)
                        .firstOrNull()?.let(DesktopStatsAggregator::normalizeArtistKey).orEmpty()
                    if (candidate.id in alreadyQueuedIds || cKey in alreadyQueuedKeys || cKey in acceptedKeys) continue
                    if (DesktopWaveFilterPolicy.isExcluded(candidate, exclusions, seenHistory, language)) continue
                    if (primaryArtist.isNotBlank() && (artistCounts[primaryArtist] ?: 0) >= 2) continue
                    accepted += candidate
                    acceptedKeys += cKey
                    if (primaryArtist.isNotBlank()) artistCounts[primaryArtist] = (artistCounts[primaryArtist] ?: 0) + 1
                }

                // Fallback pass: if artist diversity cap left the batch empty, relax the per-artist cap.
                if (accepted.isEmpty()) {
                    for (candidate in pool) {
                        if (accepted.size >= 8) break
                        val cKey = DesktopWaveFilterPolicy.canonicalKey(candidate.artist, candidate.title)
                        if (candidate.id in alreadyQueuedIds || cKey in acceptedKeys) continue
                        if (DesktopWaveFilterPolicy.isExcluded(candidate, exclusions, emptySet(), language)) continue
                        accepted += candidate
                        acceptedKeys += cKey
                    }
                }

                if (accepted.isEmpty()) {
                    waveActive = false
                    notify("Новых треков пока нет. Измените настроение или язык волны.", true)
                    return@launch
                }

                val newHistoryEntries = accepted.map { "track:${DesktopWaveFilterPolicy.canonicalKey(it.artist, it.title)}" }
                updateSettings { current ->
                    current.copy(waveHistoryKeys = DesktopWaveFilterPolicy.trimHistory(current.waveHistoryKeys + newHistoryEntries))
                }

                waveRecommendations = (waveRecommendations + accepted).distinctBy { it.id }
                val additions = accepted.map { it.toPlayItem() }
                if (initial) {
                    queue = additions
                    queueIndex = 0
                    startItem(queue.first())
                } else {
                    val previousSize = queue.size
                    queue = queue + additions
                    if (queueIndex >= previousSize - 1) playFromQueue(previousSize)
                }
            } catch (error: Exception) {
                waveActive = false
                notify("Не удалось обновить «Мою волну»: " + (error.message ?: "ошибка поиска"), true)
            } finally {
                if (requestSession == waveSession) waveLoading = false
            }
        }
    }

    fun playWaveTrack(track: OnlineTrack) {
        waveActive = true
        val items = waveRecommendations.map { it.toPlayItem() }
        val index = items.indexOfFirst { it.id == track.id }
        if (index >= 0) {
            queue = items
            queueIndex = index
            startItem(queue[index])
        } else {
            queue = listOf(track.toPlayItem())
            queueIndex = 0
            startItem(queue.first())
        }
    }

    fun dislikeWaveTrack(track: OnlineTrack) {
        val keys = DesktopWaveFilterPolicy.candidateKeys(track)
        updateSettings { current ->
            current.copy(waveDislikedKeys = (current.waveDislikedKeys + keys).distinct().takeLast(500))
        }
        waveRecommendations = waveRecommendations.filterNot { it.id == track.id }
        val currentId = queue.getOrNull(queueIndex)?.id
        val updatedQueue = queue.filterIndexed { index, item -> item.id != track.id || index == queueIndex }
        queue = updatedQueue
        queueIndex = currentId?.let { id -> updatedQueue.indexOfFirst { it.id == id } } ?: -1
        notify("Трек исключён из «Моей волны»")
    }

    fun applyPalette(p: VibePalette) {
        settings = prefs.applyPalette(p)
    }
    val visualizerConfig: StudioVisualizerConfig
        get() = StudioVisualizerPresetStore.decodeConfig(settings.visualizerStudioJson)

    val visualizerPresets: List<StudioVisualizerPreset>
        get() = StudioVisualizerPresetStore.decode(settings.visualizerPresetsJson)

    fun applyVisualizerConfig(config: StudioVisualizerConfig) {
        updateSettings { it.copy(visualizerStudioJson = StudioVisualizerPresetStore.encodeConfig(config)) }
    }

    fun saveVisualizerPreset(name: String) {
        val next = StudioVisualizerPresetStore.save(visualizerPresets, name, visualizerConfig)
        updateSettings { it.copy(visualizerPresetsJson = StudioVisualizerPresetStore.encode(next)) }
        notify("Пресет визуализатора сохранён")
    }

    fun renameVisualizerPreset(id: String, name: String) {
        val next = StudioVisualizerPresetStore.rename(visualizerPresets, id, name)
        updateSettings { it.copy(visualizerPresetsJson = StudioVisualizerPresetStore.encode(next)) }
    }

    fun deleteVisualizerPreset(id: String) {
        val next = StudioVisualizerPresetStore.delete(visualizerPresets, id)
        updateSettings { it.copy(visualizerPresetsJson = StudioVisualizerPresetStore.encode(next)) }
        notify("Пресет визуализатора удалён")
    }

    val savedThemePresets: List<DesktopSavedThemePreset>
        get() = DesktopSavedThemePresetStore.parse(settings.savedThemePresetsJson)

    fun saveCurrentThemePreset(name: String) {
        val vm2 = exportVm2(name)
        val next = DesktopSavedThemePresetStore.save(
            presets = savedThemePresets,
            name = name,
            vm2Code = vm2,
            homeLayoutConfig = settings.homeLayoutConfig,
            visualizerStudioJson = settings.visualizerStudioJson
        )
        updateSettings { it.copy(savedThemePresetsJson = DesktopSavedThemePresetStore.encode(next)) }
        notify("Оформление сохранено")
    }

    fun applySavedThemePreset(preset: DesktopSavedThemePreset) {
        Vm2ThemeCodec.decode(preset.vm2Code).onSuccess { p ->
            settings = prefs.applyPalette(p)
            updateSettings { cur ->
                cur.copy(
                    homeLayoutConfig = preset.homeLayoutConfig.ifBlank { cur.homeLayoutConfig },
                    visualizerStudioJson = preset.visualizerStudioJson.ifBlank { cur.visualizerStudioJson }
                )
            }
            notify("Оформление применено: ${preset.name}")
        }.onFailure { notify(it.message ?: "Не удалось применить оформление", true) }
    }

    fun renameSavedThemePreset(id: String, newName: String) {
        val next = DesktopSavedThemePresetStore.rename(savedThemePresets, id, newName)
        updateSettings { it.copy(savedThemePresetsJson = DesktopSavedThemePresetStore.encode(next)) }
    }

    fun duplicateSavedThemePreset(id: String) {
        val next = DesktopSavedThemePresetStore.duplicate(savedThemePresets, id)
        updateSettings { it.copy(savedThemePresetsJson = DesktopSavedThemePresetStore.encode(next)) }
        notify("Создана копия оформления")
    }

    fun deleteSavedThemePreset(id: String) {
        val next = DesktopSavedThemePresetStore.delete(savedThemePresets, id)
        updateSettings { it.copy(savedThemePresetsJson = DesktopSavedThemePresetStore.encode(next)) }
        notify("Оформление удалено")
    }

    fun updateDockActions(actions: List<String>) {
        val cleaned = actions.distinct().ifEmpty { listOf("LYRICS", "SPEED", "EQUALIZER", "SLEEP") }
        updateSettings { it.copy(dockActions = cleaned) }
    }

    fun setAmbientVolume(sound: AmbientSound, volume: Float) {
        val clamped = volume.coerceIn(0f, 1f)
        ambientMixer.setVolume(sound, clamped)
        ambientVolumes = ambientVolumes.toMutableMap().apply { put(sound, clamped) }
    }

    fun stopAllAmbient() {
        ambientMixer.stopAll()
        ambientVolumes = AmbientSound.entries.associateWith { 0f }
    }

    fun dailyMixes(): List<DesktopDailyMix> = DesktopDailyMixGenerator.generate(
        library = library,
        favorites = collection.favorites,
        history = collection.history,
        charts = chartList
    )

    fun playDailyMix(mix: DesktopDailyMix) {
        if (mix.tracks.isEmpty()) {
            notify("В этом миксе пока нет треков", true)
            return
        }
        queue = mix.tracks
        queueIndex = 0
        startItem(mix.tracks.first())
    }

    fun exportPlaylistM3u8(playlist: DesktopPlaylist, targetFile: File) {
        scope.launch {
            runCatching {
                withContext(Dispatchers.IO) {
                    val content = DesktopM3uCodec.exportM3u8(playlist.name, playlist.tracks)
                    targetFile.parentFile?.mkdirs()
                    targetFile.writeText(content, StandardCharsets.UTF_8)
                }
            }.onSuccess {
                notify("Плейлист экспортирован: ${targetFile.name}")
            }.onFailure {
                notify("Ошибка экспорта: ${it.message}", true)
            }
        }
    }

    fun importPlaylistM3u8(sourceFile: File) {
        scope.launch {
            runCatching {
                withContext(Dispatchers.IO) {
                    val raw = sourceFile.readText(StandardCharsets.UTF_8)
                    val ext = sourceFile.extension.lowercase()
                    if (ext == "csv" || ext == "txt") {
                        com.vibemusic.desktop.core.DesktopPlaylistTextImporter.parseTextOrCsv(raw, sourceFile.nameWithoutExtension)
                    } else {
                        DesktopM3uCodec.importM3u8(raw, sourceFile.nameWithoutExtension, baseDir = sourceFile.parentFile)
                    }
                }
            }.onSuccess { imported ->
                if (imported.tracks.isEmpty()) {
                    notify("В файле нет треков для импорта", true)
                    return@onSuccess
                }
                val mutation = DesktopSyncMutation(
                    entityType = "playlist",
                    operation = "upsert",
                    playlistId = imported.id,
                    playlistName = imported.name
                )
                saveCollection(
                    collection.copy(playlists = listOf(imported) + collection.playlists),
                    listOf(mutation)
                )
                notify("Импортирован плейлист «${imported.name}» (${imported.tracks.size} треков)")
            }.onFailure {
                notify("Ошибка импорта: ${it.message}", true)
            }
        }
    }

    fun editLocalTrackMetadata(track: LocalTrack, title: String, artist: String, album: String) {
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                DesktopTagEditor.updateLocalTrackTags(File(track.path), title, artist, album)
            }
            result.onSuccess {
                library = library.map {
                    if (it.id == track.id) it.copy(
                        title = title.trim().ifBlank { it.title },
                        artist = artist.trim().ifBlank { it.artist },
                        album = album.trim()
                    ) else it
                }
                notify("Теги обновлены")
            }.onFailure {
                notify("Не удалось изменить теги: ${it.message}", true)
            }
        }
    }

    fun findLocalDuplicates(): List<List<LocalTrack>> =
        DesktopDuplicateFinder.findDuplicateGroups(
            tracks = library,
            minDurationMs = settings.minTrackDurationSec.coerceAtLeast(35) * 1000L
        )

    fun setMinTrackDurationSec(sec: Int) {
        val clean = sec.coerceIn(0, 180)
        updateSettings { it.copy(minTrackDurationSec = clean) }
        scanLibrary(silent = true)
        notify(
            if (clean == 0) "Фильтр коротких звуков выключен"
            else "Скрываем звуки короче ${clean}с"
        )
    }

    fun hideLocalTrack(track: LocalTrack) {
        val canon = runCatching { File(track.path).canonicalPath }.getOrDefault(track.path)
        updateSettings { current ->
            val next = (current.hiddenTrackPaths + listOf(track.path, canon)).distinct()
            current.copy(hiddenTrackPaths = next)
        }
        library = library.filterNot { it.id == track.id || it.path == track.path }
        notify("Скрыто из медиатеки (файл на диске сохранён)")
    }

    fun clearHiddenTracks() {
        updateSettings { it.copy(hiddenTrackPaths = emptyList()) }
        scanLibrary(silent = true)
        notify("Скрытые файлы снова доступны при сканировании")
    }

    fun setExcludeProductionFolders(enabled: Boolean) {
        updateSettings { it.copy(excludeProductionFolders = enabled) }
        scanLibrary(silent = true)
        notify(
            if (enabled) "Папки битов, китов, сэмплов и DAW скрыты"
            else "Автоисключение папок битов и сэмплов выключено"
        )
    }

    fun addExcludedFolder(path: String) {
        val canon = runCatching { File(path).canonicalPath }.getOrDefault(path)
        updateSettings { current ->
            current.copy(excludedFolders = (current.excludedFolders + canon).distinct())
        }
        scanLibrary(silent = true)
        notify("Папка исключена из медиатеки: ${File(canon).name}")
    }

    fun removeExcludedFolder(path: String) {
        updateSettings { current ->
            current.copy(excludedFolders = current.excludedFolders.filterNot { it == path })
        }
        scanLibrary(silent = true)
    }

    private fun cleanupDeletedLocalPathFromCollection(deletedPath: String) {
        fun isCloudBacked(rec: DesktopTrackRecord): Boolean =
            (!rec.provider.isNullOrBlank() && !rec.providerTrackId.isNullOrBlank()) ||
                !rec.webpageUrl.isNullOrBlank()

        fun transform(list: List<DesktopTrackRecord>): List<DesktopTrackRecord> =
            list.mapNotNull { rec ->
                if (rec.localPath != deletedPath) rec
                else if (isCloudBacked(rec)) rec.copy(localPath = null)
                else null
            }

        val nextFavs = transform(collection.favorites)
        val nextPlaylists = collection.playlists.map { pl -> pl.copy(tracks = transform(pl.tracks)) }
        if (nextFavs != collection.favorites || nextPlaylists != collection.playlists) {
            saveCollection(collection.copy(favorites = nextFavs, playlists = nextPlaylists))
        }
    }

    fun deleteLocalTrackFile(track: LocalTrack) {
        scope.launch {
            val deleted = withContext(Dispatchers.IO) {
                runCatching { File(track.path).delete() }.getOrDefault(false)
            }
            if (deleted) {
                library = library.filterNot { it.id == track.id }
                cleanupDeletedLocalPathFromCollection(track.path)
                notify("Файл удалён: ${File(track.path).name}")
            } else {
                notify("Не удалось удалить файл", true)
            }
        }
    }

    fun downloadSavedTrack(track: DesktopTrackRecord) {
        if (!track.localPath.isNullOrBlank() && File(track.localPath).isFile) {
            notify("Трек уже скачан на ПК")
            return
        }
        downloadOnline(
            OnlineTrack(
                id = track.id,
                title = track.title,
                artist = track.artist,
                album = track.album,
                artworkUrl = track.artworkSource?.takeIf { it.startsWith("http") },
                streamUrl = null,
                durationMs = track.durationMs,
                source = track.source,
                webpageUrl = track.webpageUrl,
                provider = track.provider,
                providerTrackId = track.providerTrackId
            )
        )
    }

    fun deleteSavedTrackFile(track: DesktopTrackRecord) {
        val path = track.localPath?.takeIf { it.isNotBlank() } ?: return
        scope.launch {
            val file = File(path)
            val deleted = withContext(Dispatchers.IO) {
                if (!file.exists()) true else runCatching { file.delete() }.getOrDefault(false)
            }
            if (deleted) {
                library = library.filterNot { it.path == path }
                cleanupDeletedLocalPathFromCollection(path)
                notify("Файл удалён: ${file.name}")
            } else {
                notify("Не удалось удалить файл", true)
            }
        }
    }

    fun deduplicateCollection(silent: Boolean = false): Int {
        val before = collection.favorites.size + collection.playlists.sumOf { it.tracks.size }
        val deduped = com.vibemusic.desktop.core.DesktopLibraryDeduplicator.deduplicate(collection, library)
        val after = deduped.favorites.size + deduped.playlists.sumOf { it.tracks.size }
        val removed = (before - after).coerceAtLeast(0)
        if (removed > 0) {
            saveCollection(deduped)
            if (!silent) notify("Удалено дубликатов: $removed")
        } else if (!silent) {
            notify("Дубликатов не найдено")
        }
        return removed
    }

    fun downloadCurrentTrack() {
        val current = queue.getOrNull(queueIndex)
        if (current == null) {
            notify("Сейчас ничего не играет", true)
            return
        }
        if (!current.localPath.isNullOrBlank() && File(current.localPath).isFile) {
            notify("Трек уже сохранён на компьютере: ${File(current.localPath).name}")
            return
        }
        downloadOnline(
            OnlineTrack(
                id = current.id,
                title = current.title,
                artist = current.artist,
                artworkUrl = current.artworkUrl,
                streamUrl = current.streamUrl,
                durationMs = current.durationMs,
                source = current.source,
                webpageUrl = current.webpageUrl,
                provider = current.provider,
                providerTrackId = current.providerTrackId
            )
        )
    }


    fun exportVm2(name: String = ""): String =
        Vm2ThemeCodec.export(palette, profileName = name, author = session?.displayName ?: "VibeMusic Desktop")

    fun importVm2(raw: String) {
        Vm2ThemeCodec.decode(raw).onSuccess { p ->
            settings = prefs.applyPalette(p)
            notify("Конфиг VM2 применён: ${p.preset.label}")
        }.onFailure { notify(it.message ?: "Не удалось распознать VM2", true) }
    }

    fun resetStyle() {
        settings = prefs.applyPalette(paletteFor(ShellPreset.VIBEMUSIC))
        notify("Стиль сброшен к VibeMusic")
    }

    fun setVolume(v: Int) {
        audio.setVolume(v)
        updateSettings { it.copy(volume = v) }
    }

    fun applyEq(bands: List<Float>, enabled: Boolean) {
        updateSettings { it.copy(eqBands = bands, eqEnabled = enabled) }
        audio.setEqualizer(bands, 0f, enabled)
    }

    fun setRate(rate: Float) {
        audio.setRate(rate)
        if (kotlin.math.abs(rate - activeAudioFxMode.rate) > 0.02f) {
            activeAudioFxMode = DesktopAudioFxMode.NORMAL
        }
    }

    fun applyAudioFxMode(mode: DesktopAudioFxMode) {
        activeAudioFxMode = mode
        audio.setRate(mode.rate)
        val fxBands = mode.eqBands
        if (fxBands != null) {
            audio.setEqualizer(fxBands, mode.preampDb, true)
        } else {
            audio.setEqualizer(settings.eqBands, 0f, settings.eqEnabled)
        }
        notify("Режим звука: ${mode.label}")
    }

    fun pickAndScanFolder(chooseFolder: () -> String?) {
        val folder = chooseFolder() ?: return
        val folders = (settings.musicFolders + folder).distinct()
        updateSettings { it.copy(musicFolders = folders) }
        scanLibrary()
    }

    fun importAudioFiles(files: List<File>) {
        val supported = setOf("mp3", "wav", "flac", "m4a", "aac", "ogg", "opus", "webm", "wma", "aiff", "aif")
        val selected = files.filter { it.isFile && it.extension.lowercase() in supported }
        if (selected.isEmpty()) {
            notify("Выберите аудиофайлы: MP3, WAV, FLAC, M4A, AAC, OGG или OPUS.", true)
            return
        }
        scope.launch {
            busy = true
            busyLabel = "Импортируем аудио…"
            val imported = withContext(Dispatchers.IO) {
                val dir = DesktopAppPaths.importDir
                selected.mapNotNull { source ->
                    runCatching {
                        val canonicalSource = source.canonicalFile
                        if (!canonicalSource.exists() || !canonicalSource.canRead()) {
                            error("Файл недоступен: ${source.name}")
                        }
                        val directTarget = File(dir, canonicalSource.name)
                        if (canonicalSource == directTarget.canonicalFile) {
                            directTarget
                        } else {
                            var target = directTarget
                            var suffix = 2
                            while (target.exists()) {
                                val stem = canonicalSource.nameWithoutExtension
                                val ext = canonicalSource.extension
                                target = File(dir, "$stem ($suffix)" + if (ext.isBlank()) "" else ".$ext")
                                suffix++
                            }
                            canonicalSource.copyTo(target, overwrite = false)
                            target
                        }
                    }.getOrNull()
                }
            }
            if (imported.isNotEmpty()) {
                updateSettings { current ->
                    current.copy(musicFolders = (current.musicFolders + DesktopAppPaths.importDir.absolutePath).distinct())
                }
                val importedFolders = settings.musicFolders
                library = withContext(Dispatchers.IO) { LibraryScanner.scan(importedFolders) }
                notify("Импортировано аудиофайлов: ${imported.size}")
            } else {
                notify("Не удалось импортировать выбранные файлы", true)
            }
            busy = false
            busyLabel = ""
        }
    }

    fun scanLibrary(silent: Boolean = false) {
        val folders = buildList {
            addAll(settings.musicFolders)
            settings.downloadDir.takeIf { it.isNotBlank() && File(it).isDirectory }?.let(::add)
        }.distinctBy { runCatching { File(it).canonicalPath }.getOrDefault(it) }
        if (folders.isEmpty()) {
            if (!silent) notify("Добавьте папку с музыкой в разделе «Библиотека»", true)
            return
        }
        scope.launch {
            if (!silent) { busy = true; busyLabel = "Сканирую музыку…" }
            val minDurMs = settings.minTrackDurationSec.coerceAtLeast(0) * 1000L
            val hidden = settings.hiddenTrackPaths.toSet()
            val excludeProd = settings.excludeProductionFolders
            val exclFolders = settings.excludedFolders.toSet()
            val withCachedArt = withContext(Dispatchers.IO) {
                LibraryScanner.scan(
                    folders = folders,
                    minDurationMs = minDurMs,
                    hiddenPaths = hidden,
                    excludeProductionFolders = excludeProd,
                    excludedFolders = exclFolders
                ).map { track ->
                    if (!track.artworkPath.isNullOrBlank()) track
                    else DesktopArtworkEnricher.cachedCoverFor(track)?.let { track.copy(artworkPath = it) } ?: track
                }
            }
            library = withCachedArt
            val linked = DesktopLibraryDeduplicator.deduplicate(collection, withCachedArt)
            if (linked != collection) {
                collection = runCatching { libraryStore.save(linked) }.getOrDefault(collection)
            }
            if (!silent) {
                busy = false
                notify("Найдено треков: ${withCachedArt.size}")
            }
            enrichLocalLibraryArtwork(withCachedArt)
        }
    }

    private fun enrichLocalLibraryArtwork(snapshot: List<LocalTrack>) {
        val missing = snapshot.filter { it.artworkPath.isNullOrBlank() }
        if (missing.isEmpty()) return
        artworkEnrichJob?.cancel()
        artworkEnrichJob = scope.launch {
            val semaphore = Semaphore(3)
            val updates = java.util.concurrent.ConcurrentHashMap<String, String>()
            var batchCounter = 0
            coroutineScope {
                missing.chunked(6).forEach { chunk ->
                    chunk.map { track ->
                        async(Dispatchers.IO) {
                            semaphore.withPermit {
                                val cover = DesktopArtworkEnricher.fetchCoverFor(track)
                                if (!cover.isNullOrBlank()) {
                                    updates[track.id] = cover
                                }
                            }
                        }
                    }.awaitAll()
                    batchCounter += chunk.size
                    if (updates.isNotEmpty()) {
                        val copy = HashMap(updates)
                        updates.clear()
                        library = library.map { tr ->
                            copy[tr.id]?.let { tr.copy(artworkPath = it) } ?: tr
                        }
                    }
                    if (batchCounter < missing.size) delay(120L)
                }
            }
        }
    }

    fun loadCharts(region: String = chartsRegion, platform: String = chartsPlatform) {
        chartsRegion = region
        chartsPlatform = platform
        scope.launch {
            chartLoading = true
            val config = prefs.supabaseConfig()
            val result = when {
                platform == "yandex" -> {
                    val direct = charts.fetchYandexChart(region)
                    if (direct.isSuccess && direct.getOrDefault(emptyList()).isNotEmpty()) direct
                    else if (config.isConfigured) discovery.charts(config, region, platform)
                    else charts.fetchCharts("РФ")
                }
                config.isConfigured -> discovery.charts(config, region, platform)
                else -> charts.fetchCharts(region)
            }
            if (result.isSuccess && result.getOrDefault(emptyList()).isNotEmpty()) {
                chartList = result.getOrDefault(emptyList())
            } else {
                val fallback = charts.fetchCharts(if (platform == "yandex") "РФ" else region)
                fallback.onSuccess { chartList = it }
                    .onFailure { notify("Чарт: ${result.exceptionOrNull()?.message ?: it.message}", true) }
            }
            chartLoading = false
        }
    }

    fun searchOnline(query: String, useYtDlp: Boolean = false, provider: String = SearchProviders.ALL) {
        onlineQuery = query
        val trimmed = query.trim()
        if (trimmed.isBlank()) return
        updateSettings { it.copy(recentSearches = DesktopSearchHistory.record(it.recentSearches, trimmed)) }
        scope.launch {
            onlineSearching = true
            onlineResults = emptyList()
            try {
                val result = if (useYtDlp) {
                    ytdlp.search(trimmed)
                } else {
                    val config = prefs.supabaseConfig()
                    val normalized = SearchProviders.normalizeId(provider)
                    if (normalized == SearchProviders.YOUTUBE) {
                        val edgeRes = if (config.isConfigured) discovery.search(config, trimmed, SearchProviders.YOUTUBE)
                        else Result.failure(IllegalStateException("Сервис поиска недоступен"))
                        val edgeList = edgeRes.getOrDefault(emptyList())
                        if (edgeRes.isSuccess && edgeList.size >= 3) {
                            Result.success(edgeList)
                        } else {
                            val ytFallback = ytdlp.search(trimmed, limit = 15)
                            val merged = (edgeList + ytFallback.getOrDefault(emptyList())).distinctBy { tr ->
                                tr.providerTrackId?.takeIf { it.isNotBlank() }?.let { "youtube:$it" } ?: tr.id
                            }
                            if (merged.isNotEmpty()) Result.success(merged)
                            else ytFallback.takeIf { it.isFailure } ?: edgeRes
                        }
                    } else if (config.isConfigured) {
                        val edgeRes = discovery.search(config, trimmed, normalized)
                        val edgeList = edgeRes.getOrDefault(emptyList())
                        if (normalized == SearchProviders.ALL && edgeList.none { SearchProviders.isYouTube(it.provider ?: it.source) }) {
                            val ytFallback = runCatching { ytdlp.search(trimmed, limit = 8).getOrDefault(emptyList()) }.getOrDefault(emptyList())
                            val merged = edgeList + ytFallback
                            if (merged.isNotEmpty()) Result.success(merged) else edgeRes
                        } else edgeRes
                    } else if (normalized == SearchProviders.ALL) {
                        ytdlp.search(trimmed, limit = 15)
                    } else {
                        Result.failure(IllegalStateException(
                            "Поиск временно недоступен. Проверьте подключение к интернету."
                        ))
                    }
                }
                result.onSuccess { list ->
                    onlineResults = list.distinctBy { tr ->
                        tr.providerTrackId?.takeIf { !tr.provider.isNullOrBlank() && it.isNotBlank() }?.let { "${tr.provider}:$it" }
                            ?: tr.id.ifBlank { "${tr.title}|${tr.artist}|${tr.source}" }
                    }
                }.onFailure { notify("Поиск: ${it.message}", true) }
            } catch (t: Throwable) {
                notify("Поиск: ${t.message ?: "ошибка поиска"}", true)
            } finally {
                onlineSearching = false
            }
        }
    }

    fun loadCommunity() {
        val cfg = prefs.supabaseConfig()
        val requestId = ++communityRequestId
        communityEndpointHost = runCatching { URI(cfg.url).host }.getOrNull()

        if (!cfg.isConfigured) {
            communityLoading = false
            communityError = "Сервис сообщества временно недоступен. Проверьте подключение к интернету."
            return
        }

        communityLoading = true
        communityError = null
        scope.launch {
            val result = supabase.fetchCommunityTracks(cfg.url, cfg.anonKey)
            // Ignore late responses from a previous endpoint/configuration.
            if (requestId != communityRequestId) return@launch

            result.onSuccess { tracks ->
                community = tracks
                communityError = null
            }.onFailure { error ->
                communityError = error.message?.takeIf { it.isNotBlank() }
                    ?: "Неизвестная ошибка при загрузке общего чарта."
                if (community.isEmpty()) {
                    notify("Сообщество: $communityError", true)
                }
            }
            communityLoading = false
        }
    }

    fun refreshCommunity() = loadCommunity()

    private fun scheduleAutoSync(delayMs: Long = 2_500L) {
        if (session == null) return
        autoSyncJob?.cancel()
        autoSyncJob = scope.launch {
            delay(delayMs)
            syncLibrary(silent = true)
        }
    }

    /** Syncs favorites, playlists and history with the user's cloud account. */
    fun syncLibrary(silent: Boolean = false) {
        val account = session
        if (account == null) {
            if (!silent) notify("Войдите в аккаунт VibeMusic, чтобы синхронизировать библиотеку", true)
            return
        }
        val config = prefs.supabaseConfig()
        if (!config.isConfigured) {
            if (!silent) notify("Синхронизация временно недоступна. Проверьте интернет.", true)
            return
        }
        if (librarySyncBusy) return

        scope.launch {
            librarySyncBusy = true
            librarySyncStatus = "Подготовка библиотеки…"
            try {
                val prepared = syncBackfill.prepareAndReconcile(
                    data = libraryStore.load(),
                    userId = account.userId,
                    localTracks = library,
                    config = config,
                    forceRetryMisses = !silent,
                    onProgress = { status -> librarySyncStatus = status }
                )
                if (session?.userId == account.userId) {
                    collection = libraryStore.save(prepared)
                }
                librarySyncStatus = "Синхронизация с облаком…"

                suspend fun runSyncOnce(active: AuthSession): Pair<DesktopLibraryData, com.vibemusic.desktop.net.DesktopSyncOutcome> {
                    val baseline = libraryStore.load()
                    val baselineQueueIds = baseline.syncStates[active.userId]?.queue
                        ?.mapTo(mutableSetOf()) { it.operationId }
                        ?: mutableSetOf()
                    val outcome = librarySyncClient.syncOnce(
                        url = config.url,
                        anonKey = config.anonKey,
                        userId = active.userId,
                        accessToken = active.accessToken,
                        initial = baseline,
                        persist = { saved ->
                            val latest = libraryStore.load()
                            val savedState = saved.syncStates[active.userId]
                            if (savedState != null) {
                                val latestState = latest.syncStates[active.userId]
                                val pendingLocalMutations = latestState?.queue.orEmpty().filter { operation ->
                                    operation.operationId !in baselineQueueIds &&
                                        savedState.queue.none { it.operationId == operation.operationId }
                                }
                                val mergedState = savedState.copy(
                                    queue = savedState.queue + pendingLocalMutations
                                )
                                libraryStore.save(latest.copy(
                                    syncStates = latest.syncStates + (active.userId to mergedState)
                                ))
                            }
                        }
                    )
                    return baseline to outcome
                }

                val firstAttempt = runCatching { runSyncOnce(account) }
                val (baseline, result) = if (firstAttempt.isSuccess) {
                    firstAttempt.getOrThrow()
                } else {
                    val err = firstAttempt.exceptionOrNull()!!
                    val msg = err.message.orEmpty()
                    val isAuthError = msg.contains("401") ||
                        msg.contains("JWT expired", ignoreCase = true) ||
                        msg.contains("invalid jwt", ignoreCase = true) ||
                        msg.contains("unauthorized", ignoreCase = true)
                    if (!isAuthError) throw err
                    val refreshed = refreshSessionTokens(account.accessToken).getOrThrow()
                    check(session?.userId == account.userId) {
                        "Аккаунт изменился до начала синхронизации. Повторите операцию."
                    }
                    runSyncOnce(refreshed)
                }

                val activeUserId = session?.userId
                check(activeUserId == account.userId) {
                    "Account changed while syncing. Cloud changes were not applied to the active local library."
                }
                val latest = libraryStore.load()
                val merged = DesktopLibrarySyncMerge.merge(baseline, latest, result.data)
                    .copy(syncStates = latest.syncStates)
                val deduplicated = DesktopLibraryDeduplicator.deduplicate(merged, library)
                collection = libraryStore.save(deduplicated)
                if (!silent) {
                    notify(
                        "Синхронизация завершена: отправлено ${result.pushed}, " +
                            "получено ${result.applied}, локальных без облачной привязки: ${result.skippedLocalOnly}"
                    )
                }
            } catch (failure: Throwable) {
                collection = libraryStore.load()
                if (!silent) {
                    notify(failure.message ?: "Не удалось синхронизировать медиатеку", true)
                }
            } finally {
                librarySyncBusy = false
                librarySyncStatus = null
            }
        }
    }

    private fun saveCollection(
        next: DesktopLibraryData,
        mutations: List<DesktopSyncMutation> = emptyList()
    ) {
        // Sync progress may be persisted on an IO thread while the user is still editing
        // the local collection. Always carry forward the latest account-scoped sync state.
        val latest = libraryStore.load()
        val withLatestSyncState = next.copy(syncStates = latest.syncStates)
        val queued = DesktopLibrarySyncQueue.enqueue(withLatestSyncState, session?.userId, mutations)
        collection = runCatching { libraryStore.save(queued) }
            .getOrElse {
                notify("Не удалось сохранить медиатеку: ${it.message}", true)
                collection
            }
        if (session != null && mutations.isNotEmpty()) {
            scheduleAutoSync()
        }
    }

    private fun favoriteMutation(record: DesktopTrackRecord, operation: String): DesktopSyncMutation? {
        val snapshot = DesktopSyncTrackSnapshot.from(record) ?: return null
        return DesktopSyncMutation(entityType = "favorite", operation = operation, track = snapshot)
    }

    private fun playlistItemMutation(
        playlist: DesktopPlaylist,
        record: DesktopTrackRecord,
        operation: String
    ): DesktopSyncMutation? {
        val snapshot = DesktopSyncTrackSnapshot.from(record) ?: return null
        val itemId = DesktopLibraryIds.canonicalUuid(record.membershipId) ?: return null
        return DesktopSyncMutation(
            entityType = "playlist_item",
            operation = operation,
            track = snapshot,
            playlistId = playlist.id,
            playlistName = playlist.name,
            itemId = itemId,
            position = record.position
        )
    }

    private fun historyMutation(record: DesktopTrackRecord, operation: String): DesktopSyncMutation? {
        val snapshot = DesktopSyncTrackSnapshot.from(record) ?: return null
        val eventId = DesktopLibraryIds.canonicalUuid(record.eventId) ?: return null
        return DesktopSyncMutation(
            entityType = "history_event",
            operation = operation,
            track = snapshot,
            eventId = eventId,
            playedAt = record.playedAt
        )
    }

    private fun LocalTrack.toRecord() = DesktopTrackRecord(
        id = id,
        title = title,
        artist = artist,
        album = album,
        durationMs = durationMs,
        artworkSource = artworkPath,
        localPath = path,
        source = "Локальная библиотека"
    )

    private fun PlayItem.toRecord() = DesktopTrackRecord(
        id = id,
        title = title,
        artist = artist,
        durationMs = durationMs,
        artworkSource = localArtworkPath ?: artworkUrl,
        localPath = localPath,
        webpageUrl = webpageUrl,
        source = source,
        provider = provider,
        providerTrackId = providerTrackId
    )

    private fun OnlineTrack.toPlayItem(): PlayItem {
        val raw = PlayItem(
            id = id,
            title = title,
            artist = artist,
            artworkUrl = artworkUrl,
            streamUrl = streamUrl,
            webpageUrl = webpageUrl ?: if (streamUrl == null) id.removePrefix("yt:") else null,
            source = source,
            durationMs = durationMs,
            provider = provider,
            providerTrackId = providerTrackId
        )
        return if (raw.webpageUrl != null && !raw.webpageUrl.startsWith("http")) {
            raw.copy(webpageUrl = "https://www.youtube.com/watch?v=" + raw.webpageUrl)
        } else raw
    }

    private fun DesktopTrackRecord.toPlayItem(): PlayItem {
        val localExists = !localPath.isNullOrBlank() && File(localPath).isFile
        val resolvedProvider = provider?.trim()?.lowercase().orEmpty()
        val resolvedProviderId = providerTrackId?.trim().orEmpty()
        val fallbackStream = if (!localExists && resolvedProvider == "community" && resolvedProviderId.isNotBlank()) {
            community.firstOrNull { it.id.equals(resolvedProviderId, ignoreCase = true) }?.audioUrl
        } else null
        val fallbackWeb = when {
            !webpageUrl.isNullOrBlank() -> webpageUrl
            localExists || !fallbackStream.isNullOrBlank() -> null
            resolvedProvider in setOf("youtube", "youtube_music") && resolvedProviderId.isNotBlank() ->
                "https://www.youtube.com/watch?v=$resolvedProviderId"
            title.isNotBlank() -> "ytsearch1:${artist} ${title}".trim()
            else -> null
        }
        return PlayItem(
            id = id,
            title = title,
            artist = artist,
            artworkUrl = artworkSource?.takeIf { it.startsWith("http://") || it.startsWith("https://") },
            streamUrl = fallbackStream,
            localPath = localPath,
            localArtworkPath = artworkSource?.takeUnless { it.startsWith("http://") || it.startsWith("https://") },
            webpageUrl = fallbackWeb,
            source = source,
            durationMs = durationMs,
            provider = provider,
            providerTrackId = providerTrackId
        )
    }

    fun isFavorite(trackId: String): Boolean = collection.favorites.any { it.id == trackId }

    fun isFavorite(record: DesktopTrackRecord): Boolean =
        collection.favorites.any { DesktopLibraryDeduplicator.sameTrack(it, record) }

    fun isFavorite(track: LocalTrack): Boolean = isFavorite(track.toRecord())

    fun isFavorite(track: OnlineTrack): Boolean = isFavorite(track.toPlayItem().toRecord())

    fun isFavorite(item: PlayItem): Boolean = isFavorite(item.toRecord())

    fun isFavorite(track: CommunityTrack): Boolean =
        isFavorite(
            PlayItem(
                id = "community:${track.id}",
                title = track.title,
                artist = track.artist,
                provider = "community".takeIf { communityUuidRegex.matches(track.id) },
                providerTrackId = track.id.lowercase().takeIf { communityUuidRegex.matches(track.id) }
            )
        )

    fun toggleFavorite(record: DesktopTrackRecord) {
        val current = collection.favorites
        val existing = current.firstOrNull { DesktopLibraryDeduplicator.sameTrack(it, record) }
        val removing = existing != null
        val next = if (removing) {
            current.filterNot { DesktopLibraryDeduplicator.sameTrack(it, record) }
        } else {
            listOf(record) + current
        }
        val mutation = favoriteMutation(existing ?: record, if (removing) "delete" else "upsert")
        saveCollection(collection.copy(favorites = next), listOfNotNull(mutation))
        if (!removing && session != null && mutation == null) {
            scheduleAutoSync()
        }
        notify(if (removing) "Удалено из избранного" else "Добавлено в избранное")
    }

    fun toggleFavorite(track: LocalTrack) = toggleFavorite(track.toRecord())

    /** Provider-backed online/community items may be favourited without uploading stream URLs. */
    fun toggleFavorite(track: PlayItem) = toggleFavorite(track.toRecord())

    fun toggleFavorite(track: OnlineTrack) = toggleFavorite(track.toPlayItem())

    fun toggleFavoriteCommunity(track: CommunityTrack) =
        toggleFavorite(
            PlayItem(
                id = "community:${track.id}",
                title = track.title,
                artist = track.artist,
                artworkUrl = track.coverUrl,
                streamUrl = track.audioUrl,
                source = "Сообщество",
                provider = "community".takeIf { communityUuidRegex.matches(track.id) },
                providerTrackId = track.id.lowercase().takeIf { communityUuidRegex.matches(track.id) }
            )
        )

    fun enqueueOnlineTrack(track: OnlineTrack) = enqueueSavedTrack(track.toPlayItem().toRecord())

    fun addTrackToPlaylist(playlistId: String, track: OnlineTrack) =
        addTrackToPlaylist(playlistId, track.toPlayItem())

    fun createPlaylist(name: String): String? {
        val clean = name.trim().take(80)
        if (clean.isBlank()) {
            notify("Введите название плейлиста", true)
            return null
        }
        if (collection.playlists.any { it.name.equals(clean, ignoreCase = true) }) {
            notify("Плейлист с таким названием уже существует", true)
            return null
        }
        val playlist = DesktopPlaylist(
            id = DesktopLibraryIds.newUuid(),
            name = clean
        )
        saveCollection(
            collection.copy(playlists = listOf(playlist) + collection.playlists),
            listOf(DesktopSyncMutation(
                entityType = "playlist",
                operation = "upsert",
                playlistId = playlist.id,
                playlistName = playlist.name
            ))
        )
        notify("Плейлист «$clean» создан")
        return playlist.id
    }

    fun deletePlaylist(playlistId: String) {
        val playlist = collection.playlists.firstOrNull { it.id == playlistId } ?: return
        val mutations = playlist.tracks.mapNotNull {
            playlistItemMutation(playlist, it, "delete")
        } + DesktopSyncMutation(
            entityType = "playlist",
            operation = "delete",
            playlistId = playlist.id,
            playlistName = playlist.name
        )
        saveCollection(collection.copy(playlists = collection.playlists.filterNot { it.id == playlistId }), mutations)
        notify("Плейлист «${playlist.name}» удалён")
    }

    fun addTrackToPlaylist(playlistId: String, track: LocalTrack) {
        val target = collection.playlists.firstOrNull { it.id == playlistId } ?: return
        if (target.tracks.any { it.id == track.id }) {
            notify("Этот трек уже есть в плейлисте", true)
            return
        }
        val snapshot = track.toRecord().copy(
            membershipId = DesktopLibraryIds.newUuid(),
            position = target.tracks.size * 1024L
        )
        val updated = target.copy(
            tracks = target.tracks + snapshot,
            updatedAt = System.currentTimeMillis()
        )
        saveCollection(
            collection.copy(playlists = collection.playlists.map { if (it.id == playlistId) updated else it }),
            listOfNotNull(playlistItemMutation(updated, snapshot, "upsert"))
        )
        notify("Добавлено в «${target.name}»")
    }

    fun addTrackToPlaylist(playlistId: String, item: PlayItem) {
        val target = collection.playlists.firstOrNull { it.id == playlistId } ?: return
        if (target.tracks.any { it.id == item.id }) {
            notify("Этот трек уже есть в плейлисте", true)
            return
        }
        val snapshot = item.toRecord().copy(
            membershipId = DesktopLibraryIds.newUuid(),
            position = target.tracks.size * 1024L
        )
        val updated = target.copy(
            tracks = target.tracks + snapshot,
            updatedAt = System.currentTimeMillis()
        )
        saveCollection(
            collection.copy(playlists = collection.playlists.map { if (it.id == playlistId) updated else it }),
            listOfNotNull(playlistItemMutation(updated, snapshot, "upsert"))
        )
        notify("Добавлено в «${target.name}»")
    }

    fun batchAddLocalTracksToPlaylist(playlistId: String, tracks: List<LocalTrack>) {
        val target = collection.playlists.firstOrNull { it.id == playlistId } ?: return
        val existing = target.tracks.toMutableList()
        val basePos = target.tracks.size
        val additions = mutableListOf<DesktopTrackRecord>()
        tracks.distinctBy { it.id }.forEach { track ->
            val candidate = track.toRecord()
            if (existing.none { com.vibemusic.desktop.core.DesktopLibraryDeduplicator.sameTrack(it, candidate) }) {
                val item = candidate.copy(
                    membershipId = DesktopLibraryIds.newUuid(),
                    position = (basePos + additions.size) * 1024L
                )
                existing += item
                additions += item
            }
        }
        if (additions.isEmpty()) {
            notify("Все выбранные треки уже есть в «${target.name}»")
            return
        }
        val updated = target.copy(
            tracks = target.tracks + additions,
            updatedAt = System.currentTimeMillis()
        )
        val mutations = additions.mapNotNull { playlistItemMutation(updated, it, "upsert") }
        saveCollection(
            collection.copy(playlists = collection.playlists.map { if (it.id == playlistId) updated else it }),
            mutations
        )
        notify("Добавлено в «${target.name}»: ${additions.size}")
    }

    fun batchAddRecordsToPlaylist(playlistId: String, tracks: List<DesktopTrackRecord>) {
        val target = collection.playlists.firstOrNull { it.id == playlistId } ?: return
        val existing = target.tracks.toMutableList()
        val basePos = target.tracks.size
        val additions = mutableListOf<DesktopTrackRecord>()
        tracks.distinctBy { it.id }.forEach { track ->
            if (existing.none { com.vibemusic.desktop.core.DesktopLibraryDeduplicator.sameTrack(it, track) }) {
                val item = track.copy(
                    membershipId = DesktopLibraryIds.newUuid(),
                    position = (basePos + additions.size) * 1024L
                )
                existing += item
                additions += item
            }
        }
        if (additions.isEmpty()) {
            notify("Все выбранные треки уже есть в «${target.name}»")
            return
        }
        val updated = target.copy(
            tracks = target.tracks + additions,
            updatedAt = System.currentTimeMillis()
        )
        val mutations = additions.mapNotNull { playlistItemMutation(updated, it, "upsert") }
        saveCollection(
            collection.copy(playlists = collection.playlists.map { if (it.id == playlistId) updated else it }),
            mutations
        )
        notify("Добавлено в «${target.name}»: ${additions.size}")
    }

    fun batchFavoriteLocalTracks(tracks: List<LocalTrack>) {
        val existing = collection.favorites.toMutableList()
        val additions = mutableListOf<DesktopTrackRecord>()
        tracks.distinctBy { it.id }.forEach { track ->
            val candidate = track.toRecord()
            if (existing.none { com.vibemusic.desktop.core.DesktopLibraryDeduplicator.sameTrack(it, candidate) }) {
                existing += candidate
                additions += candidate
            }
        }
        if (additions.isEmpty()) {
            notify("Все выбранные треки уже в «Любимых»")
            return
        }
        val mutations = additions.mapNotNull { favoriteMutation(it, "upsert") }
        val deduped = com.vibemusic.desktop.core.DesktopLibraryDeduplicator.deduplicate(
            collection.copy(favorites = additions + collection.favorites),
            library
        )
        saveCollection(deduped, mutations)
        if (session != null && mutations.isEmpty()) {
            scheduleAutoSync()
        }
        notify("Добавлено в «Любимые»: ${additions.size}")
    }

    fun removeTrackFromPlaylist(playlistId: String, trackId: String) {
        val playlist = collection.playlists.firstOrNull { it.id == playlistId } ?: return
        val removed = playlist.tracks.firstOrNull { it.id == trackId } ?: return
        val updated = playlist.copy(
            tracks = playlist.tracks.filterNot { it.id == trackId },
            updatedAt = System.currentTimeMillis()
        )
        saveCollection(
            collection.copy(playlists = collection.playlists.map { if (it.id == playlistId) updated else it }),
            listOfNotNull(playlistItemMutation(playlist, removed, "delete"))
        )
    }

    fun removeFavorite(trackId: String) {
        val removed = collection.favorites.firstOrNull { it.id == trackId } ?: return
        saveCollection(
            collection.copy(favorites = collection.favorites.filterNot { it.id == trackId }),
            listOfNotNull(favoriteMutation(removed, "delete"))
        )
    }

    fun clearHistory() {
        val mutations = collection.history.mapNotNull { historyMutation(it, "delete") }
        saveCollection(collection.copy(history = emptyList()), mutations)
        notify("История прослушивания очищена")
    }

    fun playSavedTrack(track: DesktopTrackRecord) {
        val item = track.toPlayItem()
        val localExists = !item.localPath.isNullOrBlank() && File(item.localPath).isFile
        if (!localExists && item.streamUrl.isNullOrBlank() && item.webpageUrl.isNullOrBlank()) {
            notify("Источник трека больше недоступен. Найдите его заново или добавьте локальный файл.", true)
            return
        }
        playQueue(listOf(item), 0)
    }

    fun playSavedQueue(tracks: List<DesktopTrackRecord>) {
        val items = tracks.map { it.toPlayItem() }.filter { item ->
            (!item.localPath.isNullOrBlank() && File(item.localPath).isFile) ||
                !item.streamUrl.isNullOrBlank() ||
                !item.webpageUrl.isNullOrBlank()
        }
        if (items.isEmpty()) {
            notify("В этой подборке нет доступных для воспроизведения треков", true)
            return
        }
        playQueue(items, 0)
    }

    fun enqueueSavedTrack(track: DesktopTrackRecord) {
        val item = track.toPlayItem()
        val available = (!item.localPath.isNullOrBlank() && File(item.localPath).isFile) ||
            !item.streamUrl.isNullOrBlank() || !item.webpageUrl.isNullOrBlank()
        if (!available) {
            notify("Источник трека недоступен", true)
            return
        }
        if (queue.any { it.id == item.id }) {
            notify("Трек уже есть в очереди")
            return
        }
        queue = queue + item
        notify("Добавлено в очередь")
    }

    fun removeQueueItem(index: Int) {
        if (index !in queue.indices) return
        if (index == queueIndex) {
            notify("Сначала переключитесь на другой трек, чтобы убрать текущий", true)
            return
        }
        queue = queue.toMutableList().also { it.removeAt(index) }
        if (queueIndex > index) queueIndex -= 1
        if (queue.isEmpty()) queueIndex = -1
    }

    private fun recordPlay(item: PlayItem) {
        // History is an event list: every start receives its own stable event UUID.
        // Strip any trailing @<timestamp> suffix so replaying from history never stacks IDs.
        val timestamp = System.currentTimeMillis()
        val baseId = item.id.replace(Regex("""(?:@\d+)+$"""), "")
        val record = item.toRecord().copy(
            id = "${baseId}@${timestamp}",
            eventId = DesktopLibraryIds.newUuid(),
            playedAt = timestamp
        )
        saveCollection(
            collection.copy(history = (listOf(record) + collection.history).take(200)),
            listOfNotNull(historyMutation(record, "upsert"))
        )
    }

    private fun handleTrackStarted() {
        val attempt = playbackStartAttempt
        val item = activePlaybackItem ?: return
        if (attempt <= 0L) return

        if (attempt > recordedPlaybackAttempt) {
            recordedPlaybackAttempt = attempt
            recordPlay(item)
            if (waveActive) {
                val historyKey = "track:${DesktopWaveFilterPolicy.canonicalKey(item.artist, item.title)}"
                updateSettings { current ->
                    current.copy(waveHistoryKeys = DesktopWaveFilterPolicy.trimHistory(current.waveHistoryKeys + historyKey))
                }
            }
        }
        if (waveActive && queue.lastIndex - queueIndex <= 3) loadMoreWave()

        val trackId = item.providerTrackId?.lowercase() ?: return
        if (!communityPlayCountGate.shouldCount(attempt, item.provider, trackId)) return

        val cfg = prefs.supabaseConfig()
        if (!cfg.isConfigured) return
        scope.launch {
            supabase.incrementCommunityTrackPlay(cfg.url, cfg.anonKey, trackId)
                .onSuccess {
                    community = community.map { track ->
                        if (track.id.equals(trackId, ignoreCase = true)) track.copy(plays = track.plays + 1)
                        else track
                    }
                }
        }
    }

    fun playLocalQueue(track: LocalTrack) {
        val items = library.map {
            PlayItem(
                id = it.id, title = it.title, artist = it.artist,
                localPath = it.path, localArtworkPath = it.artworkPath,
                source = "Локальная библиотека", durationMs = it.durationMs
            )
        }
        val idx = items.indexOfFirst { it.id == track.id }.coerceAtLeast(0)
        playQueue(items, idx)
    }

    fun downloadChart(entry: ChartEntry) {
        scope.launch {
            notify("Ищу «${entry.artist} — ${entry.title}» для загрузки…")
            val search = ytdlp.search("${entry.artist} ${entry.title}", 3)
            val candidates = search.getOrNull().orEmpty().mapNotNull { it.webpageUrl?.takeIf { u -> u.isNotBlank() } }.distinct()
            if (candidates.isEmpty()) {
                val err = search.exceptionOrNull()?.message.orEmpty()
                notify("Не удалось найти трек в YouTube${if (err.isNotBlank()) ": ${YtDlpService.friendlyErrorMessage(err)}" else ""}", true)
                return@launch
            }
            notify("Скачиваю «${entry.title}»…")
            val dir = File(settings.downloadDir).apply { mkdirs() }
            var saved: File? = null
            var lastErr: Throwable? = null
            for (url in candidates.take(2)) {
                val res = ytdlp.downloadAudio(url, dir, "best", "${entry.artist} - ${entry.title}")
                if (res.isSuccess) {
                    saved = res.getOrThrow()
                    break
                }
                lastErr = res.exceptionOrNull()
            }
            if (saved != null) {
                notify("Сохранено: ${saved.nameWithoutExtension}")
                scanLibrary()
            } else {
                notify("Загрузка: ${YtDlpService.friendlyErrorMessage(lastErr?.message.orEmpty())}", true)
            }
        }
    }

    private fun ChartEntry.toPlayItem(): PlayItem {
        val preview = previewUrl?.takeIf { it.isNotBlank() }
        val stableId = if (!provider.isNullOrBlank() && !providerTrackId.isNullOrBlank()) {
            "${provider.lowercase()}:$providerTrackId"
        } else {
            "chart:$title:$artist"
        }
        return PlayItem(
            id = stableId,
            title = title,
            artist = artist,
            artworkUrl = artworkUrl,
            streamUrl = preview,
            webpageUrl = "ytsearch1:$artist $title",
            source = "Чарт $region",
            durationMs = 0L,
            provider = provider,
            providerTrackId = providerTrackId
        )
    }

    fun isChartFavorite(entry: ChartEntry): Boolean = isFavorite(entry.toPlayItem())

    fun toggleFavoriteChart(entry: ChartEntry) = toggleFavorite(entry.toPlayItem())

    fun playChart(entry: ChartEntry) {
        playQueue(listOf(entry.toPlayItem()), 0)
    }

    fun openSource(track: OnlineTrack) {
        val raw = track.webpageUrl
        if (raw.isNullOrBlank() || !(raw.startsWith("https://") || raw.startsWith("http://"))) {
            notify("Ссылка источника недоступна", true)
            return
        }
        runCatching { Desktop.getDesktop().browse(URI(raw)) }
            .onFailure { notify("Не удалось открыть источник: ${it.message}", true) }
    }

    fun openChartSource(entry: ChartEntry) {
        val raw = entry.webpageUrl
        if (raw.isNullOrBlank() || !(raw.startsWith("https://") || raw.startsWith("http://"))) {
            notify("У этого рейтинга нет внешней ссылки", true)
            return
        }
        runCatching { Desktop.getDesktop().browse(URI(raw)) }
            .onFailure { notify("Не удалось открыть источник: ${it.message}", true) }
    }

    fun playOnline(track: OnlineTrack) {
        scope.launch {
            val playable = if (track.provider == "soundcloud" && track.streamUrl.isNullOrBlank()) {
                val config = prefs.supabaseConfig()
                if (!config.isConfigured) {
                    notify("Для воспроизведения SoundCloud нужно подключение VibeMusic.", true)
                    return@launch
                }
                discovery.resolveSoundCloud(config, track).getOrElse {
                    notify(it.message ?: "Не удалось получить поток SoundCloud", true)
                    return@launch
                }
            } else track
            playQueue(listOf(playable.toPlayItem()), 0)
        }
    }

    fun playCommunity(track: CommunityTrack) {
        val item = PlayItem(
            id = "community:${track.id}", title = track.title, artist = track.artist,
            artworkUrl = track.coverUrl, streamUrl = track.audioUrl,
            source = "Сообщество • ${track.uploaderPublicId.ifBlank { "VibeMusic" }}",
            provider = "community".takeIf { communityUuidRegex.matches(track.id) },
            providerTrackId = track.id.lowercase().takeIf { communityUuidRegex.matches(track.id) }
        )
        playQueue(listOf(item), 0)
    }

    fun loadLyrics() {
        val track = queue.getOrNull(queueIndex) ?: run {
            notify("Сначала выберите трек", true)
            return
        }
        showLyrics = true
        lyricsTrackId = track.id
        lyricsTrackTitle = track.title
        lyricsTrackArtist = track.artist
        lyricsSyncedLines = emptyList()
        lyricsText = ""
        lyricsError = ""
        lyricsShowTranslation = false
        lyricsTranslating = false
        lyricsTranslatedLines = emptyList()
        lyricsTranslationError = ""
        lyricsLoading = true

        scope.launch {
            try {
                val raw = lyrics.fetchLyrics(track.title, track.artist, track.durationMs).getOrThrow()
                if (queue.getOrNull(queueIndex)?.id != track.id) return@launch
                val syncedLines = LyricsClient.parseSyncedLines(raw)
                lyricsSyncedLines = syncedLines
                lyricsText = if (syncedLines.isEmpty()) {
                    raw.lines().map { it.trim() }.filter { it.isNotBlank() }.joinToString("\n")
                } else {
                    ""
                }
            } catch (error: Exception) {
                if (queue.getOrNull(queueIndex)?.id == track.id) {
                    lyricsError = error.message?.takeIf { it == "Текст песни не найден" }
                        ?: "Не удалось загрузить текст. Проверьте подключение к интернету."
                }
            } finally {
                if (queue.getOrNull(queueIndex)?.id == track.id) lyricsLoading = false
            }
        }
    }

    fun playFromQueue(index: Int) {
        if (index !in queue.indices) return
        queueIndex = index
        persistQueueState()
        startItem(queue[index])
    }

    fun playQueue(items: List<PlayItem>, index: Int) {
        if (items.isEmpty()) return
        waveActive = false
        preloadJob?.cancel()
        preloadedFiles.values.forEach { runCatching { deleteStreamCacheFile(it, streamCacheDir) } }
        preloadedFiles.clear()
        queue = items
        queueIndex = index.coerceIn(0, items.lastIndex)
        persistQueueState()
        startItem(queue[queueIndex])
    }

    private fun startItem(item: PlayItem) {
        if (lyricsTrackId.isNotBlank() && lyricsTrackId != item.id) {
            showLyrics = false
            lyricsLoading = false
            lyricsText = ""
            lyricsError = ""
            lyricsTrackArtist = ""
            lyricsSyncedLines = emptyList()
            lyricsTrackId = ""
        }
        prepareJob?.cancel()
        preloadJob?.cancel()
        prepareJob = scope.launch {
            val id = item.id
            resolvingId = id
            try {
                val preloaded = preloadedFiles.remove(id)?.takeIf { it.exists() }
                val file = preloaded ?: prepareAudio(item)
                if (resolvingId == id) {
                    val previous = currentPreparedFile
                    currentPreparedFile = file
                    playbackStartAttempt += 1
                    activePlaybackItem = item
                    audio.play(file.absolutePath, item.title, item.artist, item.artworkUrl ?: item.localArtworkPath, item.durationMs)
                    updateNowPlaying(item)
                    runCatching { cleanupPreviousPreparedFile(previous, file, streamCacheDir) }
                    preloadNext()
                }
            } catch (ce: kotlinx.coroutines.CancellationException) {
                throw ce
            } catch (err: Exception) {
                notify("Поток: ${err.message}", true)
            } finally {
                if (resolvingId == id) {
                    resolvingId = null
                    resolvingStatus = ""
                }
            }
        }
    }

    /** Warms the next queue item while the current one is playing. */
    private fun preloadNext() {
        preloadJob?.cancel()
        if (queue.size <= 1) return
        val nextIndex = (queueIndex + 1) % queue.size
        val nextItem = queue.getOrNull(nextIndex) ?: return
        // Never keep more than one speculative file on disk.
        val stale = preloadedFiles.keys.filter { it != nextItem.id }
        stale.forEach { staleId ->
            preloadedFiles.remove(staleId)?.let { runCatching { deleteStreamCacheFile(it, streamCacheDir) } }
        }
        if (preloadedFiles.containsKey(nextItem.id)) return
        preloadJob = scope.launch {
            val prepared = runCatching { prepareAudio(nextItem) }.getOrNull() ?: return@launch
            if (queue.getOrNull(nextIndex)?.id == nextItem.id && !preloadedFiles.containsKey(nextItem.id)) {
                preloadedFiles[nextItem.id] = prepared
            } else {
                runCatching { deleteStreamCacheFile(prepared, streamCacheDir) }
            }
        }
    }

    fun purgeStreamCacheFiles() {
        currentPreparedFile = null
        preloadedFiles.clear()
        runCatching { purgeStreamCacheDir(streamCacheDir) }
    }

    /** Deletes stream-cache files on exit so downloads/converted audio never accumulate. */
    fun cleanupStreamCache() {
        runCatching { audio.stop() }
        purgeStreamCacheFiles()
    }

    private fun cacheKey(raw: String): String {
        val digest = java.security.MessageDigest.getInstance("SHA-1").digest(raw.toByteArray())
        return digest.joinToString("") { "%02x".format(it) }
    }

    private suspend fun downloadDirectToCache(url: String): File = withContext(Dispatchers.IO) {
        val key = cacheKey(url)
        streamCacheDir.listFiles()
            ?.firstOrNull { it.name.startsWith(key) && it.length() > 1024L }
            ?.let { return@withContext it }
        val request = Request.Builder().url(url).header("User-Agent", "VibeMusic/1.0").build()
        http.newCall(request).execute().use { response ->
            if (!response.isSuccessful) error("HTTP ${response.code}")
            val path = response.request.url.encodedPath.lowercase()
            val contentType = response.header("Content-Type").orEmpty().lowercase()
            val ext = when {
                contentType.startsWith("audio/mpeg") -> "mp3"
                contentType.contains("audio/mp4") || contentType.contains("m4a") -> "m4a"
                contentType.contains("webm") -> "webm"
                contentType.contains("ogg") || contentType.contains("opus") -> "ogg"
                path.endsWith(".m4a") || path.endsWith(".mp4") -> "m4a"
                path.endsWith(".mp3") -> "mp3"
                path.endsWith(".webm") -> "webm"
                path.endsWith(".aac") -> "aac"
                path.endsWith(".ogg") || path.endsWith(".opus") -> "ogg"
                else -> "audio"
            }
            val raw = File(streamCacheDir, "$key.$ext")
            response.body?.byteStream()?.use { input ->
                raw.outputStream().use { output -> input.copyTo(output) }
            } ?: error("Пустой поток")
            raw
        }
    }

    private suspend fun transcodeToMp3(input: File): File = withContext(Dispatchers.IO) {
        if (input.extension.equals("mp3", true)) return@withContext input
        val key = cacheKey(input.absolutePath + ":" + input.length())
        val output = File(streamCacheDir, "$key.mp3")
        if (output.exists() && output.length() > 1024L) {
            runCatching { deleteStreamCacheFile(input, streamCacheDir) }
            return@withContext output
        }
        val ffmpeg = ytdlp.findFfmpeg() ?: RuntimeToolInstaller.ensureFfmpeg()
        val process = ProcessBuilder(
            ffmpeg.absolutePath, "-y", "-i", input.absolutePath,
            "-vn", "-acodec", "libmp3lame", "-q:a", "4", output.absolutePath
        ).redirectErrorStream(true).start()
        val log = StringBuilder()
        val drain = Thread {
            runCatching {
                process.inputStream.bufferedReader(Charsets.UTF_8).use { reader ->
                    val chunk = CharArray(4096)
                    while (true) {
                        val n = reader.read(chunk)
                        if (n < 0) break
                        log.append(chunk, 0, n)
                        if (log.length > 64_000) log.delete(0, log.length - 64_000)
                    }
                }
            }
        }.apply { isDaemon = true; start() }
        val finished = process.waitFor(120, TimeUnit.SECONDS)
        if (!finished) {
            process.destroyForcibly()
            drain.join(1500)
            error("ffmpeg: превышено время конвертации")
        }
        drain.join(2500)
        if (process.exitValue() != 0 || !output.exists() || output.length() < 1024L) {
            error("ffmpeg: ${log.toString().takeLast(220)}")
        }
        runCatching { deleteStreamCacheFile(input, streamCacheDir) }
        output
    }

    private suspend fun prepareDirectOrHls(url: String, minDurationSec: Double = 0.0): File {
        val raw = if (DesktopStreamResolver.isHlsPlaylistUrl(url)) {
            withContext(Dispatchers.IO) {
                DesktopStreamResolver.downloadHlsToFile(http, url, streamCacheDir, cacheKey(url), minDurationSec = minDurationSec)
            }
        } else {
            downloadDirectToCache(url)
        }
        return if (needsMp3Conversion(raw)) transcodeToMp3(raw) else raw
    }

    private suspend fun findSoundCloudStream(item: PlayItem, minScore: Int, requireFullLength: Boolean): String? {
        val cfg = prefs.supabaseConfig()
        if (!cfg.isConfigured || item.title.isBlank()) return null
        val query = "${item.artist} ${item.title}".trim()
        val candidates = discovery.search(cfg, query, "soundcloud").getOrNull().orEmpty()
        val ranked = candidates
            .filter {
                val u = it.streamUrl.orEmpty()
                u.startsWith("https://") && !DesktopStreamResolver.isEncryptedStreamUrl(u)
            }
            .map { candidate ->
                candidate to DesktopStreamResolver.scoreStreamMatch(
                    targetTitle = item.title,
                    targetArtist = item.artist,
                    candidateTitle = candidate.title,
                    candidateArtist = candidate.artist,
                    candidateDurationMs = candidate.durationMs
                )
            }
            .filter { (candidate, score) ->
                score >= minScore && (!requireFullLength || candidate.durationMs == 0L || candidate.durationMs >= 75_000L)
            }
            .sortedByDescending { it.second }
        return ranked.firstOrNull()?.first?.streamUrl
    }

    private suspend fun prepareAudio(item: PlayItem): File {
        val isActive = resolvingId == item.id
        fun status(text: String) {
            if (isActive && resolvingId == item.id) resolvingStatus = text
        }

        // 0. Local file (instant)
        item.localPath?.let { rawPath ->
            val file = File(rawPath)
            if (file.isFile) {
                status("Подготавливаем звук…")
                return if (needsMp3Conversion(file)) transcodeToMp3(file) else file
            }
        }
        val previewFallback = item.streamUrl?.takeIf {
            it.startsWith("http") && DesktopStreamResolver.isPreviewStreamUrl(it)
        }
        var lastError: Throwable? = null

        val expectFull = item.durationMs == 0L || item.durationMs >= 65_000L
        val minHlsSec = if (expectFull) 50.0 else 0.0

        // 1. Direct or unencrypted full HLS streamUrl (fast parallel assembly)
        val directFullUrl = item.streamUrl?.takeIf {
            it.startsWith("http") &&
                !DesktopStreamResolver.isEncryptedStreamUrl(it) &&
                !DesktopStreamResolver.isPreviewStreamUrl(it)
        }
        if (directFullUrl != null) {
            status("Загружаем аудио…")
            val res = runCatching { prepareDirectOrHls(directFullUrl, minDurationSec = minHlsSec) }
            if (res.isSuccess) return res.getOrThrow()
            lastError = res.exceptionOrNull()
        }

        // 2. FAST PATH: exact high-confidence SoundCloud full-track search FIRST (~1.2s total)
        status("Ищем полный поток…")
        val fastScStream = runCatching {
            findSoundCloudStream(item, minScore = 24, requireFullLength = true)
        }.getOrNull()
        if (fastScStream != null) {
            status("Загружаем аудио…")
            val scRes = runCatching { prepareDirectOrHls(fastScStream, minDurationSec = minHlsSec) }
            if (scRes.isSuccess) return scRes.getOrThrow()
            lastError = lastError ?: scRes.exceptionOrNull()
        }

        // 3. YouTube full-track resolution via yt-dlp (direct stream first, download fallback)
        val explicitPage = item.webpageUrl?.takeIf {
            it.startsWith("ytsearch") ||
                (it.startsWith("http") &&
                    !it.contains("music.apple.com", true) &&
                    !it.contains("itunes.apple.com", true) &&
                    !it.contains("music.yandex.ru/search", true) &&
                    !it.contains("soundcloud.com", true))
        }
        val page = explicitPage ?: item.title.takeIf { it.isNotBlank() }?.let { "ytsearch1:${item.artist} $it".trim() }
        if (page != null) {
            status("Загружаем через YouTube…")
            val res = runCatching {
                val target = if (page.startsWith("ytsearch")) {
                    val query = page.removePrefix("ytsearch1:")
                    ytdlp.search(query, 1).getOrThrow().firstOrNull()?.webpageUrl
                        ?: error("Трек не найден в YouTube")
                } else page
                val directRes = runCatching {
                    val directUrl = ytdlp.resolveStreamUrl(target).getOrThrow()
                    val downloaded = downloadDirectToCache(directUrl)
                    if (needsMp3Conversion(downloaded)) transcodeToMp3(downloaded) else downloaded
                }
                if (directRes.isSuccess) return@runCatching directRes.getOrThrow()
                val downloaded = ytdlp.downloadAudio(target, streamCacheDir, "best", "${item.artist} - ${item.title}", timeoutSeconds = 90).getOrThrow()
                if (needsMp3Conversion(downloaded)) transcodeToMp3(downloaded) else downloaded
            }
            if (res.isSuccess) return res.getOrThrow()
            lastError = res.exceptionOrNull()
        }

        // 4. Secondary SoundCloud match (allows shorter valid tracks if yt-dlp failed)
        status("Подбираем альтернативный поток…")
        val altScStream = runCatching {
            findSoundCloudStream(item, minScore = 10, requireFullLength = false)
        }.getOrNull()
        if (altScStream != null) {
            val scRes = runCatching { prepareDirectOrHls(altScStream, minDurationSec = 0.0) }
            if (scRes.isSuccess) return scRes.getOrThrow()
            lastError = lastError ?: scRes.exceptionOrNull()
        }

        // 5. Last-resort 30s iTunes preview
        if (previewFallback != null) {
            status("Загружаем превью…")
            notify("Полная версия недоступна — воспроизводится превью 30 сек.")
            return prepareDirectOrHls(previewFallback)
        }

        throw lastError ?: IllegalStateException("Нет доступного источника воспроизведения")
    }

    private fun updateNowPlaying(item: PlayItem) {
        val s = session ?: return
        val cfg = prefs.supabaseConfig()
        if (!cfg.isConfigured) return
        scope.launch {
            supabase.updateNowPlaying(cfg.url, cfg.anonKey, s.accessToken, s.userId, item.title, item.artist)
        }
    }

    fun toggleLyricsTranslation() {
        val sourceLines = if (lyricsSyncedLines.isNotEmpty()) {
            lyricsSyncedLines.map { it.text }
        } else {
            lyricsText.lines().map { it.trim() }.filter { it.isNotBlank() }
        }
        if (sourceLines.isEmpty()) {
            notify("Сначала загрузите текст песни", true)
            return
        }
        if (lyricsShowTranslation) {
            lyricsShowTranslation = false
            return
        }
        lyricsShowTranslation = true
        if (lyricsTranslatedLines.size == sourceLines.size) return
        val activeTrackId = lyricsTrackId
        lyricsTranslating = true
        lyricsTranslationError = ""
        scope.launch {
            val res = lyrics.translateLinesToRussian(sourceLines)
            if (lyricsTrackId != activeTrackId) return@launch
            lyricsTranslating = false
            res.onSuccess { translated ->
                lyricsTranslatedLines = translated
            }.onFailure {
                lyricsTranslationError = "Не удалось перевести текст. Проверьте подключение к интернету."
            }
        }
    }

    fun togglePlay() = audio.togglePlayPause()

    private fun handleTrackFinished() {
        val currentTimer = DesktopSleepTimerState(sleepTimerMinutes, sleepTimerStopAtEndOfTrack)
        val (shouldStop, nextTimer) = DesktopSleepTimerPolicy.consumeEndOfTrack(currentTimer)
        if (shouldStop) {
            sleepTimerStopAtEndOfTrack = nextTimer.stopAtEndOfTrack
            sleepTimerMinutes = nextTimer.minutes
            sleepTimerJob?.cancel()
            sleepTimerJob = null
            notify("Таймер сна: остановлено в конце трека")
            return
        }

        val nextIndex = DesktopPlaybackQueuePolicy.nextIndex(
            queueSize = queue.size,
            currentIndex = queueIndex,
            shuffle = shuffle,
            repeatMode = repeatMode,
            manual = false
        )
        if (nextIndex != null) playFromQueue(nextIndex)
        else if (waveActive) loadMoreWave()
    }

    fun toggleShuffle() {
        shuffle = !shuffle
        notify(if (shuffle) "Перемешивание включено" else "Перемешивание выключено")
    }

    fun cycleRepeat() {
        repeatMode = when (repeatMode) {
            DesktopRepeatMode.ALL -> DesktopRepeatMode.ONE
            DesktopRepeatMode.ONE -> DesktopRepeatMode.OFF
            DesktopRepeatMode.OFF -> DesktopRepeatMode.ALL
        }
        notify(
            when (repeatMode) {
                DesktopRepeatMode.ALL -> "Повтор всей очереди"
                DesktopRepeatMode.ONE -> "Повтор одного трека"
                DesktopRepeatMode.OFF -> "Повтор выключен"
            }
        )
    }

    fun cycleSleepTimer() {
        // Tap cycle: off → 15 → 30 → 60 → stop at end of current track → off.
        val currentTimer = DesktopSleepTimerState(sleepTimerMinutes, sleepTimerStopAtEndOfTrack)
        val nextState = DesktopSleepTimerPolicy.nextCycle(currentTimer)

        sleepTimerJob?.cancel()
        sleepTimerJob = null
        audio.setSleepFadeFactor(1f)
        sleepTimerStopAtEndOfTrack = nextState.stopAtEndOfTrack
        sleepTimerMinutes = nextState.minutes
        if (nextState.stopAtEndOfTrack) {
            notify("Воспроизведение остановится в конце текущего трека")
            return
        }
        if (nextState.minutes == 0) {
            notify("Таймер сна выключен")
            return
        }

        val scheduled = nextState.minutes
        notify("Таймер сна: $scheduled мин (плавное затухание)")
        sleepTimerJob = scope.launch {
            try {
                val fadeMs = 8_000L
                val totalMs = scheduled * 60_000L
                delay((totalMs - fadeMs).coerceAtLeast(0L))
                val activePreFade = DesktopSleepTimerState(sleepTimerMinutes, sleepTimerStopAtEndOfTrack)
                if (!DesktopSleepTimerPolicy.shouldPauseOnCountdownExpiry(activePreFade, scheduled)) return@launch
                val steps = 16
                for (step in 1..steps) {
                    val activeNow = DesktopSleepTimerState(sleepTimerMinutes, sleepTimerStopAtEndOfTrack)
                    if (!DesktopSleepTimerPolicy.shouldPauseOnCountdownExpiry(activeNow, scheduled)) {
                        return@launch
                    }
                    audio.setSleepFadeFactor(DesktopSleepTimerPolicy.fadeFactor(step, steps))
                    delay(fadeMs / steps)
                }
                val activeEnd = DesktopSleepTimerState(sleepTimerMinutes, sleepTimerStopAtEndOfTrack)
                if (DesktopSleepTimerPolicy.shouldPauseOnCountdownExpiry(activeEnd, scheduled)) {
                    audio.pause()
                    sleepTimerMinutes = 0
                    sleepTimerJob = null
                    notify("Таймер сна: воспроизведение плавно остановлено")
                }
            } finally {
                audio.setSleepFadeFactor(1f)
            }
        }
    }

    fun cancelSleepTimer() {
        sleepTimerJob?.cancel()
        sleepTimerJob = null
        sleepTimerMinutes = 0
        sleepTimerStopAtEndOfTrack = false
        audio.setSleepFadeFactor(1f)
    }

    fun next() {
        val nextIndex = DesktopPlaybackQueuePolicy.nextIndex(
            queueSize = queue.size,
            currentIndex = queueIndex,
            shuffle = shuffle,
            repeatMode = repeatMode,
            manual = true
        ) ?: return
        playFromQueue(nextIndex)
    }

    fun previous() {
        if (audio.state.value.positionMs > 3_000L) {
            audio.seekTo(0L)
            return
        }
        val previousIndex = DesktopPlaybackQueuePolicy.previousIndex(
            queueSize = queue.size,
            currentIndex = queueIndex,
            shuffle = shuffle
        ) ?: return
        playFromQueue(previousIndex)
    }

    fun downloadOnline(track: OnlineTrack) {
        val name = "${track.artist} - ${track.title}".trim().ifBlank { track.title }
        val cleanBase = YtDlpService.cleanDownloadBaseName(name)
        val permitted = track.downloadUrl?.takeIf { track.canDownload && it.startsWith("https://") }
        if (permitted != null) {
            downloadDirect(permitted, name)
            return
        }
        val directStream = track.streamUrl?.takeIf {
            it.startsWith("http://") || it.startsWith("https://")
        }
        val pageUrl = track.webpageUrl?.takeIf { it.startsWith("http://") || it.startsWith("https://") }
        scope.launch {
            notify("Скачиваю «${track.title}»…")
            val dir = File(settings.downloadDir).apply { mkdirs() }
            val failedVideoIds = mutableSetOf<String>()
            track.providerTrackId?.takeIf { it.matches(Regex("^[A-Za-z0-9_-]{11}$")) }?.let(failedVideoIds::add)
            YtDlpService.extractYouTubeVideoId(pageUrl)?.let(failedVideoIds::add)

            fun isTruncatedPreview(file: File): Boolean =
                track.durationMs > 85_000L && file.length() in 1L..900_000L

            suspend fun downloadHttpToCleanFile(url: String, hintExt: String = "mp3"): File = withContext(Dispatchers.IO) {
                if (url.contains(".m3u8", ignoreCase = true) || url.contains("/playlist", ignoreCase = true)) {
                    val tmpFile = DesktopStreamResolver.downloadHlsToFile(http, url, dir, ".vm_hls_${System.nanoTime()}")
                    val finalFile = YtDlpService.resolveUniqueTargetFile(dir, cleanBase, tmpFile.extension.ifBlank { "m4a" })
                    if (!tmpFile.renameTo(finalFile)) {
                        tmpFile.copyTo(finalFile, overwrite = true)
                        runCatching { tmpFile.delete() }
                    }
                    return@withContext finalFile
                }
                val req = Request.Builder().url(url).header("User-Agent", "VibeMusic/1.0").build()
                http.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) error("HTTP ${resp.code}")
                    val ext = when {
                        resp.request.url.encodedPath.endsWith(".m4a", ignoreCase = true) -> "m4a"
                        resp.request.url.encodedPath.endsWith(".mp3", ignoreCase = true) -> "mp3"
                        else -> hintExt
                    }
                    val out = YtDlpService.resolveUniqueTargetFile(dir, cleanBase, ext)
                    resp.body?.byteStream()?.use { input -> out.outputStream().use { input.copyTo(it) } }
                    out
                }
            }

            var savedFile: File? = null
            var lastError: Throwable? = null

            // 1. Primary source when yt-dlp directly supports the URL (YouTube / SoundCloud)
            if (pageUrl != null && YtDlpService.isSupportedDirectYtDlpUrl(pageUrl)) {
                if (YtDlpService.isSoundCloudUrl(pageUrl) && directStream != null &&
                    !DesktopStreamResolver.isEncryptedStreamUrl(directStream)
                ) {
                    val scRes = runCatching { downloadHttpToCleanFile(directStream) }
                    if (scRes.isSuccess) {
                        val f = scRes.getOrThrow()
                        if (!isTruncatedPreview(f)) savedFile = f
                        else runCatching { f.delete() }
                    } else {
                        lastError = scRes.exceptionOrNull()
                    }
                }
                if (savedFile == null) {
                    val dlRes = ytdlp.downloadAudio(pageUrl, dir, "best", name)
                    if (dlRes.isSuccess) {
                        val f = dlRes.getOrThrow()
                        if (YtDlpService.isSoundCloudUrl(pageUrl) && isTruncatedPreview(f)) {
                            runCatching { f.delete() }
                        } else {
                            savedFile = f
                        }
                    } else {
                        lastError = dlRes.exceptionOrNull()
                    }
                }
            } else if (directStream != null && !directStream.contains(".m3u8", ignoreCase = true) &&
                track.provider != SearchProviders.ITUNES && track.provider != "apple_music"
            ) {
                val res = runCatching { downloadHttpToCleanFile(directStream) }
                if (res.isSuccess) {
                    val f = res.getOrThrow()
                    if (!isTruncatedPreview(f)) savedFile = f
                    else runCatching { f.delete() }
                } else {
                    lastError = res.exceptionOrNull()
                }
            }

            // 2. Fallback A: alternate YouTube uploads (fixes bot/cookie/age-restricted videos and iTunes/Apple URLs)
            if (savedFile == null) {
                val altCandidates = ytdlp.search("${track.artist} - ${track.title}".trim(), 5)
                    .getOrNull()
                    .orEmpty()
                    .filter { cand ->
                        val url = cand.webpageUrl
                        if (url.isNullOrBlank()) return@filter false
                        val vid = YtDlpService.extractYouTubeVideoId(url)
                        vid == null || vid !in failedVideoIds
                    }
                    .take(2)
                for (cand in altCandidates) {
                    val url = cand.webpageUrl ?: continue
                    val res = ytdlp.downloadAudio(url, dir, "best", name)
                    if (res.isSuccess) {
                        savedFile = res.getOrThrow()
                        break
                    }
                    lastError = res.exceptionOrNull()
                }
            }

            // 3. Fallback B: SoundCloud via MusicDiscoveryClient
            if (savedFile == null) {
                val cfg = prefs.supabaseConfig()
                if (cfg.isConfigured) {
                    val scMatches = discovery.search(cfg, "${track.artist} ${track.title}".trim(), SearchProviders.SOUNDCLOUD)
                        .getOrNull()
                        .orEmpty()
                        .filter { it.durationMs == 0L || it.durationMs > 35_000L }
                        .take(3)
                    for (cand in scMatches) {
                        val resolved = discovery.resolveSoundCloud(cfg, cand).getOrNull() ?: continue
                        val stream = resolved.streamUrl?.takeIf {
                            it.startsWith("https://") && !DesktopStreamResolver.isEncryptedStreamUrl(it)
                        } ?: continue
                        val res = runCatching { downloadHttpToCleanFile(stream) }
                        if (res.isSuccess) {
                            val f = res.getOrThrow()
                            if (!isTruncatedPreview(f)) {
                                savedFile = f
                                break
                            }
                            runCatching { f.delete() }
                        } else {
                            lastError = res.exceptionOrNull()
                        }
                    }
                }
            }

            if (savedFile != null) {
                notify("Сохранено: ${savedFile.nameWithoutExtension}")
                scanLibrary(silent = true)
            } else {
                val msg = YtDlpService.friendlyErrorMessage(lastError?.message.orEmpty())
                notify("Загрузка: $msg", true)
            }
        }
    }

    private fun downloadDirect(url: String, name: String) {
        scope.launch {
            runCatching {
                withContext(Dispatchers.IO) {
                    val req = Request.Builder().url(url).header("User-Agent", "VibeMusic/1.0").build()
                    http.newCall(req).execute().use { resp ->
                        if (!resp.isSuccessful) error("HTTP ${resp.code}")
                        val ext = if (resp.request.url.encodedPath.endsWith(".m4a", ignoreCase = true)) "m4a" else "mp3"
                        val dir = File(settings.downloadDir).apply { mkdirs() }
                        val out = YtDlpService.resolveUniqueTargetFile(dir, name, ext)
                        resp.body?.byteStream()?.use { input -> out.outputStream().use { input.copyTo(it) } }
                        out
                    }
                }
            }.onSuccess { notify("Сохранено: ${it.nameWithoutExtension}") }
                .onFailure { notify("Загрузка: ${YtDlpService.friendlyErrorMessage(it.message.orEmpty())}", true) }
        }
    }

    // ---------------- Auth & Profile ----------------

    suspend fun validateEmail(email: String): String? {
        return withContext(Dispatchers.IO) {
            EmailDomainValidator.validate(email).exceptionOrNull()?.message
        }
    }

    fun signUp(email: String, password: String, username: String, displayName: String, onResult: (String?) -> Unit) {
        val cfg = prefs.supabaseConfig()
        if (!cfg.isConfigured) { onResult("Вход временно недоступен. Проверьте интернет и повторите."); return }
        scope.launch {
            val emailErr = validateEmail(email)
            if (emailErr != null) { onResult(emailErr); return@launch }
            runCatching { EmailDomainValidator.validate(email).getOrThrow() }
            busy = true; busyLabel = "Регистрация…"
            val res = supabase.signUp(cfg.url, cfg.anonKey, email, password, username, displayName)
            busy = false
            res.onSuccess { out ->
                when (out) {
                    is com.vibemusic.desktop.net.SignUpResult.SignedIn -> {
                        applySession(out.session)
                        onResult(null)
                    }
                    is com.vibemusic.desktop.net.SignUpResult.ConfirmationRequired -> {
                        onResult("CONFIRM:${out.email}")
                    }
                }
            }.onFailure { onResult(it.message ?: "Ошибка регистрации") }
        }
    }

    fun startGoogleOAuth() {
        val cfg = prefs.supabaseConfig()
        if (!cfg.isConfigured) {
            busy = false
            busyLabel = ""
            notify("Вход через Google временно недоступен. Проверьте подключение к интернету.", true)
            return
        }

        googleOAuthServer?.stop(0)
        googleOAuthServer = null
        val server = runCatching {
            HttpServer.create(InetSocketAddress("127.0.0.1", 43821), 0)
        }.getOrElse {
            notify("Не удалось открыть локальный адрес авторизации (порт 43821 занят).", true)
            return
        }

        val random = SecureRandom()
        val verifierBytes = ByteArray(32).also { random.nextBytes(it) }
        val verifier = Base64.getUrlEncoder().withoutPadding().encodeToString(verifierBytes)
        val challengeBytes = MessageDigest.getInstance("SHA-256").digest(verifier.toByteArray(StandardCharsets.US_ASCII))
        val challenge = Base64.getUrlEncoder().withoutPadding().encodeToString(challengeBytes)
        val callbackRoute = newGoogleOAuthCallbackRoute(random)

        server.createContext("/auth/callback") { exchange ->
            val routeMatches = isTrustedGoogleOAuthCallback(
                remoteAddress = exchange.remoteAddress.address,
                requestPath = exchange.requestURI.path,
                expectedPath = callbackRoute.path
            )
            if (!routeMatches || exchange.requestMethod != "GET") {
                val forbidden = "This VibeMusic authorization callback is invalid.".toByteArray(StandardCharsets.UTF_8)
                exchange.sendResponseHeaders(403, forbidden.size.toLong())
                exchange.responseBody.use { it.write(forbidden) }
                return@createContext
            }

            val params = exchange.requestURI.rawQuery.orEmpty()
                .split('&')
                .mapNotNull { part ->
                    val separator = part.indexOf('=')
                    if (separator <= 0) null
                    else URLDecoder.decode(part.substring(0, separator), "UTF-8") to
                        URLDecoder.decode(part.substring(separator + 1), "UTF-8")
                }.toMap()
            val authCode = params["code"].orEmpty()
            val callbackError = params["error_description"] ?: params["error"]
            val html = if (authCode.isNotBlank() && callbackError.isNullOrBlank()) {
                "<!doctype html><meta charset=\"utf-8\"><title>VibeMusic</title><h2>Авторизация завершена</h2><p>Вернитесь в приложение VibeMusic для завершения входа.</p>"
            } else {
                "<!doctype html><meta charset=\"utf-8\"><title>VibeMusic</title><h2>Не удалось завершить вход</h2><p>Вернитесь в VibeMusic и повторите попытку.</p>"
            }
            val bytes = html.toByteArray(StandardCharsets.UTF_8)
            exchange.responseHeaders.set("Content-Type", "text/html; charset=utf-8")
            exchange.responseHeaders.set("Cache-Control", "no-store")
            exchange.sendResponseHeaders(200, bytes.size.toLong())
            exchange.responseBody.use { it.write(bytes) }

            if (googleOAuthServer === server) googleOAuthServer = null
            server.stop(0)

            scope.launch {
                if (authCode.isBlank() || !callbackError.isNullOrBlank()) {
                    busy = false
                    busyLabel = ""
                    notify(callbackError ?: "Google не вернул код авторизации. Запустите вход ещё раз.", true)
                    return@launch
                }
                busy = true
                busyLabel = "Завершаем вход через Google…"
                supabase.exchangeGoogleOAuthCode(cfg.url, cfg.anonKey, authCode, verifier)
                    .onSuccess { applySession(it) }
                    .onFailure { notify(it.message ?: "Не удалось выполнить вход через Google", true) }
                busy = false
                busyLabel = ""
            }
        }

        server.start()
        googleOAuthServer = server
        busy = true
        busyLabel = "Ожидаем подтверждение Google в браузере…"
        val browserStart = "https://applet7.github.io/VibeMusic/?vm_desktop_callback=" +
            URLEncoder.encode(callbackRoute.redirectUri, "UTF-8") +
            "&vm_desktop_challenge=" + URLEncoder.encode(challenge, "UTF-8")
        try {
            Desktop.getDesktop().browse(URI(browserStart))
            notify("Завершите вход через Google в браузере…")
        } catch (error: Exception) {
            server.stop(0)
            googleOAuthServer = null
            busy = false
            busyLabel = ""
            notify("Не удалось открыть браузер: ${error.message ?: "ошибка запуска"}", true)
            return
        }

        scope.launch {
            delay(5 * 60 * 1000L)
            if (googleOAuthServer === server) {
                server.stop(0)
                googleOAuthServer = null
                busy = false
                busyLabel = ""
                notify("Время ожидания входа через Google истекло. Попробуйте ещё раз.", true)
            }
        }
    }

    fun stopGoogleOAuthServer() {
        googleOAuthServer?.stop(0)
        googleOAuthServer = null
    }

    fun loginStart(email: String, password: String, onResult: (String?) -> Unit) {
        val cfg = prefs.supabaseConfig()
        if (!cfg.isConfigured) { onResult("Вход временно недоступен. Проверьте интернет и повторите."); return }
        scope.launch {
            busy = true; busyLabel = "Проверка пароля и отправка кода 2FA…"
            val res = supabase.verifyPasswordAndSendLoginOtp(cfg.url, cfg.anonKey, email, password)
            busy = false
            res.onSuccess { onResult(null) }
                .onFailure { onResult(it.message ?: "Ошибка входа") }
        }
    }

    fun verifyLoginOtp(email: String, code: String, isLogin: Boolean, onResult: (String?) -> Unit) {
        val cfg = prefs.supabaseConfig()
        if (!cfg.isConfigured) { onResult("Вход временно недоступен. Проверьте интернет и повторите."); return }
        scope.launch {
            busy = true; busyLabel = "Проверка кода из письма…"
            val res = supabase.verifyEmailOtp(cfg.url, cfg.anonKey, email, code, isLogin)
            busy = false
            res.onSuccess {
                applySession(it)
                onResult(null)
            }.onFailure { onResult(it.message ?: "Неверный код") }
        }
    }

    fun resendOtp(email: String) {
        val cfg = prefs.supabaseConfig()
        scope.launch {
            supabase.sendLoginOtp(cfg.url, cfg.anonKey, email)
                .onSuccess { notify("Код отправлен на $email") }
                .onFailure { notify(it.message ?: "Не удалось отправить код", true) }
        }
    }

    private fun applySession(s: AuthSession) {
        authExpiredNotified = false
        session = s
        prefs.saveSession(s)
        notify("Вход выполнен: ${s.displayName} (${s.publicId})")
        refreshCommunity()
        refreshFriends()
        syncLibrary(silent = true)
    }

    fun logout() {
        session = null
        prefs.saveSession(null)
        friends = emptyList()
        messages = emptyList()
        selectedPeer = null
        notify("Вы вышли из аккаунта")
    }

    fun refreshProfile(silent: Boolean = false) {
        val starting = session ?: return
        val cfg = prefs.supabaseConfig()
        if (!cfg.isConfigured) return
        scope.launch {
            var active = starting
            var profile = supabase.fetchProfileById(cfg.url, cfg.anonKey, active.accessToken, active.userId)
            if (profile == null && active.refreshToken.isNotBlank()) {
                refreshSessionTokens(active.accessToken).onSuccess { updated -> active = updated }
                profile = supabase.fetchProfileById(cfg.url, cfg.anonKey, active.accessToken, active.userId)
            }
            if (profile == null) {
                if (!silent) notify("Не удалось обновить профиль. Проверьте интернет и повторите.", true)
                return@launch
            }
            val remoteAvatar = profile["avatar_url"]?.jsonPrimitive?.contentOrNull
                ?.takeIf { it.startsWith("https://") || it.startsWith("http://") }
            val updated = active.copy(
                publicId = profile["public_id"]?.jsonPrimitive?.contentOrNull.orEmpty().ifBlank { active.publicId },
                username = profile["username"]?.jsonPrimitive?.contentOrNull.orEmpty().ifBlank { active.username },
                displayName = profile["display_name"]?.jsonPrimitive?.contentOrNull.orEmpty().ifBlank { active.displayName },
                bio = profile["bio"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                avatarUrl = remoteAvatar,
                role = profile["role"]?.jsonPrimitive?.contentOrNull.orEmpty().ifBlank { active.role },
                verifiedArtistName = profile["verified_artist_name"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                shareListening = profile["share_listening"]?.jsonPrimitive?.contentOrNull?.toBooleanStrictOrNull()
                    ?: active.shareListening
            )
            if (session?.userId == active.userId) {
                session = updated
                prefs.saveSession(updated)
                if (!silent) notify("Профиль обновлён с сервера")
            }
        }
    }

    fun uploadAvatar(file: File) {
        val starting = session ?: run {
            notify("Сначала войдите в аккаунт", true)
            return
        }
        if (!file.isFile || file.length() <= 0L) {
            notify("Выберите корректное изображение", true)
            return
        }
        if (file.length() > 20L * 1024L * 1024L) {
            notify("Изображение слишком большое. Максимум 20 МБ.", true)
            return
        }
        val cfg = prefs.supabaseConfig()
        if (!cfg.isConfigured) {
            notify("Подключение к аккаунту временно недоступно", true)
            return
        }
        scope.launch {
            busy = true
            busyLabel = "Загружаем аватар…"
            try {
                val imageBytes = withContext(Dispatchers.IO) { encodeAvatarJpeg(file) }
                var active = starting
                refreshSessionTokens(active.accessToken).onSuccess { updated -> active = updated }
                val objectPath = "${active.userId}/avatar_${System.currentTimeMillis()}.jpg"
                val publicUrl = supabase.uploadStorageFile(
                    url = cfg.url,
                    key = cfg.anonKey,
                    token = active.accessToken,
                    bucket = "avatars",
                    objectPath = objectPath,
                    bytes = imageBytes,
                    mimeType = "image/jpeg"
                ).getOrThrow()
                supabase.upsertProfile(
                    url = cfg.url,
                    key = cfg.anonKey,
                    token = active.accessToken,
                    userId = active.userId,
                    username = active.username,
                    displayName = active.displayName,
                    bio = active.bio,
                    avatarUrl = publicUrl,
                    shareListening = active.shareListening
                ).getOrThrow()
                val updated = active.copy(avatarUrl = publicUrl)
                if (session?.userId == active.userId) {
                    session = updated
                    prefs.saveSession(updated)
                }
                notify("Аватар обновлён и синхронизирован со всеми устройствами")
            } catch (error: Throwable) {
                notify(error.message ?: "Не удалось загрузить аватар", true)
            } finally {
                busy = false
                busyLabel = ""
            }
        }
    }

    private fun encodeAvatarJpeg(file: File): ByteArray {
        val source = ImageIO.read(file) ?: error("Не удалось прочитать изображение. Используйте PNG или JPG.")
        val scale = minOf(1.0, 768.0 / maxOf(source.width, source.height).toDouble())
        val width = (source.width * scale).toInt().coerceAtLeast(1)
        val height = (source.height * scale).toInt().coerceAtLeast(1)
        val resized = BufferedImage(width, height, BufferedImage.TYPE_INT_RGB)
        val graphics = resized.createGraphics()
        try {
            graphics.color = java.awt.Color(18, 18, 18)
            graphics.fillRect(0, 0, width, height)
            graphics.drawImage(source, 0, 0, width, height, null)
        } finally {
            graphics.dispose()
            source.flush()
        }
        return ByteArrayOutputStream().use { output ->
            check(ImageIO.write(resized, "jpg", output)) { "Не удалось подготовить изображение" }
            resized.flush()
            output.toByteArray()
        }
    }

    fun updateProfile(displayName: String, bio: String, username: String, shareListening: Boolean) {
        val s = session ?: return
        val cfg = prefs.supabaseConfig()
        scope.launch {
            supabase.upsertProfile(cfg.url, cfg.anonKey, s.accessToken, s.userId, username, displayName, bio, s.avatarUrl, shareListening)
                .onSuccess {
                    val updated = s.copy(displayName = displayName, bio = bio, username = username, shareListening = shareListening)
                    session = updated
                    prefs.saveSession(updated)
                    notify("Профиль обновлён")
                }
                .onFailure { notify(it.message ?: "Ошибка профиля", true) }
        }
    }

    fun deleteAccount() {
        val s = session ?: return
        val cfg = prefs.supabaseConfig()
        scope.launch {
            supabase.deleteAccount(cfg.url, cfg.anonKey, s.accessToken)
                .onSuccess {
                    logout()
                    notify("Аккаунт и данные удалены")
                }
                .onFailure { notify(it.message ?: "Не удалось удалить аккаунт", true) }
        }
    }

    // ---------------- Social ----------------

    private suspend fun refreshSessionTokens(failedAccessToken: String? = null): Result<AuthSession> =
        tokenRefreshMutex.withLock {
            val current = session ?: return@withLock Result.failure(IllegalStateException("Войдите в аккаунт"))
            if (failedAccessToken != null && current.accessToken.isNotBlank() && current.accessToken != failedAccessToken) {
                return@withLock Result.success(current)
            }
            val cfg = prefs.supabaseConfig()
            if (!cfg.isConfigured) {
                return@withLock Result.failure(IllegalStateException("Подключение к аккаунту временно недоступно"))
            }
            if (current.refreshToken.isBlank()) {
                val msg = "Сессия устарела — нажмите «Выйти» и войдите заново в разделе «Аккаунт»"
                if (!authExpiredNotified) {
                    authExpiredNotified = true
                    notify(msg, true)
                }
                return@withLock Result.failure(IllegalStateException(msg))
            }
            val result = supabase.refreshSession(cfg.url, cfg.anonKey, current.refreshToken)
            val err = result.exceptionOrNull()
            if (err != null) {
                val raw = err.message.orEmpty()
                val expired = raw.contains("refresh_token_not_found", ignoreCase = true) ||
                    raw.contains("Invalid Refresh Token", ignoreCase = true) ||
                    raw.contains("invalid_grant", ignoreCase = true)
                val friendly = if (expired) {
                    "Сессия аккаунта устарела — нажмите «Выйти» и войдите заново в разделе «Аккаунт»"
                } else raw.ifBlank { "Не удалось обновить сессию аккаунта" }
                if (expired && !authExpiredNotified) {
                    authExpiredNotified = true
                    notify(friendly, true)
                }
                return@withLock Result.failure(IllegalStateException(friendly, err))
            }
            val (access, refresh) = result.getOrThrow()
            if (access.isBlank()) {
                return@withLock Result.failure(IllegalStateException("Не удалось обновить сессию аккаунта"))
            }
            authExpiredNotified = false
            val updated = current.copy(
                accessToken = access,
                refreshToken = refresh.ifBlank { current.refreshToken }
            )
            session = updated
            prefs.saveSession(updated)
            Result.success(updated)
        }

    fun refreshFriends() {
        val s = session ?: return
        val cfg = prefs.supabaseConfig()
        if (!cfg.isConfigured) return
        scope.launch {
            val first = supabase.fetchFriends(cfg.url, cfg.anonKey, s.accessToken, s.userId)
            if (first.isSuccess) {
                friends = first.getOrDefault(emptyList())
                return@launch
            }
            val errMsg = first.exceptionOrNull()?.message.orEmpty()
            if (errMsg.contains("JWT expired", ignoreCase = true) || errMsg.contains("401")) {
                val refreshed = refreshSessionTokens(s.accessToken).getOrNull() ?: return@launch
                supabase.fetchFriends(cfg.url, cfg.anonKey, refreshed.accessToken, refreshed.userId)
                    .onSuccess { friends = it }
                return@launch
            }
            if (friends.isEmpty()) notify("Друзья: $errMsg", true)
        }
    }

    fun searchUsers(query: String) {
        val s = session ?: return
        val cfg = prefs.supabaseConfig()
        if (query.trim().length < 2) { userSearch = emptyList(); return }
        scope.launch {
            socialLoading = true
            supabase.searchProfiles(cfg.url, cfg.anonKey, s.accessToken, query, s.userId)
                .onSuccess { userSearch = it }
                .onFailure { notify(it.message ?: "Поиск пользователей", true) }
            socialLoading = false
        }
    }

    fun sendFriendRequest(peer: FriendProfile) {
        val s = session ?: return
        val cfg = prefs.supabaseConfig()
        scope.launch {
            supabase.sendFriendRequest(cfg.url, cfg.anonKey, s.accessToken, s.userId, peer.id)
                .onSuccess { notify("Запрос отправлен @${peer.username}"); refreshFriends() }
                .onFailure { notify(it.message ?: "Не удалось отправить запрос", true) }
        }
    }

    fun acceptFriend(peer: FriendProfile) {
        val s = session ?: return
        val cfg = prefs.supabaseConfig()
        scope.launch {
            supabase.acceptFriendRequest(cfg.url, cfg.anonKey, s.accessToken, s.userId, peer.id)
                .onSuccess { notify("Теперь вы друзья с @${peer.username}"); refreshFriends() }
                .onFailure { notify(it.message ?: "Ошибка", true) }
        }
    }

    fun removeFriend(peer: FriendProfile) {
        val s = session ?: return
        val cfg = prefs.supabaseConfig()
        scope.launch {
            supabase.removeFriend(cfg.url, cfg.anonKey, s.accessToken, s.userId, peer.id)
                .onSuccess { notify("Удалён из друзей"); refreshFriends(); if (selectedPeer?.id == peer.id) selectedPeer = null }
                .onFailure { notify(it.message ?: "Ошибка", true) }
        }
    }

    fun openChat(peer: FriendProfile) {
        selectedPeer = peer
        messages = emptyList()
        messagesJob?.cancel()
        messagesJob = scope.launch {
            while (true) {
                loadMessagesOnce(peer)
                delay(3000)
            }
        }
    }

    private suspend fun loadMessagesOnce(peer: FriendProfile) {
        val s = session ?: return
        val cfg = prefs.supabaseConfig()
        supabase.fetchMessages(cfg.url, cfg.anonKey, s.accessToken, s.userId, peer.id)
            .onSuccess { messages = it }
    }

    fun sendChat(body: String, type: String = "TEXT", payload: String = "") {
        val s = session ?: return
        val peer = selectedPeer ?: return
        val cfg = prefs.supabaseConfig()
        if (body.isBlank() && payload.isBlank()) return
        scope.launch {
            supabase.sendMessage(cfg.url, cfg.anonKey, s.accessToken, s.userId, peer.id, body, type, payload)
                .onSuccess { loadMessagesOnce(peer) }
                .onFailure { notify(it.message ?: "Сообщение не отправлено", true) }
        }
    }

    // ---------------- Community & moderation ----------------

    fun uploadCommunityTrack(
        title: String, artist: String, genre: String, description: String,
        socialLink: String, audioFile: File, coverFile: File?,
        onDone: (String?) -> Unit
    ) {
        val s = session ?: run { onDone("Войдите в аккаунт"); return }
        val cfg = prefs.supabaseConfig()
        scope.launch {
            busy = true; busyLabel = "Загрузка трека в облако…"
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    com.vibemusic.desktop.net.ArtistVerificationGuard.check(title, artist)
                    val ext = audioFile.extension.lowercase().ifBlank { "mp3" }
                    val contentType = when (ext) {
                        "wav" -> "audio/wav"
                        "flac" -> "audio/flac"
                        "m4a" -> "audio/mp4"
                        "ogg" -> "audio/ogg"
                        else -> "audio/mpeg"
                    }
                    val audioPath = "${s.userId}/${UUID.randomUUID()}.$ext"
                    val audioUrl = supabase.uploadStorageFile(
                        cfg.url, cfg.anonKey, s.accessToken, "community-audio", audioPath, audioFile, contentType
                    ).getOrThrow()
                    val coverUrl = coverFile?.let { cf ->
                        val cext = cf.extension.lowercase().ifBlank { "jpg" }
                        val ctype = if (cext == "png") "image/png" else "image/jpeg"
                        val cpath = "${s.userId}/${UUID.randomUUID()}.$cext"
                        supabase.uploadStorageFile(cfg.url, cfg.anonKey, s.accessToken, "community-covers", cpath, cf, ctype).getOrThrow()
                    }
                    supabase.publishCommunityTrack(
                        cfg.url, cfg.anonKey, s.accessToken, title, artist, genre, description,
                        socialLink, audioUrl, coverUrl, 0L
                    ).getOrThrow()
                }
            }
            busy = false
            result.onSuccess {
                onDone(null)
                notify("Трек отправлен (статус: на модерации / опубликован для подтверждённых артистов)")
                refreshCommunity()
            }.onFailure {
                onDone(it.message ?: "Ошибка загрузки")
            }
        }
    }

    fun reportCommunityTrack(track: CommunityTrack, reason: String) {
        val s = session ?: run { notify("Войдите для отправки жалобы", true); return }
        val cfg = prefs.supabaseConfig()
        scope.launch {
            supabase.reportTrack(cfg.url, cfg.anonKey, s.accessToken, track.id, s.userId, reason.ifBlank { "Подозрение на фейк/чужое имя" })
                .onSuccess { notify("Жалоба отправлена. При 3 жалобах трек скрывается автоматически."); refreshCommunity() }
                .onFailure { notify(it.message ?: "Не удалось отправить жалобу", true) }
        }
    }

    /**
     * Restore the Supabase endpoint/key bundled into this desktop build.
     * This is intentionally explicit: a user may have a separate staging
     * backend configured and must not be silently switched during upgrades.
     */
    fun restoreBundledSupabaseConfig(): Boolean {
        val url = AppBuildInfo.supabaseUrl.trim().trimEnd('/')
        val key = AppBuildInfo.supabaseAnonKey.trim()
        if (url.isBlank() || key.isBlank()) return false
        updateSettings { it.copy(supabaseUrl = url, supabaseAnonKey = key) }
        return true
    }

    fun setSupabaseConfig(url: String, key: String): String? {
        val cleanUrl = url.trim().trimEnd('/')
        val cleanKey = key.trim()
        updateSettings { it.copy(supabaseUrl = cleanUrl, supabaseAnonKey = cleanKey) }
        return null
    }

    fun testSupabase(url: String, key: String, onResult: (String, Boolean) -> Unit) {
        scope.launch {
            busy = true; busyLabel = "Проверка подключения…"
            val res = supabase.testConnection(url, key)
            busy = false
            res.onSuccess { onResult(it, false) }
                .onFailure { onResult(it.message ?: "Ошибка подключения", true) }
        }
    }
}


private fun <T : Enum<T>> enumValueOrDefault(values: Array<T>, raw: String, fallback: T): T =
    values.firstOrNull { it.name == raw } ?: fallback
