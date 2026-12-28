package com.vibemusic.app.data.local

import java.io.File
import java.net.URI

/**
 * Separates a real audio file on this device from cloud-only library metadata.
 *
 * A row ID, a remote ID, or a URI using vibemusic-sync:// is not proof that audio
 * exists locally. Downloaded files are considered available only while the file
 * is still present. MediaStore content URIs are local sources managed by Android.
 */
object TrackAvailabilityPolicy {

    fun isAvailableOffline(track: TrackEntity): Boolean = when (track.source) {
        TrackSource.SYNCED -> false
        TrackSource.DOWNLOADED -> hasLocalFile(track.filePath, track.uri)
        TrackSource.LOCAL -> track.uri.startsWith("content://", ignoreCase = true) ||
            hasLocalFile(track.filePath, track.uri)
    }

    fun isDownloaded(track: TrackEntity): Boolean =
        track.source == TrackSource.DOWNLOADED && hasLocalFile(track.filePath, track.uri)

    private fun hasLocalFile(filePath: String, uri: String): Boolean {
        if (filePath.isNotBlank() && runCatching { File(filePath).isFile }.getOrDefault(false)) {
            return true
        }
        if (!uri.startsWith("file:", ignoreCase = true)) return false
        return runCatching { File(URI(uri)).isFile }.getOrDefault(false)
    }
}
