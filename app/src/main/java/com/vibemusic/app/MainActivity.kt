package com.vibemusic.app

import android.Manifest
import android.app.DownloadManager
import android.content.BroadcastReceiver
import android.content.IntentFilter
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.view.KeyEvent
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.viewmodel.compose.viewModel
import coil.compose.AsyncImage
import com.vibemusic.app.data.local.PlaylistWithTracks
import com.vibemusic.app.data.local.TrackEntity
import com.vibemusic.app.data.local.TrackMetadataCleaner
import com.vibemusic.app.data.prefs.AppPreferences
import com.vibemusic.app.data.prefs.NavBarStyle
import com.vibemusic.app.data.prefs.LayoutActionCommand
import com.vibemusic.app.data.prefs.LayoutNavigationStyle
import com.vibemusic.app.data.prefs.LayoutScreen
import com.vibemusic.app.data.prefs.isSectionVisible
import com.vibemusic.app.data.prefs.rememberScreenLayoutConfig
import com.vibemusic.app.data.remote.NativeGoogleSignInHelper
import com.vibemusic.app.data.remote.isGoogleOAuthCallback
import com.vibemusic.app.player.ShakeDetector
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import com.vibemusic.app.ui.components.AddToPlaylistDialog
import com.vibemusic.app.ui.components.AmbientSoundSheet
import com.vibemusic.app.ui.components.ArtworkImage
import com.vibemusic.app.ui.components.AudioOutputSheet
import com.vibemusic.app.ui.components.AudioTrimmerSheet
import com.vibemusic.app.ui.components.CommunityUploadSheet
import com.vibemusic.app.ui.components.CreatePlaylistDialog
import com.vibemusic.app.ui.components.DuplicateCleanerSheet
import com.vibemusic.app.ui.components.EditTrackMetadataDialog
import com.vibemusic.app.ui.components.EqualizerSheet
import com.vibemusic.app.ui.components.ImportPlaylistDialog
import com.vibemusic.app.ui.components.MiniPlayer
import com.vibemusic.app.ui.components.MoodTagsDialog
import com.vibemusic.app.ui.components.NowPlayingSheet
import com.vibemusic.app.ui.components.SleepTimerSheet
import com.vibemusic.app.ui.components.TrackInfoSheet
import com.vibemusic.app.ui.components.TravelPackSheet
import com.vibemusic.app.ui.components.VibeGlassCard
import com.vibemusic.app.ui.components.VibeJamDialog
import com.vibemusic.app.ui.components.WifiTransferDialog
import com.vibemusic.app.ui.screens.AccountScreen
import com.vibemusic.app.ui.screens.ArtistDetailScreen
import com.vibemusic.app.ui.screens.CarModeScreen
import com.vibemusic.app.ui.screens.CustomizationScreen
import com.vibemusic.app.ui.screens.HomeScreen
import com.vibemusic.app.ui.screens.LibraryFilter
import com.vibemusic.app.ui.screens.LibraryScreen
import com.vibemusic.app.ui.screens.PlaylistDetailScreen
import com.vibemusic.app.ui.screens.ProfileHubScreen
import com.vibemusic.app.ui.screens.SearchScreen
import com.vibemusic.app.ui.screens.SettingsScreen
import com.vibemusic.app.ui.screens.ShareTrackToFriendSheet
import com.vibemusic.app.ui.screens.SocialHubScreen
import com.vibemusic.app.ui.screens.StatsScreen
import com.vibemusic.app.ui.state.MainViewModel
import com.vibemusic.app.ui.theme.SpotifyBlack
import com.vibemusic.app.ui.theme.SpotifyGreen
import com.vibemusic.app.ui.theme.SpotifySurface
import com.vibemusic.app.ui.theme.SpotifyTextPrimary
import com.vibemusic.app.ui.theme.SpotifyTextSecondary
import com.vibemusic.app.ui.theme.VibeMusicTheme
import com.vibemusic.app.update.AppUpdateInfo
import com.vibemusic.app.update.AppUpdateManager
import com.vibemusic.app.update.UpdateCheckResult

enum class BottomTab(val label: String) {
    HOME("Главная"),
    SEARCH("Поиск"),
    LIBRARY("Медиатека"),
    PROFILE("Профиль")
}

class MainActivity : ComponentActivity() {
    private val activityVm: MainViewModel by lazy {
        ViewModelProvider(this)[MainViewModel::class.java]
    }

    private val updateState by lazy {
        getSharedPreferences("vibemusic_update_state", Context.MODE_PRIVATE)
    }
    private var pendingUpdateDownloadId: Long = -1L
    private var pendingUpdateInfo: AppUpdateInfo? = null
    private var pendingInstallUri: Uri? = null
    var requiresInstallPermission by mutableStateOf(false)
        private set
    private var updateReceiverRegistered = false
    private var updateVerificationRunning = false

    private fun persistPendingUpdate(downloadId: Long, update: AppUpdateInfo) {
        updateState.edit()
            .putLong("download_id", downloadId)
            .putString("version", update.version)
            .putString("sha256", update.sha256)
            .commit()
    }

    private fun persistVerifiedInstallerUri(uri: Uri) {
        pendingInstallUri = uri
        updateState.edit()
            .remove("download_id")
            .remove("version")
            .remove("sha256")
            .putString("install_uri", uri.toString())
            .commit()
    }

    private fun clearPendingUpdate() {
        pendingUpdateDownloadId = -1L
        pendingUpdateInfo = null
        pendingInstallUri = null
        requiresInstallPermission = false
        updateState.edit().clear().commit()
    }

    private fun canInstallPackages(): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.O || packageManager.canRequestPackageInstalls()

    private fun launchPendingPackageInstaller() {
        val uri = pendingInstallUri
            ?: updateState.getString("install_uri", null)?.let(Uri::parse)
            ?: return
        pendingInstallUri = uri

        if (!canInstallPackages()) {
            requiresInstallPermission = true
            return
        }

        val installIntent = Intent(Intent.ACTION_VIEW)
            .setDataAndType(uri, AppUpdateManager.APK_MIME_TYPE)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

        runCatching { startActivity(installIntent) }
            .onSuccess { clearPendingUpdate() }
            .onFailure {
                requiresInstallPermission = true
                activityVm.showMessage("Android не смог открыть установщик. Проверьте разрешение на установку приложений.")
            }
    }

    fun openInstallPermissionSettings() {
        if (canInstallPackages()) {
            launchPendingPackageInstaller()
            return
        }

        requiresInstallPermission = true
        val settingsIntent = Intent(
            Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
            Uri.parse("package:$packageName")
        )
        runCatching { startActivity(settingsIntent) }
            .onFailure {
                activityVm.showMessage("Откройте настройки Android → Специальный доступ → Установка неизвестных приложений → VibeMusic.")
            }
    }

    fun dismissInstallPermissionPrompt() {
        requiresInstallPermission = false
    }

    override fun onResume() {
        super.onResume()
        val restoredUri = updateState.getString("install_uri", null)?.let(Uri::parse)
        if (restoredUri != null) {
            pendingInstallUri = restoredUri
            if (canInstallPackages()) {
                launchPendingPackageInstaller()
            } else {
                requiresInstallPermission = true
            }
        }
    }

    /**
     * DownloadManager can finish after Android kills the app process. Keep the
     * download ID and checksum in app-private preferences so the next launch
     * can resume verification and open the installer instead of losing the update.
     */
    private fun restorePendingUpdateDownload() {
        val savedInstallerUri = updateState.getString("install_uri", null)
        if (!savedInstallerUri.isNullOrBlank()) {
            pendingInstallUri = runCatching { Uri.parse(savedInstallerUri) }.getOrNull()
            requiresInstallPermission = pendingInstallUri != null && !canInstallPackages()
            if (pendingInstallUri == null) clearPendingUpdate()
            return
        }

        val downloadId = updateState.getLong("download_id", -1L)
        val version = updateState.getString("version", null).orEmpty()
        val sha256 = updateState.getString("sha256", null).orEmpty().lowercase()
        if (downloadId <= 0L || version.isBlank() || !Regex("^[0-9a-f]{64}$").matches(sha256)) {
            clearPendingUpdate()
            return
        }

        pendingUpdateDownloadId = downloadId
        pendingUpdateInfo = AppUpdateInfo(
            version = version,
            apkUrl = "",
            sha256 = sha256,
            releaseNotes = ""
        )
        processCompletedUpdate(downloadId)
    }

