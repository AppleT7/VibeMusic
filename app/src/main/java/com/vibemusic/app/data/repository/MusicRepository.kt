package com.vibemusic.app.data.repository

import android.content.Context
import android.media.MediaMetadataRetriever
import androidx.room.withTransaction
import com.vibemusic.app.data.local.AiTrackDetector
import com.vibemusic.app.data.local.AppDatabase
import com.vibemusic.app.data.local.CommunityTrackEntity
import com.vibemusic.app.data.local.LibraryBackupManager
import com.vibemusic.app.data.local.MediaStoreScanner
import com.vibemusic.app.data.local.PlayEventEntity
import com.vibemusic.app.data.local.PlaylistEntity
import com.vibemusic.app.data.local.PlaylistTrackCrossRef
import com.vibemusic.app.data.local.PlaylistWithTracks
import com.vibemusic.app.data.local.SavedQueueEntity
import com.vibemusic.app.data.local.TrackEntity
import com.vibemusic.app.data.local.TrackAvailabilityPolicy
import com.vibemusic.app.data.local.TrackMetadataCleaner
import com.vibemusic.app.data.local.TrackSource
import com.vibemusic.app.data.prefs.AppPreferences
import com.vibemusic.app.data.prefs.WaveCharacter
import com.vibemusic.app.data.prefs.WaveLanguage
import com.vibemusic.app.data.prefs.WaveMood
import com.vibemusic.app.data.remote.AggregatedChartTrack
import com.vibemusic.app.data.remote.ChartPlatform
import com.vibemusic.app.data.remote.ChartRegion
import com.vibemusic.app.data.remote.ChartsClient
import com.vibemusic.app.data.remote.DiscoveryCategory
import com.vibemusic.app.data.remote.GenreDiscoveryClient
import com.vibemusic.app.data.remote.LyricsClient
import com.vibemusic.app.data.remote.LibraryTrackIdentityResolver
import com.vibemusic.app.data.remote.MetadataEnricher
import com.vibemusic.app.data.remote.Mp4SidxMerger
import com.vibemusic.app.data.remote.MusicVideoResolver
import com.vibemusic.app.data.remote.MusicVideoUiState
import com.vibemusic.app.data.remote.OnlineTrackResult
import com.vibemusic.app.data.remote.PlaylistImporter
import com.vibemusic.app.data.remote.SmartCacheManager
import com.vibemusic.app.data.remote.TrackDownloader
import com.vibemusic.app.data.remote.TrackSearchMatchValidator
import com.vibemusic.app.data.remote.YouTubeMusicSearchClient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.io.File
import java.util.concurrent.atomic.AtomicInteger

