package com.vibemusic.app.data.repository

import com.vibemusic.app.data.local.TrackSource

/**
 * Metadata-only rows mirrored from another device are not audio files.
 * Fuzzy title/artist matching must never merge them with local/downloaded rows.
 * Exact provider-identity resolution is handled separately.
 */
internal fun canFuzzyMergeByMetadata(
    existingSource: TrackSource,
    incomingSource: TrackSource
): Boolean = existingSource != TrackSource.SYNCED && incomingSource != TrackSource.SYNCED

/**
 * Deterministic survivor order for exact provider-ID and file-path duplicates.
 * A cloud metadata-only row must never outrank playable media.
 */
internal fun deduplicationSourcePriority(source: TrackSource): Int = when (source) {
    TrackSource.LOCAL -> 3
    TrackSource.DOWNLOADED -> 2
    TrackSource.SYNCED -> 1
}