    private val updateDownloadReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (intent.action != DownloadManager.ACTION_DOWNLOAD_COMPLETE) return
            val completedId = intent.getLongExtra(DownloadManager.EXTRA_DOWNLOAD_ID, -1L)
            if (completedId <= 0L || completedId != pendingUpdateDownloadId) return
            processCompletedUpdate(completedId)
        }
    }

    private fun processCompletedUpdate(downloadId: Long) {
        val update = pendingUpdateInfo ?: return
        if (updateVerificationRunning) return
        updateVerificationRunning = true

        // APK verification reads the full file; keep disk I/O and hashing off
        // the main thread to avoid freezing the player on slower devices.
        lifecycleScope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val manager = getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
                    val status = manager.query(DownloadManager.Query().setFilterById(downloadId)).use { cursor ->
                        if (!cursor.moveToFirst()) error("Файл обновления не найден в загрузках.")
                        cursor.getInt(cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS))
                    }

                    if (status == DownloadManager.STATUS_PENDING || status == DownloadManager.STATUS_RUNNING ||
                        status == DownloadManager.STATUS_PAUSED
                    ) return@runCatching null
                    if (status != DownloadManager.STATUS_SUCCESSFUL) {
                        error("Не удалось загрузить обновление VibeMusic. Попробуйте ещё раз.")
                    }

                    val apkUri = manager.getUriForDownloadedFile(downloadId)
                        ?: error("Загруженный APK не найден.")
                    if (!AppUpdateManager.verifyDownloadedFile(this@MainActivity, apkUri, update.sha256)) {
                        error("Проверка обновления не пройдена. Установка отменена.")
                    }
                    apkUri
                }
            }

            updateVerificationRunning = false
            if (isFinishing || isDestroyed) return@launch

            result.onSuccess { apkUri ->
                // null means DownloadManager is still working; keep the saved state
                // and wait for ACTION_DOWNLOAD_COMPLETE.
                if (apkUri == null) return@onSuccess

                // Save the verified URI before navigating to system settings.
                // This survives process recreation while the user enables installs.
                persistVerifiedInstallerUri(apkUri)
                if (canInstallPackages()) {
                    launchPendingPackageInstaller()
                } else {
                    requiresInstallPermission = true
                    activityVm.showMessage("Разрешите VibeMusic устанавливать обновления в настройках Android.")
                    openInstallPermissionSettings()
                }
            }.onFailure {
                clearPendingUpdate()
                activityVm.showMessage(it.message ?: "Не удалось проверить обновление.")
            }
        }
    }

    fun downloadAndInstallUpdate(update: AppUpdateInfo) {
        runCatching {
            val downloadId = AppUpdateManager.enqueueDownload(this, update)
            pendingUpdateInfo = update
            pendingUpdateDownloadId = downloadId
            persistPendingUpdate(downloadId, update)
            activityVm.showMessage("Загружаем VibeMusic ${update.version}…")
        }.onFailure {
            clearPendingUpdate()
            activityVm.showMessage("Не удалось начать загрузку обновления: ${it.message ?: "ошибка"}")
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val updateFilter = IntentFilter(DownloadManager.ACTION_DOWNLOAD_COMPLETE)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            registerReceiver(updateDownloadReceiver, updateFilter, Context.RECEIVER_NOT_EXPORTED)
        } else {
            @Suppress("DEPRECATION")
            registerReceiver(updateDownloadReceiver, updateFilter)
        }
        updateReceiverRegistered = true
        restorePendingUpdateDownload()
        enableEdgeToEdge()
        handleWidgetOrTileIntent(intent)
        setContent {
            val prefsState by activityVm.preferencesState.collectAsState()
            VibeMusicTheme(prefs = prefsState) {
                VibeMusicRoot(activityVm)
            }
        }
    }

    override fun onDestroy() {
        if (updateReceiverRegistered) {
            runCatching { unregisterReceiver(updateDownloadReceiver) }
            updateReceiverRegistered = false
        }
        super.onDestroy()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleWidgetOrTileIntent(intent)
    }

    private fun handleWidgetOrTileIntent(intent: Intent?) {
        if (intent?.getStringExtra("extra_action") == "play_my_wave") {
            activityVm.playMyWave()
        }
        val uri = intent?.data
        if (uri != null && isGoogleOAuthCallback(
                action = intent?.action,
                scheme = uri.scheme,
                host = uri.host,
                path = uri.path
            )
        ) {
            val error = uri.getQueryParameter("error_description")
                ?: uri.getQueryParameter("error")
            val authCode = uri.getQueryParameter("code").orEmpty()
            when {
                !error.isNullOrBlank() -> {
                    activityVm.cancelGoogleOAuthAttempt()
                    activityVm.showMessage("Ошибка авторизации: $error")
                }
                authCode.isNotBlank() && authCode.length <= 2048 -> {
                    activityVm.completeGoogleOAuth(authCode)
                }
                else -> {
                    activityVm.cancelGoogleOAuthAttempt()
                    activityVm.showMessage("Google не вернул код авторизации. Запустите вход ещё раз.")
                }
            }
        }
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        if (activityVm.preferencesState.value.volumeLongPressSkip &&
            (keyCode == KeyEvent.KEYCODE_VOLUME_UP || keyCode == KeyEvent.KEYCODE_VOLUME_DOWN)
        ) {
            event?.startTracking()
        }
        return super.onKeyDown(keyCode, event)
    }

    override fun onKeyLongPress(keyCode: Int, event: KeyEvent?): Boolean {
        if (activityVm.preferencesState.value.volumeLongPressSkip) {
            when (keyCode) {
                KeyEvent.KEYCODE_VOLUME_UP -> {
                    activityVm.playerController.skipNext()
                    return true
                }
                KeyEvent.KEYCODE_VOLUME_DOWN -> {
                    activityVm.playerController.skipPrevious()
                    return true
                }
            }
        }
        return super.onKeyLongPress(keyCode, event)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VibeMusicRoot(vm: MainViewModel = viewModel()) {
    val context = LocalContext.current
    val layoutConfig = rememberScreenLayoutConfig()
    var availableUpdate by remember { mutableStateOf<AppUpdateInfo?>(null) }
    var isCheckingAppUpdate by remember { mutableStateOf(false) }
    var appUpdateStatus by remember { mutableStateOf<String?>(null) }
    val uiScope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    val allTracks by vm.allTracks.collectAsState()
    val favoriteTracks by vm.favoriteTracks.collectAsState()
    val downloadedTracks by vm.downloadedTracks.collectAsState()
    val localTracks by vm.localTracks.collectAsState()
    val recentTracks by vm.recentTracks.collectAsState()
    val mostPlayedTracks by vm.mostPlayedTracks.collectAsState()
    val playlists by vm.playlists.collectAsState()
    val downloadedRemoteIds by vm.downloadedRemoteIds.collectAsState()
    val playbackState by vm.playbackState.collectAsState()
    val sleepTimerState by vm.sleepTimerState.collectAsState()
    val equalizerState by vm.equalizerState.collectAsState()
    val prefsState by vm.preferencesState.collectAsState()
    val isOnline by vm.isOnline.collectAsState()
    val isScanning by vm.isScanning.collectAsState()
    val onlineQuery by vm.onlineQuery.collectAsState()
    val onlineResults by vm.onlineResults.collectAsState()
    val isSearchingOnline by vm.isSearchingOnline.collectAsState()
    val onlineError by vm.onlineError.collectAsState()
    val downloadProgress by vm.downloadProgress.collectAsState()
    val downloadingChartKeys by vm.downloadingChartKeys.collectAsState()
    val downloadingPlayingUris by vm.downloadingPlayingUris.collectAsState()
    val isUpdatingYtDlp by vm.isUpdatingYtDlp.collectAsState()
    val lyricsText by vm.lyricsText.collectAsState()
    val translatedLyrics by vm.translatedLyrics.collectAsState()
    val showLyricsTranslation by vm.showLyricsTranslation.collectAsState()
    val isTranslatingLyrics by vm.isTranslatingLyrics.collectAsState()
    val isLoadingLyrics by vm.isLoadingLyrics.collectAsState()
    val importStatus by vm.importStatus.collectAsState()
    val charts by vm.charts.collectAsState()
    val chartRegion by vm.chartRegion.collectAsState()
    val chartPlatform by vm.chartPlatform.collectAsState()
    val chartFromDays by vm.chartFromDays.collectAsState()
    val chartToDays by vm.chartToDays.collectAsState()
    val chartsError by vm.chartsError.collectAsState()
    val isLoadingCharts by vm.isLoadingCharts.collectAsState()
    val waveRecommendations by vm.waveRecommendations.collectAsState()
    val waveSeedTracks by vm.waveSeedTracks.collectAsState()
    val currentWaveform by vm.currentWaveform.collectAsState()
    val savedQueues by vm.savedQueues.collectAsState()
    val artistOnlineTracks by vm.artistOnlineTracks.collectAsState()
    val isLoadingArtistOnline by vm.isLoadingArtistOnline.collectAsState()
    val travelPackStatus by vm.travelPackStatus.collectAsState()
    val wifiIsRunning by vm.wifiTransferServer.isRunning.collectAsState()
    val wifiUrl by vm.wifiTransferServer.serverUrl.collectAsState()
    val wifiUploadedCount by vm.wifiTransferServer.uploadedCount.collectAsState()
    val statsSummary by vm.statsSummary.collectAsState()
    val smartCacheSizeMb by vm.smartCacheSizeMb.collectAsState()
    val jamRunning by vm.vibeJamServer.isRunning.collectAsState()
    val jamUrl by vm.vibeJamServer.jamUrl.collectAsState()
    val jamGuestCount by vm.vibeJamServer.guestRequestsCount.collectAsState()
    val dailyMixes by vm.dailyMixes.collectAsState()
    val ambientState by vm.ambientSoundEngine.state.collectAsState()
    val currentTechInfo by vm.currentTrackTechInfo.collectAsState()
    val musicVideoState by vm.musicVideoState.collectAsState()
    val selectedDiscoveryCategory by vm.selectedDiscoveryCategory.collectAsState()
    val discoveryTracks by vm.discoveryTracks.collectAsState()
    val isLoadingDiscovery by vm.isLoadingDiscovery.collectAsState()
    val communityTracks by vm.communityTracks.collectAsState()
    val accountState by vm.accountState.collectAsState()
    val isLibrarySyncing by vm.isLibrarySyncing.collectAsState()
    val friends by vm.friends.collectAsState()
    val cloudSearchResults by vm.cloudUserSearchResults.collectAsState()
    val isSocialLoading by vm.isSocialLoading.collectAsState()
    val socialError by vm.socialError.collectAsState()
    val pendingConfirmationEmail by vm.pendingConfirmationEmail.collectAsState()
    val pendingOtpIsLogin by vm.pendingOtpIsLogin.collectAsState()
    val isVerifyingCommunityPublish by vm.isVerifyingCommunityPublish.collectAsState()
    val communityPublishError by vm.communityPublishError.collectAsState()

    var currentTab by remember { mutableStateOf(BottomTab.HOME) }
    var libraryFilter by remember { mutableStateOf(LibraryFilter.ALL) }
    var showSettings by remember { mutableStateOf(false) }
    var showStats by remember { mutableStateOf(false) }
    var showCustomization by remember { mutableStateOf(false) }
    var showHudEditor by remember { mutableStateOf(false) }
    var showAccount by remember { mutableStateOf(false) }
    var showSocialHub by remember { mutableStateOf(false) }
    var showCarMode by remember { mutableStateOf(false) }
    var trackToShareToFriend by remember { mutableStateOf<TrackEntity?>(null) }
    var showNowPlaying by remember { mutableStateOf(false) }
    var selectedArtist by remember { mutableStateOf<String?>(null) }
    var artistPickerChoices by remember { mutableStateOf<List<String>?>(null) }
    val openArtistSmart: (String) -> Unit = { raw ->
        val parts = TrackMetadataCleaner.splitArtists(raw)
        if (parts.size > 1) {
            artistPickerChoices = parts
        } else {
            selectedArtist = parts.firstOrNull() ?: raw
            showNowPlaying = false
        }
    }
    var showTravelPack by remember { mutableStateOf(false) }
    var showWifiTransfer by remember { mutableStateOf(false) }
    var showVibeJam by remember { mutableStateOf(false) }
    var showAmbientMixer by remember { mutableStateOf(false) }
    var showDuplicateCleaner by remember { mutableStateOf(false) }
    var showUploadCommunity by remember { mutableStateOf(false) }
    var pickedCommunityAudioUri by remember { mutableStateOf<android.net.Uri?>(null) }
    var pickedCommunityAudioLabel by remember { mutableStateOf("Выбрать аудио") }
    var pickedCommunityCoverUri by remember { mutableStateOf<android.net.Uri?>(null) }
    var pendingThemeNameForExport by remember { mutableStateOf("") }
    var trackForInfo by remember { mutableStateOf<TrackEntity?>(null) }
    var playlistM3u8ExportTarget by remember { mutableStateOf<PlaylistWithTracks?>(null) }
    var trackToTrim by remember { mutableStateOf<TrackEntity?>(null) }
    var trackForMoodTags by remember { mutableStateOf<TrackEntity?>(null) }
    var batchIdsForPlaylist by remember { mutableStateOf<Set<Long>?>(null) }
    var batchIdsForMoodTags by remember { mutableStateOf<Set<Long>?>(null) }
    var selectedPlaylistId by remember { mutableStateOf<Long?>(null) }
    var showEqualizer by remember { mutableStateOf(false) }
    var showAudioOutput by remember { mutableStateOf(false) }
    var showSleepTimer by remember { mutableStateOf(false) }
    var showCreatePlaylist by remember { mutableStateOf(false) }
    var showImportPlaylist by remember { mutableStateOf(false) }
    var trackForPlaylist by remember { mutableStateOf<TrackEntity?>(null) }
    var trackToDeleteConfirm by remember { mutableStateOf<TrackEntity?>(null) }
    var trackToEditMetadata by remember { mutableStateOf<TrackEntity?>(null) }

    // Permissions
    val requiredPermissions = remember {
        buildList {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                add(Manifest.permission.READ_MEDIA_AUDIO)
                add(Manifest.permission.POST_NOTIFICATIONS)
            } else {
                add(Manifest.permission.READ_EXTERNAL_STORAGE)
            }
        }.toTypedArray()
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { granted ->
        val audioGranted = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            granted[Manifest.permission.READ_MEDIA_AUDIO] == true
        } else {
            granted[Manifest.permission.READ_EXTERNAL_STORAGE] == true
        }
        if (audioGranted) {
            vm.scanDeviceMusic(silent = true)
        }
    }

    val wallpaperPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            vm.importWallpaper(uri)
        }
    }

    val logoPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            vm.importCustomLogo(uri)
        }
    }

    val customFontPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            vm.importCustomFont(uri)
        }
    }

    val backupExportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) {
            vm.exportBackup(uri)
        }
    }

    val backupImportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            vm.importBackup(uri)
        }
    }

    val playlistM3u8ExportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("audio/x-mpegurl")
    ) { uri ->
        val target = playlistM3u8ExportTarget
        playlistM3u8ExportTarget = null
        if (uri != null && target != null) {
            vm.exportPlaylistM3u8(uri, target)
        }
    }

    val themeExportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        val themeName = pendingThemeNameForExport
        pendingThemeNameForExport = ""
        if (uri != null) {
            vm.exportThemeToUri(uri, themeName)
        }
    }

    val themeImportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            vm.importThemeFromUri(uri)
        }
    }

    val communityAudioPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            pickedCommunityAudioUri = uri
            pickedCommunityAudioLabel = uri.lastPathSegment?.substringAfterLast('/') ?: "Аудиофайл выбран"
        }
    }

    val communityCoverPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            pickedCommunityCoverUri = uri
        }
    }

    val accountAvatarPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            vm.importAccountAvatar(uri)
        }
    }

    val shakeDetector = remember {
        ShakeDetector(context) {
            vm.playerController.skipNext()
            vm.showMessage("Трек пропущен встряхиванием")
        }
    }
    LaunchedEffect(prefsState.shakeToSkip, prefsState.shakeSensitivity, playbackState.isPlaying) {
        shakeDetector.setActive(prefsState.shakeToSkip && playbackState.isPlaying, prefsState.shakeSensitivity)
    }
    DisposableEffect(Unit) {
        onDispose { shakeDetector.setActive(false, 1f) }
    }

    LaunchedEffect(Unit) {
        val audioPerm = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            Manifest.permission.READ_MEDIA_AUDIO
        } else {
            Manifest.permission.READ_EXTERNAL_STORAGE
        }
        if (ContextCompat.checkSelfPermission(context, audioPerm) == PackageManager.PERMISSION_GRANTED) {
            vm.scanDeviceMusic(silent = true)
        } else {
            permissionLauncher.launch(requiredPermissions)
        }
    }

    LaunchedEffect(Unit) {
        vm.messages.collect { msg ->
            snackbarHostState.showSnackbar(msg)
        }
    }

    // Non-intrusive Clipboard Music Link & VibeMusic Theme Detector
    var clipboardMusicUrl by remember { mutableStateOf<String?>(null) }
    var clipboardThemeCode by remember { mutableStateOf<String?>(null) }
    var lastHandledClipboard by remember { mutableStateOf("") }
    val lifecycleOwner = LocalLifecycleOwner.current
    var lastUpdateCheckElapsedMs by remember { mutableStateOf(0L) }
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                val now = SystemClock.elapsedRealtime()
                val checkIntervalMs = 6L * 60L * 60L * 1000L
                if (lastUpdateCheckElapsedMs == 0L || now - lastUpdateCheckElapsedMs >= checkIntervalMs) {
                    lastUpdateCheckElapsedMs = now
                    uiScope.launch {
                        availableUpdate = AppUpdateManager.checkForUpdate(BuildConfig.VERSION_NAME)
                    }
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    val windowInfo = LocalWindowInfo.current
    fun readClipboardWhenFocused() {
        // Android 10+ denies clipboard reads to windows without focus; never touch it at launch.
        if (!windowInfo.isWindowFocused) return
        runCatching {
            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            val clip = cm.primaryClip?.getItemAt(0)?.coerceToText(context)?.toString()?.trim().orEmpty()
            if (clip.isNotBlank() && clip != lastHandledClipboard) {
                val themeMatch = Regex("""(VM[12]:[A-Za-z0-9+/=_-]+)""").find(clip)?.groupValues?.getOrNull(1)
                val isMusicLink = listOf("open.spotify.com/", "music.yandex.", "soundcloud.com/", "music.apple.com/", "youtube.com/playlist")
                    .any { clip.contains(it, ignoreCase = true) }
                if (themeMatch != null) {
                    clipboardThemeCode = themeMatch
                } else if (isMusicLink) {
                    clipboardMusicUrl = clip
                }
            }
        }
    }
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) readClipboardWhenFocused()
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    LaunchedEffect(windowInfo) {
        snapshotFlow { windowInfo.isWindowFocused }
            .distinctUntilChanged()
            .collect { focused -> if (focused) readClipboardWhenFocused() }
    }

    val currentTrackFavorite = remember(playbackState.currentTrack, favoriteTracks) {
        val cur = playbackState.currentTrack
        cur != null && favoriteTracks.any { fav ->
            (cur.id > 0L && fav.id == cur.id) ||
                fav.uri == cur.uri ||
                (!cur.remoteId.isNullOrBlank() && fav.remoteId == cur.remoteId) ||
                (TrackMetadataCleaner.coreTitleKey(fav.title, fav.artist) == TrackMetadataCleaner.coreTitleKey(cur.title, cur.artist) &&
                    TrackMetadataCleaner.artistsMatch(fav.artist, cur.artist))
        }
    }

    // Hierarchical Android System Back Gesture / Button Handling
    val canHandleRootBack = showAudioOutput || showCarMode || showHudEditor || showNowPlaying || showCustomization || showAccount ||
        showSocialHub || showStats || showSettings || selectedPlaylistId != null || selectedArtist != null ||
        (currentTab == BottomTab.SEARCH && selectedDiscoveryCategory != null) ||
        currentTab != BottomTab.HOME

    BackHandler(enabled = canHandleRootBack) {
        when {
            showAudioOutput -> showAudioOutput = false
            showCarMode -> showCarMode = false
            showHudEditor -> showHudEditor = false
            showNowPlaying -> showNowPlaying = false
            showCustomization -> showCustomization = false
            showAccount -> showAccount = false
            showSocialHub -> showSocialHub = false
            showStats -> showStats = false
            showSettings -> showSettings = false
            selectedPlaylistId != null -> selectedPlaylistId = null
            selectedArtist != null -> selectedArtist = null
            currentTab == BottomTab.SEARCH && selectedDiscoveryCategory != null -> vm.closeDiscoveryCategory()
            currentTab != BottomTab.HOME -> currentTab = BottomTab.HOME
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(SpotifyBlack)
    ) {
        // Optional Wallpaper Layer
        if (!prefsState.wallpaperUri.isNullOrBlank()) {
            AsyncImage(
                model = prefsState.wallpaperUri,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                alpha = prefsState.wallpaperAlpha,
                modifier = Modifier.fillMaxSize()
            )
        }

        Scaffold(
            containerColor = Color.Transparent,
            snackbarHost = {
                SnackbarHost(snackbarHostState) { data ->
                    Snackbar(
                        snackbarData = data,
                        containerColor = Color(0xFF1F2430),
                        contentColor = Color.White,
                        actionColor = SpotifyGreen,
                        shape = RoundedCornerShape(14.dp)
                    )
                }
            },
            bottomBar = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color(0xFF0E0F15).copy(alpha = 0.95f))
                        .navigationBarsPadding()
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(1.dp)
                            .background(Color.White.copy(alpha = 0.08f))
                    )
                    MiniPlayer(
                        state = playbackState,
                        style = prefsState.miniPlayerStyle,
                        swipeRightNext = prefsState.playerSwipeRightNext,
                        isFavorite = currentTrackFavorite,
                        onToggleFavorite = { playbackState.currentTrack?.let { vm.toggleFavorite(it) } },
                        onOpenAudioOutput = { showAudioOutput = true },
                        onClick = { showNowPlaying = true },
                        onPlayPause = { vm.playerController.togglePlayPause() },
                        onNext = { vm.playerController.skipNext() },
                        onPrevious = { vm.playerController.skipPrevious(forceTrackSwitch = true) },
                        customActions = layoutConfig.actions,
                        onCustomAction = { action ->
                            when (action) {
                                LayoutActionCommand.TOGGLE_FAVORITE -> playbackState.currentTrack?.let { vm.toggleFavorite(it) }
                                LayoutActionCommand.SHUFFLE_LIBRARY -> if (allTracks.isNotEmpty()) vm.playTracks(allTracks.shuffled(), 0)
                                LayoutActionCommand.NEXT_TRACK -> vm.playerController.skipNext()
                                LayoutActionCommand.PREVIOUS_TRACK -> vm.playerController.skipPrevious(forceTrackSwitch = true)
                                LayoutActionCommand.OPEN_HOME -> {
                                    showSettings = false
                                    showCustomization = false
                                    showStats = false
                                    showAccount = false
                                    showSocialHub = false
                                    selectedPlaylistId = null
                                    selectedArtist = null
                                    currentTab = BottomTab.HOME
                                }
                                LayoutActionCommand.OPEN_SEARCH -> {
                                    showSettings = false
                                    showCustomization = false
                                    showStats = false
                                    showAccount = false
                                    showSocialHub = false
                                    selectedPlaylistId = null
                                    selectedArtist = null
                                    currentTab = BottomTab.SEARCH
                                }
                                LayoutActionCommand.OPEN_LIBRARY -> {
                                    showSettings = false
                                    showCustomization = false
                                    showStats = false
                                    showAccount = false
                                    showSocialHub = false
                                    selectedPlaylistId = null
                                    selectedArtist = null
                                    currentTab = BottomTab.LIBRARY
                                }
                                LayoutActionCommand.OPEN_PLAYER -> showNowPlaying = true
                                LayoutActionCommand.OPEN_EQUALIZER -> showEqualizer = true
                                LayoutActionCommand.OPEN_AUDIO_OUTPUT -> showAudioOutput = true
                                LayoutActionCommand.OPEN_SLEEP_TIMER -> showSleepTimer = true
                            }
                        }
                    )

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .then(if (layoutConfig.navigationStyle == LayoutNavigationStyle.FLOATING) Modifier.padding(horizontal = 10.dp).clip(RoundedCornerShape(22.dp)).background(Color(0xFF1A1B23)) else Modifier)
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val isHomeRoot = !showSettings && !showCustomization && !showStats && !showAccount && !showSocialHub && selectedPlaylistId == null && selectedArtist == null
                        val navigationOrder = layoutConfig.sectionOrder[LayoutScreen.NAVIGATION].orEmpty()
                        BottomTab.entries
                            .filter { tab ->
                                val id = when (tab) {
                                    BottomTab.HOME -> "home_tab"
                                    BottomTab.SEARCH -> "search_tab"
                                    BottomTab.LIBRARY -> "library_tab"
                                    BottomTab.PROFILE -> "profile_tab"
                                }
                                layoutConfig.isSectionVisible(id)
                            }
                            .sortedBy { tab ->
                                val id = when (tab) {
                                    BottomTab.HOME -> "home_tab"
                                    BottomTab.SEARCH -> "search_tab"
                                    BottomTab.LIBRARY -> "library_tab"
                                    BottomTab.PROFILE -> "profile_tab"
                                }
                                navigationOrder.indexOf(id).let { if (it < 0) Int.MAX_VALUE else it }
                            }
                            .forEach { tab ->
                            val selected = currentTab == tab && isHomeRoot
                            val icon = when (tab) {
                                BottomTab.HOME -> Icons.Default.Home
                                BottomTab.SEARCH -> Icons.Default.Search
                                BottomTab.LIBRARY -> Icons.Default.LibraryMusic
                                BottomTab.PROFILE -> Icons.Default.Person
                            }
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(14.dp))
                                    .clickable {
                                        showSettings = false
                                        showCustomization = false
                                        showStats = false
                                        showAccount = false
                                        showSocialHub = false
                                        selectedPlaylistId = null
                                        selectedArtist = null
                                        currentTab = tab
                                    }
                                    .padding(vertical = 4.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                if (prefsState.navBarStyle == NavBarStyle.TOP_LINE) {
                                    Box(
                                        modifier = Modifier
                                            .padding(bottom = 4.dp)
                                            .width(28.dp)
                                            .height(3.dp)
                                            .clip(CircleShape)
                                            .background(if (selected) SpotifyGreen else Color.Transparent)
                                    )
                                }
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(
                                            if (selected && (prefsState.navBarStyle == NavBarStyle.PILL || layoutConfig.navigationStyle == LayoutNavigationStyle.PILL || layoutConfig.navigationStyle == LayoutNavigationStyle.FLOATING)) {
                                                SpotifyGreen.copy(alpha = 0.16f)
                                            } else Color.Transparent
                                        )
                                        .padding(horizontal = 14.dp, vertical = 4.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = icon,
                                        contentDescription = tab.label,
                                        tint = if (selected) SpotifyGreen else SpotifyTextSecondary,
                                        modifier = Modifier.size(22.dp)
                                    )
                                }
                                if (layoutConfig.navigationStyle != LayoutNavigationStyle.ICONS_ONLY && layoutConfig.navigationStyle != LayoutNavigationStyle.RAIL) Text(
                                    text = tab.label,
                                    color = if (selected) SpotifyGreen else SpotifyTextSecondary,
                                    fontSize = 11.sp,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (prefsState.navBarStyle == NavBarStyle.DOT) {
                                    Box(
                                        modifier = Modifier
                                            .padding(top = 2.dp)
                                            .size(5.dp)
                                            .clip(CircleShape)
                                            .background(if (selected) SpotifyGreen else Color.Transparent)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        ) { innerPadding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .padding(bottom = innerPadding.calculateBottomPadding())
            ) {
                val activePlaylist = selectedPlaylistId?.let { pid ->
                    playlists.firstOrNull { it.playlist.id == pid }
                }

                val navKey = when {
                    showCustomization -> "custom"
                    showAccount -> "account"
                    showSocialHub -> "social"
                    showStats -> "stats"
                    showSettings -> "settings"
                    activePlaylist != null -> "pl_${activePlaylist.playlist.id}"
                    selectedArtist != null -> "art_$selectedArtist"
                    else -> currentTab.name
                }

                AnimatedContent(
                    targetState = navKey,
                    transitionSpec = { fadeIn(tween(220)) togetherWith fadeOut(tween(180)) },
                    label = "rootNav"
                ) { target ->
                    when {
                        target == "custom" -> {
                            CustomizationScreen(
                                prefs = prefsState,
                                onBack = { showCustomization = false },
                                onResetTheme = { vm.resetTheme() },
                                onAccentColorChange = { vm.setAccentColor(it) },
                                onCustomBgColorChange = { vm.setCustomBgColor(it) },
                                onCustomCardColorChange = { vm.setCustomCardColor(it) },
                                onCustomTextColorChange = { vm.setCustomTextColor(it) },
                                onBgPresetChange = { vm.setBgPreset(it) },
                                onFontStyleChange = { vm.setFontStyle(it) },
                                onPickCustomFont = { customFontPicker.launch(arrayOf("*/*")) },
                                onFontScaleChange = { vm.setFontScale(it) },
                                onCornerRadiusChange = { vm.setCornerRadiusDp(it) },
                                onCardCornerRadiusChange = { vm.setCardCornerRadiusDp(it) },
                                onCompactModeChange = { vm.setCompactMode(it) },
                                onPickWallpaper = { wallpaperPicker.launch(arrayOf("image/*")) },
                                onClearWallpaper = { vm.setWallpaperUri(null) },
                                onWallpaperAlphaChange = { vm.setWallpaperAlpha(it) },
                                onLauncherIconChange = { vm.switchLauncherIcon(it) },
                                onPickCustomLogo = { logoPicker.launch(arrayOf("image/*")) },
                                onClearCustomLogo = { vm.setCustomLogoUri(null) },
                                onLogoShapeChange = { vm.setCustomLogoShape(it) },
                                onLogoBorderWidthChange = { vm.setCustomLogoBorderWidthDp(it) },
                                onPlayerLayoutChange = { vm.setPlayerLayout(it) },
                                onApplyHudLayouts = { vm.setHudLayouts(it) },
                                onOpenHudEditor = { showHudEditor = true },
                                onVisualizerStyleChange = { vm.setVisualizerStyle(it) },
                                onSeekbarStyleChange = { vm.setSeekbarStyle(it) },
                                onShowPlayerLyricsPillChange = { vm.setShowPlayerLyricsPill(it) },
                                onKeepScreenOnChange = { vm.setKeepScreenOnLyricsVideo(it) },
                                onHomeSectionVisibleChange = { sec, vis -> vm.setHomeSectionVisible(sec, vis) },
                                onMeshGradientChange = { vm.setMeshGradientBg(it) },
                                onMaterialYouChange = { vm.setMaterialYouDynamic(it) },
                                onHapticsChange = { vm.setHapticsEnabled(it) },
                                onExportThemeCode = { vm.exportThemeCode() },
                                onExportNamedThemeCode = { name -> vm.exportThemeCode(profileName = name) },
                                onImportThemeCode = { vm.importThemeConfig(it) },
                                onExportThemeFile = { name ->
                                    pendingThemeNameForExport = name
                                    val safe = name.trim().replace(Regex("[^a-zA-Zа-яА-Я0-9_-]"), "_").ifBlank { "vibemusic_style" }
                                    themeExportLauncher.launch("$safe.json")
                                },
                                onImportThemeFile = { themeImportLauncher.launch(arrayOf("application/json", "text/plain", "*/*")) },
                                onApplyStylePreset = { vm.applyStylePreset(it) },
                                onNavBarStyleChange = { vm.setNavBarStyle(it) },
                                onMiniPlayerStyleChange = { vm.setMiniPlayerStyle(it) },
                                onPlayButtonStyleChange = { vm.setPlayButtonStyle(it) },
                                onPlayerButtonScaleChange = { vm.setPlayerButtonScale(it) },
                                onPlayerSwipeRightNextChange = { vm.setPlayerSwipeRightNext(it) },
                                onPlayerDockActionsChange = { vm.setPlayerDockActions(it) },
                                savedUserPresets = vm.savedUserThemePresets.collectAsState().value,
                                onSaveUserPreset = { vm.saveUserThemePreset(it) },
                                onApplyUserPreset = { vm.applyUserThemePreset(it) },
                                onRenameUserPreset = { id, name -> vm.renameUserThemePreset(id, name) },
                                onDuplicateUserPreset = { vm.duplicateUserThemePreset(it) },
                                onDeleteUserPreset = { vm.deleteUserThemePreset(it) },
                                onExportUserPresetCode = { vm.exportUserThemePresetCode(it) },
                                onNotify = { vm.showMessage(it) }
                            )
                        }
                        target == "account" -> {
                            AccountScreen(
                                account = accountState,
                                isLoading = isSocialLoading,
                                errorText = socialError,
                                pendingConfirmationEmail = pendingConfirmationEmail,
                                pendingOtpIsLogin = pendingOtpIsLogin,
                                profileCode = vm.exportProfileCode(),
                                onBack = { showAccount = false },
                                onPickAvatar = { accountAvatarPicker.launch(arrayOf("image/*")) },
                                onUpdateProfile = { d, b -> vm.updateProfile(d, b) },
                                onSetShareListening = { vm.setShareListeningStatus(it) },
                                onSignUpCloud = { e, p, u, d -> vm.signUpCloud(e, p, u, d) },
                                onResendConfirmation = { email -> vm.resendConfirmationEmail(email) },
                                onVerifyOtp = { email, code -> vm.verifyEmailOtp(email, code) },
                                onCancelPendingOtp = { vm.cancelPendingOtp() },
                                onSignInCloud = { e, p -> vm.signInCloud(e, p) },
                                onSignInWithGoogle = {
                                    val webClientId = BuildConfig.GOOGLE_WEB_CLIENT_ID
                                    if (webClientId.isNotBlank()) {
                                        uiScope.launch {
                                            val res = NativeGoogleSignInHelper.getGoogleIdToken(context, webClientId)
                                            res.onSuccess { (idToken, rawNonce) ->
                                                vm.signInWithGoogleIdToken(idToken, rawNonce)
                                            }.onFailure { err ->
                                                if (!NativeGoogleSignInHelper.isCancellation(err)) {
                                                    vm.requestGoogleOAuthUrl { url ->
                                                        context.startActivity(Intent(Intent.ACTION_VIEW, android.net.Uri.parse(url)))
                                                    }
                                                }
                                            }
                                        }
                                    } else {
                                        vm.requestGoogleOAuthUrl { url ->
                                            context.startActivity(Intent(Intent.ACTION_VIEW, android.net.Uri.parse(url)))
                                        }
                                    }
                                },
                                onSignOut = { vm.signOutAccount() },
                                onDeleteAccount = { vm.deleteAccount() },
                                onNotify = { vm.showMessage(it) }
                            )
                        }
                        target == "social" -> {
                            SocialHubScreen(
                                account = accountState,
                                friends = friends,
                                cloudSearchResults = cloudSearchResults,
                                allTracks = allTracks,
                                currentPlayingTrack = playbackState.currentTrack,
                                profileCode = vm.exportProfileCode(),
                                observeMessages = { peerId -> vm.observeChatMessages(peerId) },
                                onBack = { showSocialHub = false },
                                onOpenAccount = { showAccount = true },
                                onRefreshFriends = { vm.refreshFriends() },
                                onSearchCloudUsers = { vm.searchCloudUsers(it) },
                                onAddFriendByCode = { vm.addFriendByCode(it) },
                                onSendFriendRequest = { vm.sendFriendRequest(it) },
                                onAcceptFriend = { vm.acceptFriend(it) },
                                onRemoveFriend = { vm.removeFriend(it) },
                                onSyncMessages = { vm.syncChatMessages(it) },
                                onSendTextMessage = { p, txt -> vm.sendTextMessage(p, txt) },
                                onSendTrackToFriend = { p, tr -> vm.sendTrackToFriend(p, tr) },
                                onSendThemeToFriend = { p, name -> vm.sendThemeToFriend(p, name) },
                                onPlaySharedTrack = { tit, art, artUri, rId, uri ->
                                    vm.playSharedChatTrack(tit, art, artUri, rId, uri)
                                },
                                onApplySharedTheme = { code -> vm.importThemeConfig(code) },
                                onNotify = { vm.showMessage(it) }
                            )
                        }
                        target == "stats" -> {
                            StatsScreen(
                                stats = statsSummary,
                                allTracks = allTracks,
                                account = accountState,
                                onOpenAccount = { showAccount = true },
                                onBack = { showStats = false },
                                onLoadPeriod = { vm.loadStats(it) },
                                onPlayTrackByTitle = { tit, art ->
                                    val match = allTracks.firstOrNull {
                                        it.title.equals(tit, ignoreCase = true) && it.artist.equals(art, ignoreCase = true)
                                    } ?: allTracks.firstOrNull { it.title.equals(tit, ignoreCase = true) }
                                    if (match != null) {
                                        vm.playTracks(listOf(match), 0)
                                    } else {
                                        vm.updateOnlineQuery("$art - $tit")
                                        vm.searchOnline("$art - $tit")
                                        showStats = false
                                        currentTab = BottomTab.SEARCH
                                    }
                                }
                            )
                        }
                        target == "settings" -> {
                            SettingsScreen(
                                prefs = prefsState,
                                isUpdatingYtDlp = isUpdatingYtDlp,
                                isScanning = isScanning,
                                smartCacheSizeMb = smartCacheSizeMb,
                                onBack = { showSettings = false },
                                onOpenCustomization = { showCustomization = true },
                                onOpenStats = { showStats = true },
                                onOpenTravelPack = { showTravelPack = true },
                                onOpenWifiTransfer = { showWifiTransfer = true },
                                onOpenVibeJam = { showVibeJam = true },
                                onClearSmartCache = { vm.clearSmartCache() },
                                onSmartCacheChange = { vm.setSmartCacheEnabled(it) },
                                onSmartShuffleChange = { vm.setSmartShuffle(it) },
                                onSmartShuffleModeChange = { vm.setSmartShuffleMode(it) },
                                onAutoBtPlayChange = { vm.setAutoPlayOnBluetooth(it) },
                                onShakeSkipChange = { vm.setShakeToSkip(it) },
                                onVolumeSkipChange = { vm.setVolumeLongPressSkip(it) },
                                onHideAiTracksChange = { vm.setHideAiTracks(it) },
                                onUnblockArtist = { vm.unblockArtist(it) },
                                onClearBlockedArtists = { vm.clearBlockedArtists() },
                                onExportBackup = {
                                    backupExportLauncher.launch("vibemusic_backup.json")
                                },
                                onImportBackup = {
                                    backupImportLauncher.launch(arrayOf("application/json", "*/*"))
                                },
                                onAudioFormatChange = { vm.setAudioFormat(it) },
                                onUpdateYtDlp = { vm.updateYtDlp() },
                                onScanDevice = { vm.scanDeviceMusic() },
                                onEnrichMetadata = { vm.enrichMetadata() },
                                appVersion = BuildConfig.VERSION_NAME,
                                isCheckingAppUpdate = isCheckingAppUpdate,
                                appUpdateStatus = appUpdateStatus,
                                availableAppUpdate = availableUpdate,
                                onCheckAppUpdate = {
                                    if (!isCheckingAppUpdate) {
                                        isCheckingAppUpdate = true
                                        appUpdateStatus = null
                                        uiScope.launch {
                                            when (val result = AppUpdateManager.checkForUpdateDetailed(BuildConfig.VERSION_NAME)) {
                                                is UpdateCheckResult.Available -> {
                                                    availableUpdate = result.info
                                                    appUpdateStatus = "Доступна версия ${result.info.version}"
                                                }
                                                UpdateCheckResult.UpToDate -> {
                                                    appUpdateStatus = "Установлена последняя версия (${BuildConfig.VERSION_NAME})"
                                                }
                                                is UpdateCheckResult.Error -> {
                                                    appUpdateStatus = result.message
                                                }
                                            }
                                            isCheckingAppUpdate = false
                                        }
                                    }
                                },
                                onInstallAppUpdate = { update ->
                                    (context as? MainActivity)?.downloadAndInstallUpdate(update)
                                        ?: vm.showMessage("Не удалось запустить установщик обновления.")
                                }
                            )
                        }
                        target.startsWith("pl_") && activePlaylist != null -> {
                            PlaylistDetailScreen(
                                playlistWithTracks = activePlaylist,
                                currentPlayingUri = playbackState.currentTrack?.uri,
                                isPlaybackPlaying = playbackState.isPlaying,
                                onBack = { selectedPlaylistId = null },
                                onPlayTracks = { list, idx -> vm.playTracks(list, idx) },
                                onToggleFavorite = { vm.toggleFavorite(it) },
                                onPlayNext = { vm.playNext(it) },
                                onAddToQueue = { vm.addToQueue(it) },
                                onAddToPlaylist = { trackForPlaylist = it },
                                onRemoveFromPlaylist = { track ->
                                    vm.removeTrackFromPlaylist(activePlaylist.playlist.id, track.id)
                                },
                                onExportM3u8 = {
                                    playlistM3u8ExportTarget = activePlaylist
                                    val safeName = activePlaylist.playlist.name.replace(Regex("[^a-zA-Zа-яА-Я0-9_-]"), "_")
                                    playlistM3u8ExportLauncher.launch("$safeName.m3u8")
                                },
                                onShareText = {
                                    val textList = activePlaylist.tracks.joinToString("\n") { "${it.artist} — ${it.title}" }
                                    val intent = Intent(Intent.ACTION_SEND).apply {
                                        type = "text/plain"
                                        putExtra(Intent.EXTRA_TEXT, "Плейлист «${activePlaylist.playlist.name}»:\n\n$textList")
                                    }
                                    context.startActivity(Intent.createChooser(intent, "Поделиться плейлистом"))
                                },
                                onShowTrackInfo = { trackForInfo = it }
                            )
                        }
                        target.startsWith("art_") && selectedArtist != null -> {
                            ArtistDetailScreen(
                                artistName = selectedArtist!!,
                                allTracks = allTracks,
                                onlineTracks = artistOnlineTracks,
                                isLoadingOnline = isLoadingArtistOnline,
                                downloadedRemoteIds = downloadedRemoteIds,
                                downloadProgress = downloadProgress,
                                currentPlayingUri = playbackState.currentTrack?.uri,
                                isPlaybackPlaying = playbackState.isPlaying,
                                onBack = { selectedArtist = null },
                                onLoadArtistOnline = { vm.loadArtistOnline(it) },
                                onPlayTracks = { list, idx -> vm.playTracks(list, idx) },
                                onShuffleTracks = { vm.smartShufflePlay(it) },
                                onPlayOnlineTrack = { vm.playOnlineTrack(it) },
                                onDownloadOnlineTrack = { vm.downloadOnlineTrack(it) },
                                onToggleFavorite = { vm.toggleFavorite(it) },
                                onPlayNext = { vm.playNext(it) },
                                onAddToQueue = { vm.addToQueue(it) },
                                onAddToPlaylist = { trackForPlaylist = it },
                                onEditMetadata = { trackToEditMetadata = it },
                                onDeleteTrack = { vm.deleteTrack(it) },
                                isBlocked = AppPreferences.isArtistBlocked(selectedArtist!!, prefsState.blockedArtists),
                                onToggleBlockArtist = {
                                    val art = selectedArtist!!
                                    if (AppPreferences.isArtistBlocked(art, prefsState.blockedArtists)) {
                                        vm.unblockArtist(art)
                                        vm.showMessage("«$art» снова в рекомендациях")
                                    } else {
                                        vm.blockArtist(art)
                                    }
                                }
                            )
                        }
                        target == BottomTab.SEARCH.name -> {
                            SearchScreen(
                                isOnline = isOnline,
                                onlineQuery = onlineQuery,
                                onlineResults = onlineResults,
                                isSearchingOnline = isSearchingOnline,
                                onlineError = onlineError,
                                downloadedRemoteIds = downloadedRemoteIds,
                                downloadProgress = downloadProgress,
                                allLocalTracks = allTracks,
                                currentPlayingUri = playbackState.currentTrack?.uri,
                                isPlaybackPlaying = playbackState.isPlaying,
                                searchHistory = prefsState.searchHistory,
                                onOnlineQueryChange = { vm.updateOnlineQuery(it) },
                                onSearchOnline = { vm.searchOnline() },
                                onCommitSearchHistory = { vm.commitSearchHistory(it) },
                                onVoiceOrLyricsRecognize = { vm.searchByVoiceOrLyrics(it) },
                                onClearSearchHistory = { vm.clearSearchHistory() },
                                onPlayOnlineTrack = { vm.playOnlineTrack(it) },
                                onDownloadOnlineTrack = { vm.downloadOnlineTrack(it) },
                                onPlayLocalTracks = { list, idx -> vm.playTracks(list, idx) },
                                onToggleFavorite = { vm.toggleFavorite(it) },
                                onPlayNext = { vm.playNext(it) },
                                onAddToQueue = { vm.addToQueue(it) },
                                onAddToPlaylist = { trackForPlaylist = it },
                                onEditMetadata = { trackToEditMetadata = it },
                                onDeleteTrack = { vm.deleteTrack(it) },
                                onDeleteFromDevice = { trackToDeleteConfirm = it },
                                onShowTrackInfo = { trackForInfo = it },
                                selectedDiscoveryCategory = selectedDiscoveryCategory,
                                discoveryTracks = discoveryTracks,
                                isLoadingDiscovery = isLoadingDiscovery,
                                onOpenDiscoveryCategory = { cat, refresh -> vm.openDiscoveryCategory(cat, refresh) },
                                onCloseDiscoveryCategory = { vm.closeDiscoveryCategory() },
                                onPlayDiscoveryAll = { list, shuf -> vm.playDiscoveryCategory(list, shuf) },
                                hideAiTracks = prefsState.hideAiTracks,
                                blockedArtists = prefsState.blockedArtists,
                                onBlockArtist = { vm.blockArtist(it) }
                            )
                        }
                        target == BottomTab.LIBRARY.name -> {
                            LibraryScreen(
                                selectedFilter = libraryFilter,
                                onFilterChange = { libraryFilter = it },
                                importStatus = importStatus,
                                allTracks = allTracks,
                                downloadedTracks = downloadedTracks,
                                localTracks = localTracks,
                                favoriteTracks = favoriteTracks,
                                playlists = playlists,
                                currentPlayingUri = playbackState.currentTrack?.uri,
                                isPlaybackPlaying = playbackState.isPlaying,
                                isScanning = isScanning,
                                onPlayTracks = { list, idx -> vm.playTracks(list, idx) },
                                onSmartShuffle = { vm.smartShufflePlay(it) },
                                onToggleFavorite = { vm.toggleFavorite(it) },
                                onPlayNext = { vm.playNext(it) },
                                onAddToQueue = { vm.addToQueue(it) },
                                onAddToPlaylist = { trackForPlaylist = it },
                                onEditMetadata = { trackToEditMetadata = it },
                                onOpenArtist = { openArtistSmart(it) },
                                onStartTrackRadio = { vm.startTrackRadio(it) },
                                onEditMoodTags = { trackForMoodTags = it },
                                onTrimTrack = { trackToTrim = it },
                                onShowTrackInfo = { trackForInfo = it },
                                onBatchAddFavorite = { vm.batchFavorite(it) },
                                onBatchAddToPlaylist = { batchIdsForPlaylist = it },
                                onBatchEditMoodTags = { batchIdsForMoodTags = it },
                                onBatchDelete = { vm.batchDeleteTracks(it) },
                                onDeleteTrack = { vm.deleteTrack(it) },
                                onDeleteFromDevice = { trackToDeleteConfirm = it },
                                onMarkAllFavorites = { vm.markAllAsFavorites() },
                                onDownloadAll = { vm.downloadAllTracks(it) },
                                onCreatePlaylist = { showCreatePlaylist = true },
                                onOpenImportPlaylist = { showImportPlaylist = true },
                                onOpenPlaylist = { selectedPlaylistId = it.playlist.id },
                                onDeletePlaylist = { vm.deletePlaylist(it) },
                                onOpenTravelPack = { showTravelPack = true },
                                onOpenWifiTransfer = {
                                    vm.wifiTransferServer.start()
                                    showWifiTransfer = true
                                },
                                onOpenDuplicateCleaner = { showDuplicateCleaner = true },
                                onScanDevice = { vm.scanDeviceMusic() },
                                onBlockArtist = { vm.blockArtist(it) },
                                canSyncLibrary = accountState.isCloudAccount && accountState.isCloudConfigured,
                                isLibrarySyncing = isLibrarySyncing,
                                onSyncLibrary = { vm.syncLibrary() }
                            )
                        }
                        target == BottomTab.PROFILE.name -> {
                            ProfileHubScreen(
                                prefs = prefsState,
                                allTracks = allTracks,
                                favoriteTracks = favoriteTracks,
                                downloadedTracks = downloadedTracks,
                                statsSummary = statsSummary,
                                smartCacheSizeMb = smartCacheSizeMb,
                                ambientState = ambientState,
                                onOpenStats = { showStats = true },
                                onOpenAmbientMixer = { showAmbientMixer = true },
                                onOpenCustomization = { showCustomization = true },
                                onOpenTravelPack = { showTravelPack = true },
                                onOpenWifiTransfer = {
                                    vm.wifiTransferServer.start()
                                    showWifiTransfer = true
                                },
                                onOpenVibeJam = { showVibeJam = true },
                                onOpenDuplicateCleaner = { showDuplicateCleaner = true },
                                onEnrichMetadata = { vm.enrichMetadata() },
                                onExportBackup = { backupExportLauncher.launch("vibemusic_backup.json") },
                                onClearSmartCache = { vm.clearSmartCache() },
                                onOpenSettings = { showSettings = true },
                                onOpenUploadCommunityTrack = {
                                    pickedCommunityAudioUri = null
                                    pickedCommunityCoverUri = null
                                    showUploadCommunity = true
                                },
                                account = accountState,
                                friendsCount = friends.count { it.status == "ACCEPTED" },
                                pendingRequestsCount = friends.count { it.status == "PENDING_IN" },
                                onOpenAccount = { showAccount = true },
                                onOpenSocialHub = { showSocialHub = true }
                            )
                        }
                        else -> {
                            HomeScreen(
                                prefs = prefsState,
                                isOnline = isOnline,
                                allTracks = allTracks,
                                recentTracks = recentTracks,
                                downloadedTracks = downloadedTracks,
                                favoriteTracks = favoriteTracks,
                                mostPlayedTracks = mostPlayedTracks,
                                charts = charts,
                                chartRegion = chartRegion,
                                chartPlatform = chartPlatform,
                                chartFromDays = chartFromDays,
                                chartToDays = chartToDays,
                                chartsError = chartsError,
                                isLoadingCharts = isLoadingCharts,
                                downloadingChartKeys = downloadingChartKeys,
                                waveRecommendations = waveRecommendations,
                                waveSeedTracks = waveSeedTracks,
                                currentPlayingUri = playbackState.currentTrack?.uri,
                                isPlaybackPlaying = playbackState.isPlaying,
                                onPlayTracks = { list, idx -> vm.playTracks(list, idx) },
                                onPlayMyWave = { vm.playMyWave() },
                                onSelectChartRegion = { vm.loadCharts(region = it) },
                                onSelectChartPlatform = { vm.loadCharts(platform = it) },
                                onSelectChartRange = { from, to -> vm.loadCharts(fromDays = from, toDays = to) },
                                onRefreshCharts = { vm.loadCharts() },
                                onPlayChartTrack = { vm.playChartTrack(it) },
                                onDownloadChartTrack = { vm.downloadChartTrack(it) },
                                onDeleteLocalTrack = { trackToDeleteConfirm = it },
                                onPlayOnlineTrack = { vm.playOnlineTrack(it) },
                                onOpenFavorites = {
                                    libraryFilter = LibraryFilter.FAVORITES
                                    currentTab = BottomTab.LIBRARY
                                },
                                onOpenDownloaded = {
                                    libraryFilter = LibraryFilter.DOWNLOADED
                                    currentTab = BottomTab.LIBRARY
                                },
                                onGoToSearch = { currentTab = BottomTab.SEARCH },
                                onScanDevice = { vm.scanDeviceMusic() },
                                onOpenSettings = { showSettings = true },
                                onOpenStats = { showStats = true },
                                onOpenTravelPack = { showTravelPack = true },
                                onSelectWaveFilters = { m, c, l -> vm.setWaveFilters(m, c, l) },
                                onSetWaveSeedTracks = { vm.setWaveSeedTracks(it) },
                                onClearWaveSeedTracks = { vm.clearWaveSeedTracks() },
                                onDislikeWaveItem = { vm.dislikeWaveItem(it) },
                                dailyMixes = dailyMixes,
                                communityTracks = communityTracks,
                                onOpenUploadCommunityTrack = {
                                    pickedCommunityAudioUri = null
                                    pickedCommunityCoverUri = null
                                    vm.clearCommunityPublishError()
                                    showUploadCommunity = true
                                },
                                onPlayCommunityTrack = { vm.playCommunityTrack(it, communityTracks) },
                                onToggleCommunityLike = { vm.toggleCommunityLike(it) },
                                onDeleteCommunityTrack = { vm.deleteCommunityTrack(it) },
                                onReportCommunityTrack = { tr, reason -> vm.reportCommunityTrack(tr, reason) },
                                onBlockArtist = { vm.blockArtist(it) },
                                onToggleHideAiTracks = { vm.setHideAiTracks(it) },
                                onSyncCloudCommunityTracks = { vm.syncCloudCommunityTracks() }
                            )
                        }
                    }
                }
            }
        }

        // Fullscreen HUD Editor 2.0 (mounts above Scaffold so bottom nav bar is completely hidden)
        if (showHudEditor) {
            com.vibemusic.app.ui.components.HudEditorOverlay(
                prefs = prefsState,
                initialLayouts = prefsState.hudLayouts,
                onSave = { layouts ->
                    vm.setHudLayouts(layouts)
                    showHudEditor = false
                    vm.showMessage("Раскладка сохранена")
                },
                onDismiss = { showHudEditor = false },
                onNotify = { vm.showMessage(it) }
            )
        }

        // Fullscreen Now Playing Sheet
        AnimatedVisibility(
            visible = showNowPlaying && playbackState.currentTrack != null,
            enter = slideInVertically(initialOffsetY = { it }),
            exit = slideOutVertically(targetOffsetY = { it })
        ) {
            NowPlayingSheet(
                state = playbackState,
                prefs = prefsState,
                sleepTimerState = sleepTimerState,
                isFavorite = currentTrackFavorite,
                lyricsText = lyricsText,
                translatedLyrics = translatedLyrics,
                showTranslation = showLyricsTranslation,
                isTranslatingLyrics = isTranslatingLyrics,
                isLoadingLyrics = isLoadingLyrics,
                waveformBars = currentWaveform,
                visualizerBarsFlow = vm.visualizerBars,
                playbackStateFlow = vm.playbackState,
                savedQueues = savedQueues,
                isDownloadingCurrentTrack = playbackState.currentTrack?.let { t ->
                    downloadingPlayingUris.contains(t.uri) ||
                        (!t.remoteId.isNullOrBlank() && downloadProgress.containsKey(t.remoteId))
                } == true,
                isCurrentTrackDownloaded = playbackState.currentTrack?.let { t ->
                    t.id > 0L || downloadedTracks.any { d ->
                        (!t.remoteId.isNullOrBlank() && d.remoteId == t.remoteId) ||
                            (d.title.equals(t.title, ignoreCase = true) && d.artist.equals(t.artist, ignoreCase = true))
                    }
                } == true,
                onDismiss = { showNowPlaying = false },
                onPlayPause = { vm.playerController.togglePlayPause() },
                onNext = { vm.playerController.skipNext() },
                onPrevious = { vm.playerController.skipPrevious() },
                onSeekTo = { vm.playerController.seekTo(it) },
                onToggleShuffle = { vm.playerController.toggleShuffle() },
                onCycleRepeat = { vm.playerController.cycleRepeatMode() },
                onToggleFavorite = {
                    playbackState.currentTrack?.let { vm.toggleFavorite(it) }
                },
                onCycleSpeed = { vm.playerController.cyclePlaybackSpeed() },
                onOpenEqualizer = { showEqualizer = true },
                onOpenSleepTimer = { showSleepTimer = true },
                onLoadLyrics = { vm.loadLyrics(it) },
                onToggleLyricsTranslation = { vm.toggleLyricsTranslation() },
                onAdjustLyricsOffset = { tr, off -> vm.adjustLyricsOffset(tr, off) },
                onSaveCustomLyrics = { tr, txt -> vm.saveCustomLyrics(tr, txt) },
                onToggleLoopA = { vm.playerController.toggleLoopA() },
                onClearLoop = { vm.playerController.clearLoopPoints() },
                onOpenCarMode = { showCarMode = true },
                onOpenArtist = { openArtistSmart(it) },
                onStartTrackRadio = { vm.startTrackRadio(it) },
                onOpenMoodTags = { trackForMoodTags = it },
                onOpenTrimmer = { trackToTrim = it },
                onDownloadCurrentTrack = { vm.downloadPlayingTrack(it) },
                onDeleteCurrentTrack = { trackToDeleteConfirm = it },
                onAddToPlaylist = { trackForPlaylist = it },
                onSkipToQueueIndex = { vm.playerController.skipToQueueIndex(it) },
                onRemoveFromQueue = { vm.playerController.removeFromQueue(it) },
                onMoveQueueItem = { from, to -> vm.playerController.moveQueueItem(from, to) },
                onClearQueue = { vm.playerController.clearQueue() },
                onSaveCurrentQueue = { vm.saveCurrentQueue(it) },
                onLoadSavedQueue = { vm.loadSavedQueue(it) },
                onDeleteSavedQueue = { vm.deleteSavedQueue(it) },
                audioTechBadge = currentTechInfo?.badgeText,
                isAmbientActive = ambientState.isActive,
                musicVideoState = musicVideoState,
                onOpenAmbientMixer = { showAmbientMixer = true },
                onOpenTrackInfo = {
                    playbackState.currentTrack?.let { trackForInfo = it }
                },
                onSelectVisualMode = { vm.setNowPlayingVisualMode(it) },
                onLoadMusicVideo = { tr, next -> vm.loadMusicVideo(tr, next) },
                onSetSpeed = { spd ->
                    val label = if (kotlin.math.abs(spd - 1.0f) < 0.02f) "Обычный" else String.format("%.2gx", spd)
                    vm.playerController.setSpeedAndPitch(spd, playbackState.pitch, label)
                },
                onBlockArtist = { vm.blockArtist(it) },
                onOpenAudioOutput = { showAudioOutput = true },
                onShareToFriend = { trackToShareToFriend = it }
            )
        }

        AnimatedVisibility(
            visible = showCarMode,
            enter = slideInVertically(initialOffsetY = { it }),
            exit = slideOutVertically(targetOffsetY = { it })
        ) {
            CarModeScreen(
                state = playbackState,
                isFavorite = currentTrackFavorite,
                swipeRightNext = prefsState.playerSwipeRightNext,
                onPlayPause = { vm.playerController.togglePlayPause() },
                onNext = { vm.playerController.skipNext() },
                onPrevious = { vm.playerController.skipPrevious(forceTrackSwitch = true) },
                onToggleFavorite = { playbackState.currentTrack?.let { vm.toggleFavorite(it) } },
                onOpenOutputPicker = { showAudioOutput = true },
                onExit = { showCarMode = false }
            )
        }

        if (showAudioOutput) {
            AudioOutputSheet(
                onStatusMessage = { vm.showMessage(it) },
                onDismiss = { showAudioOutput = false }
            )
        }

        trackToShareToFriend?.let { shareTrack ->
            ShareTrackToFriendSheet(
                track = shareTrack,
                friends = friends,
                onSelectFriend = { peer -> vm.sendTrackToFriend(peer.id, shareTrack) },
                onOpenSocialHub = {
                    showNowPlaying = false
                    showSocialHub = true
                },
                onDismiss = { trackToShareToFriend = null }
            )
        }

        if (showEqualizer) {
            EqualizerSheet(
                state = equalizerState,
                prefs = prefsState,
                playbackSpeed = playbackState.playbackSpeed,
                pitch = playbackState.pitch,
                dspMode = playbackState.dspMode,
                onApplyDspMode = { vm.playerController.applyDspMode(it) },
                onSpeedPitchChange = { spd, pit -> vm.playerController.setSpeedAndPitch(spd, pit) },
                onCrossfadeChange = { vm.setCrossfadeSeconds(it) },
                onSkipSilenceChange = { vm.setSkipSilence(it) },
                onNormalizeVolumeChange = { vm.setNormalizeVolume(it) },
                onAutoDeviceEqChange = { vm.setAutoDeviceEq(it) },
                onSaveDeviceProfile = { vm.saveCurrentDeviceEqProfile() },
                onDismiss = { showEqualizer = false }
            )
        }

        if (showSleepTimer) {
            SleepTimerSheet(
                state = sleepTimerState,
                onSelectMinutes = { vm.playerController.sleepTimer.startTimerMinutes(it) },
                onSelectEndOfTrack = { vm.playerController.sleepTimer.setStopAtEndOfTrack() },
                onCancel = { vm.playerController.sleepTimer.cancel() },
                onDismiss = { showSleepTimer = false }
            )
        }

        if (showCreatePlaylist) {
            CreatePlaylistDialog(
                onDismiss = { showCreatePlaylist = false },
                onCreate = { vm.createPlaylist(it) }
            )
        }

        if (showImportPlaylist) {
            ImportPlaylistDialog(
                onDismiss = { showImportPlaylist = false },
                onImport = { input, toFavorites -> vm.importPlaylist(input, toFavorites) }
            )
        }

        trackForPlaylist?.let { targetTrack ->
            AddToPlaylistDialog(
                playlists = playlists,
                onDismiss = { trackForPlaylist = null },
                onSelectPlaylist = { pid -> vm.addTrackToPlaylist(pid, targetTrack) },
                onCreateNew = { showCreatePlaylist = true }
            )
        }

        trackToDeleteConfirm?.let { targetTrack ->
            AlertDialog(
                onDismissRequest = { trackToDeleteConfirm = null },
                containerColor = Color(0xFF282828),
                title = { Text("Удалить с устройства?", color = Color.White) },
                text = {
                    Text(
                        "Файл «${targetTrack.title}» будет удалён с телефона.",
                        color = SpotifyTextSecondary
                    )
                },
                confirmButton = {
                    TextButton(
                        onClick = {
                            vm.deleteTrackFromDevice(targetTrack)
                            trackToDeleteConfirm = null
                        }
                    ) {
                        Text("Удалить", color = Color(0xFFFF5252))
                    }
                },
                dismissButton = {
                    TextButton(onClick = { trackToDeleteConfirm = null }) {
                        Text("Отмена", color = SpotifyTextSecondary)
                    }
                }
            )
        }

        trackToEditMetadata?.let { targetTrack ->
            EditTrackMetadataDialog(
                initialTitle = targetTrack.title,
                initialArtist = targetTrack.artist,
                onDismiss = { trackToEditMetadata = null },
                onSave = { title, artist, findCover, autoCorrect ->
                    vm.updateTrackMetadata(targetTrack, title, artist, findCover, autoCorrect)
                }
            )
        }

        if (showTravelPack) {
            TravelPackSheet(
                allTracks = allTracks,
                favoriteTracks = favoriteTracks,
                travelStatus = travelPackStatus,
                onPrepareFlightPack = { vm.prepareFlightPack() },
                onDismiss = { showTravelPack = false }
            )
        }

        if (showWifiTransfer) {
            WifiTransferDialog(
                isRunning = wifiIsRunning,
                serverUrl = wifiUrl,
                uploadedCount = wifiUploadedCount,
                onStart = { vm.wifiTransferServer.start() },
                onStop = { vm.wifiTransferServer.stop() },
                onDismiss = { showWifiTransfer = false }
            )
        }

        if (showVibeJam) {
            VibeJamDialog(
                isRunning = jamRunning,
                jamUrl = jamUrl,
                guestCount = jamGuestCount,
                onStart = { vm.vibeJamServer.start() },
                onStop = { vm.vibeJamServer.stop() },
                onDismiss = { showVibeJam = false }
            )
        }

        if (showAmbientMixer) {
            AmbientSoundSheet(
                state = ambientState,
                onSelectSound = { vm.ambientSoundEngine.setSound(it) },
                onVolumeChange = { vm.ambientSoundEngine.setVolume(it) },
                onDismiss = { showAmbientMixer = false }
            )
        }

        trackForInfo?.let { targetTrack ->
            TrackInfoSheet(
                track = targetTrack,
                initialTechInfo = if (targetTrack.uri == playbackState.currentTrack?.uri) currentTechInfo else null,
                onEditMetadata = { trackToEditMetadata = targetTrack },
                onDismiss = { trackForInfo = null }
            )
        }

        if (showDuplicateCleaner) {
            DuplicateCleanerSheet(
                allTracks = allTracks,
                onDeleteTrack = { vm.deleteTrack(it) },
                onDeleteAllDuplicates = { vm.deleteDuplicateTracks(it) },
                onDismiss = { showDuplicateCleaner = false }
            )
        }

        artistPickerChoices?.let { choices ->
            ModalBottomSheet(
                onDismissRequest = { artistPickerChoices = null },
                containerColor = Color(0xFF171821)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp, vertical = 8.dp)
                        .padding(bottom = 26.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text("Выберите исполнителя", style = MaterialTheme.typography.titleLarge, color = SpotifyTextPrimary)
                    choices.forEach { artistName ->
                        val matchingTracks = remember(allTracks, artistName) {
                            allTracks.filter { t ->
                                TrackMetadataCleaner.splitArtists(t.artist, t.title).any { p ->
                                    p.equals(artistName, ignoreCase = true) || TrackMetadataCleaner.artistsMatch(p, artistName)
                                }
                            }
                        }
                        val art = matchingTracks.firstOrNull { !it.artworkUri.isNullOrBlank() }?.artworkUri
                        VibeGlassCard(
                            onClick = {
                                artistPickerChoices = null
                                showNowPlaying = false
                                selectedArtist = artistName
                            },
                            cornerRadius = 16.dp
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                if (art != null) {
                                    ArtworkImage(artworkUri = art, contentDescription = artistName, size = 48.dp, cornerRadius = 24.dp)
                                } else {
                                    Box(
                                        modifier = Modifier
                                            .size(48.dp)
                                            .clip(CircleShape)
                                            .background(SpotifyGreen.copy(alpha = 0.16f)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(Icons.Default.Person, contentDescription = null, tint = SpotifyGreen)
                                    }
                                }
                                Spacer(Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(artistName, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold), color = SpotifyTextPrimary)
                                    Text(
                                        text = if (matchingTracks.isNotEmpty()) "${matchingTracks.size} треков в медиатеке" else "Открыть страницу артиста",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = SpotifyTextSecondary
                                    )
                                }
                                Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = SpotifyTextSecondary)
                            }
                        }
                    }
                }
            }
        }

        trackToTrim?.let { targetTrack ->
            AudioTrimmerSheet(
                track = targetTrack,
                onPreviewSeek = {},
                onPauseMainPlayer = { if (playbackState.isPlaying) vm.playerController.togglePlayPause() },
                onResultMessage = { msg -> vm.showMessage(msg) },
                onDismiss = { trackToTrim = null }
            )
        }

        trackForMoodTags?.let { targetTrack ->
            MoodTagsDialog(
                initialTags = targetTrack.moodTags,
                onDismiss = { trackForMoodTags = null },
                onSave = { tags -> vm.updateMoodTags(targetTrack, tags) }
            )
        }

        batchIdsForPlaylist?.let { ids ->
            AddToPlaylistDialog(
                playlists = playlists,
                onDismiss = { batchIdsForPlaylist = null },
                onSelectPlaylist = { pid -> vm.batchAddToPlaylist(pid, ids) },
                onCreateNew = { showCreatePlaylist = true }
            )
        }

        batchIdsForMoodTags?.let { ids ->
            MoodTagsDialog(
                initialTags = "",
                onDismiss = { batchIdsForMoodTags = null },
                onSave = { tags -> vm.batchUpdateMoodTags(ids, tags) }
            )
        }

        if (showUploadCommunity) {
            CommunityUploadSheet(
                account = accountState,
                pickedAudioUri = pickedCommunityAudioUri,
                pickedAudioLabel = pickedCommunityAudioLabel,
                pickedCoverUri = pickedCommunityCoverUri,
                isVerifying = isVerifyingCommunityPublish,
                verificationError = communityPublishError,
                onPickAudioFile = { communityAudioPicker.launch(arrayOf("audio/*")) },
                onPickCoverFile = { communityCoverPicker.launch(arrayOf("image/*")) },
                onOpenAccount = { showAccount = true },
                onClearVerificationError = { vm.clearCommunityPublishError() },
                onPublish = { tit, art, gen, desc, link ->
                    val audio = pickedCommunityAudioUri
                    if (audio != null) {
                        vm.publishCommunityTrack(audio, pickedCommunityCoverUri, tit, art, gen, desc, link) {
                            showUploadCommunity = false
                        }
                    }
                },
                onDismiss = {
                    vm.clearCommunityPublishError()
                    showUploadCommunity = false
                }
            )
        }

        clipboardThemeCode?.let { themeCode ->
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = 14.dp, vertical = 10.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color(0xFF1E2230))
                        .border(1.dp, SpotifyGreen.copy(alpha = 0.5f), RoundedCornerShape(12.dp))
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Найден конфиг стиля VibeMusic", color = Color.White, fontWeight = FontWeight.Bold)
                        Text("Применить скопированное оформление?", color = SpotifyTextSecondary, fontSize = 12.sp)
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Button(
                            onClick = {
                                lastHandledClipboard = themeCode
                                clipboardThemeCode = null
                                vm.importThemeConfig(themeCode)
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = SpotifyGreen, contentColor = Color.Black)
                        ) {
                            Text("Применить")
                        }
                        IconButton(onClick = {
                            lastHandledClipboard = themeCode
                            clipboardThemeCode = null
                        }) {
                            Icon(Icons.Default.Close, contentDescription = "Скрыть", tint = SpotifyTextSecondary)
                        }
                    }
                }
            }
        }

        clipboardMusicUrl?.let { link ->
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = 14.dp, vertical = 10.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color(0xFF222A24))
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Default.Link, contentDescription = null, tint = SpotifyGreen)
                        Spacer(Modifier.width(8.dp))
                        Column {
                            Text("Найдена ссылка на музыку", color = Color.White)
                            Text(link.take(36), color = SpotifyTextSecondary)
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Button(
                            onClick = {
                                lastHandledClipboard = link
                                clipboardMusicUrl = null
                                vm.importPlaylist(link, toFavorites = false)
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = SpotifyGreen, contentColor = Color.Black)
                        ) {
                            Text("Импорт")
                        }
                        IconButton(onClick = {
                            lastHandledClipboard = link
                            clipboardMusicUrl = null
                        }) {
                            Icon(Icons.Default.Close, contentDescription = "Скрыть", tint = SpotifyTextSecondary)
                        }
                    }
                }
            }
        }
        availableUpdate?.let { update ->
            AlertDialog(
                onDismissRequest = { availableUpdate = null },
                containerColor = Color(0xFF282828),
                title = { Text("Вышло обновление VibeMusic", color = Color.White) },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            "Доступна версия ${update.version}. Обновление будет загружено прямо в приложении.",
                            color = Color.White
                        )
                        Text(
                            "После загрузки Android откроет системное подтверждение установки. Ваш аккаунт и локальная медиатека сохранятся.",
                            color = SpotifyTextSecondary,
                            fontSize = 12.sp
                        )
                        if (update.releaseNotes.isNotBlank()) {
                            Text(
                                update.releaseNotes.take(480),
                                color = SpotifyTextSecondary,
                                fontSize = 12.sp,
                                maxLines = 7,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                },
                confirmButton = {
                    TextButton(onClick = {
                        (context as? MainActivity)?.downloadAndInstallUpdate(update)
                            ?: vm.showMessage("Не удалось запустить установщик обновления.")
                        availableUpdate = null
                    }) {
                        Text("Обновить", color = SpotifyGreen)
                    }
                },
                dismissButton = {
                    TextButton(onClick = { availableUpdate = null }) {
                        Text("Позже", color = SpotifyTextSecondary)
                    }
                }
            )
        }

        val updateHostActivity = context as? MainActivity
        if (updateHostActivity?.requiresInstallPermission == true) {
            AlertDialog(
                onDismissRequest = { updateHostActivity.dismissInstallPermissionPrompt() },
                containerColor = Color(0xFF282828),
                title = { Text("Разрешите установку обновления", color = Color.White) },
                text = {
                    Text(
                        "Android защищает устройство и просит отдельно разрешить VibeMusic устанавливать APK. Готовый файл уже скачан и проверен — повторно загружать его не придётся.",
                        color = SpotifyTextSecondary
                    )
                },
                confirmButton = {
                    TextButton(onClick = { updateHostActivity.openInstallPermissionSettings() }) {
                        Text("Открыть настройки", color = SpotifyGreen)
                    }
                },
                dismissButton = {
                    TextButton(onClick = { updateHostActivity.dismissInstallPermissionPrompt() }) {
                        Text("Позже", color = SpotifyTextSecondary)
                    }
                }
            )
        }

    }
}
