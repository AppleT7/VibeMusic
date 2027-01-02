package com.vibemusic.app.ui.state

import android.app.Application
import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.Uri
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.media3.common.PlaybackException
import com.vibemusic.app.data.local.AiTrackDetector
import com.vibemusic.app.data.local.ChatMessageEntity
import com.vibemusic.app.data.local.CommunityTrackEntity
import com.vibemusic.app.data.local.DailyMix
import com.vibemusic.app.data.local.DailyMixGenerator
import com.vibemusic.app.data.local.FriendEntity
import com.vibemusic.app.data.local.PlaylistEntity
import com.vibemusic.app.data.local.PlaylistWithTracks
import com.vibemusic.app.data.local.SavedQueueEntity
import com.vibemusic.app.data.local.TrackEntity
import com.vibemusic.app.data.local.TrackAvailabilityPolicy
import com.vibemusic.app.data.local.TrackSource
import com.vibemusic.app.data.local.TrackMetadataCleaner
import java.io.File
import com.vibemusic.app.data.prefs.AppBgPreset
import com.vibemusic.app.data.prefs.AppFontStyle
import com.vibemusic.app.data.prefs.AppPreferences
import com.vibemusic.app.data.prefs.AppStylePreset
import com.vibemusic.app.data.prefs.HomeLayoutConfig
import com.vibemusic.app.data.prefs.HomeLayoutStore
import com.vibemusic.app.data.prefs.HomeSectionId
import com.vibemusic.app.data.prefs.HudElementLayout
import com.vibemusic.app.data.prefs.LauncherIconStyle
import com.vibemusic.app.data.prefs.LogoShape
import com.vibemusic.app.data.prefs.MiniPlayerStyle
import com.vibemusic.app.data.prefs.NavBarStyle
import com.vibemusic.app.data.prefs.NowPlayingVisualMode
import com.vibemusic.app.data.prefs.PlayButtonStyle
import com.vibemusic.app.data.prefs.PlayerDockAction
import com.vibemusic.app.data.prefs.PlayerLayoutStyle
import com.vibemusic.app.data.prefs.SeekbarStyle
import com.vibemusic.app.data.prefs.SmartShuffleMode
import com.vibemusic.app.data.prefs.SocialAccountState
import com.vibemusic.app.data.prefs.UserPreferencesState
import com.vibemusic.app.data.prefs.VisualizerStyle
import com.vibemusic.app.data.prefs.WaveCharacter
import com.vibemusic.app.data.prefs.WaveLanguage
import com.vibemusic.app.data.prefs.WaveMood
import com.vibemusic.app.data.remote.AggregatedChartTrack
import com.vibemusic.app.data.remote.ChartPlatform
import com.vibemusic.app.data.remote.ChartRegion
import com.vibemusic.app.data.remote.DiscoveryCategory
import com.vibemusic.app.data.remote.MusicVideoUiState
import com.vibemusic.app.data.remote.TrackSearchMatchValidator
import com.vibemusic.app.data.remote.OnlineTrackResult
import com.vibemusic.app.data.remote.LibraryTrackIdentityResolver
import com.vibemusic.app.data.remote.VibeJamServer
import com.vibemusic.app.data.remote.WifiTransferServer
import com.vibemusic.app.data.repository.MusicRepository
import com.vibemusic.app.data.repository.SocialRepository
import com.vibemusic.app.data.repository.WaveFilterPolicy
import com.vibemusic.app.data.repository.communityLocalIdFromPlaybackRemoteId
import com.vibemusic.app.ui.components.VisualizerStudioMode
import com.vibemusic.app.ui.components.VisualizerStudioStore
import com.vibemusic.app.player.AmbientSoundEngine
import com.vibemusic.app.player.AudioTechInfo
import com.vibemusic.app.player.AudioTechInspector
import com.vibemusic.app.player.AudioVisualizerEngine
import com.vibemusic.app.player.EqualizerManager
import com.vibemusic.app.player.EqualizerState
import com.vibemusic.app.player.PlaybackRecoveryGate
import com.vibemusic.app.player.PlaybackUiState
import com.vibemusic.app.player.PlayerController
import com.vibemusic.app.player.SleepTimerState
import com.vibemusic.app.player.WaveformExtractor
import com.vibemusic.app.ui.screens.StatsSummary
import kotlinx.coroutines.Job
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val socialRepository = SocialRepository(application)
    private val repository = MusicRepository(application) {
        val account = socialRepository.accountState.value
        account.userId.takeIf {
            account.isCloudAccount && account.isCloudConfigured && it.isNotBlank()
        }
    }
    private val prefs = AppPreferences(application)
    private val playbackRecoveryGate = PlaybackRecoveryGate()

    val playerController = PlayerController(
        context = application,
        scope = viewModelScope,
        prefs = prefs,
        onTrackStarted = { track ->
            if (track.id > 0) {
                viewModelScope.launch { repository.touchLastPlayed(track.id) }
            }
            loadWaveformFor(track)
            prefetchNextQueuedStream()
            viewModelScope.launch { socialRepository.updateNowPlayingIfEnabled(track) }
        },
        onGenuinePlayQualified = { track ->
            // Keep the longer listen qualification for local listening history.
            if (track.id > 0) {
                viewModelScope.launch { repository.markPlayed(track.id) }
            }
        },
        onPlaybackConfirmed = { track ->
            playbackRecoveryGate.clear(track.remoteId.orEmpty())
            // Match Desktop, iOS and PWA: count once when the player confirms actual playback,
            // not after Android's separate 15–30 second local-history threshold.
            val communityLocalId = communityLocalIdFromPlaybackRemoteId(track.remoteId)
            if (communityLocalId != null) {
                viewModelScope.launch {
                    // Query Room directly instead of depending on a UI-collected StateFlow.
                    val communityTrack = repository.getCommunityTrackById(communityLocalId) ?: return@launch
                    repository.incrementCommunityPlays(communityTrack.id)
                    socialRepository.syncCommunityPlays(communityTrack)
                }
            }
        },
        onTrackSessionFinished = { track, listenedMs, completed ->
            viewModelScope.launch { repository.recordListenSession(track, listenedMs, completed) }
        },
        onNeedFallbackTrack = { current, forward -> handleNeedFallbackTrack(current, forward) },
        onPlaybackError = { track, error -> handlePlaybackError(track, error) }
    )

    private fun handlePlaybackError(track: TrackEntity, error: PlaybackException) {
        if (track.id > 0L) {
            Log.w("VibePlayer", "Local track error for id=${track.id}: ${error.errorCodeName}")
            if (playerController.skipToNextAfterError(track.uri)) {
                _messages.tryEmit("Файл «${track.title}» недоступен — переключил на следующий трек")
            }
            return
        }
        if (!track.uri.startsWith("http", ignoreCase = true)) {
            playerController.skipToNextAfterError(track.uri)
            return
        }
        val remoteId = track.remoteId?.takeIf { it.isNotBlank() } ?: run {
            playerController.skipToNextAfterError(track.uri)
            return
        }
        Log.w("VibePlayer", "Playback error for $remoteId: ${error.errorCodeName} ${error.message}")
        val cachedUri = repository.smartCacheManager.getCachedUri(remoteId)
        if (!cachedUri.isNullOrBlank()) {
            playerController.replaceCurrentTrack(track.uri, track.copy(uri = cachedUri))
            return
        }
        if (!_isOnline.value) {
            if (playerController.skipToNextAfterError(track.uri)) {
                _messages.tryEmit("Нет сети — пропустил «${track.title}»")
            } else {
                _messages.tryEmit("Нет сети. Не удалось продолжить воспроизведение «${track.title}».")
            }
            return
        }
        if (!playbackRecoveryGate.tryAcquire(remoteId, System.currentTimeMillis())) {
            if (!playerController.skipToNextAfterError(track.uri)) {
                _messages.tryEmit("Не удалось воспроизвести «${track.title}»: источник не отдал рабочий поток. Попробуйте другой трек или скачайте его.")
            }
            return
        }
        _messages.tryEmit("Поток недоступен, восстанавливаю «${track.title}»...")
        val failedUri = track.uri
        viewModelScope.launch {
            val item = OnlineTrackResult(
                videoId = remoteId,
                title = track.title,
                artist = track.artist,
                album = track.album,
                durationMs = track.durationMs,
                thumbnailUrl = track.artworkUri.orEmpty(),
                provider = track.remoteProvider.ifBlank {
                    when {
                        remoteId.startsWith("sc_") -> "soundcloud"
                        remoteId.startsWith("itunes_") -> "itunes"
                        else -> "youtube_music"
                    }
                }
            )
            val newUrl = repository.resolveStreamUrl(item, forceRefresh = true).getOrNull()
            if (!newUrl.isNullOrBlank() && newUrl != failedUri) {
                playerController.replaceCurrentTrack(failedUri, track.copy(uri = newUrl))
                return@launch
            }
            if (!newUrl.isNullOrBlank() && prefs.state.value.smartCacheEnabled) {
                val cached = repository.smartCacheManager.cacheStreamIfEligible(
                    remoteId = remoteId,
                    streamUrl = newUrl,
                    limitMb = prefs.state.value.smartCacheLimitMb
                )
                if (cached != null && cached.exists() && cached.length() > 1024L) {
                    playerController.replaceCurrentTrack(failedUri, track.copy(uri = cached.toURI().toString()))
                    return@launch
                }
            }
            if (playerController.skipToNextAfterError(failedUri)) {
                _messages.tryEmit("Не удалось загрузить «${track.title}» — включил следующий трек")
            } else {
                _messages.tryEmit("Не удалось восстановить поток для «${track.title}». Попробуйте другой трек или скачайте его.")
            }
        }
    }

    private fun handleNeedFallbackTrack(current: TrackEntity?, forward: Boolean) {
        val all = allTracks.value.filter { it.source != TrackSource.SYNCED }
        val pool = all.filter { it.uri != current?.uri }
        if (pool.isNotEmpty()) {
            val flowList: List<TrackEntity> = if (forward) {
                val ordered = playerController.genreFlowShuffleTracks(all, seedTrack = current)
                val idx = ordered.indexOfFirst { it.uri == current?.uri }
                if (idx >= 0 && ordered.size > 1) {
                    ordered.subList(idx + 1, ordered.size) + ordered.subList(0, idx + 1)
                } else ordered
            } else {
                listOf(pool.random()) + pool
            }
            playerController.playQueue(flowList.distinctBy { it.uri }, 0)
        } else if (current != null) {
            playerController.seekTo(0L)
        }
    }

    val savedQueues: StateFlow<List<SavedQueueEntity>> = repository.savedQueues
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val communityTracks: StateFlow<List<CommunityTrackEntity>> = repository.communityTracks
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _currentWaveform = MutableStateFlow<List<Float>>(emptyList())
    val currentWaveform: StateFlow<List<Float>> = _currentWaveform.asStateFlow()

    val visualizerBars: StateFlow<FloatArray> = AudioVisualizerEngine.bars

    val allTracks: StateFlow<List<TrackEntity>> = repository.allTracks
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val dailyMixes: StateFlow<List<DailyMix>> = allTracks
        .map { tracks -> DailyMixGenerator.generate(tracks.filter { it.source != TrackSource.SYNCED }) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val favoriteTracks: StateFlow<List<TrackEntity>> = repository.favoriteTracks
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val downloadedTracks: StateFlow<List<TrackEntity>> = repository.downloadedTracks
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val localTracks: StateFlow<List<TrackEntity>> = repository.localTracks
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val recentTracks: StateFlow<List<TrackEntity>> = repository.recentTracks
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val mostPlayedTracks: StateFlow<List<TrackEntity>> = repository.mostPlayedTracks
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val playlists: StateFlow<List<PlaylistWithTracks>> = repository.playlistsWithTracks
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val downloadedRemoteIds: StateFlow<Set<String>> = repository.downloadedRemoteIds
        .map { it.toSet() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptySet())

    val playbackState: StateFlow<PlaybackUiState> = playerController.uiState
    val sleepTimerState: StateFlow<SleepTimerState> = playerController.sleepTimer.state
    val equalizerState: StateFlow<EqualizerState> = EqualizerManager.state
    val preferencesState: StateFlow<UserPreferencesState> = prefs.state

    private val _isOnline = MutableStateFlow(checkNetworkOnline(application))
    val isOnline: StateFlow<Boolean> = _isOnline.asStateFlow()

    private val _isScanning = MutableStateFlow(false)
    val isScanning: StateFlow<Boolean> = _isScanning.asStateFlow()

    private val _onlineQuery = MutableStateFlow("")
    val onlineQuery: StateFlow<String> = _onlineQuery.asStateFlow()

    private val _onlineResults = MutableStateFlow<List<OnlineTrackResult>>(emptyList())
    val onlineResults: StateFlow<List<OnlineTrackResult>> = _onlineResults.asStateFlow()

    private val _isSearchingOnline = MutableStateFlow(false)
    val isSearchingOnline: StateFlow<Boolean> = _isSearchingOnline.asStateFlow()

    private val _onlineError = MutableStateFlow<String?>(null)
    val onlineError: StateFlow<String?> = _onlineError.asStateFlow()

    private val _downloadProgress = MutableStateFlow<Map<String, Float>>(emptyMap())
    val downloadProgress: StateFlow<Map<String, Float>> = _downloadProgress.asStateFlow()

    private val _downloadingChartKeys = MutableStateFlow<Set<String>>(emptySet())
    val downloadingChartKeys: StateFlow<Set<String>> = _downloadingChartKeys.asStateFlow()

    private val _downloadingPlayingUris = MutableStateFlow<Set<String>>(emptySet())
    val downloadingPlayingUris: StateFlow<Set<String>> = _downloadingPlayingUris.asStateFlow()

    private val _isUpdatingYtDlp = MutableStateFlow(false)
    val isUpdatingYtDlp: StateFlow<Boolean> = _isUpdatingYtDlp.asStateFlow()

    private val _lyricsText = MutableStateFlow<String?>(null)
    val lyricsText: StateFlow<String?> = _lyricsText.asStateFlow()

    private val _translatedLyrics = MutableStateFlow<List<String>>(emptyList())
    val translatedLyrics: StateFlow<List<String>> = _translatedLyrics.asStateFlow()

    private val _isTranslatingLyrics = MutableStateFlow(false)
    val isTranslatingLyrics: StateFlow<Boolean> = _isTranslatingLyrics.asStateFlow()

    private val _showLyricsTranslation = MutableStateFlow(false)
    val showLyricsTranslation: StateFlow<Boolean> = _showLyricsTranslation.asStateFlow()

    private val _isLoadingLyrics = MutableStateFlow(false)
    val isLoadingLyrics: StateFlow<Boolean> = _isLoadingLyrics.asStateFlow()

    private val _importStatus = MutableStateFlow<String?>(null)
    val importStatus: StateFlow<String?> = _importStatus.asStateFlow()

    private val _charts = MutableStateFlow<List<AggregatedChartTrack>>(emptyList())
    val charts: StateFlow<List<AggregatedChartTrack>> = _charts.asStateFlow()

    private val _chartRegion = MutableStateFlow(ChartRegion.ALL)
    val chartRegion: StateFlow<ChartRegion> = _chartRegion.asStateFlow()

    private val _chartPlatform = MutableStateFlow(ChartPlatform.ALL)
    val chartPlatform: StateFlow<ChartPlatform> = _chartPlatform.asStateFlow()

    private val _chartFromDays = MutableStateFlow(0)
    val chartFromDays: StateFlow<Int> = _chartFromDays.asStateFlow()

    private val _chartToDays = MutableStateFlow(7)
    val chartToDays: StateFlow<Int> = _chartToDays.asStateFlow()

    private val _chartsError = MutableStateFlow<String?>(null)
    val chartsError: StateFlow<String?> = _chartsError.asStateFlow()

    private val _isLoadingCharts = MutableStateFlow(false)
    val isLoadingCharts: StateFlow<Boolean> = _isLoadingCharts.asStateFlow()

    private val _waveRecommendations = MutableStateFlow<List<OnlineTrackResult>>(emptyList())
    val waveRecommendations: StateFlow<List<OnlineTrackResult>> = _waveRecommendations.asStateFlow()

    private val _waveSeedTracks = MutableStateFlow<List<TrackEntity>>(emptyList())
    val waveSeedTracks: StateFlow<List<TrackEntity>> = _waveSeedTracks.asStateFlow()

    private val waveHistoryPrefs by lazy {
        getApplication<Application>().getSharedPreferences("vibemusic_wave_history", Context.MODE_PRIVATE)
    }
    private val waveSessionKeys = HashSet<String>()
    @Volatile private var isMyWaveSessionActive = false
    @Volatile private var isExtendingWave = false
    private var waveBatchIndex = 0
    private var waveLaunchJob: kotlinx.coroutines.Job? = null

    private val _artistOnlineTracks = MutableStateFlow<List<OnlineTrackResult>>(emptyList())
    val artistOnlineTracks: StateFlow<List<OnlineTrackResult>> = _artistOnlineTracks.asStateFlow()

    private val _isLoadingArtistOnline = MutableStateFlow(false)
    val isLoadingArtistOnline: StateFlow<Boolean> = _isLoadingArtistOnline.asStateFlow()

    private val _travelPackStatus = MutableStateFlow<String?>(null)
    val travelPackStatus: StateFlow<String?> = _travelPackStatus.asStateFlow()

    private val _smartCacheSizeMb = MutableStateFlow(repository.smartCacheManager.getCacheSizeMb())
    val smartCacheSizeMb: StateFlow<Float> = _smartCacheSizeMb.asStateFlow()

    private val _statsSummary = MutableStateFlow(StatsSummary())
    val statsSummary: StateFlow<StatsSummary> = _statsSummary.asStateFlow()

    val ambientSoundEngine = AmbientSoundEngine(application, viewModelScope)

    private val _currentTrackTechInfo = MutableStateFlow<AudioTechInfo?>(null)
    val currentTrackTechInfo: StateFlow<AudioTechInfo?> = _currentTrackTechInfo.asStateFlow()

    private val _musicVideoState = MutableStateFlow(MusicVideoUiState())
    val musicVideoState: StateFlow<MusicVideoUiState> = _musicVideoState.asStateFlow()

    private val _selectedDiscoveryCategory = MutableStateFlow<DiscoveryCategory?>(null)
    val selectedDiscoveryCategory: StateFlow<DiscoveryCategory?> = _selectedDiscoveryCategory.asStateFlow()

    private val _discoveryTracks = MutableStateFlow<List<OnlineTrackResult>>(emptyList())
    val discoveryTracks: StateFlow<List<OnlineTrackResult>> = _discoveryTracks.asStateFlow()

    private val _isLoadingDiscovery = MutableStateFlow(false)
    val isLoadingDiscovery: StateFlow<Boolean> = _isLoadingDiscovery.asStateFlow()

    val accountState: StateFlow<SocialAccountState> = socialRepository.accountState
    val friends: StateFlow<List<FriendEntity>> = socialRepository.friends
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _cloudUserSearchResults = MutableStateFlow<List<FriendEntity>>(emptyList())
    val cloudUserSearchResults: StateFlow<List<FriendEntity>> = _cloudUserSearchResults.asStateFlow()

    private val _isSocialLoading = MutableStateFlow(false)
    val isSocialLoading: StateFlow<Boolean> = _isSocialLoading.asStateFlow()

    private val _isLibrarySyncing = MutableStateFlow(false)
    val isLibrarySyncing: StateFlow<Boolean> = _isLibrarySyncing.asStateFlow()
    private val _librarySyncStatus = MutableStateFlow<String?>(null)
    val librarySyncStatus: StateFlow<String?> = _librarySyncStatus.asStateFlow()
    private var autoSyncJob: Job? = null
    @Volatile
    private var notifyWhenSyncCompletes = false

    private val _socialError = MutableStateFlow<String?>(null)
    val socialError: StateFlow<String?> = _socialError.asStateFlow()

    private val _pendingConfirmationEmail = MutableStateFlow<String?>(null)
    val pendingConfirmationEmail: StateFlow<String?> = _pendingConfirmationEmail.asStateFlow()

    private val _pendingOtpIsLogin = MutableStateFlow(false)
    val pendingOtpIsLogin: StateFlow<Boolean> = _pendingOtpIsLogin.asStateFlow()

    private val _isVerifyingCommunityPublish = MutableStateFlow(false)
    val isVerifyingCommunityPublish: StateFlow<Boolean> = _isVerifyingCommunityPublish.asStateFlow()

    private val _communityPublishError = MutableStateFlow<String?>(null)
    val communityPublishError: StateFlow<String?> = _communityPublishError.asStateFlow()

    private val _pendingModerationTracks = MutableStateFlow<List<CommunityTrackEntity>>(emptyList())
    val pendingModerationTracks: StateFlow<List<CommunityTrackEntity>> = _pendingModerationTracks.asStateFlow()

    private val discoveryCache = mutableMapOf<DiscoveryCategory, List<OnlineTrackResult>>()
    private var discoveryJob: Job? = null

    private var videoResolveJob: Job? = null
    private var lastLoadedLyricsUri: String? = null

    val wifiTransferServer = WifiTransferServer(
        context = application,
        scope = viewModelScope,
        onTrackUploaded = { file ->
            repository.importLocalUploadedFile(file)
            _messages.tryEmit("Получено по Wi-Fi: ${file.nameWithoutExtension}")
        }
    )

    val vibeJamServer = VibeJamServer(
        scope = viewModelScope,
        tracksProvider = { allTracks.value },
        playbackProvider = { playbackState.value },
        onGuestAddToQueue = { track ->
            playerController.addToQueue(track)
            _messages.tryEmit("Vibe Jam: гость добавил «${track.title}»")
        }
    )

    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val messages: SharedFlow<String> = _messages.asSharedFlow()

    private var searchDebounceJob: Job? = null

    private val connectivityManager =
        application.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager

    private val networkCallback = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) {
            _isOnline.value = true
            if (_charts.value.isEmpty() && !_isLoadingCharts.value) {
                loadCharts()
            }
        }

        override fun onLost(network: Network) {
            _isOnline.value = checkNetworkOnline(getApplication())
        }
    }

    init {
        playerController.connect()
        runCatching {
            connectivityManager.registerDefaultNetworkCallback(networkCallback)
        }
        viewModelScope.launch {
            runCatching { repository.repairTruncatedDownloads() }
            runCatching { loadStats(365) }
            runCatching { repository.cleanAndDeduplicateLibrary() }
            if (_isOnline.value) {
                runCatching { repository.enrichMissingMetadata() }
            }
        }
        if (_isOnline.value) {
            loadCharts()
            val acc = accountState.value
            if (acc.isCloudAccount && acc.isCloudConfigured) {
                scheduleAutoSync(delayMs = 1_500L)
            }
        }
        viewModelScope.launch {
            var lastInspectedUri: String? = null
            playbackState.collect { st ->
                val cur = st.currentTrack
                if (cur != null && cur.uri != lastInspectedUri) {
                    lastInspectedUri = cur.uri
                    // Reset previous song's lyrics immediately so stale lyrics never bleed across tracks
                    val cachedOfflineLyrics = cur.lyrics?.takeIf { it.isNotBlank() && !it.equals("null", ignoreCase = true) }
                    _lyricsText.value = cachedOfflineLyrics
                    _translatedLyrics.value = emptyList()
                    lastLoadedLyricsUri = if (cachedOfflineLyrics != null) cur.uri else null
                    if (cachedOfflineLyrics == null && _isOnline.value && prefs.state.value.showPlayerLyricsPill) {
                        loadLyrics(cur)
                    }
                    viewModelScope.launch {
                        _currentTrackTechInfo.value = AudioTechInspector.inspect(getApplication(), cur)
                    }
                } else if (cur == null) {
                    lastInspectedUri = null
                    _currentTrackTechInfo.value = null
                    _lyricsText.value = null
                    _translatedLyrics.value = emptyList()
                    lastLoadedLyricsUri = null
                }
                bindVisualizer(st)
                if (isMyWaveSessionActive && _isOnline.value && !isExtendingWave &&
                    st.queue.isNotEmpty() && (st.queue.size - 1 - st.currentIndex) <= 3
                ) {
                    extendMyWaveQueue()
                }
            }
        }
        viewModelScope.launch {
            prefs.state.collect {
                bindVisualizer(playerController.uiState.value)
            }
        }
        VisualizerStudioStore.ensureLoaded(getApplication(), prefs.state.value.visualizerStyle)
        HomeLayoutStore.ensureLoaded(getApplication(), prefs.state.value.stylePreset)
        viewModelScope.launch {
            VisualizerStudioStore.config.collect {
                bindVisualizer(playerController.uiState.value)
            }
        }
    }

    private fun bindVisualizer(st: PlaybackUiState) {
        val prefsState = prefs.state.value
        val studioEnabled = VisualizerStudioStore.config.value.mode != VisualizerStudioMode.OFF
        AudioVisualizerEngine.bind(
            context = getApplication(),
            scope = viewModelScope,
            audioSessionId = 0,
            isPlaying = st.isPlaying,
            enabled = prefsState.visualizerStyle != VisualizerStyle.OFF ||
                studioEnabled ||
                prefsState.playerLayout == PlayerLayoutStyle.CUSTOM_HUD,
            waveformProvider = { _currentWaveform.value },
            progressFractionProvider = {
                val latest = playerController.uiState.value
                if (latest.durationMs > 0) latest.positionMs.toFloat() / latest.durationMs.toFloat() else 0f
            }
        )
    }

    override fun onCleared() {
        ambientSoundEngine.release()
        vibeJamServer.stop()
        wifiTransferServer.stop()
        runCatching { connectivityManager.unregisterNetworkCallback(networkCallback) }
        playerController.disconnect()
        super.onCleared()
    }

    fun scanDeviceMusic(silent: Boolean = false) {
        if (_isScanning.value) return
        viewModelScope.launch {
            _isScanning.value = true
            val count = runCatching { repository.scanDeviceMusic() }.getOrDefault(0)
            _isScanning.value = false
            if (!silent) {
                _messages.tryEmit("Найдено треков на устройстве: $count")
            }
            if (_isOnline.value) {
                runCatching { repository.enrichMissingMetadata() }
            }
        }
    }

    fun verifyLibraryFiles() {
        if (_isScanning.value) return
        viewModelScope.launch {
            _isScanning.value = true
            val report = runCatching { repository.verifyAndRepairLibraryFiles() }.getOrNull()
            _isScanning.value = false
            if (report == null) {
                _messages.tryEmit("Не удалось проверить файлы библиотеки")
                return@launch
            }
            val msg = when {
                report.demotedCount == 0 && report.missingLocalCount == 0 ->
                    "Все файлы на месте (проверено: ${report.healthyCount})"
                else -> buildString {
                    append("Проверено: ${report.healthyCount}")
                    if (report.demotedCount > 0) {
                        append(" • переведено в облако для повторной загрузки: ${report.demotedCount}")
                    }
                    if (report.missingLocalCount > 0) {
                        append(" • не найдено локальных файлов: ${report.missingLocalCount}")
                    }
                }
            }
            _messages.tryEmit(msg)
        }
    }

    fun enrichMetadata(forceRefresh: Boolean = true) {
        if (!_isOnline.value) {
            _messages.tryEmit("Нужен интернет для поиска обложек и авторов.")
            return
        }
        viewModelScope.launch {
            _messages.tryEmit("Точно подбираю обложки и авторов (YouTube Music + длительность)...")
            val updated = runCatching { repository.enrichMissingMetadata(forceRefresh) }.getOrDefault(0)
            _messages.tryEmit("Обновлено треков: $updated")
        }
    }

    private fun syncedTrackToOnlineResult(track: TrackEntity): OnlineTrackResult? {
        if (track.source != TrackSource.SYNCED) return null
        val provider = track.remoteProvider.trim().lowercase()
        val remoteId = track.remoteId?.trim().orEmpty()
        if (remoteId.isBlank()) return null

        val videoId = when (provider) {
            "youtube", "youtube_music" -> remoteId.takeIf {
                Regex("^[A-Za-z0-9_-]{11}$").matches(it)
            }
            "itunes" -> if (remoteId.startsWith("itunes_")) remoteId else "itunes_$remoteId"
            "apple_music" -> remoteId
            else -> null
        } ?: return null

        return OnlineTrackResult(
            videoId = videoId,
            title = track.title,
            artist = track.artist,
            album = track.album,
            durationMs = track.durationMs,
            thumbnailUrl = track.artworkUri.orEmpty(),
            provider = provider
        )
    }

    fun playTracks(tracks: List<TrackEntity>, startIndex: Int = 0) {
        isMyWaveSessionActive = false
        val requested = tracks.getOrNull(startIndex)
        if (requested?.source == TrackSource.SYNCED) {
            viewModelScope.launch {
                val resolved = repository.resolvePlayableTracks(tracks)
                val exactOfflineIdx = resolved.indexOfFirst { it.first == startIndex }
                if (exactOfflineIdx >= 0) {
                    playerController.playQueue(resolved.map { it.second }, exactOfflineIdx)
                    return@launch
                }
                if (!_isOnline.value) {
                    val playableOriginalIndices = resolved.map { it.first }.toSet()
                    val fallbackOrigIdx = com.vibemusic.app.player.MixedQueueNavigator.nextIndex(
                        queue = tracks,
                        currentIndex = startIndex,
                        repeatMode = com.vibemusic.app.player.MixedRepeatMode.ALL
                    ) { candidate ->
                        val idx = tracks.indexOf(candidate)
                        idx in playableOriginalIndices
                    }
                    val fallbackResolvedIdx = fallbackOrigIdx?.let { orig ->
                        resolved.indexOfFirst { it.first == orig }
                    } ?: -1
                    if (fallbackResolvedIdx >= 0) {
                        playerController.playQueue(resolved.map { it.second }, fallbackResolvedIdx)
                        _messages.tryEmit("Нет сети: «${requested.title}» в облаке, запущен следующий скачанный трек")
                        return@launch
                    }
                    _messages.tryEmit("Нет интернета: скачайте треки на устройство для офлайн-прослушивания")
                    return@launch
                }
                val online = TrackSearchMatchValidator.toOnlineTrackResult(requested)
                playOnlineTrack(online)
            }
            return
        }
        viewModelScope.launch {
            val resolved = repository.resolvePlayableTracks(tracks)
            if (resolved.isEmpty()) {
                val firstSynced = tracks.firstOrNull { it.source == TrackSource.SYNCED }
                if (firstSynced != null && _isOnline.value) {
                    playOnlineTrack(TrackSearchMatchValidator.toOnlineTrackResult(firstSynced))
                    return@launch
                }
                _messages.tryEmit("Эти треки ещё не загружены на это устройство")
                return@launch
            }
            val resolvedStart = resolved.indexOfFirst { it.first >= startIndex }.takeIf { it >= 0 } ?: 0
            playerController.playQueue(resolved.map { it.second }, resolvedStart)
        }
    }

    fun playNext(track: TrackEntity) {
        viewModelScope.launch {
            val playable = repository.resolvePlayableTracks(listOf(track)).firstOrNull()?.second
            if (playable != null) {
                playerController.playNext(playable)
                _messages.tryEmit("«" + playable.title + "» будет следующим")
                return@launch
            }
            if (track.source == TrackSource.SYNCED && _isOnline.value) {
                val online = TrackSearchMatchValidator.toOnlineTrackResult(track)
                repository.resolveStreamUrl(online)
                    .onSuccess { streamUrl ->
                        val tempTrack = track.copy(
                            id = 0L,
                            uri = streamUrl,
                            filePath = "",
                            source = TrackSource.LOCAL,
                            remoteId = online.videoId,
                            remoteProvider = online.provider
                        )
                        playerController.playNext(tempTrack)
                        _messages.tryEmit("«" + tempTrack.title + "» будет следующим")
                    }
                    .onFailure {
                        _messages.tryEmit("Не удалось подготовить поток для «${track.title}»")
                    }
                return@launch
            }
            _messages.tryEmit("Сначала скачайте этот трек на устройство")
        }
    }

    fun addToQueue(track: TrackEntity) {
        viewModelScope.launch {
            val playable = repository.resolvePlayableTracks(listOf(track)).firstOrNull()?.second
            if (playable != null) {
                playerController.addToQueue(playable)
                _messages.tryEmit("Добавлено в очередь: " + playable.title)
                return@launch
            }
            if (track.source == TrackSource.SYNCED && _isOnline.value) {
                val online = TrackSearchMatchValidator.toOnlineTrackResult(track)
                repository.resolveStreamUrl(online)
                    .onSuccess { streamUrl ->
                        val tempTrack = track.copy(
                            id = 0L,
                            uri = streamUrl,
                            filePath = "",
                            source = TrackSource.LOCAL,
                            remoteId = online.videoId,
                            remoteProvider = online.provider
                        )
                        playerController.addToQueue(tempTrack)
                        _messages.tryEmit("Добавлено в очередь: " + tempTrack.title)
                    }
                    .onFailure {
                        _messages.tryEmit("Не удалось подготовить поток для «${track.title}»")
                    }
                return@launch
            }
            _messages.tryEmit("Сначала скачайте этот трек на устройство")
        }
    }

    fun toggleFavorite(track: TrackEntity) {
        viewModelScope.launch {
            val existing = allTracks.value.firstOrNull { t ->
                (track.id > 0L && t.id == track.id) ||
                    t.uri == track.uri ||
                    (!track.remoteId.isNullOrBlank() && t.remoteId == track.remoteId) ||
                    (TrackMetadataCleaner.coreTitleKey(t.title, t.artist) == TrackMetadataCleaner.coreTitleKey(track.title, track.artist) &&
                        TrackMetadataCleaner.artistsMatch(t.artist, track.artist))
            }
            if (existing != null) {
                repository.toggleFavorite(existing)
                scheduleAutoSync()
                return@launch
            }

            // Online track not yet in Room DB: auto-download & mark as Favorite in 1 tap!
            if (!_isOnline.value) {
                _messages.tryEmit("Нужен интернет, чтобы сохранить онлайн-трек в «Любимые»")
                return@launch
            }
            _messages.tryEmit("Сохраняю в «Любимые» офлайн: ${track.title}...")
            val remoteItem = if (!track.remoteId.isNullOrBlank()) {
                val inferredProvider = track.remoteProvider.takeIf { it.isNotBlank() } ?: when {
                    track.remoteId.startsWith("itunes_") -> "itunes"
                    Regex("^[A-Za-z0-9_-]{11}$").matches(track.remoteId) -> "youtube"
                    else -> ""
                }
                OnlineTrackResult(
                    videoId = track.remoteId,
                    title = track.title,
                    artist = track.artist,
                    album = track.album,
                    durationMs = track.durationMs,
                    thumbnailUrl = track.artworkUri.orEmpty(),
                    fallbackPreviewUrl = if (track.uri.startsWith("http")) track.uri else "",
                    provider = inferredProvider
                )
            } else {
                repository.searchOnline("${track.artist} - ${track.title}").getOrNull()?.firstOrNull()
            }
            if (remoteItem != null) {
                val format = prefs.state.value.audioFormat
                _downloadProgress.value = _downloadProgress.value + (remoteItem.videoId to 0.02f)
                repository.downloadOnlineTrack(remoteItem, format) { p ->
                    _downloadProgress.value = _downloadProgress.value + (remoteItem.videoId to p)
                }.onSuccess { saved ->
                    _downloadProgress.value = _downloadProgress.value - remoteItem.videoId
                    repository.setFavorite(saved.id, true)
                    scheduleAutoSync()
                    _messages.tryEmit("В «Любимых» и скачано: ${saved.title}")
                }.onFailure {
                    _downloadProgress.value = _downloadProgress.value - remoteItem.videoId
                    _messages.tryEmit("Не удалось сохранить «${track.title}»")
                }
            } else {
                _messages.tryEmit("Не удалось найти источник для «${track.title}»")
            }
        }
    }

    fun markAllAsFavorites() {
        viewModelScope.launch {
            repository.markAllAsFavorites()
            scheduleAutoSync()
            _messages.tryEmit("Все треки добавлены в «Любимые»")
        }
    }

    fun downloadLibraryTrack(track: TrackEntity) {
        if (!_isOnline.value) {
            _messages.tryEmit("Нужен интернет для скачивания трека.")
            return
        }
        val key = TrackSearchMatchValidator.downloadProgressKey(track)
        if (_downloadProgress.value.containsKey(key)) return
        viewModelScope.launch {
            _downloadProgress.value = _downloadProgress.value + (key to 0.01f)
            val format = prefs.state.value.audioFormat
            repository.downloadLibraryTrack(track, format) { progress ->
                _downloadProgress.value = _downloadProgress.value + (key to progress)
            }.onSuccess { saved ->
                _downloadProgress.value = _downloadProgress.value - key
                _messages.tryEmit("Скачано для офлайна: ${saved.title}")
            }.onFailure { err ->
                _downloadProgress.value = _downloadProgress.value - key
                _messages.tryEmit("Не удалось скачать «${track.title}»: ${err.localizedMessage ?: "ошибка"}")
            }
        }
    }

    fun downloadAllTracks(tracks: List<TrackEntity>) {
        if (!_isOnline.value) {
            _messages.tryEmit("Нужен интернет для скачивания треков.")
            return
        }
        val toDownload = tracks.filter {
            !TrackSearchMatchValidator.isOfflinePlayable(it) { path -> File(path).exists() }
        }
        if (toDownload.isEmpty()) {
            _messages.tryEmit("Все треки из этого списка уже скачаны!")
            return
        }
        if (_importStatus.value != null) return
        viewModelScope.launch {
            val format = prefs.state.value.audioFormat
            var count = 0
            toDownload.forEachIndexed { idx, track ->
                _importStatus.value = "Скачивание ${idx + 1}/${toDownload.size}: ${track.title}"
                val key = TrackSearchMatchValidator.downloadProgressKey(track)
                _downloadProgress.value = _downloadProgress.value + (key to 0.01f)
                repository.downloadLibraryTrack(track, format) { progress ->
                    _downloadProgress.value = _downloadProgress.value + (key to progress)
                }.onSuccess { saved ->
                    _downloadProgress.value = _downloadProgress.value - key
                    if (track.isFavorite && !saved.isFavorite) {
                        repository.setFavorite(saved.id, true)
                    }
                    count++
                }.onFailure {
                    _downloadProgress.value = _downloadProgress.value - key
                }
            }
            _importStatus.value = null
            _messages.tryEmit("Скачано треков: $count из ${toDownload.size}")
        }
    }

    fun deleteTrack(track: TrackEntity) {
        viewModelScope.launch {
            repository.hideOrDeleteTrack(track)
            _messages.tryEmit("Скрыто: ${track.title}")
        }
    }

    fun deleteTrackFromDevice(track: TrackEntity) {
        viewModelScope.launch {
            val deleted = repository.deleteFromDevice(track)
            if (deleted) {
                _messages.tryEmit("Удалено с устройства: ${track.title}")
            } else {
                _messages.tryEmit("Убрано из медиатеки: ${track.title}")
            }
        }
    }

    private fun loadPersistedWaveHistory(): MutableList<String> {
        val raw = waveHistoryPrefs.getString("keys", "").orEmpty()
        return if (raw.isBlank()) mutableListOf() else raw.lines().filter { it.isNotBlank() }.toMutableList()
    }

    private fun recordWaveHistory(items: List<Pair<String, String>>) {
        if (items.isEmpty()) return
        val history = loadPersistedWaveHistory()
        items.forEach { (vid, key) ->
            if (vid.isNotBlank()) {
                waveSessionKeys.add(vid)
                history.add(vid)
            }
            if (key.isNotBlank()) {
                waveSessionKeys.add(key)
                history.add(key)
            }
        }
        val trimmed = WaveFilterPolicy.trimHistory(history.distinct())
        waveHistoryPrefs.edit().putString("keys", trimmed.joinToString("\n")).apply()
    }

    private fun resetHalfWaveHistory() {
        val history = loadPersistedWaveHistory()
        val kept = history.takeLast((history.size / 2).coerceAtLeast(0))
        waveHistoryPrefs.edit().putString("keys", kept.joinToString("\n")).apply()
    }

    fun setWaveSeedTracks(tracks: List<TrackEntity>) {
        _waveSeedTracks.value = tracks.distinctBy { it.id.takeIf { id -> id > 0 } ?: it.uri.hashCode().toLong() }
        waveBatchIndex = 0
        loadWaveRecommendations()
    }

    fun clearWaveSeedTracks() {
        _waveSeedTracks.value = emptyList()
        waveBatchIndex = 0
        loadWaveRecommendations()
    }

    fun startWaveFromTrack(track: TrackEntity) {
        _waveSeedTracks.value = listOf(track)
        waveBatchIndex = 0
        playMyWave()
    }

    fun playMyWave() {
        val tracks = allTracks.value
        val seeds = _waveSeedTracks.value
        if (_isOnline.value) {
            val wState = prefs.state.value
            waveLaunchJob?.cancel()
            waveBatchIndex = 0
            waveSessionKeys.clear()
            isMyWaveSessionActive = false
            waveLaunchJob = viewModelScope.launch {
                _messages.tryEmit(
                    if (seeds.isNotEmpty()) "Подбираю волну по выбранным трекам..."
                    else "Подбираю вашу бесконечную волну..."
                )
                val history = loadPersistedWaveHistory().toSet()
                var exclude = history + waveSessionKeys
                var recs = runCatching {
                    repository.fetchOnlineWaveRecommendations(
                        tracks = tracks,
                        mood = wState.waveMood,
                        character = wState.waveCharacter,
                        language = wState.waveLanguage,
                        seedTracks = seeds,
                        excludeKeys = exclude,
                        batchIndex = waveBatchIndex
                    )
                }.getOrDefault(emptyList())

                if (recs.isEmpty() && history.isNotEmpty()) {
                    resetHalfWaveHistory()
                    exclude = loadPersistedWaveHistory().toSet()
                    recs = runCatching {
                        repository.fetchOnlineWaveRecommendations(
                            tracks = tracks,
                            mood = wState.waveMood,
                            character = wState.waveCharacter,
                            language = wState.waveLanguage,
                            seedTracks = seeds,
                            excludeKeys = exclude,
                            batchIndex = ++waveBatchIndex
                        )
                    }.getOrDefault(emptyList())
                }

                if (recs.isNotEmpty()) {
                    _waveRecommendations.value = recs
                    val startedTracks = mutableListOf<TrackEntity>()
                    val historyPairs = mutableListOf<Pair<String, String>>()
                    var queueStarted = false

                    for (chunk in recs.take(16).chunked(4)) {
                        val resolved = chunk.map { item ->
                            async {
                                val streamUrl = runCatching { repository.resolveStreamUrl(item).getOrNull() }.getOrNull()
                                if (!streamUrl.isNullOrBlank()) {
                                    Triple(
                                        item,
                                        WaveFilterPolicy.canonicalKey(item.artist, item.title),
                                        TrackEntity(
                                            id = 0L,
                                            title = item.title,
                                            artist = item.artist,
                                            album = item.album,
                                            durationMs = item.durationMs,
                                            uri = streamUrl,
                                            artworkUri = item.thumbnailUrl,
                                            remoteId = item.videoId
                                        )
                                    )
                                } else null
                            }
                        }.awaitAll().filterNotNull()

                        if (resolved.isEmpty()) continue
                        resolved.forEach { (item, key, entity) ->
                            historyPairs.add(item.videoId to key)
                            if (!queueStarted) {
                                startedTracks.add(entity)
                            } else {
                                playerController.addToQueue(entity)
                            }
                        }
                        if (!queueStarted && startedTracks.size >= 2) {
                            playerController.ensureNotRepeatOne()
                            playerController.playQueue(startedTracks.toList(), 0)
                            isMyWaveSessionActive = true
                            queueStarted = true
                            _messages.tryEmit("Моя волна запущена • новые треки будут добавляться автоматически")
                        }
                    }

                    if (!queueStarted && startedTracks.isNotEmpty()) {
                        playerController.ensureNotRepeatOne()
                        playerController.playQueue(startedTracks.toList(), 0)
                        isMyWaveSessionActive = true
                        queueStarted = true
                        _messages.tryEmit("Моя волна запущена")
                    }

                    if (queueStarted) {
                        recordWaveHistory(historyPairs)
                        waveBatchIndex++
                        if (playerController.uiState.value.queue.size <= 4) {
                            extendMyWaveQueue()
                        }
                        return@launch
                    }
                }

                // Fallback to offline smart wave if online resolution returned nothing
                if (tracks.isNotEmpty()) {
                    val wave = repository.generateSmartWave(
                        tracks = tracks,
                        mood = wState.waveMood,
                        character = wState.waveCharacter,
                        language = wState.waveLanguage
                    )
                    playerController.ensureNotRepeatOne()
                    playerController.playQueue(wave, 0)
                    _messages.tryEmit("Моя волна (офлайн): ${wave.size} треков")
                } else {
                    _messages.tryEmit("Не удалось подобрать волну. Попробуйте поиск треков.")
                }
            }
        } else {
            if (tracks.isEmpty()) {
                _messages.tryEmit("Нет сети и медиатека пуста. Скачайте треки заранее.")
                return
            }
            val wState = prefs.state.value
            val wave = repository.generateSmartWave(
                tracks = tracks,
                mood = wState.waveMood,
                character = wState.waveCharacter,
                language = wState.waveLanguage
            )
            playerController.ensureNotRepeatOne()
            playerController.playQueue(wave, 0)
            _messages.tryEmit("Моя волна (офлайн): ${wave.size} треков по вашему вкусу")
        }
    }

    private fun extendMyWaveQueue() {
        if (isExtendingWave || !isMyWaveSessionActive || !_isOnline.value) return
        isExtendingWave = true
        val tracks = allTracks.value
        val seeds = _waveSeedTracks.value
        val wState = prefs.state.value
        viewModelScope.launch {
            try {
                val history = loadPersistedWaveHistory().toSet()
                var exclude = history + waveSessionKeys
                var recs = runCatching {
                    repository.fetchOnlineWaveRecommendations(
                        tracks = tracks,
                        mood = wState.waveMood,
                        character = wState.waveCharacter,
                        language = wState.waveLanguage,
                        seedTracks = seeds,
                        excludeKeys = exclude,
                        batchIndex = waveBatchIndex++
                    )
                }.getOrDefault(emptyList())

                if (recs.isEmpty() && history.isNotEmpty()) {
                    resetHalfWaveHistory()
                    exclude = loadPersistedWaveHistory().toSet() + waveSessionKeys
                    recs = runCatching {
                        repository.fetchOnlineWaveRecommendations(
                            tracks = tracks,
                            mood = wState.waveMood,
                            character = wState.waveCharacter,
                            language = wState.waveLanguage,
                            seedTracks = seeds,
                            excludeKeys = exclude,
                            batchIndex = waveBatchIndex++
                        )
                    }.getOrDefault(emptyList())
                }

                val historyPairs = mutableListOf<Pair<String, String>>()
                val resolved = recs.take(10).map { item ->
                    async {
                        val url = runCatching { repository.resolveStreamUrl(item).getOrNull() }.getOrNull()
                        if (!url.isNullOrBlank()) {
                            Triple(
                                item,
                                WaveFilterPolicy.canonicalKey(item.artist, item.title),
                                TrackEntity(
                                    id = 0L,
                                    title = item.title,
                                    artist = item.artist,
                                    album = item.album,
                                    durationMs = item.durationMs,
                                    uri = url,
                                    artworkUri = item.thumbnailUrl,
                                    remoteId = item.videoId
                                )
                            )
                        } else null
                    }
                }.awaitAll().filterNotNull()

                if (isMyWaveSessionActive) {
                    resolved.forEach { (item, key, entity) ->
                        playerController.addToQueue(entity)
                        historyPairs.add(item.videoId to key)
                    }
                    recordWaveHistory(historyPairs)
                    if (recs.isNotEmpty()) {
                        _waveRecommendations.value = recs
                    }
                }
            } finally {
                isExtendingWave = false
            }
        }
    }

    fun loadWaveRecommendations() {
        if (!_isOnline.value) return
        val wState = prefs.state.value
        val seeds = _waveSeedTracks.value
        val exclude = loadPersistedWaveHistory().toSet() + waveSessionKeys
        viewModelScope.launch {
            val recs = runCatching {
                repository.fetchOnlineWaveRecommendations(
                    tracks = allTracks.value,
                    mood = wState.waveMood,
                    character = wState.waveCharacter,
                    language = wState.waveLanguage,
                    seedTracks = seeds,
                    excludeKeys = exclude,
                    batchIndex = waveBatchIndex
                )
            }.getOrDefault(emptyList())
            _waveRecommendations.value = recs
        }
    }

    fun setWaveFilters(mood: WaveMood, character: WaveCharacter, language: WaveLanguage) {
        prefs.setWaveFilters(mood, character, language)
        loadWaveRecommendations()
    }

    fun dislikeWaveItem(item: OnlineTrackResult) {
        _waveRecommendations.value = _waveRecommendations.value.filterNot { it.videoId == item.videoId }
        _messages.tryEmit("Скрыто из волны: ${item.title}")
    }

    fun loadCharts(
        region: ChartRegion = _chartRegion.value,
        platform: ChartPlatform = _chartPlatform.value,
        fromDays: Int = _chartFromDays.value,
        toDays: Int = _chartToDays.value
    ) {
        _chartRegion.value = region
        _chartPlatform.value = platform
        _chartFromDays.value = fromDays.coerceIn(0, 3650)
        _chartToDays.value = toDays.coerceIn(_chartFromDays.value, 3650)
        if (platform == ChartPlatform.COMMUNITY) {
            _isLoadingCharts.value = false
            _chartsError.value = null
            _charts.value = emptyList()
            return
        }
        if (!_isOnline.value) return
        viewModelScope.launch {
            _isLoadingCharts.value = true
            _chartsError.value = null
            _charts.value = emptyList()
            repository.fetchAggregatedCharts(_chartRegion.value, _chartPlatform.value, _chartFromDays.value, _chartToDays.value)
                .onSuccess { _charts.value = it }
                .onFailure { _chartsError.value = it.localizedMessage ?: "Не удалось загрузить чарт" }
            _isLoadingCharts.value = false
        }
    }

    fun playChartTrack(item: AggregatedChartTrack) {
        isMyWaveSessionActive = false
        viewModelScope.launch {
            // 1. Check offline library first
            val local = allTracks.value.firstOrNull {
                TrackAvailabilityPolicy.isAvailableOffline(it) &&
                    TrackMetadataCleaner.coreTitleKey(it.title) == TrackMetadataCleaner.coreTitleKey(item.title) &&
                    TrackMetadataCleaner.artistsMatch(it.artist, item.artist)
            }
            if (local != null) {
                playerController.playQueue(listOf(local), 0)
                return@launch
            }

            _messages.tryEmit("Ищу трек: ${item.title}...")
            val primaryArtist = item.artist.substringBefore(",").substringBefore("&").trim()
            val cleanTitle = item.title
                .replace(Regex("""\((?:feat\.|ft\.|with)[^)]*\)""", RegexOption.IGNORE_CASE), "")
                .replace(Regex("""-\s*Remastered.*""", RegexOption.IGNORE_CASE), "")
                .trim()
            val rawQuery = "${item.artist} - ${item.title}"
            val primaryQuery = "$primaryArtist - $cleanTitle".trim()

            val primaryCandidates = repository.searchOnline(rawQuery).getOrNull().orEmpty()
            val altCandidates = if (primaryQuery.isNotBlank() && !primaryQuery.equals(rawQuery, ignoreCase = true) &&
                primaryCandidates.none { it.durationMs == 0L || it.durationMs >= 75_000L }
            ) {
                repository.searchOnline(primaryQuery).getOrNull().orEmpty()
            } else {
                emptyList()
            }
            val ordered = (primaryCandidates + altCandidates)
                .distinctBy { it.videoId }
                .sortedByDescending { if (it.durationMs == 0L || it.durationMs >= 75_000L) 1 else 0 }

            for (cand in ordered.take(3)) {
                val cachedUri = repository.smartCacheManager.getCachedUri(cand.videoId)
                val resolvedUrl = cachedUri ?: repository.resolveStreamUrl(cand).getOrNull()
                if (!resolvedUrl.isNullOrBlank()) {
                    val tempTrack = TrackEntity(
                        id = 0L,
                        title = cand.title.ifBlank { item.title },
                        artist = cand.artist.ifBlank { item.artist },
                        album = cand.album,
                        durationMs = cand.durationMs,
                        uri = resolvedUrl,
                        artworkUri = cand.thumbnailUrl.ifBlank { item.artworkUrl },
                        remoteId = cand.videoId
                    )
                    playerController.playQueue(listOf(tempTrack), 0)
                    return@launch
                }
            }
            _messages.tryEmit("Не удалось запустить поток для «${item.title}»")
        }
    }

    private fun chartKey(item: AggregatedChartTrack): String =
        "${item.artist.lowercase().trim()}|${item.title.lowercase().trim()}"

    fun downloadChartTrack(item: AggregatedChartTrack) {
        val key = chartKey(item)
        if (_downloadingChartKeys.value.contains(key)) return
        viewModelScope.launch {
            _downloadingChartKeys.value = _downloadingChartKeys.value + key
            try {
                val query = "${item.artist} - ${item.title}"
                val primaryArtist = item.artist.substringBefore(",").trim()
                val primaryList = repository.searchOnline(query).getOrNull().orEmpty()
                val altList = if (primaryList.none { it.durationMs == 0L || it.durationMs >= 75_000L } &&
                    primaryArtist.isNotBlank() && primaryArtist != item.artist
                ) {
                    repository.searchOnline("$primaryArtist - ${item.title}").getOrNull().orEmpty()
                } else emptyList()
                val combined = primaryList + altList
                val res = combined.firstOrNull { it.durationMs == 0L || it.durationMs >= 75_000L } ?: combined.firstOrNull()
                if (res != null) {
                    performDownload(res)
                } else {
                    _messages.tryEmit("Не удалось найти «${item.title}» для скачивания")
                }
            } finally {
                _downloadingChartKeys.value = _downloadingChartKeys.value - key
            }
        }
    }

    fun downloadPlayingTrack(track: TrackEntity) {
        val uriKey = track.uri
        if (_downloadingPlayingUris.value.contains(uriKey)) return
        viewModelScope.launch {
            _downloadingPlayingUris.value = _downloadingPlayingUris.value + uriKey
            try {
                if (track.id > 0L) {
                    val format = prefs.state.value.audioFormat
                    val key = TrackSearchMatchValidator.downloadProgressKey(track)
                    _downloadProgress.value = _downloadProgress.value + (key to 0.01f)
                    repository.downloadLibraryTrack(track, format) { progress ->
                        _downloadProgress.value = _downloadProgress.value + (key to progress)
                    }.onSuccess { saved ->
                        _downloadProgress.value = _downloadProgress.value - key
                        _messages.tryEmit("Скачано для офлайна: ${saved.title}")
                    }.onFailure { err ->
                        _downloadProgress.value = _downloadProgress.value - key
                        _messages.tryEmit("Не удалось скачать «${track.title}»: ${err.localizedMessage ?: "ошибка"}")
                    }
                    return@launch
                }
                val remoteId = track.remoteId
                if (!remoteId.isNullOrBlank()) {
                    performDownload(TrackSearchMatchValidator.toOnlineTrackResult(track))
                    return@launch
                }
                val primaryArtist = track.artist.substringBefore(",").trim()
                val candidates = repository.searchOnline("${track.artist} - ${track.title}").getOrNull().orEmpty()
                    .ifEmpty {
                        if (primaryArtist.isNotBlank() && primaryArtist != track.artist) {
                            repository.searchOnline("$primaryArtist - ${track.title}").getOrNull().orEmpty()
                        } else emptyList()
                    }
                val found = TrackSearchMatchValidator.pickBestStrictMatch(
                    candidates = candidates,
                    targetTitle = track.title,
                    targetArtist = track.artist,
                    targetDurationMs = track.durationMs
                )
                if (found != null) {
                    performDownload(found)
                } else {
                    _messages.tryEmit("Не удалось найти точное совпадение для скачивания")
                }
            } finally {
                _downloadingPlayingUris.value = _downloadingPlayingUris.value - uriKey
            }
        }
    }

    fun updateOnlineQuery(q: String) {
        _onlineQuery.value = q
        searchDebounceJob?.cancel()
        val trimmed = q.trim()
        if (trimmed.length >= 2) {
            searchDebounceJob = viewModelScope.launch {
                delay(280L)
                searchOnline(trimmed, saveToHistory = false)
            }
        } else if (trimmed.isEmpty()) {
            _onlineResults.value = emptyList()
            _onlineError.value = null
        }
    }

    fun commitSearchHistory(query: String = _onlineQuery.value) {
        val trimmed = query.trim()
        if (trimmed.length >= 2) {
            prefs.addSearchHistory(trimmed)
        }
    }

    fun searchOnline(query: String = _onlineQuery.value, saveToHistory: Boolean = true) {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return
        if (saveToHistory) {
            prefs.addSearchHistory(trimmed)
        }
        if (!_isOnline.value) {
            _onlineError.value = "Нет подключения к интернету. Вы можете слушать скачанные треки офлайн."
            return
        }
        viewModelScope.launch {
            _isSearchingOnline.value = true
            _onlineError.value = null
            repository.searchOnline(trimmed)
                .onSuccess { list ->
                    _onlineResults.value = list
                    if (list.isEmpty()) {
                        _onlineError.value = "Ничего не найдено по запросу «$trimmed»"
                    }
                }
                .onFailure { err ->
                    _onlineError.value = "Ошибка поиска (возможно, источник недоступен в вашей сети): ${err.localizedMessage ?: "нет ответа"}"
                }
            _isSearchingOnline.value = false
        }
    }

    fun clearSearchHistory() = prefs.clearSearchHistory()

    fun searchByVoiceOrLyrics(spokenText: String) {
        val clean = spokenText.trim()
        if (clean.isBlank()) return
        _onlineQuery.value = clean
        prefs.addSearchHistory(clean)
        viewModelScope.launch {
            _isSearchingOnline.value = true
            _onlineError.value = null
            val byLyric = if (_isOnline.value) repository.findSongByLyricSnippet(clean) else null
            val effectiveQuery = byLyric ?: clean
            if (byLyric != null) {
                _onlineQuery.value = byLyric
                _messages.tryEmit("Найдено по строчке: $byLyric")
            }
            repository.searchOnline(effectiveQuery)
                .onSuccess { _onlineResults.value = it }
                .onFailure { _onlineError.value = "Не удалось найти по запросу «$effectiveQuery»" }
            _isSearchingOnline.value = false
        }
    }

    fun loadStats(days: Int) {
        viewModelScope.launch {
            _statsSummary.value = repository.computeStatsSummary(days)
        }
    }

    fun downloadOnlineTrack(item: OnlineTrackResult) {
        if (_downloadProgress.value.containsKey(item.videoId)) return
        viewModelScope.launch {
            performDownload(item)
        }
    }

    /** Download a cloud-synced catalog entry to this device, preserving its provider identity. */
    fun downloadSyncedTrack(track: TrackEntity) {
        val item = syncedTrackToOnlineResult(track)
        if (item == null) {
            _messages.tryEmit("Для «${track.title}» не удалось восстановить исходный источник")
            return
        }
        viewModelScope.launch { performDownload(item) }
    }

    private suspend fun performDownload(item: OnlineTrackResult) {
        if (_downloadProgress.value.containsKey(item.videoId)) return
        _downloadProgress.value = _downloadProgress.value + (item.videoId to 0.01f)
        val format = prefs.state.value.audioFormat
        repository.downloadOnlineTrack(item, format) { progress ->
            _downloadProgress.value = _downloadProgress.value + (item.videoId to progress)
        }.onSuccess { saved ->
            _downloadProgress.value = _downloadProgress.value - item.videoId
            _messages.tryEmit("Скачано для офлайна: ${saved.title}")
        }.onFailure { err ->
            _downloadProgress.value = _downloadProgress.value - item.videoId
            _messages.tryEmit("Не удалось скачать «${item.title}»: ${err.localizedMessage ?: "ошибка"}")
        }
    }

    fun playOnlineTrack(item: OnlineTrackResult) {
        isMyWaveSessionActive = false
        viewModelScope.launch {
            // 1. Offline library track match (NEVER match metadata-only TrackSource.SYNCED or missing files!)
            val bareItemId = item.videoId.removePrefix("itunes_").removePrefix("sc_")
            val local = allTracks.value.firstOrNull { cand ->
                if (!TrackAvailabilityPolicy.isAvailableOffline(cand)) {
                    false
                } else {
                    val sameRemote = !cand.remoteId.isNullOrBlank() &&
                        (cand.remoteId == item.videoId ||
                            (bareItemId.isNotBlank() && cand.remoteId == bareItemId &&
                                (item.provider.isBlank() || cand.remoteProvider.equals(item.provider, ignoreCase = true))))
                    val sameTitleArtist = TrackMetadataCleaner.coreTitleKey(cand.title, cand.artist) ==
                        TrackMetadataCleaner.coreTitleKey(item.title, item.artist) &&
                        TrackMetadataCleaner.artistsMatch(cand.artist, item.artist) &&
                        (item.durationMs <= 15_000L || cand.durationMs <= 15_000L ||
                            kotlin.math.abs(cand.durationMs - item.durationMs) <= 15_000L)
                    sameRemote || sameTitleArtist
                }
            }
            if (local != null) {
                playerController.playQueue(listOf(local), 0)
                return@launch
            }
            // 2. Smart Cache hit (plays offline!)
            val cachedUri = repository.smartCacheManager.getCachedUri(item.videoId)
            if (cachedUri != null) {
                val cachedTrack = TrackEntity(
                    id = 0L,
                    title = item.title,
                    artist = item.artist,
                    album = item.album,
                    durationMs = item.durationMs,
                    uri = cachedUri,
                    artworkUri = item.thumbnailUrl,
                    remoteId = item.videoId,
                    remoteProvider = item.provider
                )
                playerController.playQueue(listOf(cachedTrack), 0)
                return@launch
            }
            if (!_isOnline.value) {
                _messages.tryEmit("Нет сети. Скачайте трек заранее для офлайна.")
                return@launch
            }
            _messages.tryEmit("Загрузка потока: ${item.title}...")
            repository.resolveStreamUrl(item)
                .onSuccess { streamUrl ->
                    val tempTrack = TrackEntity(
                        id = 0L,
                        title = item.title,
                        artist = item.artist,
                        album = item.album,
                        durationMs = item.durationMs,
                        uri = streamUrl,
                        artworkUri = item.thumbnailUrl,
                        remoteId = item.videoId,
                        remoteProvider = item.provider
                    )
                    playerController.playQueue(listOf(tempTrack), 0)
                    if (prefs.state.value.smartCacheEnabled) {
                        viewModelScope.launch {
                            repository.smartCacheManager.cacheStreamIfEligible(
                                remoteId = item.videoId,
                                streamUrl = streamUrl,
                                limitMb = prefs.state.value.smartCacheLimitMb
                            )
                            _smartCacheSizeMb.value = repository.smartCacheManager.getCacheSizeMb()
                        }
                    }
                }
                .onFailure { error ->
                    val reason = error.localizedMessage?.takeIf { it.isNotBlank() }
                    _messages.tryEmit(
                        if (item.provider == "youtube" || item.provider == "youtube_music") {
                            "Не удалось воспроизвести «${item.title}» внутри VibeMusic: YouTube не предоставил доступный аудиопоток. Внешнее приложение не открывается."
                        } else {
                            "Не удалось запустить поток для «${item.title}».${reason?.let { " $it" } ?: " Источник не предоставил доступный аудиопоток."}"
                        }
                    )
                }
        }
    }

    fun createPlaylist(name: String, description: String = "") {
        if (name.isBlank()) return
        viewModelScope.launch {
            repository.createPlaylist(name, description)
            scheduleAutoSync()
            _messages.tryEmit("Плейлист «${name.trim()}» создан")
        }
    }

    fun renamePlaylist(playlist: PlaylistEntity, newName: String) {
        if (newName.isBlank()) return
        viewModelScope.launch {
            repository.renamePlaylist(playlist, newName)
            scheduleAutoSync()
        }
    }

    fun deletePlaylist(playlist: PlaylistEntity) {
        viewModelScope.launch {
            repository.deletePlaylist(playlist)
            scheduleAutoSync()
            _messages.tryEmit("Плейлист «${playlist.name}» удалён")
        }
    }

    fun addTrackToPlaylist(playlistId: Long, track: TrackEntity) {
        viewModelScope.launch {
            repository.addTrackToPlaylist(playlistId, track.id)
            scheduleAutoSync()
            _messages.tryEmit("Добавлено в плейлист")
        }
    }

    fun removeTrackFromPlaylist(playlistId: Long, trackId: Long) {
        viewModelScope.launch {
            repository.removeTrackFromPlaylist(playlistId, trackId)
            scheduleAutoSync()
        }
    }

    fun setWallpaperUri(uri: String?) = prefs.setWallpaperUri(uri)
    fun setWallpaperAlpha(alpha: Float) = prefs.setWallpaperAlpha(alpha)
    fun setAudioFormat(format: String) = prefs.setAudioFormat(format)
    fun setAccentColor(hex: Long) = prefs.setAccentColor(hex)
    fun setCustomBgColor(hex: Long) = prefs.setCustomBgColor(hex)
    fun setCustomCardColor(hex: Long) = prefs.setCustomCardColor(hex)
    fun setCustomTextColor(hex: Long) = prefs.setCustomTextColor(hex)
    fun setBgPreset(preset: AppBgPreset) = prefs.setBgPreset(preset)
    fun setFontStyle(style: AppFontStyle) = prefs.setFontStyle(style)
    fun setFontScale(scale: Float) = prefs.setFontScale(scale)
    fun setCornerRadiusDp(dp: Int) = prefs.setCornerRadiusDp(dp)
    fun setCardCornerRadiusDp(dp: Int) = prefs.setCardCornerRadiusDp(dp)
    fun setCompactMode(compact: Boolean) = prefs.setCompactMode(compact)
    fun setCustomLogoUri(uri: String?) = prefs.setCustomLogoUri(uri)
    fun setCustomLogoShape(shape: LogoShape) = prefs.setCustomLogoShape(shape)
    fun setCustomLogoBorderWidthDp(dp: Int) = prefs.setCustomLogoBorderWidthDp(dp)
    fun setPlayerLayout(layout: PlayerLayoutStyle) = prefs.setPlayerLayout(layout)

    fun setHudLayouts(layouts: Map<String, HudElementLayout>) {
        prefs.setHudLayouts(layouts)
        prefs.setPlayerLayout(PlayerLayoutStyle.CUSTOM_HUD)
    }

    fun applyHudPreset(key: String) = prefs.applyHudPreset(key)
    fun resetHudLayouts() = prefs.resetHudLayouts()
    fun setNowPlayingVisualMode(mode: NowPlayingVisualMode) = prefs.setNowPlayingVisualMode(mode)

    fun openDiscoveryCategory(category: DiscoveryCategory, forceRefresh: Boolean = false) {
        _selectedDiscoveryCategory.value = category
        val cached = if (!forceRefresh) discoveryCache[category] else null
        if (!cached.isNullOrEmpty()) {
            _discoveryTracks.value = cached
            _isLoadingDiscovery.value = false
            return
        }
        if (!_isOnline.value) {
            _discoveryTracks.value = emptyList()
            _isLoadingDiscovery.value = false
            _messages.tryEmit("Нет подключения к интернету для загрузки подборки «${category.title}»")
            return
        }
        discoveryJob?.cancel()
        _isLoadingDiscovery.value = true
        _discoveryTracks.value = emptyList()
        discoveryJob = viewModelScope.launch {
            val list = runCatching { repository.fetchGenreTracks(category) }.getOrDefault(emptyList())
            if (list.isNotEmpty()) {
                discoveryCache[category] = list
            }
            _discoveryTracks.value = list
            _isLoadingDiscovery.value = false
        }
    }

    fun closeDiscoveryCategory() {
        _selectedDiscoveryCategory.value = null
    }

    private var discoveryPlayJob: Job? = null
    private var queuePrefetchJob: Job? = null

    /** Resolve the next remote YouTube track when the active queue advances. */
    private fun prefetchNextQueuedStream() {
        queuePrefetchJob?.cancel()
        queuePrefetchJob = null
        val state = playerController.uiState.value
        val nextTrack = state.queue.getOrNull(state.currentIndex + 1) ?: return
        val remoteId = nextTrack.remoteId?.takeIf { it.isNotBlank() } ?: return
        val isYoutubeId = Regex("^[A-Za-z0-9_-]{11}$").matches(remoteId)
        val isRemoteHttp = nextTrack.uri.startsWith("http", ignoreCase = true)
        if (!isYoutubeId && !isRemoteHttp) return
        queuePrefetchJob = viewModelScope.launch {
            if (isYoutubeId) {
                repository.prefetchStreamUrl(remoteId)
            }
            if (isRemoteHttp && _isOnline.value) {
                val cached = repository.smartCacheManager.getCachedUri(remoteId)
                if (!cached.isNullOrBlank() && cached != nextTrack.uri) {
                    playerController.replaceQueueTrack(nextTrack.uri, nextTrack.copy(uri = cached))
                    return@launch
                }
                val item = OnlineTrackResult(
                    videoId = remoteId,
                    title = nextTrack.title,
                    artist = nextTrack.artist,
                    album = nextTrack.album,
                    durationMs = nextTrack.durationMs,
                    thumbnailUrl = nextTrack.artworkUri.orEmpty(),
                    provider = nextTrack.remoteProvider.ifBlank {
                        when {
                            remoteId.startsWith("sc_") -> "soundcloud"
                            remoteId.startsWith("itunes_") -> "itunes"
                            else -> "youtube_music"
                        }
                    }
                )
                val freshUrl = repository.resolveStreamUrl(item).getOrNull()
                if (!freshUrl.isNullOrBlank() && freshUrl != nextTrack.uri) {
                    playerController.replaceQueueTrack(nextTrack.uri, nextTrack.copy(uri = freshUrl))
                }
            }
        }
    }

    private suspend fun resolveOnlineItemToTrackEntity(item: OnlineTrackResult): TrackEntity? {
        val local = allTracks.value.firstOrNull {
            it.remoteId == item.videoId ||
                (TrackMetadataCleaner.coreTitleKey(it.title, it.artist) == TrackMetadataCleaner.coreTitleKey(item.title, item.artist) &&
                    TrackMetadataCleaner.artistsMatch(it.artist, item.artist))
        }
        if (local != null) return local

        val cachedUri = repository.smartCacheManager.getCachedUri(item.videoId)
        if (cachedUri != null) {
            return TrackEntity(
                id = 0L,
                title = item.title,
                artist = item.artist,
                album = item.album,
                durationMs = item.durationMs,
                uri = cachedUri,
                artworkUri = item.thumbnailUrl,
                remoteId = item.videoId
            )
        }
        if (!_isOnline.value) return null
        val streamUrl = repository.resolveStreamUrl(item).getOrNull() ?: return null
        return TrackEntity(
            id = 0L,
            title = item.title,
            artist = item.artist,
            album = item.album,
            durationMs = item.durationMs,
            uri = streamUrl,
            artworkUri = item.thumbnailUrl,
            remoteId = item.videoId
        )
    }

    fun playDiscoveryCategory(tracks: List<OnlineTrackResult>, shuffle: Boolean = false) {
        val pool = if (shuffle) tracks.shuffled() else tracks
        if (pool.isEmpty()) return
        discoveryPlayJob?.cancel()
        discoveryPlayJob = viewModelScope.launch {
            var startedFirst = false
            var prefetchJob: Job? = null
            val queueItems = pool.take(14)
            for ((index, item) in queueItems.withIndex()) {
                // Start resolving the following item while this one is being prepared/queued.
                // Await it before moving to that item to avoid duplicate Innertube requests.
                prefetchJob?.join()
                val next = queueItems.getOrNull(index + 1)
                prefetchJob = next?.let { upcoming ->
                    viewModelScope.launch { repository.prefetchStreamUrl(upcoming) }
                }
                val resolved = resolveOnlineItemToTrackEntity(item) ?: continue
                if (!startedFirst) {
                    playerController.playQueue(listOf(resolved), 0)
                    startedFirst = true
                } else {
                    playerController.addToQueue(resolved)
                }
            }
            if (!startedFirst) {
                _messages.tryEmit("Не удалось запустить подборку (проверьте интернет)")
            }
        }
    }
    fun setVisualizerStyle(style: VisualizerStyle) = prefs.setVisualizerStyle(style)
    fun setSeekbarStyle(style: SeekbarStyle) = prefs.setSeekbarStyle(style)
    fun setShowPlayerLyricsPill(enabled: Boolean) = prefs.setShowPlayerLyricsPill(enabled)
    fun setKeepScreenOnLyricsVideo(enabled: Boolean) = prefs.setKeepScreenOnLyricsVideo(enabled)
    val homeLayoutConfig: StateFlow<HomeLayoutConfig> = HomeLayoutStore.config

    fun setHomeSectionVisible(section: String, visible: Boolean) {
        prefs.setHomeSectionVisible(section, visible)
        val sectionId = HomeSectionId.entries.firstOrNull { it.legacyKey == section }
        if (sectionId != null) {
            HomeLayoutStore.update(getApplication(), HomeLayoutStore.config.value.withSectionVisible(sectionId, visible))
        }
    }

    fun setHomeLayoutConfig(config: HomeLayoutConfig) {
        val norm = config.normalized()
        HomeLayoutStore.update(getApplication(), norm)
        HomeSectionId.entries.forEach { id ->
            id.legacyKey?.let { key ->
                prefs.setHomeSectionVisible(key, norm.isVisible(id))
            }
        }
    }

    fun resetHomeLayoutToPreset() {
        val preset = prefs.state.value.stylePreset
        HomeLayoutStore.applyPreset(getApplication(), preset)
        listOf("wave", "mixes", "recent", "charts").forEach { key ->
            prefs.setHomeSectionVisible(key, true)
        }
        _messages.tryEmit("Раскладка сброшена к стилю «${preset.label}»")
    }
    fun setMeshGradientBg(enabled: Boolean) = prefs.setMeshGradientBg(enabled)
    fun setMaterialYouDynamic(enabled: Boolean) = prefs.setMaterialYouDynamic(enabled)
    fun setHapticsEnabled(enabled: Boolean) = prefs.setHapticsEnabled(enabled)
    fun setCrossfadeSeconds(seconds: Int) = prefs.setCrossfadeSeconds(seconds)
    fun setSkipSilence(enabled: Boolean) {
        prefs.setSkipSilence(enabled)
        playerController.syncServiceAudioPrefs()
    }
    fun setNormalizeVolume(enabled: Boolean) {
        prefs.setNormalizeVolume(enabled)
        playerController.syncServiceAudioPrefs()
    }
    fun setAutoDeviceEq(enabled: Boolean) {
        prefs.setAutoDeviceEq(enabled)
    }
    fun setSmartCacheEnabled(enabled: Boolean) = prefs.setSmartCacheEnabled(enabled)
    fun setSmartShuffle(enabled: Boolean) = prefs.setSmartShuffle(enabled)
    fun setAutoPlayOnBluetooth(enabled: Boolean) = prefs.setAutoPlayOnBluetooth(enabled)
    fun setShakeToSkip(enabled: Boolean) = prefs.setShakeToSkip(enabled)
    fun setVolumeLongPressSkip(enabled: Boolean) = prefs.setVolumeLongPressSkip(enabled)

    fun applyStylePreset(preset: AppStylePreset) {
        prefs.applyStylePreset(preset)
        HomeLayoutStore.applyPreset(getApplication(), preset)
        listOf("wave", "mixes", "recent", "charts").forEach { key ->
            prefs.setHomeSectionVisible(key, true)
        }
        val visId = when (preset) {
            AppStylePreset.VIBEMUSIC -> "bi_vibemusic"
            AppStylePreset.SPOTIFY -> "bi_spotify"
            AppStylePreset.SOUNDCLOUD -> "bi_soundcloud"
            AppStylePreset.YANDEX -> "bi_yandex"
            AppStylePreset.APPLE -> "bi_apple"
            AppStylePreset.DEEZER -> "bi_deezer"
        }
        val matchedVis = com.vibemusic.app.ui.components.VisualizerStudioPresets.builtIns
            .firstOrNull { it.id == visId }?.config
        if (matchedVis != null) {
            com.vibemusic.app.ui.components.VisualizerStudioStore.updateConfig(getApplication(), matchedVis)
        }
        _messages.tryEmit("Применена стилистика «${preset.label}»")
    }

    private val _savedUserThemePresets = MutableStateFlow(prefs.getSavedUserThemePresets())
    val savedUserThemePresets: StateFlow<List<com.vibemusic.app.data.prefs.SavedUserThemePreset>> =
        _savedUserThemePresets.asStateFlow()

    fun saveUserThemePreset(name: String) {
        runCatching { prefs.saveUserThemePreset(name) }
            .onSuccess {
                HomeLayoutStore.saveForUserPreset(getApplication(), it.id, HomeLayoutStore.config.value)
                _savedUserThemePresets.value = prefs.getSavedUserThemePresets()
                _messages.tryEmit("Пресет «${it.name}» сохранён")
            }
            .onFailure { _messages.tryEmit(it.message ?: "Не удалось сохранить пресет") }
    }

    fun applyUserThemePreset(preset: com.vibemusic.app.data.prefs.SavedUserThemePreset) {
        prefs.applySavedUserThemeSnapshot(preset.snapshot)
        val savedHome = HomeLayoutStore.loadForUserPreset(getApplication(), preset.id)
        if (savedHome != null) {
            setHomeLayoutConfig(savedHome)
        } else {
            val base = com.vibemusic.app.data.prefs.HomeLayoutPresets.forStylePreset(preset.snapshot.stylePreset)
                .withSectionVisible(HomeSectionId.WAVE, preset.snapshot.homeShowWave)
                .withSectionVisible(HomeSectionId.MIXES, preset.snapshot.homeShowMixes)
                .withSectionVisible(HomeSectionId.RECENT, preset.snapshot.homeShowRecent)
                .withSectionVisible(HomeSectionId.CHARTS, preset.snapshot.homeShowCharts)
            HomeLayoutStore.update(getApplication(), base)
        }
        _messages.tryEmit("Применён пресет «${preset.name}»")
    }

    fun renameUserThemePreset(id: String, name: String) {
        runCatching { prefs.renameUserThemePreset(id, name) }
            .onSuccess {
                _savedUserThemePresets.value = prefs.getSavedUserThemePresets()
            }
            .onFailure { _messages.tryEmit(it.message ?: "Не удалось переименовать") }
    }

    fun duplicateUserThemePreset(id: String) {
        runCatching { prefs.duplicateUserThemePreset(id) }
            .onSuccess { dup ->
                if (dup != null) {
                    val srcLayout = HomeLayoutStore.loadForUserPreset(getApplication(), id)
                        ?: HomeLayoutStore.config.value
                    HomeLayoutStore.saveForUserPreset(getApplication(), dup.id, srcLayout)
                }
                _savedUserThemePresets.value = prefs.getSavedUserThemePresets()
            }
    }

    fun deleteUserThemePreset(id: String) {
        if (prefs.deleteUserThemePreset(id)) {
            HomeLayoutStore.deleteForUserPreset(getApplication(), id)
            _savedUserThemePresets.value = prefs.getSavedUserThemePresets()
        }
    }

    fun exportUserThemePresetCode(id: String): String =
        prefs.exportUserThemePresetCode(id).orEmpty()

    fun exportThemeCode(profileName: String = "", author: String = ""): String =
        prefs.exportThemeCode(profileName, author)

    fun exportThemeJson(profileName: String = "", author: String = ""): String =
        prefs.exportThemeJson(profileName, author)

    fun importThemeConfig(rawInput: String) {
        prefs.importThemeConfig(rawInput)
            .onSuccess { name -> _messages.tryEmit("Стиль «$name» применён!") }
            .onFailure { err -> _messages.tryEmit(err.localizedMessage ?: "Неверный формат настроек стиля") }
    }

    fun importThemeCode(code: String) = importThemeConfig(code)

    fun exportThemeToUri(destUri: Uri, profileName: String = "", author: String = "") {
        viewModelScope.launch {
            val json = prefs.exportThemeJson(profileName, author)
            val ok = runCatching {
                getApplication<Application>().contentResolver.openOutputStream(destUri)?.use { out ->
                    out.write(json.toByteArray(Charsets.UTF_8))
                }
                true
            }.getOrDefault(false)
            _messages.tryEmit(if (ok) "Конфиг стиля сохранён (.json)" else "Не удалось сохранить файл стиля")
        }
    }

    fun importThemeFromUri(srcUri: Uri) {
        viewModelScope.launch {
            val raw = runCatching {
                getApplication<Application>().contentResolver.openInputStream(srcUri)?.use { input ->
                    input.bufferedReader(Charsets.UTF_8).readText()
                }
            }.getOrNull()
            if (raw.isNullOrBlank()) {
                _messages.tryEmit("Не удалось прочитать файл стиля")
            } else {
                importThemeConfig(raw)
            }
        }
    }

    fun setHideAiTracks(enabled: Boolean) {
        prefs.setHideAiTracks(enabled)
        _messages.tryEmit(if (enabled) "ИИ-треки скрыты из подборок и чартов" else "Показ ИИ-треков включён")
    }

    fun blockArtist(artist: String) {
        val clean = artist.trim()
        if (clean.isBlank()) return
        prefs.blockArtist(clean)
        _waveRecommendations.value = _waveRecommendations.value.filterNot {
            AppPreferences.isArtistBlocked(it.artist, prefs.state.value.blockedArtists)
        }
        val cur = playbackState.value.currentTrack
        if (cur != null && AppPreferences.isArtistBlocked(cur.artist, prefs.state.value.blockedArtists)) {
            playerController.skipNext()
        }
        _messages.tryEmit("Исполнитель «$clean» больше не будет рекомендоваться")
    }

    fun unblockArtist(artist: String) {
        prefs.unblockArtist(artist)
    }

    fun clearBlockedArtists() {
        prefs.clearBlockedArtists()
        _messages.tryEmit("Список скрытых исполнителей очищен")
    }

    fun clearCommunityPublishError() {
        _communityPublishError.value = null
    }

    fun publishCommunityTrack(
        audioUri: Uri,
        coverUri: Uri?,
        title: String,
        artist: String,
        genre: String,
        description: String,
        socialLink: String,
        onSuccessClose: () -> Unit = {}
    ) {
        viewModelScope.launch {
            _isVerifyingCommunityPublish.value = true
            _communityPublishError.value = null

            val ver = socialRepository.verifyTrackPublish(artist, title)
            if (!ver.allowed) {
                _communityPublishError.value = ver.reason
                _isVerifyingCommunityPublish.value = false
                return@launch
            }

            val acc = accountState.value
            val modStatus = if (acc.isCloudAccount && !acc.isVerifiedArtistAccount) "pending" else "approved"
            _messages.tryEmit("Публикую трек «$title»...")
            repository.publishCommunityTrack(
                audioUri = audioUri,
                coverUri = coverUri,
                title = title,
                artist = artist,
                genre = genre,
                description = description,
                socialLink = socialLink,
                uploaderId = acc.userId,
                uploaderPublicId = acc.publicId,
                moderationStatus = modStatus,
                isArtistVerified = ver.isVerifiedArtist
            ).onSuccess { saved ->
                _chartPlatform.value = ChartPlatform.COMMUNITY
                if (acc.isCloudAccount && acc.isCloudConfigured) {
                    socialRepository.uploadLocalCommunityTrackToCloud(saved)
                        .onSuccess { uploaded ->
                            val statusMsg = if (uploaded.moderationStatus == "pending") {
                                "Трек «${saved.title}» отправлен на проверку модерации!"
                            } else {
                                "Трек «${saved.title}» опубликован в общий чарт!"
                            }
                            _messages.tryEmit(statusMsg)
                            onSuccessClose()
                        }
                        .onFailure { err ->
                            val msg = err.localizedMessage ?: "ошибка"
                            if (msg.contains("защищено") || msg.contains("закреплён") || msg.contains("занят")) {
                                repository.deleteCommunityTrack(saved)
                                _communityPublishError.value = msg
                            } else {
                                _messages.tryEmit("Выложено локально (облако: $msg)")
                                onSuccessClose()
                            }
                        }
                } else {
                    _messages.tryEmit("Трек «${saved.title}» выложен в чарт «Выложенные здесь»!")
                    onSuccessClose()
                }
            }.onFailure { err ->
                _communityPublishError.value = "Не удалось выложить трек: ${err.localizedMessage ?: "ошибка"}"
            }
            _isVerifyingCommunityPublish.value = false
        }
    }

    fun playCommunityTrack(track: CommunityTrackEntity, allCommunity: List<CommunityTrackEntity>) {
        val idx = allCommunity.indexOfFirst { it.id == track.id }.coerceAtLeast(0)
        val queue = allCommunity.map { c ->
            TrackEntity(
                id = 0L,
                title = c.title,
                artist = c.artist,
                album = c.genre,
                durationMs = c.durationMs,
                uri = c.uri,
                filePath = c.filePath,
                artworkUri = c.artworkUri,
                remoteId = "community_${c.id}"
            )
        }
        if (queue.isNotEmpty()) {
            // Community analytics are counted by onPlaybackConfirmed after Media3 reports actual playback.
            playerController.playQueue(queue, idx)
        }
    }

    fun toggleCommunityLike(track: CommunityTrackEntity) {
        viewModelScope.launch {
            repository.toggleCommunityLike(track)
            socialRepository.syncCommunityLike(track, isLiked = !track.isLikedByMe)
        }
    }

    fun deleteCommunityTrack(track: CommunityTrackEntity) {
        viewModelScope.launch {
            repository.deleteCommunityTrack(track)
            _messages.tryEmit("Удалено из чарта: ${track.title}")
        }
    }
    fun saveCurrentDeviceEqProfile() {
        EqualizerManager.saveCurrentToDeviceProfile(prefs)
        _messages.tryEmit("Эквалайзер сохранён для этого устройства")
    }

    private fun loadWaveformFor(track: TrackEntity) {
        viewModelScope.launch {
            val cached = WaveformExtractor.parseJson(track.waveformJson)
            if (cached != null) {
                _currentWaveform.value = cached
                return@launch
            }
            val extracted = WaveformExtractor.extractWaveform(
                context = getApplication(),
                uriString = track.uri,
                fallbackSeed = "${track.artist}_${track.title}"
            )
            _currentWaveform.value = extracted
            if (track.id > 0L) {
                repository.updateWaveform(track.id, WaveformExtractor.toJson(extracted))
            }
        }
    }

    fun adjustLyricsOffset(track: TrackEntity, newOffsetMs: Long) {
        viewModelScope.launch {
            repository.updateLyricsOffset(track.id, newOffsetMs)
        }
    }

    fun saveCustomLyrics(track: TrackEntity, newLyrics: String) {
        viewModelScope.launch {
            repository.saveCustomLyrics(track.id, newLyrics)
            _lyricsText.value = newLyrics
            _translatedLyrics.value = emptyList()
            _messages.tryEmit("Текст песни сохранён")
        }
    }

    fun updateMoodTags(track: TrackEntity, tags: String) {
        viewModelScope.launch {
            repository.updateMoodTags(track.id, tags)
            _messages.tryEmit("Теги обновлены")
        }
    }

    fun saveCurrentQueue(name: String) {
        val st = playbackState.value
        if (st.queue.isEmpty()) return
        viewModelScope.launch {
            repository.saveQueue(name, st.queue, st.currentIndex, st.positionMs)
            _messages.tryEmit("Очередь «$name» сохранена")
        }
    }

    fun loadSavedQueue(sq: SavedQueueEntity) {
        viewModelScope.launch {
            val tracks = repository.resolveQueueTracks(sq.trackIdsJson)
            if (tracks.isNotEmpty()) {
                playerController.playQueue(tracks, sq.currentIndex.coerceIn(0, tracks.lastIndex))
                if (sq.positionMs > 1000L) {
                    playerController.seekTo(sq.positionMs)
                }
                _messages.tryEmit("Загружена очередь «${sq.name}»")
            } else {
                _messages.tryEmit("Треки из этой очереди не найдены")
            }
        }
    }

    fun deleteSavedQueue(sq: SavedQueueEntity) {
        viewModelScope.launch { repository.deleteSavedQueue(sq) }
    }

    fun smartShufflePlay(tracks: List<TrackEntity>) {
        isMyWaveSessionActive = false
        playerController.smartShufflePlay(tracks)
    }

    fun showMessage(msg: String) {
        _messages.tryEmit(msg)
    }

    fun loadArtistOnline(artistName: String) {
        val clean = artistName.trim()
        if (!_isOnline.value || clean.isBlank()) {
            _artistOnlineTracks.value = emptyList()
            return
        }
        viewModelScope.launch {
            _isLoadingArtistOnline.value = true
            try {
                val queries = listOf(clean, "$clean треки", "$clean official audio")
                val batches = queries.map { q ->
                    async { repository.searchOnline(q).getOrDefault(emptyList()) }
                }.awaitAll().flatten()
                val scored = batches.mapNotNull { item ->
                    val parts = TrackMetadataCleaner.splitArtists(item.artist, item.title)
                    val exactArtist = parts.any {
                        it.equals(clean, ignoreCase = true) || TrackMetadataCleaner.artistsMatch(it, clean)
                    }
                    val artistContains = item.artist.contains(clean, ignoreCase = true)
                    val titleContains = item.title.contains(clean, ignoreCase = true)
                    val score = when {
                        exactArtist -> 3
                        artistContains -> 2
                        titleContains -> 1
                        else -> 0
                    }
                    if (score == 0) null else item to score
                }
                _artistOnlineTracks.value = scored
                    .sortedByDescending { it.second }
                    .map { it.first }
                    .distinctBy { TrackMetadataCleaner.coreTitleKey(it.title, it.artist) }
                    .take(40)
            } finally {
                _isLoadingArtistOnline.value = false
            }
        }
    }

    fun startTrackRadio(seed: TrackEntity) {
        val localRelated = allTracks.value.filter {
            it.id != seed.id && TrackMetadataCleaner.artistsMatch(it.artist, seed.artist)
        }
        val seedQueue = listOf(seed) + localRelated
        playerController.playQueue(seedQueue, 0)
        _messages.tryEmit("Запущено радио по треку «${seed.title}»")
        if (_isOnline.value) {
            viewModelScope.launch {
                val onlineRecs = repository.fetchTrackRadioOnline(seed)
                for (item in onlineRecs.take(8)) {
                    val url = repository.resolveStreamUrl(item).getOrNull() ?: continue
                    playerController.addToQueue(
                        TrackEntity(
                            id = 0L,
                            title = item.title,
                            artist = item.artist,
                            album = item.album,
                            durationMs = item.durationMs,
                            uri = url,
                            artworkUri = item.thumbnailUrl,
                            remoteId = item.videoId
                        )
                    )
                }
            }
        }
    }

    fun prepareFlightPack() {
        if (_travelPackStatus.value != null) return
        viewModelScope.launch {
            _travelPackStatus.value = "Подготовка к офлайну..."
            val (covers, lyrics) = repository.prepareFlightPack { msg ->
                _travelPackStatus.value = msg
            }
            _travelPackStatus.value = null
            _messages.tryEmit("Готово к поездке: кэшировано обложек $covers, текстов $lyrics")
        }
    }

    fun clearSmartCache() {
        repository.smartCacheManager.clearCache()
        _smartCacheSizeMb.value = repository.smartCacheManager.getCacheSizeMb()
        _messages.tryEmit("Умный кэш очищен")
    }

    fun batchFavorite(ids: Set<Long>) {
        viewModelScope.launch {
            val map = allTracks.value.associateBy { it.id }
            ids.forEach { id ->
                map[id]?.let {
                    if (!it.isFavorite) {
                        repository.setFavorite(it.id, true)
                    }
                }
            }
            _messages.tryEmit("Добавлено в любимые: ${ids.size}")
            scheduleAutoSync()
        }
    }

    fun batchAddToPlaylist(playlistId: Long, ids: Set<Long>) {
        viewModelScope.launch {
            ids.forEach { id ->
                repository.addTrackToPlaylist(playlistId, id)
            }
            _messages.tryEmit("Добавлено в плейлист: ${ids.size}")
            scheduleAutoSync()
        }
    }

    fun batchUpdateMoodTags(ids: Set<Long>, tags: String) {
        viewModelScope.launch {
            ids.forEach { id -> repository.updateMoodTags(id, tags) }
            _messages.tryEmit("Теги применены к ${ids.size} трекам")
        }
    }

    fun batchDeleteTracks(ids: Set<Long>) {
        viewModelScope.launch {
            val map = allTracks.value.associateBy { it.id }
            ids.forEach { id -> map[id]?.let { repository.hideOrDeleteTrack(it) } }
            _messages.tryEmit("Удалено / скрыто треков: ${ids.size}")
        }
    }

    fun deleteDuplicateTracks(tracks: List<TrackEntity>) {
        if (tracks.isEmpty()) return
        viewModelScope.launch {
            tracks.forEach { repository.hideOrDeleteTrack(it) }
            _messages.tryEmit("Удалено дубликатов: ${tracks.size}")
        }
    }

    fun exportBackup(destUri: Uri) {
        viewModelScope.launch {
            repository.exportBackupToUri(destUri)
                .onSuccess { count -> _messages.tryEmit("Бэкап сохранён ($count треков)") }
                .onFailure { _messages.tryEmit("Ошибка экспорта бэкапа") }
        }
    }

    fun importBackup(srcUri: Uri) {
        viewModelScope.launch {
            repository.importBackupFromUri(srcUri)
                .onSuccess { count -> _messages.tryEmit("Восстановлено из бэкапа: $count") }
                .onFailure { _messages.tryEmit("Ошибка чтения бэкапа") }
        }
    }

    fun exportPlaylistM3u8(destUri: Uri, pw: PlaylistWithTracks) {
        viewModelScope.launch {
            repository.exportPlaylistM3u8ToUri(destUri, pw)
                .onSuccess { count -> _messages.tryEmit("Плейлист сохранён (.m3u8, $count треков)") }
                .onFailure { _messages.tryEmit("Ошибка экспорта плейлиста") }
        }
    }
    fun resetTheme() {
        prefs.resetTheme()
        HomeLayoutStore.applyPreset(getApplication(), AppStylePreset.VIBEMUSIC)
    }

    fun importCustomLogo(uri: Uri) {
        viewModelScope.launch {
            val app = getApplication<Application>()
            app.filesDir.listFiles()?.filter { it.name.startsWith("custom_logo_") }?.forEach { it.delete() }
            val dest = java.io.File(app.filesDir, "custom_logo_${System.currentTimeMillis()}.jpg")
            val ok = runCatching {
                app.contentResolver.openInputStream(uri)?.use { input ->
                    dest.outputStream().use { output -> input.copyTo(output) }
                }
                dest.exists() && dest.length() > 0
            }.getOrDefault(false)
            if (ok) {
                prefs.setCustomLogoUri(dest.toURI().toString())
                _messages.tryEmit("Логотип обновлён")
            } else {
                _messages.tryEmit("Не удалось загрузить картинку логотипа")
            }
        }
    }

    fun importWallpaper(uri: Uri) {
        viewModelScope.launch {
            val app = getApplication<Application>()
            app.filesDir.listFiles()?.filter { it.name.startsWith("custom_wall_") }?.forEach { it.delete() }
            val dest = java.io.File(app.filesDir, "custom_wall_${System.currentTimeMillis()}.jpg")
            val ok = runCatching {
                app.contentResolver.openInputStream(uri)?.use { input ->
                    dest.outputStream().use { output -> input.copyTo(output) }
                }
                dest.exists() && dest.length() > 0
            }.getOrDefault(false)
            if (ok) {
                prefs.setWallpaperUri(dest.toURI().toString())
                _messages.tryEmit("Обои установлены")
            } else {
                _messages.tryEmit("Не удалось загрузить обои")
            }
        }
    }

    fun importCustomFont(uri: Uri) {
        viewModelScope.launch {
            val app = getApplication<Application>()
            val dest = java.io.File(app.filesDir, "custom_font.ttf")
            val ok = runCatching {
                app.contentResolver.openInputStream(uri)?.use { input ->
                    dest.outputStream().use { output -> input.copyTo(output) }
                }
                dest.exists() && dest.length() > 0
            }.getOrDefault(false)
            if (ok) {
                prefs.setCustomFontPath(dest.absolutePath)
                _messages.tryEmit("Свой шрифт применён")
            } else {
                _messages.tryEmit("Не удалось загрузить файл шрифта")
            }
        }
    }

    fun switchLauncherIcon(style: LauncherIconStyle) {
        val app = getApplication<Application>()
        val pm = app.packageManager
        LauncherIconStyle.entries.forEach { entry ->
            val state = if (entry == style) {
                PackageManager.COMPONENT_ENABLED_STATE_ENABLED
            } else {
                PackageManager.COMPONENT_ENABLED_STATE_DISABLED
            }
            runCatching {
                pm.setComponentEnabledSetting(
                    ComponentName(app, entry.aliasClass),
                    state,
                    PackageManager.DONT_KILL_APP
                )
            }
        }
        prefs.setLauncherIcon(style)
        _messages.tryEmit("Иконка изменена на «${style.label}» (обновится на рабочем столе)")
    }

    fun updateTrackMetadata(
        track: TrackEntity,
        newTitle: String,
        newArtist: String,
        findCover: Boolean,
        autoCorrectArtist: Boolean
    ) {
        viewModelScope.launch {
            val saved = repository.updateTrackMetadata(track, newTitle, newArtist, findCover, autoCorrectArtist)
            _messages.tryEmit("Обновлено: ${saved.artist} — ${saved.title}")
        }
    }

    fun updateYtDlp() {
        if (_isUpdatingYtDlp.value) return
        viewModelScope.launch {
            _isUpdatingYtDlp.value = true
            repository.updateYtDlp()
                .onSuccess { status -> _messages.tryEmit("Движок загрузки обновлён ($status)") }
                .onFailure { _messages.tryEmit("Не удалось обновить движок: ${it.localizedMessage}") }
            _isUpdatingYtDlp.value = false
        }
    }

    fun loadMusicVideo(track: TrackEntity, nextVariant: Boolean = false) {
        val current = _musicVideoState.value
        val nextIndex = if (nextVariant && current.trackUri == track.uri && current.candidates.isNotEmpty()) {
            (current.activeIndex + 1) % current.candidates.size
        } else {
            if (!nextVariant && current.trackUri == track.uri && !current.activeVideoUrl.isNullOrBlank()) {
                return
            }
            0
        }

        if (!_isOnline.value) {
            _musicVideoState.value = MusicVideoUiState(
                isLoading = false,
                trackUri = track.uri,
                error = "Нет подключения к интернету для загрузки клипа"
            )
            return
        }

        videoResolveJob?.cancel()
        _musicVideoState.value = MusicVideoUiState(
            isLoading = true,
            trackUri = track.uri,
            candidates = if (current.trackUri == track.uri) current.candidates else emptyList(),
            activeIndex = nextIndex
        )
        videoResolveJob = viewModelScope.launch {
            val res = runCatching { repository.resolveMusicVideo(track, nextIndex) }
                .getOrElse {
                    MusicVideoUiState(
                        isLoading = false,
                        trackUri = track.uri,
                        error = "Не удалось загрузить клип"
                    )
                }
            _musicVideoState.value = res
        }
    }

    fun loadLyrics(track: TrackEntity) {
        if (lastLoadedLyricsUri == track.uri && !_lyricsText.value.isNullOrBlank()) return
        lastLoadedLyricsUri = track.uri
        viewModelScope.launch {
            _isLoadingLyrics.value = true
            _lyricsText.value = null
            _translatedLyrics.value = emptyList()
            repository.getOrFetchLyrics(track)
                .onSuccess { raw ->
                    _lyricsText.value = raw
                    if (_showLyricsTranslation.value) {
                        translateCurrentLyrics(raw)
                    }
                }
                .onFailure { _lyricsText.value = "Текст песни не найден." }
            _isLoadingLyrics.value = false
        }
    }

    fun toggleLyricsTranslation() {
        val next = !_showLyricsTranslation.value
        _showLyricsTranslation.value = next
        if (next && _translatedLyrics.value.isEmpty()) {
            val raw = _lyricsText.value ?: return
            viewModelScope.launch { translateCurrentLyrics(raw) }
        }
    }

    private suspend fun translateCurrentLyrics(raw: String) {
        val synced = com.vibemusic.app.data.remote.LyricsClient.parseSyncedLines(raw)
        val lines = if (synced.isNotEmpty()) synced.map { it.text } else raw.lines().filter { it.isNotBlank() }
        if (lines.isEmpty()) return
        _isTranslatingLyrics.value = true
        repository.translateLyricsLines(lines)
            .onSuccess { _translatedLyrics.value = it }
            .onFailure { _messages.tryEmit("Не удалось перевести текст") }
        _isTranslatingLyrics.value = false
    }

    fun importPlaylist(input: String, toFavorites: Boolean = false) {
        if (_importStatus.value != null) return
        viewModelScope.launch {
            val format = prefs.state.value.audioFormat
            _importStatus.value = "Анализ ссылки / списка..."
            repository.importPlaylist(input, format, toFavorites) { done, total, current ->
                _importStatus.value = "Импорт $done/$total: $current"
            }.onSuccess { (name, count, truncated) ->
                _importStatus.value = null
                val msg = if (truncated) {
                    "Готово: «$name» ($count треков). По публичной ссылке Spotify отдаёт до 100 треков — для большего списка вставьте текст или CSV (Exportify)."
                } else {
                    "Готово: «$name» ($count треков)"
                }
                _messages.tryEmit(msg)
            }.onFailure { err ->
                _importStatus.value = null
                _messages.tryEmit("Ошибка импорта: ${err.localizedMessage ?: "неизвестная ошибка"}")
            }
        }
    }

    fun setSmartShuffleMode(mode: SmartShuffleMode) = prefs.setSmartShuffleMode(mode)
    fun setNavBarStyle(style: NavBarStyle) = prefs.setNavBarStyle(style)
    fun setMiniPlayerStyle(style: MiniPlayerStyle) = prefs.setMiniPlayerStyle(style)
    fun setPlayButtonStyle(style: PlayButtonStyle) = prefs.setPlayButtonStyle(style)
    fun setPlayerButtonScale(scale: Float) = prefs.setPlayerButtonScale(scale)
    fun setPlayerSwipeRightNext(enabled: Boolean) = prefs.setPlayerSwipeRightNext(enabled)
    fun setPlayerDockActions(actions: List<PlayerDockAction>) = prefs.setPlayerDockActions(actions)

    // ==================== Phase 2 Social, Accounts, Chat & Cloud Sync ====================

    fun observeChatMessages(peerId: String): Flow<List<ChatMessageEntity>> =
        socialRepository.observeMessages(peerId)

    fun exportProfileCode(): String = socialRepository.exportProfileCode()

    private fun scheduleAutoSync(delayMs: Long = 2_500L) {
        val account = accountState.value
        if (!account.isCloudAccount || !account.isCloudConfigured || !_isOnline.value) return
        autoSyncJob?.cancel()
        autoSyncJob = viewModelScope.launch {
            delay(delayMs)
            syncLibrary(silent = true)
        }
    }

    fun syncLibrary() = syncLibrary(silent = false)

    fun syncLibrary(silent: Boolean) {
        if (_isLibrarySyncing.value) {
            if (!silent) {
                notifyWhenSyncCompletes = true
                _messages.tryEmit("Синхронизация уже выполняется, подождите…")
            }
            return
        }
        viewModelScope.launch {
            val account = accountState.value
            if (!account.isCloudAccount || !account.isCloudConfigured) {
                if (!silent) _messages.tryEmit("Сначала войдите в облачный аккаунт и настройте Supabase")
                return@launch
            }
            if (!_isOnline.value) {
                if (!silent) _messages.tryEmit("Для синхронизации медиатеки нужно подключение к интернету")
                return@launch
            }

            notifyWhenSyncCompletes = !silent
            if (!silent) {
                socialRepository.requestFreshCatalogRetry()
                _messages.tryEmit("Синхронизирую медиатеку…")
            }
            _isLibrarySyncing.value = true
            _librarySyncStatus.value = "Подготовка синхронизации…"
            socialRepository.setSyncProgressListener { _librarySyncStatus.value = it }
            try {
                socialRepository.syncLibraryOnce()
                    .onSuccess { summary ->
                        // Self-heal any legacy duplicate TrackSource.SYNCED placeholders that match real offline tracks
                        runCatching { repository.cleanAndDeduplicateLibrary() }
                        if (notifyWhenSyncCompletes) {
                            val details = mutableListOf(
                                "отправлено ${summary.pushed}",
                                "получено ${summary.applied}"
                            )
                            if (summary.pushQueueRemaining) details += "часть очереди ещё ожидает отправки"
                            if (summary.blockedOperations > 0) {
                                details += "заблокировано операций: ${summary.blockedOperations}"
                            }
                            if (summary.pullLimitReached) details += "получение продолжится при следующем запуске"
                            _messages.tryEmit("Синхронизация медиатеки: ${details.joinToString(", ")}")
                        }
                    }
                    .onFailure { failure ->
                        if (notifyWhenSyncCompletes) {
                            _messages.tryEmit(
                                "Не удалось синхронизировать медиатеку: " +
                                    (failure.localizedMessage ?: "ошибка сети или сервера")
                            )
                        }
                    }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Throwable) {
                if (notifyWhenSyncCompletes) {
                    _messages.tryEmit(
                        "Не удалось синхронизировать медиатеку: " +
                            (failure.localizedMessage ?: "неизвестная ошибка")
                    )
                }
            } finally {
                socialRepository.setSyncProgressListener(null)
                _librarySyncStatus.value = null
                notifyWhenSyncCompletes = false
                _isLibrarySyncing.value = false
            }
        }
    }

    fun configureSupabase(url: String, anonKey: String) {
        viewModelScope.launch {
            _isSocialLoading.value = true
            _socialError.value = null
            socialRepository.configureSupabase(url, anonKey)
                .onSuccess { msg -> _messages.tryEmit(msg) }
                .onFailure { err -> _socialError.value = err.localizedMessage ?: "Ошибка подключения" }
            _isSocialLoading.value = false
        }
    }

    fun updateProfile(displayName: String, bio: String) {
        viewModelScope.launch {
            _isSocialLoading.value = true
            socialRepository.updateProfile(displayName, bio)
                .onSuccess { _messages.tryEmit("Профиль обновлён") }
                .onFailure { _socialError.value = it.localizedMessage }
            _isSocialLoading.value = false
        }
    }

    fun importAccountAvatar(uri: Uri) {
        viewModelScope.launch {
            _isSocialLoading.value = true
            socialRepository.updateAvatarFromUri(uri)
                .onSuccess { _messages.tryEmit("Аватар обновлён") }
                .onFailure { _messages.tryEmit("Не удалось загрузить аватар") }
            _isSocialLoading.value = false
        }
    }

    fun setShareListeningStatus(enabled: Boolean) {
        viewModelScope.launch { socialRepository.setShareListeningStatus(enabled) }
    }

    fun cancelPendingOtp() {
        _pendingConfirmationEmail.value = null
        _pendingOtpIsLogin.value = false
    }

    fun signUpCloud(email: String, password: String, username: String, displayName: String) {
        viewModelScope.launch {
            _isSocialLoading.value = true
            _socialError.value = null
            socialRepository.signUpCloud(email, password, username, displayName)
                .onSuccess { confirmEmail ->
                    _pendingOtpIsLogin.value = false
                    if (!confirmEmail.isNullOrBlank()) {
                        _pendingConfirmationEmail.value = confirmEmail
                        _messages.tryEmit("Письмо с кодом подтверждения отправлено на $confirmEmail")
                    } else {
                        _pendingConfirmationEmail.value = null
                        _messages.tryEmit("Облачный аккаунт создан!")
                    }
                }
                .onFailure { err -> _socialError.value = err.localizedMessage ?: "Ошибка регистрации" }
            _isSocialLoading.value = false
        }
    }

    fun resendConfirmationEmail(email: String) {
        viewModelScope.launch {
            _isSocialLoading.value = true
            _socialError.value = null
            socialRepository.resendConfirmationEmail(email, isLogin = _pendingOtpIsLogin.value)
                .onSuccess { _messages.tryEmit("Повторный код отправлен на $email") }
                .onFailure { err -> _socialError.value = err.localizedMessage ?: "Не удалось отправить код" }
            _isSocialLoading.value = false
        }
    }

    fun signInCloud(email: String, password: String) {
        viewModelScope.launch {
            _isSocialLoading.value = true
            _socialError.value = null
            socialRepository.signInCloud(email, password)
                .onSuccess { targetEmail ->
                    _pendingOtpIsLogin.value = true
                    _pendingConfirmationEmail.value = targetEmail
                    _messages.tryEmit("Пароль верный! Код подтверждения входа отправлен на $targetEmail")
                }
                .onFailure { err -> _socialError.value = err.localizedMessage ?: "Ошибка входа" }
            _isSocialLoading.value = false
        }
    }

    fun requestGoogleOAuthUrl(onOpenUrl: (String) -> Unit) {
        viewModelScope.launch {
            _isSocialLoading.value = true
            _socialError.value = null
            socialRepository.resolveGoogleOAuthUrl()
                .onSuccess { url -> onOpenUrl(url) }
                .onFailure { err -> _socialError.value = err.localizedMessage }
            _isSocialLoading.value = false
        }
    }

    fun completeGoogleOAuth(authCode: String) {
        viewModelScope.launch {
            _isSocialLoading.value = true
            _socialError.value = null
            socialRepository.completeGoogleOAuth(authCode)
                .onSuccess {
                    _pendingConfirmationEmail.value = null
                    val pub = accountState.value.publicId
                    _messages.tryEmit("Вход через Google выполнен${if (pub.isNotBlank()) " ($pub)" else ""}")
                    scheduleAutoSync(delayMs = 800L)
                }
                .onFailure { err -> _socialError.value = err.localizedMessage ?: "Ошибка входа через Google" }
            _isSocialLoading.value = false
        }
    }

    fun verifyEmailOtp(email: String, code: String) {
        viewModelScope.launch {
            _isSocialLoading.value = true
            _socialError.value = null
            val isLogin = _pendingOtpIsLogin.value
            socialRepository.verifyEmailOtp(email, code, isLogin = isLogin)
                .onSuccess {
                    _pendingConfirmationEmail.value = null
                    _pendingOtpIsLogin.value = false
                    val pub = accountState.value.publicId
                    _messages.tryEmit(if (isLogin) "Вход подтверждён! Ваш ID: $pub" else "Почта подтверждена! Ваш ID: $pub")
                    scheduleAutoSync(delayMs = 800L)
                }
                .onFailure { err -> _socialError.value = err.localizedMessage ?: "Неверный код подтверждения" }
            _isSocialLoading.value = false
        }
    }

    fun signInWithGoogleIdToken(idToken: String, nonce: String = "") {
        viewModelScope.launch {
            _isSocialLoading.value = true
            _socialError.value = null
            socialRepository.signInWithGoogleIdToken(idToken, nonce)
                .onSuccess {
                    _pendingConfirmationEmail.value = null
                    val pub = accountState.value.publicId
                    _messages.tryEmit("Вход через Google выполнен! ID: $pub")
                    scheduleAutoSync(delayMs = 800L)
                }
                .onFailure { err -> _socialError.value = err.localizedMessage ?: "Ошибка входа через Google" }
            _isSocialLoading.value = false
        }
    }

    fun cancelGoogleOAuthAttempt() {
        socialRepository.cancelGoogleOAuthAttempt()
    }

    fun signOutAccount() {
        viewModelScope.launch {
            socialRepository.signOut()
            _pendingConfirmationEmail.value = null
            _messages.tryEmit("Вы вышли из аккаунта")
        }
    }

    fun deleteAccount() {
        viewModelScope.launch {
            _isSocialLoading.value = true
            _socialError.value = null
            socialRepository.deleteAccount()
                .onSuccess {
                    _pendingConfirmationEmail.value = null
                    _messages.tryEmit("Аккаунт удалён")
                }
                .onFailure { err ->
                    _socialError.value = err.localizedMessage ?: "Не удалось удалить аккаунт"
                }
            _isSocialLoading.value = false
        }
    }

    fun reportCommunityTrack(track: CommunityTrackEntity, reason: String) {
        viewModelScope.launch {
            repository.incrementCommunityReport(track.id)
            socialRepository.reportCommunityTrack(track, reason)
                .onSuccess { _messages.tryEmit("Жалоба отправлена — трек проверит модерация") }
                .onFailure { _messages.tryEmit(it.localizedMessage ?: "Жалоба учтена локально") }
        }
    }

    fun loadModerationQueue() {
        viewModelScope.launch {
            _isSocialLoading.value = true
            socialRepository.fetchPendingModerationTracks()
                .onSuccess { _pendingModerationTracks.value = it }
                .onFailure { _socialError.value = it.localizedMessage }
            _isSocialLoading.value = false
        }
    }

    fun moderateCommunityTrack(remoteId: String, approve: Boolean, reason: String = "") {
        viewModelScope.launch {
            socialRepository.moderateCloudTrack(remoteId, approve, reason)
                .onSuccess {
                    _pendingModerationTracks.value = _pendingModerationTracks.value.filterNot { it.remoteId == remoteId }
                    syncCloudCommunityTracks()
                    _messages.tryEmit(if (approve) "Трек одобрен" else "Трек отклонён")
                }
                .onFailure { _messages.tryEmit(it.localizedMessage ?: "Ошибка модерации") }
        }
    }

    fun refreshFriends() {
        viewModelScope.launch {
            _isSocialLoading.value = true
            socialRepository.refreshFriends()
                .onFailure { err -> _socialError.value = err.localizedMessage }
            _isSocialLoading.value = false
        }
    }

    fun searchCloudUsers(query: String) {
        if (query.trim().length < 2) {
            _cloudUserSearchResults.value = emptyList()
            return
        }
        viewModelScope.launch {
            _isSocialLoading.value = true
            _socialError.value = null
            socialRepository.searchCloudUsers(query)
                .onSuccess { _cloudUserSearchResults.value = it }
                .onFailure { _socialError.value = it.localizedMessage }
            _isSocialLoading.value = false
        }
    }

    fun addFriendByCode(code: String) {
        viewModelScope.launch {
            socialRepository.addFriendByCode(code)
                .onSuccess { added -> _messages.tryEmit("Добавлено в друзья: ${added.displayName}") }
                .onFailure { err -> _messages.tryEmit(err.localizedMessage ?: "Неверный код визитки") }
        }
    }

    fun sendFriendRequest(target: FriendEntity) {
        viewModelScope.launch {
            socialRepository.sendCloudFriendRequest(target)
                .onSuccess {
                    _cloudUserSearchResults.value = _cloudUserSearchResults.value.filterNot { it.id == target.id }
                    _messages.tryEmit("Заявка отправлена: ${target.displayName}")
                }
                .onFailure { _messages.tryEmit(it.localizedMessage ?: "Ошибка заявки") }
        }
    }

    fun acceptFriend(friend: FriendEntity) {
        viewModelScope.launch {
            socialRepository.acceptFriend(friend)
                .onSuccess { _messages.tryEmit("Теперь вы друзья с ${friend.displayName}") }
        }
    }

    fun removeFriend(friend: FriendEntity) {
        viewModelScope.launch {
            socialRepository.removeFriend(friend)
                .onSuccess { _messages.tryEmit("Удалено из друзей: ${friend.displayName}") }
        }
    }

    fun syncChatMessages(peerId: String) {
        viewModelScope.launch { socialRepository.syncMessages(peerId) }
    }

    fun sendTextMessage(peerId: String, text: String) {
        viewModelScope.launch {
            socialRepository.sendTextMessage(peerId, text)
                .onFailure { _messages.tryEmit(it.localizedMessage ?: "Не удалось отправить") }
        }
    }

    fun sendTrackToFriend(peerId: String, track: TrackEntity) {
        viewModelScope.launch {
            socialRepository.sendTrackMessage(peerId, track)
                .onSuccess { _messages.tryEmit("Трек отправлен в чат") }
                .onFailure { _messages.tryEmit(it.localizedMessage ?: "Ошибка отправки трека") }
        }
    }

    fun sendThemeToFriend(peerId: String, themeName: String = "Мой стиль VibeMusic") {
        val code = exportThemeCode(profileName = themeName)
        viewModelScope.launch {
            socialRepository.sendThemeMessage(peerId, themeName, code)
                .onSuccess { _messages.tryEmit("Стиль отправлен в чат!") }
                .onFailure { _messages.tryEmit(it.localizedMessage ?: "Ошибка отправки стиля") }
        }
    }

    fun playSharedChatTrack(title: String, artist: String, artworkUri: String?, remoteId: String, uri: String) {
        viewModelScope.launch {
            val localMatch = allTracks.value.firstOrNull { tr ->
                (uri.isNotBlank() && tr.uri == uri) ||
                    (remoteId.isNotBlank() && tr.remoteId == remoteId) ||
                    (TrackMetadataCleaner.coreTitleKey(tr.title, tr.artist) == TrackMetadataCleaner.coreTitleKey(title, artist) &&
                        TrackMetadataCleaner.artistsMatch(tr.artist, artist))
            }
            if (localMatch != null) {
                playerController.playQueue(listOf(localMatch), 0)
                return@launch
            }
            if (uri.startsWith("http")) {
                playerController.playQueue(
                    listOf(
                        TrackEntity(
                            id = 0L,
                            title = title,
                            artist = artist,
                            album = "От друга",
                            durationMs = 0L,
                            uri = uri,
                            artworkUri = artworkUri,
                            remoteId = remoteId.takeIf { it.isNotBlank() }
                        )
                    ),
                    0
                )
                return@launch
            }
            playChartTrack(
                AggregatedChartTrack(
                    consensusRank = 1,
                    title = title,
                    artist = artist,
                    artworkUrl = artworkUri.orEmpty(),
                    averageRank = 1.0,
                    sourceCount = 1,
                    sourcesSummary = "Чат с другом"
                )
            )
        }
    }

    fun syncCloudCommunityTracks() {
        viewModelScope.launch {
            socialRepository.syncCloudCommunityTracks()
                .onSuccess { added ->
                    if (added > 0) _messages.tryEmit("Синхронизировано новых треков авторов: $added")
                    else _messages.tryEmit("Чарт авторов актуален")
                }
                .onFailure { _messages.tryEmit("Ошибка синхронизации чарта: ${it.localizedMessage ?: "сеть"}") }
        }
    }

    private fun checkNetworkOnline(context: Context): Boolean {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val active = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(active) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }
}