class MusicRepository(
    context: Context,
    currentUserId: () -> String? = { null }
) {

    private val appContext = context.applicationContext
    private val db = AppDatabase.getInstance(context)
    private val trackDao = db.trackDao()
    private val playlistDao = db.playlistDao()
    private val statsDao = db.statsDao()
    private val savedQueueDao = db.savedQueueDao()
    private val communityTrackDao = db.communityTrackDao()
    private val libraryOutbox = LibrarySyncOutboxProducer(db, currentUserId)
    private val prefs = AppPreferences(context)
    private val scanner = MediaStoreScanner(context)
    private val searchClient = YouTubeMusicSearchClient()
    private val downloader = TrackDownloader(context, searchClient)
    private val lyricsClient = LyricsClient()
    private val playlistImporter = PlaylistImporter()
    private val metadataEnricher = MetadataEnricher(context, searchClient)
    private val chartsClient = ChartsClient()
    private val genreDiscoveryClient = GenreDiscoveryClient(searchClient)
    val smartCacheManager = SmartCacheManager(appContext)
    private val musicVideoResolver = MusicVideoResolver(searchClient, downloader)
    private val trackInsertMutex = Mutex()

    val allTracks: Flow<List<TrackEntity>> = trackDao.observeAllTracks()
    val favoriteTracks: Flow<List<TrackEntity>> = trackDao.observeFavoriteTracks()
    // Do not surface stale Room rows as downloaded after the underlying file was deleted.
    val downloadedTracks: Flow<List<TrackEntity>> = trackDao.observeBySource(TrackSource.DOWNLOADED)
        .map { rows -> rows.filter(TrackAvailabilityPolicy::isDownloaded) }
    val localTracks: Flow<List<TrackEntity>> = trackDao.observeBySource(TrackSource.LOCAL)
    val recentTracks: Flow<List<TrackEntity>> = trackDao.observeRecentTracks(12)
    val mostPlayedTracks: Flow<List<TrackEntity>> = trackDao.observeMostPlayed(12)
    val downloadedRemoteIds: Flow<List<String>> = downloadedTracks
        .map { rows -> rows.mapNotNull { it.remoteId } }
    val playlistsWithTracks: Flow<List<PlaylistWithTracks>> = playlistDao.observePlaylistsWithTracks()
    val savedQueues: Flow<List<SavedQueueEntity>> = savedQueueDao.observeAll()
    val communityTracks: Flow<List<CommunityTrackEntity>> = communityTrackDao.observeAll()

    fun observePlaylist(playlistId: Long): Flow<PlaylistWithTracks?> =
        playlistDao.observePlaylistWithTracks(playlistId)

    /**
     * Resolve metadata-only cloud entries to downloaded/local copies by exact provider ID
     * or strict normalized title/artist + compatible duration.
     */
    suspend fun resolvePlayableTracks(tracks: List<TrackEntity>): List<Pair<Int, TrackEntity>> {
        val offlineTracks = trackDao.getAllTracksOnce().filter {
            TrackSearchMatchValidator.isOfflinePlayable(it) { path -> File(path).exists() }
        }
        return tracks.mapIndexedNotNull { index, track ->
            when (track.source) {
                TrackSource.SYNCED -> {
                    val identity = LibraryTrackIdentityResolver.fromDownloadedTrack(track)
                    val exactMatch = if (identity != null) {
                        offlineTracks.firstOrNull {
                            TrackAvailabilityPolicy.isDownloaded(it) &&
                                LibraryTrackIdentityResolver.fromDownloadedTrack(it) == identity
                        }
                    } else null
                    val fallbackMatch = exactMatch ?: findDuplicate(offlineTracks, track.title, track.artist)
                        ?.takeIf { cand ->
                            track.durationMs <= 15_000L || cand.durationMs <= 15_000L ||
                                kotlin.math.abs(cand.durationMs - track.durationMs) <= 15_000L
                        }
                    fallbackMatch?.let { index to it }
                }
                TrackSource.DOWNLOADED -> if (TrackAvailabilityPolicy.isDownloaded(track)) index to track else null
                TrackSource.LOCAL -> if (TrackAvailabilityPolicy.isAvailableOffline(track)) index to track else null
            }
        }
    }

    suspend fun scanDeviceMusic(): Int {
        val hiddenUris = prefs.getHiddenUris()
        val scanned = scanner.scanDeviceAudio().filterNot { hiddenUris.contains(it.uri) }
        val existingUris = scanned.map { it.uri }
        if (existingUris.isNotEmpty()) {
            trackDao.deleteMissingLocalTracks(TrackSource.LOCAL, existingUris)
        }
        val allExisting = trackDao.getAllTracksOnce().toMutableList()
        for (track in scanned) {
            val byUri = allExisting.firstOrNull { it.uri == track.uri }
            if (byUri != null) {
                val preservedTitle = byUri.title.takeIf { it.isNotBlank() } ?: track.title
                val preservedArtist = if (!isUnknownArtist(byUri.artist)) byUri.artist else track.artist
                val preservedArt = byUri.artworkUri?.takeIf { it.isNotBlank() && it != "null" } ?: track.artworkUri
                val updated = byUri.copy(
                    title = preservedTitle,
                    artist = preservedArtist,
                    album = byUri.album.ifBlank { track.album },
                    durationMs = track.durationMs,
                    filePath = track.filePath,
                    artworkUri = preservedArt
                )
                if (updated != byUri) {
                    trackDao.update(updated)
                }
            } else {
                val dup = findDuplicate(allExisting, track.title, track.artist)
                if (dup == null) {
                    val newId = trackDao.insert(track)
                    allExisting.add(track.copy(id = newId))
                }
            }
        }
        cleanAndDeduplicateLibrary()
        return scanned.size
    }

    suspend fun enrichMissingMetadata(forceRefreshLocal: Boolean = false): Int {
        cleanAndDeduplicateLibrary()
        val tracks = trackDao.getAllTracksOnce()
        var updatedCount = 0
        for (track in tracks) {
            val cleanArtUri = track.artworkUri?.takeIf { it.isNotBlank() && it != "null" }
            val isMetaCover = cleanArtUri?.contains("meta_") == true
            val needsArt = cleanArtUri == null || (forceRefreshLocal && isMetaCover)
            val needsArtist = isUnknownArtist(track.artist) || (forceRefreshLocal && track.source == TrackSource.LOCAL && isMetaCover)
            if (!needsArt && !needsArtist) continue

            val enriched = metadataEnricher.enrichTrack(
                trackId = track.id,
                title = track.title,
                artist = if (forceRefreshLocal && isMetaCover) "" else track.artist,
                durationMs = track.durationMs
            )
            if (enriched != null) {
                val newArtist = if (needsArtist && !enriched.artist.isNullOrBlank()) enriched.artist else track.artist
                val newAlbum = if ((track.album.isBlank() || forceRefreshLocal) && !enriched.album.isNullOrBlank()) enriched.album else track.album
                val newArt = if (needsArt && !enriched.artworkUri.isNullOrBlank()) enriched.artworkUri else cleanArtUri
                if (newArtist != track.artist || newAlbum != track.album || newArt != track.artworkUri) {
                    trackDao.update(track.copy(artist = newArtist, album = newAlbum, artworkUri = newArt))
                    updatedCount++
                }
            } else if (track.artworkUri == "null") {
                trackDao.update(track.copy(artworkUri = null))
            }
        }
        return updatedCount
    }

    suspend fun cleanAndDeduplicateLibrary() {
        trackInsertMutex.withLock {
            val rawAll = trackDao.getAllTracksOnce()
            if (rawAll.isEmpty()) return@withLock

            // Build known reliable artists + titles from LOCAL tracks
            val knownArtistTokens = rawAll
                .filter { it.source == TrackSource.LOCAL && !TrackMetadataCleaner.isUnknownOrSpamArtist(it.artist) }
                .flatMap { TrackMetadataCleaner.extractArtistTokens(it.artist) }
                .toSet()
            val localCoreTitles = rawAll
                .filter { it.source == TrackSource.LOCAL }
                .map { TrackMetadataCleaner.coreTitleKey(it.title) }
                .filter { it.isNotBlank() }
                .toSet()

            // Pass 1: Clean dirty titles, un-swap reversed (title, artist), fancy Unicode, and literal "null" artwork
            val cleanedAll = rawAll.map { track ->
                val fixedArt = track.artworkUri?.takeIf { it.isNotBlank() && !it.equals("null", ignoreCase = true) }
                val fixedLyrics = track.lyrics?.takeIf { !it.equals("null", ignoreCase = true) }
                val shouldCleanText = track.source == TrackSource.DOWNLOADED ||
                    track.title.contains('\uFFFC') ||
                    track.title.contains('⧸')
                var (newTitle, newArtist) = if (shouldCleanText) {
                    TrackMetadataCleaner.cleanTitleAndArtist(track.title, track.artist, knownArtistTokens)
                } else {
                    TrackMetadataCleaner.normalizeUnicode(track.title) to TrackMetadataCleaner.normalizeUnicode(track.artist)
                }
                // Detect if a DOWNLOADED track has (title = Artist, artist = SongTitle)
                if (track.source == TrackSource.DOWNLOADED) {
                    val artAsTitleKey = TrackMetadataCleaner.coreTitleKey(newArtist)
                    val titTokens = TrackMetadataCleaner.extractArtistTokens(newTitle)
                    val artistHasRemixTag = TrackMetadataCleaner.hasVariationTag(newArtist)
                    val swappedMatchesLocal = artAsTitleKey in localCoreTitles &&
                        (newTitle.contains("&") || newTitle.contains(",") ||
                            (titTokens.isNotEmpty() && titTokens.any { it in knownArtistTokens }))
                    if (swappedMatchesLocal || (artistHasRemixTag && !TrackMetadataCleaner.hasVariationTag(newTitle))) {
                        val trailingRemix = Regex("""(\s*(?:\([^)]*\)|\[[^\]]*\]))+\s*$""").find(newTitle)?.value?.trim().orEmpty()
                        val cleanSwappedArtist = newTitle
                            .replace(Regex("""\s*\([^)]*\)"""), "")
                            .replace(Regex("""\s*\[[^\]]*\]"""), "")
                            .trim()
                        newTitle = if (trailingRemix.isNotBlank() && !newArtist.contains(trailingRemix)) "$newArtist $trailingRemix" else newArtist
                        newArtist = cleanSwappedArtist
                    }
                }
                val updated = track.copy(
                    title = newTitle.ifBlank { track.title },
                    artist = newArtist.ifBlank { track.artist },
                    artworkUri = fixedArt,
                    lyrics = fixedLyrics
                )
                if (updated != track) {
                    trackDao.update(updated)
                }
                updated
            }

            // Pass 2: Keep real media ahead of cloud-only metadata. This also protects
            // exact remote-ID duplicates, not just fuzzy title/artist matches.
            val sorted = cleanedAll.sortedWith(
                compareByDescending<TrackEntity> { deduplicationSourcePriority(it.source) }
                    .thenByDescending { !TrackMetadataCleaner.hasVariationTag(it.title) }
                    .thenByDescending { !it.artworkUri.isNullOrBlank() }
                    .thenByDescending { it.isFavorite }
                    .thenByDescending { it.playCount }
                    .thenBy { it.id }
            )

            val embeddedArtistCache = mutableMapOf<Long, Boolean>()
            fun isLocalArtistBlindlyGuessed(t: TrackEntity): Boolean {
                if (t.source != TrackSource.LOCAL) return false
                if (t.artworkUri?.contains("/meta_") != true) return false
                return embeddedArtistCache.getOrPut(t.id) {
                    !hasEmbeddedArtistTag(t.filePath)
                }
            }

            val keptByRemoteId = mutableMapOf<String, TrackEntity>()
            val keptByFilePath = mutableMapOf<String, TrackEntity>()
            val keptByCoreTitle = mutableMapOf<String, MutableList<TrackEntity>>()

            suspend fun mergeAndRemove(kept: TrackEntity, dup: TrackEntity, replaceGuessedLocalArtist: Boolean = false): TrackEntity {
                val chosenTitle = when {
                    TrackMetadataCleaner.hasVariationTag(kept.title) && !TrackMetadataCleaner.hasVariationTag(dup.title) -> dup.title
                    else -> kept.title
                }
                val chosenArtist = when {
                    replaceGuessedLocalArtist && !TrackMetadataCleaner.isUnknownOrSpamArtist(dup.artist) -> dup.artist
                    TrackMetadataCleaner.isUnknownOrSpamArtist(kept.artist) && !TrackMetadataCleaner.isUnknownOrSpamArtist(dup.artist) -> dup.artist
                    !TrackMetadataCleaner.isUnknownOrSpamArtist(dup.artist) &&
                        dup.artist.length > kept.artist.length &&
                        TrackMetadataCleaner.artistsMatch(kept.artist, dup.artist) -> dup.artist
                    else -> kept.artist
                }
                val chosenArtwork = when {
                    replaceGuessedLocalArtist && !dup.artworkUri.isNullOrBlank() -> dup.artworkUri
                    !kept.artworkUri.isNullOrBlank() -> kept.artworkUri
                    else -> dup.artworkUri
                }
                val merged = kept.copy(
                    title = chosenTitle,
                    artist = chosenArtist,
                    isFavorite = kept.isFavorite || dup.isFavorite,
                    playCount = maxOf(kept.playCount, dup.playCount),
                    lastPlayedAt = maxOf(kept.lastPlayedAt, dup.lastPlayedAt),
                    artworkUri = chosenArtwork,
                    album = kept.album.ifBlank { dup.album },
                    remoteId = kept.remoteId ?: dup.remoteId,
                    // Preserve provider metadata for whichever remote ID wins the merge.
                    remoteProvider = if (!kept.remoteId.isNullOrBlank()) kept.remoteProvider else dup.remoteProvider
                )
                if (merged != kept) {
                    trackDao.update(merged)
                }
                playlistDao.getCrossRefsForTrack(dup.id).forEach { ref ->
                    playlistDao.addTrackToPlaylist(ref.copy(trackId = merged.id))
                }
                // Reassign any cloud sync mappings pointing to the removed row so sync stays valid
                val syncDao = db.librarySyncDao()
                syncDao.getMappingsForLocalTrackAnyUser(dup.id).forEach { dupMap ->
                    val existingOnKept = syncDao.getMappingForLocalTrack(dupMap.userId, merged.id)
                    if (existingOnKept == null) {
                        syncDao.updateMappingLocalTrackId(dupMap.userId, dupMap.provider, dupMap.providerTrackId, merged.id)
                    } else if (existingOnKept.provider == dupMap.provider && existingOnKept.providerTrackId == dupMap.providerTrackId) {
                        syncDao.deleteMapping(dupMap.userId, dupMap.provider, dupMap.providerTrackId)
                    }
                }
                if (dup.source == TrackSource.DOWNLOADED && dup.filePath.isNotBlank() && dup.filePath != merged.filePath) {
                    runCatching { File(dup.filePath).delete() }
                } else if (dup.source == TrackSource.LOCAL && dup.uri != merged.uri) {
                    prefs.hideUri(dup.uri)
                }
                trackDao.delete(dup)
                return merged
            }

            for (track in sorted) {
                val remoteKey = track.remoteId?.takeIf { it.isNotBlank() }
                if (remoteKey != null && keptByRemoteId.containsKey(remoteKey)) {
                    val kept = keptByRemoteId[remoteKey]!!
                    keptByRemoteId[remoteKey] = mergeAndRemove(kept, track)
                    continue
                }

                val pathKey = track.filePath.takeIf { it.isNotBlank() }
                if (pathKey != null && keptByFilePath.containsKey(pathKey)) {
                    val kept = keptByFilePath[pathKey]!!
                    keptByFilePath[pathKey] = mergeAndRemove(kept, track)
                    continue
                }

                val cKey = TrackMetadataCleaner.coreTitleKey(track.title, track.artist)
                if (cKey.isBlank()) continue
                val existingList = keptByCoreTitle.getOrPut(cKey) { mutableListOf() }

                var replaceGuessed = false
                val dupIdx = existingList.indexOfFirst { existing ->
                    // A cloud-only metadata row is not a local audio file. Never let a
                    // title/artist similarity merge it with a downloaded/local track:
                    // mergeAndRemove() may delete the downloaded file that should win.
                    if (!canFuzzyMergeByMetadata(existing.source, track.source)) {
                        false
                    } else if (artistsCompatible(existing.artist, track.artist)) {
                        true
                    } else if (existing.source == TrackSource.LOCAL &&
                        track.source == TrackSource.DOWNLOADED &&
                        isLocalArtistBlindlyGuessed(existing) &&
                        !TrackMetadataCleaner.isUnknownOrSpamArtist(track.artist)
                    ) {
                        replaceGuessed = true
                        true
                    } else {
                        false
                    }
                }

                if (dupIdx >= 0) {
                    val kept = existingList[dupIdx]
                    val updated = mergeAndRemove(kept, track, replaceGuessedLocalArtist = replaceGuessed)
                    existingList[dupIdx] = updated
                    if (remoteKey != null && !keptByRemoteId.containsKey(remoteKey)) {
                        keptByRemoteId[remoteKey] = updated
                    }
                    if (pathKey != null && !keptByFilePath.containsKey(pathKey)) {
                        keptByFilePath[pathKey] = updated
                    }
                } else {
                    existingList.add(track)
                    if (remoteKey != null) keptByRemoteId[remoteKey] = track
                    if (pathKey != null) keptByFilePath[pathKey] = track
                }
            }

            // Pass 3 (self-healing): absorb redundant TrackSource.SYNCED placeholders into real
            // DOWNLOADED/LOCAL tracks that match strictly on title + artist + compatible duration.
            val afterMerge = trackDao.getAllTracksOnce()
            val realOffline = afterMerge.filter {
                TrackSearchMatchValidator.isOfflinePlayable(it) { path -> File(path).exists() }
            }
            val syncedOnly = afterMerge.filter { it.source == TrackSource.SYNCED }
            for (synced in syncedOnly) {
                val syncedCore = TrackMetadataCleaner.coreTitleKey(synced.title, synced.artist)
                val target = realOffline.firstOrNull { real ->
                    val sameRemote = !synced.remoteId.isNullOrBlank() &&
                        !real.remoteId.isNullOrBlank() &&
                        synced.remoteId == real.remoteId
                    val durationOk = synced.durationMs <= 15_000L || real.durationMs <= 15_000L ||
                        kotlin.math.abs(synced.durationMs - real.durationMs) <= 15_000L
                    val sameMeta = syncedCore.isNotBlank() &&
                        TrackMetadataCleaner.coreTitleKey(real.title, real.artist) == syncedCore &&
                        (TrackMetadataCleaner.artistsMatch(real.artist, synced.artist) ||
                            (real.source == TrackSource.LOCAL && LibrarySyncTrackMatcher.isGenericArtist(real.artist))) &&
                        durationOk
                    sameRemote || sameMeta
                }
                if (target != null && target.id != synced.id) {
                    mergeAndRemove(target, synced)
                }
            }
        }
    }

    private fun hasEmbeddedArtistTag(filePath: String): Boolean {
        if (filePath.isBlank()) return false
        val f = File(filePath)
        if (!f.exists() || !f.canRead()) return false
        val mmr = MediaMetadataRetriever()
        return try {
            mmr.setDataSource(filePath)
            val embedded = mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ARTIST)
                ?: mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ALBUMARTIST)
                ?: mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_AUTHOR)
            !embedded.isNullOrBlank() && !embedded.equals("<unknown>", ignoreCase = true)
        } catch (_: Throwable) {
            false
        } finally {
            runCatching { mmr.release() }
        }
    }

    private fun artistsCompatible(a: String, b: String): Boolean {
        if (TrackMetadataCleaner.isUnknownOrSpamArtist(a) || TrackMetadataCleaner.isUnknownOrSpamArtist(b)) return true
        return TrackMetadataCleaner.artistsMatch(a, b)
    }

    private fun findDuplicate(list: List<TrackEntity>, title: String, artist: String): TrackEntity? {
        val (cleanTitle, cleanArtist) = TrackMetadataCleaner.cleanTitleAndArtist(title, artist)
        val cKey = TrackMetadataCleaner.coreTitleKey(cleanTitle, cleanArtist)
        if (cKey.isBlank()) return null
        return list.firstOrNull { item ->
            item.source != TrackSource.SYNCED &&
                TrackMetadataCleaner.coreTitleKey(item.title, item.artist) == cKey &&
                (artistsCompatible(item.artist, cleanArtist) ||
                    (item.source == TrackSource.LOCAL && item.artworkUri?.contains("/meta_") == true && !hasEmbeddedArtistTag(item.filePath)))
        }
    }

    private fun isUnknownArtist(artist: String): Boolean =
        TrackMetadataCleaner.isUnknownArtist(artist)

    private fun normalizeTitleKey(title: String): String =
        TrackMetadataCleaner.coreTitleKey(title)

    private fun normalizeArtistKey(artist: String): String =
        TrackMetadataCleaner.transliterateRuToEn(artist).replace(Regex("[^a-z0-9]+"), "")

    suspend fun searchOnline(query: String): Result<List<OnlineTrackResult>> =
        searchClient.searchSongs(query)

    private fun hasSameProviderIdentity(track: TrackEntity, item: OnlineTrackResult): Boolean {
        val existing = LibraryTrackIdentityResolver.fromDownloadedRemoteId(track.remoteProvider, track.remoteId)
        val requested = LibraryTrackIdentityResolver.fromDownloadedRemoteId(item.provider, item.videoId)
        return existing != null && existing == requested
    }

    suspend fun downloadOnlineTrack(
        item: OnlineTrackResult,
        audioFormat: String,
        allowYtDlp: Boolean = true,
        onProgress: (Float) -> Unit
    ): Result<TrackEntity> {
        var upgradeTarget: TrackEntity? = null
        trackInsertMutex.withLock {
            val existing = trackDao.getAllTracksOnce()
            val downloadedById = existing.firstOrNull {
                hasSameProviderIdentity(it, item) && TrackAvailabilityPolicy.isDownloaded(it)
            }
            if (downloadedById != null) return Result.success(downloadedById)

            val syncedById = existing.firstOrNull {
                hasSameProviderIdentity(it, item) && it.source == TrackSource.SYNCED
            }
            if (syncedById != null) {
                upgradeTarget = syncedById
            } else {
                val duplicate = findDuplicate(existing, item.title, item.artist)
                if (duplicate != null && TrackAvailabilityPolicy.isAvailableOffline(duplicate)) {
                    return Result.success(duplicate)
                }
                val dupSynced = existing.firstOrNull { cand ->
                    cand.source == TrackSource.SYNCED &&
                        TrackMetadataCleaner.coreTitleKey(cand.title, cand.artist) ==
                        TrackMetadataCleaner.coreTitleKey(item.title, item.artist) &&
                        TrackMetadataCleaner.artistsMatch(cand.artist, item.artist)
                }
                if (dupSynced != null) upgradeTarget = dupSynced
            }
        }

        val result = downloader.downloadTrack(item, audioFormat, allowYtDlp = allowYtDlp, onProgress = onProgress)
        return result.map { entity ->
            trackInsertMutex.withLock {
                val existing = trackDao.getAllTracksOnce()
                val sameIdentity = existing.filter { hasSameProviderIdentity(it, item) }
                val alreadyDownloaded = sameIdentity.firstOrNull {
                    TrackAvailabilityPolicy.isDownloaded(it)
                }
                if (alreadyDownloaded != null) {
                    if (entity.filePath != alreadyDownloaded.filePath) {
                        runCatching { File(entity.filePath).delete() }
                    }
                    return@withLock alreadyDownloaded
                }

                // Upgrade metadata-only rows in place so playlist links and cloud mappings keep their IDs.
                val metadataRow = upgradeTarget
                    ?: sameIdentity.firstOrNull { it.source == TrackSource.SYNCED }
                    ?: sameIdentity.firstOrNull { it.source == TrackSource.DOWNLOADED }
                if (metadataRow != null) {
                    val upgraded = metadataRow.copy(
                        title = metadataRow.title.ifBlank { entity.title },
                        artist = if (TrackMetadataCleaner.isUnknownArtist(metadataRow.artist)) entity.artist else metadataRow.artist,
                        album = metadataRow.album.ifBlank { entity.album },
                        durationMs = entity.durationMs.takeIf { it > 0L } ?: metadataRow.durationMs,
                        uri = entity.uri,
                        filePath = entity.filePath,
                        artworkUri = metadataRow.artworkUri?.takeIf { it.isNotBlank() } ?: entity.artworkUri,
                        source = TrackSource.DOWNLOADED,
                        remoteId = entity.remoteId ?: item.videoId,
                        remoteProvider = entity.remoteProvider.ifBlank {
                            item.provider.ifBlank { metadataRow.remoteProvider }
                        }
                    )
                    trackDao.update(upgraded)
                    return@withLock upgraded
                }

                val duplicate = findDuplicate(existing, entity.title, entity.artist)
                if (duplicate != null && TrackAvailabilityPolicy.isAvailableOffline(duplicate)) {
                    if (entity.filePath != duplicate.filePath) {
                        runCatching { File(entity.filePath).delete() }
                    }
                    return@withLock duplicate
                }
                val id = trackDao.insert(entity)
                entity.copy(id = id)
            }
        }
    }

    /**
     * Downloads a library/favorite/playlist track (e.g. a cloud TrackSource.SYNCED placeholder
     * or a downloaded row whose file is missing) and upgrades it IN-PLACE so its Room ID,
     * favorite flag, playlist memberships, stats, and cloud sync mapping are all preserved.
     */
    suspend fun downloadLibraryTrack(
        existingTrack: TrackEntity,
        audioFormat: String,
        allowYtDlp: Boolean = true,
        onProgress: (Float) -> Unit
    ): Result<TrackEntity> {
        val current = trackInsertMutex.withLock {
            if (existingTrack.id > 0L) trackDao.getById(existingTrack.id) ?: existingTrack else existingTrack
        }
        if (TrackSearchMatchValidator.isOfflinePlayable(current) { p -> File(p).exists() }) {
            return Result.success(current)
        }
        val remoteCandidate = if (!current.remoteId.isNullOrBlank()) {
            TrackSearchMatchValidator.toOnlineTrackResult(current)
        } else {
            val primaryArtist = current.artist.substringBefore(",").trim()
            val query = if (TrackMetadataCleaner.isUnknownArtist(current.artist)) {
                current.title
            } else {
                "$primaryArtist - ${current.title}"
            }
            val results = searchOnline(query).getOrNull().orEmpty()
            TrackSearchMatchValidator.pickBestStrictMatch(
                candidates = results,
                targetTitle = current.title,
                targetArtist = current.artist,
                targetDurationMs = current.durationMs
            ) ?: return Result.failure(IllegalStateException("Точное совпадение для «${current.title}» не найдено"))
        }
        val downloadResult = downloader.downloadTrack(
            remoteCandidate,
            audioFormat,
            allowYtDlp = allowYtDlp,
            onProgress = onProgress
        )
        return downloadResult.map { downloaded ->
            trackInsertMutex.withLock {
                val latest = if (current.id > 0L) trackDao.getById(current.id) ?: current else current
                val upgraded = latest.copy(
                    title = latest.title.ifBlank { downloaded.title },
                    artist = if (TrackMetadataCleaner.isUnknownArtist(latest.artist)) downloaded.artist else latest.artist,
                    album = latest.album.ifBlank { downloaded.album },
                    durationMs = if (downloaded.durationMs > 0L) downloaded.durationMs else latest.durationMs,
                    uri = downloaded.uri,
                    filePath = downloaded.filePath,
                    artworkUri = latest.artworkUri?.takeIf { it.isNotBlank() } ?: downloaded.artworkUri,
                    source = TrackSource.DOWNLOADED,
                    remoteId = latest.remoteId?.takeIf { it.isNotBlank() } ?: downloaded.remoteId,
                    remoteProvider = latest.remoteProvider.ifBlank { downloaded.remoteProvider }
                )
                if (latest.id > 0L) {
                    trackDao.update(upgraded)
                    upgraded
                } else {
                    val id = trackDao.insert(upgraded)
                    upgraded.copy(id = id)
                }
            }
        }
    }

    suspend fun resolveStreamUrl(
        item: OnlineTrackResult,
        forceRefresh: Boolean = false
    ): Result<String> = downloader.resolveStreamUrl(item, forceRefresh)

    suspend fun prefetchStreamUrl(item: OnlineTrackResult) {
        prefetchStreamUrl(item.videoId)
    }

    suspend fun prefetchStreamUrl(videoId: String) {
        searchClient.prefetchAudioStream(videoId)
    }

    suspend fun fetchAggregatedCharts(
        region: ChartRegion = ChartRegion.ALL,
        platform: ChartPlatform = ChartPlatform.ALL,
        fromDays: Int = 0,
        toDays: Int = 7
    ): Result<List<AggregatedChartTrack>> =
        chartsClient.fetchAggregatedCharts(region, platform, fromDays, toDays)

    fun generateSmartWave(
        tracks: List<TrackEntity>,
        mood: WaveMood = WaveMood.ANY,
        character: WaveCharacter = WaveCharacter.MIX,
        language: WaveLanguage = WaveLanguage.ALL
    ): List<TrackEntity> {
        val prefState = prefs.state.value
        val eligible = tracks.filterNot { tr ->
            tr.dislikedInWave ||
                AppPreferences.isArtistBlocked(tr.artist, prefState.blockedArtists) ||
                (prefState.hideAiTracks && AiTrackDetector.isAiTrack(tr))
        }
        if (eligible.isEmpty()) return emptyList()

        val hasCyrillicRegex = Regex("[а-яА-ЯёЁ]")
        val langFiltered = when (language) {
            WaveLanguage.ALL -> eligible
            WaveLanguage.RUSSIAN -> eligible.filter {
                hasCyrillicRegex.containsMatchIn(it.title) || hasCyrillicRegex.containsMatchIn(it.artist)
            }.ifEmpty { eligible }
            WaveLanguage.FOREIGN -> eligible.filterNot {
                hasCyrillicRegex.containsMatchIn(it.title) || hasCyrillicRegex.containsMatchIn(it.artist)
            }.ifEmpty { eligible }
        }

        val artistWeights = mutableMapOf<String, Int>()
        for (t in langFiltered) {
            if (!isUnknownArtist(t.artist)) {
                val key = normalizeArtistKey(t.artist)
                val w = (if (t.isFavorite) 5 else 0) + t.playCount.coerceAtMost(10)
                artistWeights[key] = (artistWeights[key] ?: 0) + w
            }
        }
        return langFiltered.sortedByDescending { t ->
            val artistScore = artistWeights[normalizeArtistKey(t.artist)] ?: 0
            val favScore = when (character) {
                WaveCharacter.FAVORITE -> if (t.isFavorite) 60 else -10
                WaveCharacter.DISCOVERY -> if (t.playCount == 0) 45 else -t.playCount * 3
                WaveCharacter.POPULAR -> (t.playCount * 8).coerceAtMost(60)
                WaveCharacter.MIX -> (if (t.isFavorite) 25 else 0) + (t.playCount * 4).coerceAtMost(24)
            }
            val moodBonus = if (mood != WaveMood.ANY) {
                val tagHit = mood.keywords.any { kw ->
                    t.moodTags.contains(kw, true) || t.title.contains(kw, true)
                }
                if (tagHit) 35 else 0
            } else 0
            val jitter = kotlin.random.Random.nextInt(0, 35)
            artistScore + favScore + moodBonus + jitter
        }
    }

    suspend fun fetchOnlineWaveRecommendations(
        tracks: List<TrackEntity>,
        mood: WaveMood = WaveMood.ANY,
        character: WaveCharacter = WaveCharacter.MIX,
        language: WaveLanguage = WaveLanguage.ALL,
        seedTracks: List<TrackEntity> = emptyList(),
        excludeKeys: Set<String> = emptySet(),
        batchIndex: Int = 0
    ): List<OnlineTrackResult> {
        val prefState = prefs.state.value
        val libraryIndex = WaveFilterPolicy.buildLibraryExclusionIndex(tracks)
        val queries = WaveFilterPolicy.buildWaveQueries(
            allTracks = tracks,
            seedTracks = seedTracks,
            mood = mood,
            character = character,
            language = language,
            batchIndex = batchIndex,
            blockedArtists = prefState.blockedArtists,
            hideAiTracks = prefState.hideAiTracks
        )

        val seenKeys = HashSet<String>()
        val recs = mutableListOf<OnlineTrackResult>()
        for (q in queries.take(6)) {
            val ytFound = runCatching { searchOnline(q).getOrDefault(emptyList()) }.getOrDefault(emptyList())
            val scFound = runCatching { searchClient.soundCloud.searchTracks(q, limit = 10) }.getOrDefault(emptyList())
            for (item in (ytFound.take(8) + scFound)) {
                if (WaveFilterPolicy.isExcluded(
                        candidate = item,
                        libraryIndex = libraryIndex,
                        excludeKeys = excludeKeys,
                        blockedArtists = prefState.blockedArtists,
                        hideAiTracks = prefState.hideAiTracks,
                        language = language
                    )
                ) continue
                val key = WaveFilterPolicy.canonicalKey(item.artist, item.title)
                if (item.videoId in seenKeys || key in seenKeys) continue
                seenKeys.add(item.videoId)
                seenKeys.add(key)
                recs.add(item)
            }
        }
        return recs.shuffled().take(24)
    }

    suspend fun findSongByLyricSnippet(phrase: String): String? {
        val q = phrase.trim()
        if (q.length < 4) return null
        return runCatching {
            val encoded = java.net.URLEncoder.encode(q, "UTF-8")
            val req = okhttp3.Request.Builder()
                .url("https://lrclib.net/api/search?q=$encoded")
                .header("User-Agent", "VibeMusic/1.0")
                .build()
            okhttp3.OkHttpClient().newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@runCatching null
                val arr = org.json.JSONArray(resp.body?.string().orEmpty())
                val first = arr.optJSONObject(0) ?: return@runCatching null
                val artist = first.optString("artistName", "").trim()
                val track = first.optString("trackName", "").trim()
                if (track.isNotBlank()) {
                    if (artist.isNotBlank()) "$artist - $track" else track
                } else null
            }
        }.getOrNull()
    }

    suspend fun computeStatsSummary(days: Int): com.vibemusic.app.ui.screens.StatsSummary {
        val sinceMs = if (days <= 0) 0L else System.currentTimeMillis() - days.toLong() * 24 * 60 * 60 * 1000L
        val events = statsDao.getEventsSince(sinceMs)
        val totalMs = statsDao.getTotalListenMsSince(sinceMs)
        val topArtists = com.vibemusic.app.data.local.StatsArtistAggregator.aggregateTopArtists(events, limit = 10)
            .ifEmpty { statsDao.getTopArtistsSince(sinceMs) }
        val topTracks = statsDao.getTopTracksSince(sinceMs)

        val completedCount = events.count { it.completed }
        val completionPct = if (events.isEmpty()) 100 else ((completedCount * 100) / events.size).coerceIn(0, 100)

        val hourly = IntArray(24)
        val cal = java.util.Calendar.getInstance()
        val daysSet = HashSet<String>()
        for (ev in events) {
            cal.timeInMillis = ev.startedAt
            val h = cal.get(java.util.Calendar.HOUR_OF_DAY).coerceIn(0, 23)
            hourly[h] += 1
            daysSet.add("${cal.get(java.util.Calendar.YEAR)}-${cal.get(java.util.Calendar.DAY_OF_YEAR)}")
        }
        val peakHour = hourly.indices.maxByOrNull { hourly[it] } ?: 20
        val persona = when (peakHour) {
            in 5..11 -> "Утренний заряд"
            in 12..17 -> "Дневной ритм"
            in 18..22 -> "Вечерний вайб"
            else -> "Ночной меломан"
        }

        // Daily streak ending today or yesterday
        var streak = 0
        val checkCal = java.util.Calendar.getInstance()
        while (streak < 365) {
            val key = "${checkCal.get(java.util.Calendar.YEAR)}-${checkCal.get(java.util.Calendar.DAY_OF_YEAR)}"
            if (daysSet.contains(key)) {
                streak++
                checkCal.add(java.util.Calendar.DAY_OF_YEAR, -1)
            } else if (streak == 0) {
                checkCal.add(java.util.Calendar.DAY_OF_YEAR, -1)
                val yKey = "${checkCal.get(java.util.Calendar.YEAR)}-${checkCal.get(java.util.Calendar.DAY_OF_YEAR)}"
                if (daysSet.contains(yKey)) {
                    streak++
                    checkCal.add(java.util.Calendar.DAY_OF_YEAR, -1)
                } else break
            } else break
        }

        return com.vibemusic.app.ui.screens.StatsSummary(
            totalListenMs = totalMs,
            totalPlays = events.size,
            streakDays = streak,
            completionPct = completionPct,
            hourlyBuckets = hourly,
            peakHour = peakHour,
            personaLabel = persona,
            topArtists = topArtists,
            topTracks = topTracks
        )
    }

    suspend fun updateYtDlp(): Result<String> =
        downloader.updateYtDlp()

    suspend fun getOrFetchLyrics(track: TrackEntity): Result<String> {
        if (!track.lyrics.isNullOrBlank() && !track.lyrics.equals("null", ignoreCase = true)) {
            return Result.success(track.lyrics)
        }
        val res = lyricsClient.fetchLyrics(track.title, track.artist)
        res.onSuccess { text ->
            if (track.id > 0) {
                trackDao.updateLyrics(track.id, text)
            }
        }
        return res
    }

    suspend fun translateLyricsLines(lines: List<String>): Result<List<String>> =
        lyricsClient.translateLinesToRussian(lines)

    suspend fun importPlaylist(
        input: String,
        audioFormat: String,
        toFavorites: Boolean = false,
        onProgress: (done: Int, total: Int, currentTitle: String) -> Unit
    ): Result<Triple<String, Int, Boolean>> {
        val parsedResult = playlistImporter.parseInput(input, searchClient.soundCloud)
        val parsed = parsedResult.getOrElse { return Result.failure(it) }

        val uniqueQueries = parsed.queries.distinctBy { q ->
            normalizeTitleKey(searchClient.transliterateRuToEn(q))
        }
        val playlistId = if (!toFavorites) createPlaylist(parsed.name) else null
        val importedCount = AtomicInteger(0)
        val doneCount = AtomicInteger(0)
        val total = uniqueQueries.size
        val semaphore = Semaphore(6)

        coroutineScope {
            uniqueQueries.map { query ->
                async {
                    semaphore.withPermit {
                        val parts = query.split(" - ", limit = 2)
                        val expectedArtist = if (parts.size == 2) parts[0].trim() else ""
                        val expectedTitle = if (parts.size == 2) parts[1].trim() else query.trim()

                        val existingTracks = trackInsertMutex.withLock { trackDao.getAllTracksOnce() }
                        val alreadyInLib = findDuplicate(existingTracks, expectedTitle, expectedArtist)
                        if (alreadyInLib != null) {
                            if (expectedArtist.isNotBlank() &&
                                (isUnknownArtist(alreadyInLib.artist) ||
                                    (alreadyInLib.source == TrackSource.LOCAL &&
                                        alreadyInLib.artworkUri?.contains("/meta_") == true &&
                                        !hasEmbeddedArtistTag(alreadyInLib.filePath)))
                            ) {
                                trackDao.update(alreadyInLib.copy(artist = expectedArtist))
                            }
                            if (toFavorites) {
                                setFavorite(alreadyInLib.id, true)
                            } else if (playlistId != null) {
                                addTrackToPlaylist(playlistId, alreadyInLib.id)
                            }
                            importedCount.incrementAndGet()
                        } else {
                            val searchRes = searchClient.searchSongs(query).getOrNull()
                            val bestRaw = searchRes?.firstOrNull()
                            if (bestRaw != null) {
                                val normalizedMatch = if (expectedArtist.isNotBlank() &&
                                    !artistsCompatible(bestRaw.artist, expectedArtist)
                                ) {
                                    bestRaw.copy(
                                        artist = expectedArtist,
                                        title = expectedTitle
                                    )
                                } else {
                                    bestRaw
                                }
                                val dlRes = downloadOnlineTrack(
                                    item = normalizedMatch,
                                    audioFormat = audioFormat
                                ) {}
                                dlRes.onSuccess { savedTrack ->
                                    if (toFavorites) {
                                        setFavorite(savedTrack.id, true)
                                    } else if (playlistId != null) {
                                        addTrackToPlaylist(playlistId, savedTrack.id)
                                    }
                                    importedCount.incrementAndGet()
                                }
                            }
                        }
                        val done = doneCount.incrementAndGet()
                        onProgress(done, total, query)
                    }
                }
            }.awaitAll()
        }
        cleanAndDeduplicateLibrary()
        onProgress(total, total, "Готово")
        val targetName = if (toFavorites) "Любимые" else parsed.name
        return Result.success(Triple(targetName, importedCount.get(), parsed.truncatedAt100))
    }

    suspend fun toggleFavorite(track: TrackEntity): Boolean = db.withTransaction {
        val fresh = when {
            track.id > 0L -> trackDao.getById(track.id) ?: trackDao.getByUri(track.uri)
            track.uri.isNotBlank() -> trackDao.getByUri(track.uri)
                ?: track.remoteId?.takeIf { it.isNotBlank() }?.let { trackDao.getByRemoteId(it) }
            else -> null
        } ?: return@withTransaction false
        val nextFavorite = !fresh.isFavorite
        trackDao.setFavorite(fresh.id, nextFavorite)
        libraryOutbox.favorite(fresh.copy(isFavorite = nextFavorite), nextFavorite)
        nextFavorite
    }

    suspend fun setFavorite(trackId: Long, favorite: Boolean) {
        if (trackId <= 0L) return
        db.withTransaction {
            val current = trackDao.getById(trackId) ?: return@withTransaction
            trackDao.setFavorite(trackId, favorite)
            libraryOutbox.favorite(current.copy(isFavorite = favorite), favorite)
        }
    }

    suspend fun markAllAsFavorites() {
        db.withTransaction {
            val tracksToFavorite = trackDao.getAllTracksOnce().filterNot { it.isFavorite }
            trackDao.markAllFavorites()
            tracksToFavorite.forEach { libraryOutbox.favorite(it.copy(isFavorite = true), true) }
        }
    }

    suspend fun markPlayed(trackId: Long) {
        if (trackId > 0) {
            trackDao.markPlayed(trackId)
        }
    }

    suspend fun touchLastPlayed(trackId: Long) {
        if (trackId > 0) {
            trackDao.touchLastPlayed(trackId)
        }
    }

    suspend fun updateTrackMetadata(
        track: TrackEntity,
        newTitle: String,
        newArtist: String,
        findCoverOnline: Boolean,
        autoCorrectArtist: Boolean = true
    ): TrackEntity {
        var finalArtist = newArtist
        var updated = track.copy(title = newTitle, artist = finalArtist)
        if (findCoverOnline || autoCorrectArtist) {
            val enriched = metadataEnricher.enrichTrack(track.id, newTitle, newArtist, track.durationMs)
            if (enriched != null) {
                if (autoCorrectArtist && !enriched.artist.isNullOrBlank()) {
                    finalArtist = enriched.artist
                }
                updated = updated.copy(
                    artist = finalArtist,
                    artworkUri = if (findCoverOnline) (enriched.artworkUri ?: updated.artworkUri) else updated.artworkUri,
                    album = enriched.album ?: updated.album
                )
            }
        }
        trackDao.update(updated)
        return updated
    }

    suspend fun hideOrDeleteTrack(track: TrackEntity) {
        if (track.source == TrackSource.DOWNLOADED && track.filePath.isNotBlank()) {
            runCatching { File(track.filePath).delete() }
        } else {
            prefs.hideUri(track.uri)
        }
        trackDao.delete(track)
    }

    suspend fun deleteFromDevice(track: TrackEntity): Boolean {
        var deleted = false
        if (track.filePath.isNotBlank()) {
            deleted = runCatching { File(track.filePath).delete() }.getOrDefault(false)
        }
        if (!deleted && track.uri.startsWith("content://")) {
            deleted = runCatching {
                appContext.contentResolver.delete(android.net.Uri.parse(track.uri), null, null) > 0
            }.getOrDefault(false)
        }
        if (!deleted) {
            prefs.hideUri(track.uri)
        }
        trackDao.delete(track)
        return deleted
    }

    suspend fun createPlaylist(name: String, description: String = ""): Long = db.withTransaction {
        val id = playlistDao.insertPlaylist(
            PlaylistEntity(name = name.trim(), description = description.trim())
        )
        playlistDao.getPlaylistById(id)?.let { libraryOutbox.playlist(it) }
        id
    }

    suspend fun deletePlaylist(playlist: PlaylistEntity) {
        db.withTransaction {
            val current = playlistDao.getPlaylistById(playlist.id) ?: return@withTransaction
            val references = playlistDao.getCrossRefsForPlaylist(current.id)
            references.forEach { reference ->
                val track = trackDao.getById(reference.trackId) ?: return@forEach
                libraryOutbox.playlistItem(current, reference, track, deleted = true)
            }
            libraryOutbox.playlist(current, deleted = true)
            playlistDao.deletePlaylist(current)
        }
    }

    suspend fun renamePlaylist(playlist: PlaylistEntity, newName: String) {
        db.withTransaction {
            val current = playlistDao.getPlaylistById(playlist.id) ?: return@withTransaction
            val updated = current.copy(name = newName.trim())
            playlistDao.updatePlaylist(updated)
            libraryOutbox.playlist(updated, previousName = current.name)
        }
    }

    suspend fun addTrackToPlaylist(playlistId: Long, trackId: Long) {
        db.withTransaction {
            val currentPlaylist = playlistDao.getPlaylistById(playlistId) ?: return@withTransaction
            val track = trackDao.getById(trackId) ?: return@withTransaction
            val position = playlistDao.nextPosition(playlistId)
            playlistDao.addTrackToPlaylist(
                PlaylistTrackCrossRef(playlistId = playlistId, trackId = trackId, position = position)
            )
            val reference = playlistDao.getCrossRef(playlistId, trackId) ?: return@withTransaction
            libraryOutbox.playlistItem(currentPlaylist, reference, track)
        }
    }

    suspend fun removeTrackFromPlaylist(playlistId: Long, trackId: Long) {
        db.withTransaction {
            val currentPlaylist = playlistDao.getPlaylistById(playlistId) ?: return@withTransaction
            val reference = playlistDao.getCrossRef(playlistId, trackId) ?: return@withTransaction
            val track = trackDao.getById(trackId) ?: return@withTransaction
            libraryOutbox.playlistItem(currentPlaylist, reference, track, deleted = true)
            playlistDao.removeTrackFromPlaylist(playlistId, trackId)
        }
    }

    suspend fun recordListenSession(track: TrackEntity, listenedMs: Long, completed: Boolean): PlayEventEntity? =
        db.withTransaction {
            if (listenedMs < 10_000L && !completed) return@withTransaction null
            val event = PlayEventEntity(
                trackId = track.id,
                title = track.title,
                artist = track.artist,
                listenedMs = listenedMs,
                completed = completed
            )
            statsDao.insertEvent(event)
            if (track.id > 0L) {
                trackDao.addListenTime(track.id, listenedMs)
                if (!completed && track.durationMs > 25_000L && listenedMs < (track.durationMs * 0.30f)) {
                    trackDao.incrementSkipCount(track.id)
                }
            }
            libraryOutbox.history(event, track)
            event
        }

    suspend fun updateWaveform(trackId: Long, waveformJson: String) {
        if (trackId > 0L) trackDao.updateWaveform(trackId, waveformJson)
    }

    suspend fun updateLyricsOffset(trackId: Long, offsetMs: Long) {
        if (trackId > 0L) trackDao.updateLyricsOffset(trackId, offsetMs)
    }

    suspend fun saveCustomLyrics(trackId: Long, lyrics: String) {
        if (trackId > 0L) trackDao.updateLyrics(trackId, lyrics)
    }

    suspend fun updateMoodTags(trackId: Long, tags: String) {
        if (trackId > 0L) trackDao.updateMoodTags(trackId, tags)
    }

    suspend fun setDislikedInWave(trackId: Long, disliked: Boolean) {
        if (trackId > 0L) trackDao.setDislikedInWave(trackId, disliked)
    }

    suspend fun saveQueue(name: String, tracks: List<TrackEntity>, currentIndex: Int, positionMs: Long) {
        val ids = tracks.mapNotNull { it.id.takeIf { id -> id > 0L } }
        if (ids.isEmpty()) return
        val json = org.json.JSONArray(ids).toString()
        savedQueueDao.upsert(
            SavedQueueEntity(
                name = name.trim(),
                trackIdsJson = json,
                currentIndex = currentIndex.coerceAtLeast(0),
                positionMs = positionMs.coerceAtLeast(0L)
            )
        )
    }

    suspend fun deleteSavedQueue(queue: SavedQueueEntity) {
        savedQueueDao.delete(queue)
    }

    suspend fun resolveQueueTracks(trackIdsJson: String): List<TrackEntity> {
        val arr = runCatching { org.json.JSONArray(trackIdsJson) }.getOrNull() ?: return emptyList()
        val all = trackDao.getAllTracksOnce().associateBy { it.id }
        val out = mutableListOf<TrackEntity>()
        for (i in 0 until arr.length()) {
            all[arr.optLong(i)]?.let { out.add(it) }
        }
        return out
    }

    suspend fun importLocalUploadedFile(file: File): TrackEntity? {
        if (!file.exists() || file.length() <= 1024) return null
        val mmr = MediaMetadataRetriever()
        var rawTitle = file.nameWithoutExtension
        var rawArtist = "Неизвестный исполнитель"
        var album = ""
        var durMs = 0L
        var coverUri: String? = null
        runCatching {
            mmr.setDataSource(file.absolutePath)
            mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_TITLE)?.trim()?.takeIf { it.isNotBlank() }?.let { rawTitle = it }
            (mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ARTIST)
                ?: mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ALBUMARTIST))
                ?.trim()?.takeIf { it.isNotBlank() }?.let { rawArtist = it }
            album = mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ALBUM)?.trim().orEmpty()
            durMs = mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
            mmr.embeddedPicture?.let { bytes ->
                if (bytes.isNotEmpty()) {
                    val coversDir = File(appContext.filesDir, "covers").apply { mkdirs() }
                    val cFile = File(coversDir, "wifi_${System.currentTimeMillis()}.jpg")
                    cFile.writeBytes(bytes)
                    coverUri = cFile.toURI().toString()
                }
            }
        }
        runCatching { mmr.release() }

        val (title, artist) = TrackMetadataCleaner.cleanTitleAndArtist(rawTitle, rawArtist)
        val entity = TrackEntity(
            title = title,
            artist = artist,
            album = album,
            durationMs = durMs,
            uri = file.toURI().toString(),
            filePath = file.absolutePath,
            artworkUri = coverUri,
            source = TrackSource.DOWNLOADED
        )
        val inserted = trackInsertMutex.withLock {
            val id = trackDao.insert(entity)
            entity.copy(id = id)
        }
        cleanAndDeduplicateLibrary()
        return inserted
    }

    suspend fun prepareFlightPack(onProgress: (String) -> Unit): Pair<Int, Int> {
        val tracks = trackDao.getAllTracksOnce()
        val coversDir = File(appContext.filesDir, "covers").apply { mkdirs() }
        var coversCached = 0
        var lyricsCached = 0
        val httpClient = okhttp3.OkHttpClient()

        // 1. Cache remote http covers locally
        tracks.filter { it.artworkUri?.startsWith("http", ignoreCase = true) == true }.forEachIndexed { idx, t ->
            onProgress("Кэширую обложки (${idx + 1})...")
            val url = t.artworkUri ?: return@forEachIndexed
            val dest = File(coversDir, "offline_${t.id}.jpg")
            val ok = runCatching {
                httpClient.newCall(okhttp3.Request.Builder().url(url).build()).execute().use { r ->
                    if (!r.isSuccessful) return@runCatching false
                    val b = r.body?.bytes() ?: return@runCatching false
                    dest.writeBytes(b)
                    dest.length() > 100
                }
            }.getOrDefault(false)
            if (ok) {
                trackDao.update(t.copy(artworkUri = dest.toURI().toString()))
                coversCached++
            }
        }

        // 2. Cache missing lyrics (prioritize favorites first, max 60 tracks per run)
        val needLyrics = tracks
            .filter { it.lyrics.isNullOrBlank() || it.lyrics.equals("null", ignoreCase = true) }
            .sortedByDescending { it.isFavorite }
            .take(60)

        needLyrics.forEachIndexed { idx, t ->
            onProgress("Сохраняю тексты (${idx + 1}/${needLyrics.size})...")
            lyricsClient.fetchLyrics(t.title, t.artist).onSuccess { lyr ->
                if (t.id > 0) {
                    trackDao.updateLyrics(t.id, lyr)
                    lyricsCached++
                }
            }
        }
        return coversCached to lyricsCached
    }

    suspend fun fetchTrackRadioOnline(seed: TrackEntity): List<OnlineTrackResult> {
        val primary = seed.artist.substringBefore(",").trim()
        val queries = listOf("$primary ${seed.title}", primary).filter { it.isNotBlank() }
        val collected = mutableListOf<OnlineTrackResult>()
        for (q in queries) {
            searchClient.soundCloud.searchTracks(q, limit = 12).forEach { collected.add(it) }
        }
        val seedKey = TrackMetadataCleaner.coreTitleKey(seed.title)
        return collected
            .distinctBy { it.videoId }
            .filterNot { TrackMetadataCleaner.coreTitleKey(it.title) == seedKey }
            .take(16)
    }

    suspend fun exportBackupToUri(destUri: android.net.Uri): Result<Int> =
        LibraryBackupManager.exportBackupToUri(appContext, destUri, db, prefs)

    suspend fun importBackupFromUri(srcUri: android.net.Uri): Result<Int> =
        LibraryBackupManager.importBackupFromUri(appContext, srcUri, db, prefs)

    suspend fun exportPlaylistM3u8ToUri(destUri: android.net.Uri, pw: PlaylistWithTracks): Result<Int> =
        LibraryBackupManager.exportPlaylistM3u8ToUri(appContext, destUri, pw)

    suspend fun resolveMusicVideo(track: TrackEntity, candidateIndex: Int = 0): MusicVideoUiState =
        musicVideoResolver.resolveForTrack(track, candidateIndex)

    suspend fun publishCommunityTrack(
        audioUri: android.net.Uri,
        coverUri: android.net.Uri?,
        title: String,
        artist: String,
        genre: String,
        description: String,
        socialLink: String,
        uploaderId: String = "",
        uploaderPublicId: String = "",
        moderationStatus: String = "approved",
        isArtistVerified: Boolean = false
    ): Result<CommunityTrackEntity> = withContext(Dispatchers.IO) {
        runCatching {
            val communityDir = File(appContext.filesDir, "community").apply { mkdirs() }
            val stamp = System.currentTimeMillis()
            val audioFile = File(communityDir, "track_$stamp.m4a")
            appContext.contentResolver.openInputStream(audioUri)?.use { input ->
                audioFile.outputStream().use { out -> input.copyTo(out) }
            } ?: error("Не удалось прочитать аудиофайл")
            require(audioFile.exists() && audioFile.length() > 1024L) { "Выбранный аудиофайл пуст или повреждён" }

            var savedCoverUri: String? = null
            if (coverUri != null) {
                val coverFile = File(communityDir, "cover_$stamp.jpg")
                val copied = runCatching {
                    appContext.contentResolver.openInputStream(coverUri)?.use { input ->
                        coverFile.outputStream().use { out -> input.copyTo(out) }
                    }
                    coverFile.exists() && coverFile.length() > 100L
                }.getOrDefault(false)
                if (copied) {
                    savedCoverUri = coverFile.toURI().toString()
                } else {
                    runCatching { coverFile.delete() }
                }
            }

            var durMs = 0L
            val mmr = MediaMetadataRetriever()
            runCatching {
                mmr.setDataSource(audioFile.absolutePath)
                durMs = mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
                if (savedCoverUri == null) {
                    mmr.embeddedPicture?.takeIf { it.isNotEmpty() }?.let { bytes ->
                        val embCover = File(communityDir, "cover_$stamp.jpg")
                        embCover.writeBytes(bytes)
                        savedCoverUri = embCover.toURI().toString()
                    }
                }
            }
            runCatching { mmr.release() }

            val entity = CommunityTrackEntity(
                title = title.trim(),
                artist = artist.trim(),
                genre = genre.ifBlank { "Независимый" },
                description = description.trim(),
                socialLink = socialLink.trim(),
                durationMs = durMs,
                uri = audioFile.toURI().toString(),
                filePath = audioFile.absolutePath,
                artworkUri = savedCoverUri,
                playsCount = 0,
                likesCount = 1,
                isLikedByMe = true,
                createdAt = stamp,
                uploaderId = uploaderId,
                uploaderPublicId = uploaderPublicId,
                moderationStatus = moderationStatus,
                isArtistVerified = isArtistVerified
            )
            val id = communityTrackDao.insert(entity)
            entity.copy(id = id)
        }
    }

    suspend fun incrementCommunityPlays(id: Long) {
        if (id > 0L) communityTrackDao.incrementPlays(id)
    }

    suspend fun getCommunityTrackById(id: Long): CommunityTrackEntity? =
        id.takeIf { it > 0L }?.let { communityTrackDao.getById(it) }

    suspend fun toggleCommunityLike(track: CommunityTrackEntity) {
        val nextLiked = !track.isLikedByMe
        val delta = if (nextLiked) 1 else -1
        communityTrackDao.toggleLike(track.id, nextLiked, delta)
    }

    suspend fun incrementCommunityReport(id: Long) {
        if (id > 0L) communityTrackDao.reportTrack(id)
    }

    suspend fun deleteCommunityTrack(track: CommunityTrackEntity) = withContext(Dispatchers.IO) {
        if (track.filePath.isNotBlank()) runCatching { File(track.filePath).delete() }
        track.artworkUri?.let { art ->
            if (art.startsWith("file:")) {
                runCatching { File(java.net.URI(art)).delete() }
            }
        }
        communityTrackDao.delete(track)
    }

    suspend fun fetchGenreTracks(category: DiscoveryCategory): List<OnlineTrackResult> =
        genreDiscoveryClient.fetchCategoryTracks(category)

    /**
     * Repairs fragmented MP4 (multi-sidx HLS) downloads so backward/forward seeking is 100% accurate,
     * and removes half-downloaded/truncated files from earlier failed HLS downloads.
     */
    suspend fun repairTruncatedDownloads(): Int = withContext(Dispatchers.IO) {
        var repaired = 0
        val sem = Semaphore(4)
        val tracks = trackDao.getAllTracksOnce()

        // Clean up any leftover temporary files in downloads directory first
        tracks.firstOrNull { it.filePath.isNotBlank() }?.let { sample ->
            File(sample.filePath).parentFile?.listFiles { f ->
                f.name.endsWith(".part") || f.name.endsWith(".sidxtmp")
            }?.forEach { runCatching { it.delete() } }
        }

        // 1. Parallel lossless multi-sidx fMP4 repair across all downloaded M4A files
        val sidxFixedCount = AtomicInteger(0)
        coroutineScope {
            tracks.filter { it.filePath.endsWith(".m4a", ignoreCase = true) }.map { track ->
                async {
                    sem.withPermit {
                        val f = File(track.filePath)
                        if (f.exists() && Mp4SidxMerger.repairIfNeeded(f)) {
                            sidxFixedCount.incrementAndGet()
                        }
                    }
                }
            }.awaitAll()
        }
        if (sidxFixedCount.get() > 0) {
            android.util.Log.i("MusicRepository", "Repaired multi-SIDX seek table in ${sidxFixedCount.get()} M4A files")
        }

        // 2. Remove truncated downloads
        for (track in tracks) {
            if (track.source != TrackSource.DOWNLOADED) continue
            val path = track.filePath.takeIf { it.isNotBlank() } ?: continue
            val file = File(path)
            if (!file.exists()) continue

            if (track.durationMs > 85_000L || file.length() < 1_200_000L) {
                val actualMs = runCatching {
                    val mmr = MediaMetadataRetriever()
                    mmr.setDataSource(file.absolutePath)
                    val d = mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
                    mmr.release()
                    d
                }.getOrDefault(0L)

                if (track.durationMs > 85_000L && actualMs in 1L..65_000L && track.durationMs - actualMs > 25_000L) {
                    android.util.Log.i(
                        "MusicRepository",
                        "Removed truncated download '${track.artist} - ${track.title}' (actual=${actualMs}ms vs expected=${track.durationMs}ms, size=${file.length()})"
                    )
                    runCatching { file.delete() }
                    trackDao.delete(track)
                    repaired++
                }
            }
        }
        repaired + sidxFixedCount.get()
    }

    data class LibraryFileHealthReport(
        val demotedCount: Int,
        val missingLocalCount: Int,
        val healthyCount: Int
    )

    /**
     * Checks DOWNLOADED and LOCAL rows against disk reality.
     * Missing DOWNLOADED rows are demoted back to SYNCED placeholders so favorites/playlists
     * stay intact and can be re-downloaded in-place.
     */
    suspend fun verifyAndRepairLibraryFiles(): LibraryFileHealthReport = withContext(Dispatchers.IO) {
        val allTracks = trackDao.getAllTracksOnce()
        val plan = com.vibemusic.app.player.MixedQueueNavigator.buildRepairPlan(allTracks) { path ->
            runCatching { File(path).isFile }.getOrDefault(false)
        }
        val byId = allTracks.associateBy { it.id }
        var demoted = 0
        for (id in plan.demoteToSyncedIds) {
            val row = byId[id] ?: continue
            val fallbackUri = row.remoteId?.takeIf { it.isNotBlank() }?.let { "vibemusic-sync://$it" }
                ?: "vibemusic-sync://missing-${row.id}"
            trackDao.update(
                row.copy(
                    source = TrackSource.SYNCED,
                    filePath = "",
                    uri = fallbackUri
                )
            )
            demoted++
        }
        LibraryFileHealthReport(
            demotedCount = demoted,
            missingLocalCount = plan.missingLocalIds.size,
            healthyCount = plan.healthyCount
        )
    }
}
