package com.vibemusic.app.data.repository

/**
 * Community rows are placed in the Android player queue with a local-only
 * marker. The database row ID is deliberately not treated as the public UUID.
 */
internal fun communityLocalIdFromPlaybackRemoteId(remoteId: String?): Long? {
    val value = remoteId?.takeIf { it.startsWith("community_") }
        ?.removePrefix("community_")
        ?: return null
    return value.toLongOrNull()?.takeIf { it > 0L }
}
