package com.vibemusic.app.data.remote

import com.vibemusic.app.data.local.TrackEntity
import com.vibemusic.app.data.local.TrackMetadataCleaner
import com.vibemusic.app.data.local.TrackSource
import kotlin.math.abs

/**
 * Pure JVM helper for normalizing synced/remote track IDs and validating that
 * search-resolved fallback streams/downloads truly match the requested track.
 */
object TrackSearchMatchValidator {
    private val youtubeIdRegex = Regex("^[A-Za-z0-9_-]{11}$")
    private val numericIdRegex = Regex("^[1-9][0-9]*$")
    private val wordSplitRegex = Regex("[^a-z0-9а-яё]+")

    private val variationMarkers = listOf(
        "remix", "ремикс", "slowed", "sped up", "speed up", "beat", "бит",
        "flip", "bootleg", "mashup", "hardstyle", "edit", "cover", "кавер",
        "8d", "reverb", "bass boosted", "nightcore", "1.2x", "phonk", "karaoke",
        "караоке", "instrumental", "инструментал", "минус", "acoustic", "live"
    )

    fun isYouTubeVideoId(videoId: String): Boolean {
        val clean = videoId.trim()
        return !clean.startsWith("sc_") &&
            !clean.startsWith("itunes_") &&
            !clean.startsWith("rt_") &&
            !clean.startsWith("sync_") &&
            youtubeIdRegex.matches(clean)
    }

    fun isSoundCloudTrack(videoId: String, provider: String = ""): Boolean =
        videoId.trim().startsWith("sc_") || provider.trim().equals("soundcloud", ignoreCase = true)

    fun isItunesTrack(videoId: String, provider: String = ""): Boolean =
        videoId.trim().startsWith("itunes_") || provider.trim().equals("itunes", ignoreCase = true)

    fun isSoundCloudTrack(track: OnlineTrackResult): Boolean =
        isSoundCloudTrack(track.videoId, track.provider)

    fun isItunesTrack(track: OnlineTrackResult): Boolean =
        isItunesTrack(track.videoId, track.provider)

    fun normalizeRemoteVideoId(provider: String?, remoteId: String?, fallbackId: Long = 0L): String {
        val prov = provider?.trim()?.lowercase().orEmpty()
        val id = remoteId?.trim().orEmpty()
        if (id.isBlank()) return if (fallbackId > 0L) "sync_$fallbackId" else ""
        return when {
            id.startsWith("itunes_") || id.startsWith("sc_") || id.startsWith("rt_") || id.startsWith("sync_") -> id
            prov == "itunes" && numericIdRegex.matches(id) -> "itunes_$id"
            prov == "soundcloud" && numericIdRegex.matches(id) -> "sc_$id"
            else -> id
        }
    }

    fun toOnlineTrackResult(track: TrackEntity): OnlineTrackResult {
        val rawProvider = track.remoteProvider.trim().lowercase()
        val normalizedId = normalizeRemoteVideoId(rawProvider, track.remoteId, track.id)
        val inferredProvider = when {
            rawProvider.isNotBlank() -> rawProvider
            normalizedId.startsWith("itunes_") -> "itunes"
            normalizedId.startsWith("sc_") -> "soundcloud"
            isYouTubeVideoId(normalizedId) -> "youtube"
            else -> ""
        }
        return OnlineTrackResult(
            videoId = normalizedId,
            title = track.title,
            artist = track.artist,
            album = track.album,
            durationMs = track.durationMs,
            thumbnailUrl = track.artworkUri.orEmpty(),
            fallbackPreviewUrl = if (track.uri.startsWith("http", ignoreCase = true)) track.uri else "",
            provider = inferredProvider
        )
    }

    fun isOfflinePlayable(track: TrackEntity, fileExists: (String) -> Boolean): Boolean {
        if (track.source == TrackSource.SYNCED) return false
        if (track.uri.startsWith("vibemusic-sync://", ignoreCase = true)) return false
        if (track.source == TrackSource.DOWNLOADED) {
            return track.filePath.isNotBlank() && fileExists(track.filePath)
        }
        return track.uri.isNotBlank()
    }

    fun downloadProgressKey(track: TrackEntity): String {
        val normalized = normalizeRemoteVideoId(track.remoteProvider, track.remoteId, fallbackId = 0L)
        return normalized.ifBlank { "track_${track.id}" }
    }

