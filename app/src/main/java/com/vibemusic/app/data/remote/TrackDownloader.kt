package com.vibemusic.app.data.remote

import android.content.Context
import android.media.MediaMetadataRetriever
import android.os.Environment
import android.util.Log
import com.vibemusic.app.data.local.TrackEntity
import com.vibemusic.app.data.local.TrackMetadataCleaner
import com.vibemusic.app.data.local.TrackSource
import com.yausername.ffmpeg.FFmpeg
import com.yausername.youtubedl_android.YoutubeDL
import com.yausername.youtubedl_android.YoutubeDLRequest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.io.RandomAccessFile
import java.util.concurrent.atomic.AtomicLong
import kotlinx.coroutines.CancellationException
import java.util.concurrent.TimeUnit
import kotlin.math.abs

class TrackDownloader(
    private val context: Context,
    private val searchClient: YouTubeMusicSearchClient
) {

    private val initMutex = Mutex()
    @Volatile
    private var initialized = false
    private val ytdlpUpdateMutex = Mutex()
    private val ytdlpPrefs by lazy {
        context.applicationContext.getSharedPreferences("vibemusic_ytdlp_update", Context.MODE_PRIVATE)
    }

    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .build()

    private suspend fun ensureInitialized() {
        if (initialized) return
        initMutex.withLock {
            if (!initialized) {
                withContext(Dispatchers.IO) {
                    YoutubeDL.getInstance().init(context.applicationContext)
                    FFmpeg.getInstance().init(context.applicationContext)
                    initialized = true
                }
            }
        }
    }

    suspend fun downloadTrack(
        track: OnlineTrackResult,
        audioFormat: String = "m4a",
        allowYtDlp: Boolean = true,
        onProgress: (Float) -> Unit
    ): Result<TrackEntity> = withContext(Dispatchers.IO) {
        runCatching {
            val musicDir = File(
                context.getExternalFilesDir(Environment.DIRECTORY_MUSIC) ?: context.filesDir,
                "downloads"
            ).apply { mkdirs() }
            val coversDir = File(context.filesDir, "covers").apply { mkdirs() }

            val safeName = StreamDownloadPolicy.cleanTrackBaseName(
                artist = track.artist,
                title = track.title,
                fallbackId = track.videoId
            )

            val targetExt = if (audioFormat == "mp3") "mp3" else "m4a"

            var downloadedFile: File? = null

            // 1. Direct SoundCloud stream download (1-2s, no yt-dlp)
            if (TrackSearchMatchValidator.isSoundCloudTrack(track)) {
                val directScUrl = when {
                    track.fallbackPreviewUrl.startsWith("http") &&
                        !track.fallbackPreviewUrl.contains("api-v2.soundcloud.com/media") -> track.fallbackPreviewUrl
                    track.fallbackPreviewUrl.isNotBlank() ->
                        searchClient.soundCloud.resolveStreamUrl(track.fallbackPreviewUrl)
                    else -> {
                        val scId = track.videoId.removePrefix("sc_").toLongOrNull()
                        val fetched = scId?.let { searchClient.soundCloud.fetchTrackById(it) }
                        if (fetched != null && fetched.fallbackPreviewUrl.isNotBlank()) {
                            searchClient.soundCloud.resolveStreamUrl(fetched.fallbackPreviewUrl)
                        } else null
                    }
                }
                if (!directScUrl.isNullOrBlank()) {
                    val isHls = directScUrl.contains(".m3u8") || directScUrl.contains("/playlist")
                    val ext = if (directScUrl.contains("aac") || isHls) "m4a" else "mp3"
                    val scFile = StreamDownloadPolicy.uniqueCleanFile(musicDir, safeName, ext)
                    runCatching {
                        if (isHls) {
                            downloadHlsToFile(directScUrl, scFile, onProgress)
                        } else {
                            downloadStreamDirect(directScUrl, scFile, StreamHttpConfig.USER_AGENT, onProgress)
                        }
                    }
                    if (scFile.exists() && scFile.length() > 0) {
                        downloadedFile = scFile
                    }
                }
            }

            // 2. Fast direct YouTube Innertube stream (IOS_PRODUCER -> direct m4a, no Python/yt-dlp boot!)
            if (downloadedFile == null && !TrackSearchMatchValidator.isSoundCloudTrack(track)) {
                val fallbackFile = StreamDownloadPolicy.uniqueCleanFile(musicDir, safeName, "m4a")
                val attemptedStreamUrls = mutableSetOf<String>()

                suspend fun tryDirectStreams(streams: List<ResolvedVideoStream>) {
                    for (stream in streams) {
                        if (!attemptedStreamUrls.add(stream.url)) continue
                        val attempt = runCatching {
                            downloadStreamDirect(stream.url, fallbackFile, stream.userAgent, onProgress)
                        }
                        if (attempt.isSuccess && fallbackFile.exists() && fallbackFile.length() > 0L) {
                            downloadedFile = fallbackFile
                            return
                        }
                        runCatching { fallbackFile.delete() }
                    }
                }

                // First use the exact stream already resolved for playback / prefetch.
                tryDirectStreams(resolveYouTubeStreamsForTrack(track, maxStreams = 1))
                // Only pay for a fresh, wider candidate list when that cached transfer fails.
                if (downloadedFile == null &&
                    (isYouTubeVideoId(track.videoId) || TrackSearchMatchValidator.isItunesTrack(track))
                ) {
                    tryDirectStreams(
                        resolveYouTubeStreamsForTrack(track, maxStreams = 2, forceRefresh = true)
                    )
                }
            }

            // 3. Strict Original-Only SoundCloud fallback (rejects remixes, beat edits, & wrong durations)
            if (downloadedFile == null) {
                val primaryArtist = track.artist.substringBefore(",").trim()
                val scQuery = "${track.artist} ${track.title}"
                val scMatches = searchClient.soundCloud.searchTracks(scQuery, limit = 8)
                    .ifEmpty {
                        if (primaryArtist.isNotBlank() && primaryArtist != track.artist) {
                            searchClient.soundCloud.searchTracks("$primaryArtist ${track.title}", limit = 8)
                        } else emptyList()
                    }
                    .ifEmpty {
                        val tr = searchClient.transliterateRuToEn("$primaryArtist ${track.title}")
                        if (tr != "$primaryArtist ${track.title}".lowercase()) {
                            searchClient.soundCloud.searchTracks(tr, limit = 8)
                        } else emptyList()
                    }
                val expectedQuery = "${track.artist} - ${track.title}"
                val scBest = scMatches
                    .filter { isAuthenticSoundCloudMatch(it, track) }
                    .maxByOrNull { searchClient.scoreSearchResult(it, expectedQuery) }
                if (scBest != null && searchClient.scoreSearchResult(scBest, expectedQuery) > -20) {
                    val scUrl = searchClient.soundCloud.resolveStreamUrl(scBest.fallbackPreviewUrl)
                    if (!scUrl.isNullOrBlank()) {
                        val isHls = scUrl.contains(".m3u8") || scUrl.contains("/playlist")
                        val ext = if (scUrl.contains("aac") || isHls) "m4a" else "mp3"
                        val scFile = StreamDownloadPolicy.uniqueCleanFile(musicDir, safeName, ext)
                        runCatching {
                            if (isHls) downloadHlsToFile(scUrl, scFile, onProgress)
                            else downloadStreamDirect(scUrl, scFile, StreamHttpConfig.USER_AGENT, onProgress)
                        }
                        if (scFile.exists() && scFile.length() > 0) {
                            downloadedFile = scFile
                        }
                    }
                }
            }

            val ytdlSource = when {
                TrackSearchMatchValidator.isSoundCloudTrack(track) ->
                    track.watchUrl.ifBlank { "ytsearch1:${track.artist} - ${track.title}" }
                track.videoId.startsWith("itunes_") || track.provider.equals("itunes", ignoreCase = true) ||
                    track.provider.equals("apple_music", ignoreCase = true) ->
                    "ytsearch1:${track.artist} - ${track.title}"
                isYouTubeVideoId(track.videoId) ->
                    "https://www.youtube.com/watch?v=${track.videoId}"
                else ->
                    "ytsearch1:${track.artist} - ${track.title}"
            }

            // 4. Last resort: yt-dlp (slowest, only if direct streams failed and allowed)
            if (downloadedFile == null && allowYtDlp) {
                downloadedFile = downloadWithYtDlp(
                    ytdlSource = ytdlSource,
                    safeName = safeName,
                    videoId = track.videoId,
                    musicDir = musicDir,
                    targetExt = targetExt,
                    onProgress = onProgress
                )
            }

            val finalFile = downloadedFile ?: error("Не удалось получить аудиопоток для скачивания")

            val actualDurationMs = runCatching {
                val retriever = MediaMetadataRetriever()
                retriever.setDataSource(finalFile.absolutePath)
                val d = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
                retriever.release()
                d
            }.getOrDefault(0L)

            if (track.durationMs > 85_000L && actualDurationMs in 1L..65_000L) {
                Log.w("TrackDownloader", "Rejected truncated download (${actualDurationMs}ms vs expected ${track.durationMs}ms): ${finalFile.name}")
                runCatching { finalFile.delete() }
                error("Файл скачался не полностью (${actualDurationMs / 1000} сек из ${track.durationMs / 1000} сек)")
            }

            val cleanThumb = track.thumbnailUrl.takeIf { it.startsWith("http", ignoreCase = true) }.orEmpty()
            val localCoverPath = downloadCover(cleanThumb, File(coversDir, "${track.videoId}.jpg"))

            TrackEntity(
                title = track.title,
                artist = track.artist,
                album = track.album,
                durationMs = actualDurationMs.takeIf { it > 0L } ?: track.durationMs,
                uri = finalFile.toURI().toString(),
                filePath = finalFile.absolutePath,
                artworkUri = localCoverPath ?: cleanThumb.takeIf { it.isNotBlank() },
                source = TrackSource.DOWNLOADED,
                remoteId = track.videoId,
                remoteProvider = track.provider
            )
        }.onFailure {
            Log.e("TrackDownloader", "Download failed for ${track.videoId}", it)
        }
    }

    suspend fun resolveStreamUrl(
        track: OnlineTrackResult,
        forceRefresh: Boolean = false
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            if (TrackSearchMatchValidator.isSoundCloudTrack(track)) {
                val directSc = when {
                    track.fallbackPreviewUrl.isNotBlank() ->
                        searchClient.soundCloud.resolveStreamUrl(track.fallbackPreviewUrl)
                    else -> {
                        val scId = track.videoId.removePrefix("sc_").toLongOrNull()
                        val fetched = scId?.let { searchClient.soundCloud.fetchTrackById(it) }
                        if (fetched != null && fetched.fallbackPreviewUrl.isNotBlank()) {
                            searchClient.soundCloud.resolveStreamUrl(fetched.fallbackPreviewUrl)
                        } else null
                    }
                }
                if (!directSc.isNullOrBlank()) return@runCatching directSc
            }

            if (isYouTubeVideoId(track.videoId) || TrackSearchMatchValidator.isItunesTrack(track) ||
                track.provider.equals("apple_music", ignoreCase = true)
            ) {
                val streams = resolveYouTubeStreamsForTrack(
                    track, maxStreams = 1, forceRefresh = forceRefresh, allowOpusAudio = true
                )
                val fast = streams.firstOrNull()?.url
                if (!fast.isNullOrBlank()) return@runCatching fast
            }

            // Fallback: strict original-only SoundCloud search using cleaned title/artist (handles YouTube channel names!)
            val (cleanTitle, cleanArtist) = TrackMetadataCleaner.cleanTitleAndArtist(track.title, track.artist)
            val cleanedTrack = track.copy(title = cleanTitle.ifBlank { track.title }, artist = cleanArtist.ifBlank { track.artist })
            val primaryCleanArtist = cleanedTrack.artist.substringBefore(",").trim()
            val scQueries = buildList {
                add("${cleanedTrack.artist} ${cleanedTrack.title}".trim())
                if (primaryCleanArtist.isNotBlank() && primaryCleanArtist != cleanedTrack.artist) {
                    add("$primaryCleanArtist ${cleanedTrack.title}".trim())
                }
                val translit = searchClient.transliterateRuToEn("$primaryCleanArtist ${cleanedTrack.title}".trim())
                if (translit.isNotBlank() && translit != "$primaryCleanArtist ${cleanedTrack.title}".trim().lowercase()) {
                    add(translit)
                }
                add("${track.artist} ${track.title}".trim())
            }.distinct().filter { it.isNotBlank() }

            val expectedQuery = "${cleanedTrack.artist} - ${cleanedTrack.title}"
            val authenticPool = mutableListOf<OnlineTrackResult>()
            for (q in scQueries) {
                val found = runCatching { searchClient.soundCloud.searchTracks(q, limit = 8) }.getOrDefault(emptyList())
                val matched = found.filter { cand ->
                    isAuthenticSoundCloudMatch(cand, cleanedTrack) || isAuthenticSoundCloudMatch(cand, track)
                }
                authenticPool.addAll(matched)
                if (authenticPool.size >= 3) break
            }
            val orderedSc = authenticPool
                .distinctBy { it.videoId }
                .sortedWith(
                    compareByDescending<OnlineTrackResult> { it.fallbackPreviewUrl.contains("/progressive") }
                        .thenByDescending { searchClient.scoreSearchResult(it, expectedQuery) }
                )
                .take(3)
            for (scCand in orderedSc) {
                val scUrl = searchClient.soundCloud.resolveStreamUrl(scCand.fallbackPreviewUrl)
                if (!scUrl.isNullOrBlank()) return@runCatching scUrl
            }

            val targetUrl = when {
                TrackSearchMatchValidator.isSoundCloudTrack(track) ->
                    track.watchUrl.ifBlank { "ytsearch1:${cleanedTrack.artist} - ${cleanedTrack.title}" }
                track.videoId.startsWith("itunes_") || track.provider.equals("itunes", ignoreCase = true) ||
                    track.provider.equals("apple_music", ignoreCase = true) ->
                    "ytsearch1:${cleanedTrack.artist} - ${cleanedTrack.title}"
                isYouTubeVideoId(track.videoId) ->
                    "https://www.youtube.com/watch?v=${track.videoId}"
                else ->
                    "ytsearch1:${cleanedTrack.artist} - ${cleanedTrack.title}"
            }
            val infoUrl = resolveWithYtDlp(targetUrl)
            if (!infoUrl.isNullOrBlank()) return@runCatching infoUrl

            if (track.fallbackPreviewUrl.startsWith("http")) {
                return@runCatching track.fallbackPreviewUrl
            }
            error("Не удалось получить доступный аудиопоток")
        }
    }

    private fun isYouTubeVideoId(videoId: String): Boolean =
        TrackSearchMatchValidator.isYouTubeVideoId(videoId)

    private suspend fun resolveYouTubeStreamsForTrack(
        track: OnlineTrackResult,
        maxStreams: Int,
        forceRefresh: Boolean = false,
        allowOpusAudio: Boolean = false
    ): List<ResolvedVideoStream> {
        if (TrackSearchMatchValidator.isSoundCloudTrack(track)) return emptyList()

        // Catalog IDs (iTunes/Apple Music) are not YouTube video IDs even when 11 chars long.
        if (TrackSearchMatchValidator.isItunesTrack(track) || track.provider.equals("apple_music", ignoreCase = true)) {
            val query = "${track.artist} - ${track.title}".trim()
            if (query.isBlank()) return emptyList()
            val matches = searchClient.searchSongs(query).getOrNull().orEmpty()
                .filter {
                    isYouTubeVideoId(it.videoId) &&
                        TrackSearchMatchValidator.isValidMatch(it, track.title, track.artist, track.durationMs)
                }
                .take(2)
            for (candidate in matches) {
                val resolved = searchClient.resolvePlayableAudioStreams(
                    candidate.videoId, maxStreams, forceRefresh, allowOpusAudio
                )
                if (resolved.isNotEmpty()) return resolved
            }
            return emptyList()
        }

        if (isYouTubeVideoId(track.videoId)) {
            val primary = searchClient.resolvePlayableAudioStreams(
                track.videoId, maxStreams, forceRefresh, allowOpusAudio
            )
            if (primary.isNotEmpty()) return primary
            val query = "${track.artist} - ${track.title}".trim()
            if (query.isNotBlank()) {
                val alternates = searchClient.searchSongs(query).getOrNull().orEmpty()
                    .filter {
                        isYouTubeVideoId(it.videoId) &&
                            it.videoId != track.videoId &&
                            TrackSearchMatchValidator.isValidMatch(it, track.title, track.artist, track.durationMs)
                    }
                    .take(2)
                for (alternate in alternates) {
                    val resolved = searchClient.resolvePlayableAudioStreams(
                        alternate.videoId, 1, forceRefresh, allowOpusAudio
                    )
                    if (resolved.isNotEmpty()) return resolved
                }
            }
            return emptyList()
        }
        return emptyList()
    }

    private fun isAuthenticSoundCloudMatch(candidate: OnlineTrackResult, target: OnlineTrackResult): Boolean =
        TrackSearchMatchValidator.isValidMatch(
            candidate = candidate,
            targetTitle = target.title,
            targetArtist = target.artist,
            targetDurationMs = target.durationMs,
            maxDurationDiffMs = 22_000L
        )

    suspend fun resolveVideoStreamFallback(videoId: String): ResolvedVideoStream? = withContext(Dispatchers.IO) {
        runCatching {
            ensureInitialized()
            val targetUrl = "https://www.youtube.com/watch?v=$videoId"
            val request = YoutubeDLRequest(targetUrl).apply {
                addOption("-f", "best[height<=720][ext=mp4]/bestvideo[height<=720][vcodec^=avc1]/best[height<=480]/best")
                addOption("--extractor-args", "youtube:player_client=ios_producer,android_vr,ios,tv_embedded")
                addOption("--socket-timeout", "8")
                addOption("--no-check-certificates")
                addOption("--no-playlist")
            }
            val info = YoutubeDL.getInstance().getInfo(request)
            val ua = StreamHttpConfig.USER_AGENT

            val candidatePairs = mutableListOf<Pair<String, String>>()
            val directUrl = info.url?.takeIf { it.startsWith("http") }
            if (directUrl != null) {
                candidatePairs += directUrl to ua
            }
            info.formats
                ?.filter { f ->
                    val fUrl = f.url
                    !fUrl.isNullOrBlank() && fUrl.startsWith("http") &&
                        f.height in 240..720 &&
                        (f.vcodec.isNullOrBlank() || !f.vcodec.equals("none", ignoreCase = true))
                }
                ?.sortedByDescending { f ->
                    f.height + if (f.ext.equals("mp4", ignoreCase = true)) 400 else 0
                }
                ?.take(3)
                ?.forEach { f ->
                    val u = f.url?.takeIf { it.startsWith("http") } ?: return@forEach
                    val fUa = f.httpHeaders?.get("User-Agent")?.takeIf { it.isNotBlank() } ?: ua
                    candidatePairs.add(u to fUa)
                }

            for ((candUrl, candUa) in candidatePairs.distinctBy { it.first }) {
                if (searchClient.probeVideoStreamPlayable(candUrl, candUa)) {
                    return@runCatching ResolvedVideoStream(
                        url = candUrl,
                        isHls = StreamCandidatePolicy.isHlsUrl(candUrl),
                        userAgent = candUa
                    )
                }
            }
            null
        }.getOrNull()
    }

    suspend fun updateYtDlp(): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            ensureInitialized()
            ytdlpPrefs.edit().putLong("last_attempt_ms", System.currentTimeMillis()).apply()
            val status = YoutubeDL.getInstance().updateYoutubeDL(
                context.applicationContext,
                YoutubeDL.UpdateChannel.STABLE
            )
            ytdlpPrefs.edit().remove("last_failure_ms").apply()
            status?.name ?: "DONE"
        }.onFailure {
            ytdlpPrefs.edit().putLong("last_failure_ms", System.currentTimeMillis()).apply()
        }
    }

    private suspend fun downloadWithYtDlp(
        ytdlSource: String,
        safeName: String,
        videoId: String,
        musicDir: File,
        targetExt: String,
        onProgress: (Float) -> Unit
    ): File? {
        val first = runCatching {
            runYtDlpDownloadAttempt(ytdlSource, safeName, videoId, musicDir, targetExt, onProgress)
        }.getOrNull()
        if (first != null) return first
        if (ensureYtDlpUpdated()) {
            return runCatching {
                runYtDlpDownloadAttempt(ytdlSource, safeName, videoId, musicDir, targetExt, onProgress)
            }.getOrNull()
        }
        return null
    }

    private suspend fun runYtDlpDownloadAttempt(
        ytdlSource: String,
        safeName: String,
        videoId: String,
        musicDir: File,
        targetExt: String,
        onProgress: (Float) -> Unit
    ): File? {
        ensureInitialized()
        val tmpToken = ".vm_dl_${videoId}_${System.nanoTime()}"
        val outputTemplate = File(musicDir, "$tmpToken.%(ext)s").absolutePath
        val audioExtensions = setOf("mp3", "m4a", "opus", "webm", "ogg", "oga", "flac", "wav", "aac")
        val clientConfigs = listOf(
            "youtube:player_client=ios_producer,android_vr,tv_embedded",
            "youtube:player_client=tv,ios,mweb"
        )
        try {
            var produced: File? = null
            var lastError: Throwable? = null
            for (playerClient in clientConfigs) {
                musicDir.listFiles { f -> f.isFile && f.name.startsWith("$tmpToken.") }
                    ?.forEach { runCatching { it.delete() } }
                val request = YoutubeDLRequest(ytdlSource).apply {
                    addOption("--no-playlist")
                    addOption("--extractor-args", playerClient)
                    addOption("-f", "bestaudio[ext=m4a]/bestaudio")
                    addOption("-x")
                    addOption("--audio-format", targetExt)
                    addOption("--audio-quality", "0")
                    addOption("--embed-thumbnail")
                    addOption("--add-metadata")
                    addOption("--socket-timeout", "15")
                    addOption("--retries", "2")
                    addOption("--extractor-retries", "1")
                    addOption("-o", outputTemplate)
                }
                val attempt = runCatching {
                    YoutubeDL.getInstance().execute(request, "dl_${videoId}") { progress, _, _ ->
                        if (progress >= 0f) {
                            onProgress((progress / 100f).coerceIn(0f, 1f))
                        }
                    }
                    musicDir.listFiles()?.firstOrNull {
                        it.isFile && it.length() > 0L && it.name.startsWith("$tmpToken.") &&
                            it.extension.lowercase() in audioExtensions
                    }
                }
                if (attempt.isSuccess) {
                    val file = attempt.getOrNull()
                    if (file != null) {
                        produced = file
                        break
                    }
                } else {
                    lastError = attempt.exceptionOrNull()
                }
            }
            val tempAudio = produced ?: run {
                if (lastError != null) throw lastError
                return null
            }
            val finalFile = StreamDownloadPolicy.uniqueCleanFile(
                dir = musicDir,
                baseName = safeName,
                ext = tempAudio.extension.ifBlank { targetExt }
            )
            if (!tempAudio.renameTo(finalFile)) {
                tempAudio.copyTo(finalFile, overwrite = true)
                runCatching { tempAudio.delete() }
            }
            return finalFile
        } finally {
            musicDir.listFiles { f -> f.isFile && f.name.startsWith("$tmpToken.") }
                ?.forEach { runCatching { it.delete() } }
        }
    }

    private suspend fun resolveWithYtDlp(targetUrl: String): String? {
        val first = runCatching { runYtDlpResolveAttempt(targetUrl) }.getOrNull()
        if (!first.isNullOrBlank()) return first
        if (ensureYtDlpUpdated()) {
            return runCatching { runYtDlpResolveAttempt(targetUrl) }.getOrNull()
        }
        return null
    }

    private suspend fun runYtDlpResolveAttempt(targetUrl: String): String? {
        ensureInitialized()
        val request = YoutubeDLRequest(targetUrl).apply {
            addOption("-f", "bestaudio[ext=m4a]/bestaudio")
            addOption("--extractor-args", "youtube:player_client=ios_producer,android_vr,tv_embedded,tv,ios")
            addOption("--no-playlist")
            addOption("--socket-timeout", "15")
            addOption("--retries", "2")
            addOption("--extractor-retries", "1")
        }
        val info = YoutubeDL.getInstance().getInfo(request)
        val candidates = mutableListOf<String>()
        info.url?.takeIf { it.startsWith("http") }?.let { candidates += it }
        info.formats.orEmpty()
            .filter { f ->
                val u = f.url
                !u.isNullOrBlank() && u.startsWith("http") &&
                    (f.vcodec.isNullOrBlank() || f.vcodec.equals("none", ignoreCase = true))
            }
            .sortedByDescending { f -> if (f.ext.equals("m4a", ignoreCase = true)) 1 else 0 }
            .take(4)
            .forEach { f -> f.url?.takeIf { it.startsWith("http") }?.let { candidates += it } }
        val ordered = candidates.distinct().sortedBy { if (StreamCandidatePolicy.hasNParam(it)) 1 else 0 }
        for (candidate in ordered) {
            if (searchClient.probeVideoStreamPlayable(candidate, StreamHttpConfig.USER_AGENT)) {
                return candidate
            }
        }
        return ordered.firstOrNull()
    }

    private suspend fun ensureYtDlpUpdated(): Boolean = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        val lastAttempt = ytdlpPrefs.getLong("last_attempt_ms", 0L)
        val lastFailure = ytdlpPrefs.getLong("last_failure_ms", 0L)
        val cooldownMs = if (lastAttempt > lastFailure) 24L * 60L * 60L * 1000L else 5L * 60L * 1000L
        if (now - lastAttempt < cooldownMs) {
            return@withContext false
        }
        ytdlpUpdateMutex.withLock {
            val attemptNow = System.currentTimeMillis()
            val attemptLast = ytdlpPrefs.getLong("last_attempt_ms", 0L)
            val attemptFailure = ytdlpPrefs.getLong("last_failure_ms", 0L)
            val attemptCooldown = if (attemptLast > attemptFailure) 24L * 60L * 60L * 1000L else 5L * 60L * 1000L
            if (attemptNow - attemptLast < attemptCooldown) {
                return@withLock false
            }
            ytdlpPrefs.edit().putLong("last_attempt_ms", attemptNow).apply()
            runCatching {
                ensureInitialized()
                val status = YoutubeDL.getInstance().updateYoutubeDL(
                    context.applicationContext,
                    YoutubeDL.UpdateChannel.STABLE
                )
                Log.i("TrackDownloader", "yt-dlp update status=$status")
                ytdlpPrefs.edit().remove("last_failure_ms").apply()
                status == YoutubeDL.UpdateStatus.DONE
            }.getOrElse { e ->
                Log.w("TrackDownloader", "yt-dlp update failed: ${e.message}")
                ytdlpPrefs.edit().putLong("last_failure_ms", System.currentTimeMillis()).apply()
                false
            }
        }
    }

    private suspend fun downloadHlsToFile(m3u8Url: String, dest: File, onProgress: (Float) -> Unit) {
        val m3u8Text = httpClient.newCall(
            Request.Builder()
                .url(m3u8Url)
                .header("User-Agent", StreamHttpConfig.USER_AGENT)
                .build()
        ).execute().use { resp ->
            if (!resp.isSuccessful) error("HLS playlist HTTP ${resp.code}")
            resp.body?.string().orEmpty()
        }
        val baseUrl = m3u8Url.toHttpUrlOrNull()
        fun resolveSegmentUrl(raw: String): String {
            val trimmed = raw.trim()
            if (trimmed.startsWith("http://") || trimmed.startsWith("https://")) return trimmed
            return baseUrl?.resolve(trimmed)?.toString() ?: trimmed
        }
        val segmentUrls = mutableListOf<String>()
        val mapMatch = Regex("""#EXT-X-MAP:URI="([^"]+)"""").find(m3u8Text)
        if (mapMatch != null) {
            segmentUrls.add(resolveSegmentUrl(mapMatch.groupValues[1]))
        }
        m3u8Text.lines().forEach { line ->
            val trimmed = line.trim()
            if (trimmed.isNotEmpty() && !trimmed.startsWith("#")) {
                segmentUrls.add(resolveSegmentUrl(trimmed))
            }
        }
        require(segmentUrls.isNotEmpty()) { "Empty HLS playlist" }

        val tmpFile = File(dest.parentFile, "${dest.name}.part")
        try {
            var doneSegments = 0
            FileOutputStream(tmpFile).use { out ->
                segmentUrls.chunked(6).forEach { batch ->
                    val bytesList = coroutineScope {
                        batch.map { segUrl ->
                            async(Dispatchers.IO) {
                                var lastErr: Throwable? = null
                                for (attempt in 0 until 3) {
                                    val res = runCatching {
                                        httpClient.newCall(
                                            Request.Builder()
                                                .url(segUrl)
                                                .header("User-Agent", StreamHttpConfig.USER_AGENT)
                                                .build()
                                        ).execute().use { segResp ->
                                            if (!segResp.isSuccessful) error("HLS segment HTTP ${segResp.code}")
                                            segResp.body?.bytes() ?: ByteArray(0)
                                        }
                                    }
                                    if (res.isSuccess) return@async res.getOrThrow()
                                    lastErr = res.exceptionOrNull()
                                    if (attempt < 2) kotlinx.coroutines.delay(250L)
                                }
                                throw (lastErr ?: IllegalStateException("HLS segment failed"))
                            }
                        }.awaitAll()
                    }
                    bytesList.forEach { bytes ->
                        if (bytes.isNotEmpty()) out.write(bytes)
                    }
                    doneSegments += batch.size
                    onProgress((doneSegments.toFloat() / segmentUrls.size.toFloat()).coerceIn(0f, 1f))
                }
            }
            if (dest.exists()) dest.delete()
            if (!tmpFile.renameTo(dest)) {
                tmpFile.copyTo(dest, overwrite = true)
                tmpFile.delete()
            }
            Mp4SidxMerger.repairIfNeeded(dest)
        } catch (t: Throwable) {
            runCatching { tmpFile.delete() }
            throw t
        }
    }

    private suspend fun downloadStreamDirect(
        url: String,
        dest: File,
        userAgent: String,
        onProgress: (Float) -> Unit
    ) {
        val tmpFile = File(dest.parentFile, "${dest.name}.part")
        try {
            // googlevideo commonly throttles a single long response. Use a small probe first,
            // then fetch validated byte ranges concurrently. Any unsupported/invalid range
            // response is treated as a capability miss and safely falls back to one GET.
            val ranged = downloadGoogleVideoInChunks(url, tmpFile, userAgent, onProgress)
            if (!ranged) {
                // A failed range attempt may already have emitted partial progress.
                onProgress(0f)
                runCatching { tmpFile.delete() }
                val req = Request.Builder()
                    .url(url)
                    .header("User-Agent", userAgent)
                    .header("Accept", "*/*")
                    .build()
                httpClient.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) error("HTTP ${resp.code}")
                    val body = resp.body ?: error("Empty body")
                    val expectedLen = body.contentLength()
                    val total = expectedLen.coerceAtLeast(1L)
                    var readTotal = 0L
                    body.byteStream().use { input ->
                        FileOutputStream(tmpFile).use { output ->
                            val buf = ByteArray(16 * 1024)
                            while (true) {
                                val n = input.read(buf)
                                if (n <= 0) break
                                output.write(buf, 0, n)
                                readTotal += n
                                onProgress((readTotal.toFloat() / total.toFloat()).coerceIn(0f, 1f))
                            }
                        }
                    }
                    if (readTotal <= 0L || (expectedLen > 0L && readTotal < expectedLen * 95L / 100L)) {
                        error("Incomplete download: $readTotal / $expectedLen bytes")
                    }
                }
            }
            if (!tmpFile.exists() || tmpFile.length() <= 0L) error("Empty downloaded file")
            if (dest.exists()) dest.delete()
            if (!tmpFile.renameTo(dest)) {
                tmpFile.copyTo(dest, overwrite = true)
                tmpFile.delete()
            }
            Mp4SidxMerger.repairIfNeeded(dest)
        } catch (t: Throwable) {
            runCatching { tmpFile.delete() }
            throw t
        }
    }

    private suspend fun downloadGoogleVideoInChunks(
        url: String,
        tmpFile: File,
        userAgent: String,
        onProgress: (Float) -> Unit
    ): Boolean {
        val host = url.toHttpUrlOrNull()?.host?.lowercase().orEmpty()
        if (host != "googlevideo.com" && !host.endsWith(".googlevideo.com")) return false

        val probe = runCatching {
            httpClient.newCall(
                Request.Builder().url(url)
                    .header("User-Agent", userAgent)
                    .header("Accept", "*/*")
                    .header("Range", "bytes=0-0")
                    .build()
            ).execute().use { response ->
                val range = StreamDownloadPolicy.parseContentRange(response.header("Content-Range"))
                if (response.code != 206 || range == null || range.start != 0L || range.endInclusive != 0L) {
                    return false
                }
                range.totalLength
            }
        }.getOrElse { return false }

        val ranges = StreamDownloadPolicy.planRanges(probe)
        if (ranges.size < 2) return false
        tmpFile.parentFile?.mkdirs()
        val completedBytes = AtomicLong(0L)
        val file = RandomAccessFile(tmpFile, "rw")
        try {
            file.setLength(probe)
            val channel = file.channel
            coroutineScope {
                ranges.map { range ->
                    async(Dispatchers.IO) {
                        val response = httpClient.newCall(
                            Request.Builder().url(url)
                                .header("User-Agent", userAgent)
                                .header("Accept", "*/*")
                                .header("Range", "bytes=${range.start}-${range.endInclusive}")
                                .build()
                        ).execute()
                        response.use { resp ->
                            if (!StreamDownloadPolicy.isValidPartialResponse(
                                    resp.code, resp.header("Content-Range"), range, probe
                                )
                            ) error("Range not supported or mismatched")
                            val body = resp.body ?: error("Empty range body")
                            val expected = range.endInclusive - range.start + 1L
                            var received = 0L
                            body.byteStream().use { input ->
                                val bytes = ByteArray(16 * 1024)
                                while (true) {
                                    val count = input.read(bytes)
                                    if (count < 0) break
                                    if (count == 0) continue
                                    received += count
                                    if (received > expected) error("Range body exceeded requested length")
                                    val buffer = java.nio.ByteBuffer.wrap(bytes, 0, count)
                                    var position = range.start + received - count
                                    while (buffer.hasRemaining()) {
                                        val written = channel.write(buffer, position)
                                        if (written <= 0) error("Unable to write range chunk")
                                        position += written
                                    }
                                    val done = completedBytes.addAndGet(count.toLong())
                                    onProgress((done.toFloat() / probe.toFloat()).coerceIn(0f, 1f))
                                }
                            }
                            if (received != expected) error("Short range: $received / $expected bytes")
                        }
                    }
                }.awaitAll()
            }
            file.channel.force(true)
            return tmpFile.length() == probe
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (t: Throwable) {
            Log.w("TrackDownloader", "Range download failed; retrying as a single stream: ${t.message}")
            runCatching { tmpFile.delete() }
            return false
        } finally {
            runCatching { file.close() }
        }
    }

    private fun downloadCover(url: String, dest: File): String? {
        if (!url.startsWith("http", ignoreCase = true)) return null
        return runCatching {
            val req = Request.Builder().url(url).build()
            httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return null
                val bytes = resp.body?.bytes() ?: return null
                dest.writeBytes(bytes)
                dest.toURI().toString()
            }
        }.getOrNull()
    }
}
