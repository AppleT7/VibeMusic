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