    fun isValidMatch(
        candidate: OnlineTrackResult,
        targetTitle: String,
        targetArtist: String,
        targetDurationMs: Long,
        maxDurationDiffMs: Long = 40_000L
    ): Boolean {
        if (candidate.title.isBlank() || targetTitle.isBlank()) return false
        if (candidate.durationMs in 1L..65_000L && targetDurationMs > 80_000L) return false
        if (targetDurationMs > 20_000L && candidate.durationMs > 20_000L &&
            abs(candidate.durationMs - targetDurationMs) > maxDurationDiffMs
        ) {
            return false
        }

        val targetLow = "${TrackMetadataCleaner.normalizeUnicode(targetTitle)} ${TrackMetadataCleaner.normalizeUnicode(targetArtist)}".lowercase()
        val candLow = "${TrackMetadataCleaner.normalizeUnicode(candidate.title)} ${TrackMetadataCleaner.normalizeUnicode(candidate.artist)}".lowercase()
        for (marker in variationMarkers) {
            if (!targetLow.contains(marker) && candLow.contains(marker)) {
                return false
            }
        }

        val (cleanTargetTitleRaw, cleanTargetArtistRaw) = TrackMetadataCleaner.cleanTitleAndArtist(targetTitle, targetArtist)
        val cleanTargetTitle = cleanTargetTitleRaw.ifBlank { targetTitle }.trim()
        val cleanTargetArtist = cleanTargetArtistRaw.ifBlank { targetArtist }.trim()
        val targetArtistKnown = !TrackMetadataCleaner.isUnknownOrSpamArtist(cleanTargetArtist)

        val (cleanCandTitleRaw, cleanCandArtistRaw) = TrackMetadataCleaner.cleanTitleAndArtist(candidate.title, candidate.artist)
        val cleanCandTitle = cleanCandTitleRaw.ifBlank { candidate.title }.trim()
        val cleanCandArtist = cleanCandArtistRaw.ifBlank { candidate.artist }.trim()
        val candArtistKnown = !TrackMetadataCleaner.isUnknownOrSpamArtist(cleanCandArtist)

        // Hard artist check when both artists are known
        if (targetArtistKnown && candArtistKnown) {
            val primaryTargetArtist = cleanTargetArtist.substringBefore(",").trim()
            val artistOk = TrackMetadataCleaner.artistsMatch(cleanCandArtist, cleanTargetArtist) ||
                TrackMetadataCleaner.artistsMatch(candidate.artist, cleanTargetArtist) ||
                (primaryTargetArtist.length >= 3 && TrackMetadataCleaner.artistsMatch(cleanCandArtist, primaryTargetArtist))
            if (!artistOk) return false
        }

        val targetCore = TrackMetadataCleaner.coreTitleKey(cleanTargetTitle, cleanTargetArtist)
        val candCore = TrackMetadataCleaner.coreTitleKey(cleanCandTitle, cleanCandArtist)
        val candRawCore = TrackMetadataCleaner.coreTitleKey(candidate.title, "")

        val exactTitleMatch = targetCore.isNotBlank() && (candCore == targetCore || candRawCore == targetCore)
        if (exactTitleMatch) {
            if (!targetArtistKnown && targetDurationMs > 20_000L && candidate.durationMs > 20_000L) {
                return abs(candidate.durationMs - targetDurationMs) <= 20_000L
            }
            return true
        }

        val targetWords = tokenizeWords(cleanTargetTitle)
        val candTitleWords = tokenizeWords(cleanCandTitle)
        if (targetWords.isEmpty() || candTitleWords.isEmpty()) return false
        val overlap = targetWords.count { it in candTitleWords }
        val ratioOk = if (targetWords.size <= 2) {
            overlap == targetWords.size
        } else {
            overlap * 4 >= targetWords.size * 3
        }
        return ratioOk && (targetArtistKnown || (targetDurationMs > 20_000L && candidate.durationMs > 20_000L && abs(candidate.durationMs - targetDurationMs) <= 15_000L))
    }

    fun pickBestStrictMatch(
        candidates: List<OnlineTrackResult>,
        targetTitle: String,
        targetArtist: String,
        targetDurationMs: Long,
        maxDurationDiffMs: Long = 40_000L
    ): OnlineTrackResult? {
        if (candidates.isEmpty()) return null
        val (cleanTitleRaw, cleanArtistRaw) = TrackMetadataCleaner.cleanTitleAndArtist(targetTitle, targetArtist)
        val cleanTitle = cleanTitleRaw.ifBlank { targetTitle }.trim()
        val cleanArtist = cleanArtistRaw.ifBlank { targetArtist }.trim()
        val targetCore = TrackMetadataCleaner.coreTitleKey(cleanTitle, cleanArtist)

        return candidates
            .filter { isValidMatch(it, targetTitle, targetArtist, targetDurationMs, maxDurationDiffMs) }
            .maxByOrNull { cand ->
                var score = 0
                val (ct, ca) = TrackMetadataCleaner.cleanTitleAndArtist(cand.title, cand.artist)
                val candCore = TrackMetadataCleaner.coreTitleKey(ct.ifBlank { cand.title }, ca.ifBlank { cand.artist })
                if (targetCore.isNotBlank() && candCore == targetCore) score += 50
                if (!TrackMetadataCleaner.isUnknownOrSpamArtist(cleanArtist) &&
                    TrackMetadataCleaner.artistsMatch(ca.ifBlank { cand.artist }, cleanArtist)
                ) {
                    score += 35
                }
                if (targetDurationMs > 20_000L && cand.durationMs > 20_000L) {
                    val diff = abs(cand.durationMs - targetDurationMs)
                    score += when {
                        diff <= 5_000L -> 30
                        diff <= 15_000L -> 20
                        else -> 5
                    }
                }
                if (cand.provider == "youtube_music") score += 10
                else if (cand.provider == "youtube") score += 5
                score
            }
    }

    private fun tokenizeWords(raw: String): Set<String> =
        TrackMetadataCleaner.normalizeUnicode(raw)
            .lowercase()
            .split(wordSplitRegex)
            .map { it.trim() }
            .filter { it.length >= 2 }
            .toSet()
}
