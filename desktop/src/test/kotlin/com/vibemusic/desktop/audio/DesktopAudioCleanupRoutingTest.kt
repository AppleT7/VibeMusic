package com.vibemusic.desktop.audio

import java.io.File
import java.nio.file.Files

/**
 * Hardware- and network-independent checks for Desktop stream-cache cleanup and
 * MP3-vs-container transcode routing decisions.
 */
fun main() {
    testTranscodeRouting()
    testStreamCacheCleanup()
    testTrackSwitchAndShutdownFlow()
    println("Desktop audio cleanup and routing checks passed.")
}

private fun testTranscodeRouting() {
    // Safe MP3 files must be played directly without invoking ffmpeg.
    check(!needsMp3Conversion(File("track.mp3"))) { "MP3 must be played directly" }
    check(!needsMp3Conversion(File("/music/My Song.MP3"))) { "MP3 detection must be case-insensitive" }
    check(!needsMp3Conversion(File("archive.tar.mp3"))) { "Multi-dot MP3 names must stay direct" }
    check(!needsMp3Conversion(File("track.flac"))) { "Non-container formats must stay direct" }
    check(!needsMp3Conversion(File("track.ogg"))) { "Non-container formats must stay direct" }
    check(!needsMp3Conversion(File("noextension"))) { "Extensionless paths must stay direct" }

    // M4A/MP4/WebM containers must be routed through ffmpeg MP3 transcoding.
    for (name in listOf(
        "track.m4a", "track.M4A", "/music/Album/Song.Mp4", "clip.mp4", "stream.webm", "STREAM.WEBM"
    )) {
        check(needsMp3Conversion(File(name))) { "$name must be routed through ffmpeg conversion" }
    }
}

private fun testStreamCacheCleanup() {
    val root = Files.createTempDirectory("vibemusic-audio-cleanup-test").toFile()
    try {
        val cacheDir = File(root, "stream-cache").apply { mkdirs() }
        val userMusicDir = File(root, "music").apply { mkdirs() }

        val cachedOld = File(cacheDir, "old.mp3").apply { writeText("old-cache") }
        val cachedTemp = File(cacheDir, "download.part").apply { writeText("temp-cache") }
        val localTrack = File(userMusicDir, "song.mp3").apply { writeText("user-original") }
        val sibling = File(root, "unrelated.txt").apply { writeText("unrelated") }
        val nestedDir = File(cacheDir, "nested").apply { mkdirs() }
        val nestedFile = File(nestedDir, "keep.bin").apply { writeText("nested") }

        check(isOwnedStreamCacheFile(cachedOld, cacheDir)) { "Direct cache files are cache-owned" }
        check(!isOwnedStreamCacheFile(localTrack, cacheDir)) { "User media is not cache-owned" }
        check(!isOwnedStreamCacheFile(nestedFile, cacheDir)) { "Nested files are not direct cache files" }
        check(!isOwnedStreamCacheFile(File(cacheDir, "../music/song.mp3"), cacheDir)) {
            "Path traversal outside the cache dir must never be cache-owned"
        }

        // Track-switch cleanup only deletes the previous file when it is a cache temp file.
        check(cleanupPreviousPreparedFile(cachedOld, File(cacheDir, "new.mp3"), cacheDir)) {
            "Switching away from a cached prepared file should delete it"
        }
        check(!cachedOld.exists()) { "Old cached file should be deleted on track switch" }
        check(!cleanupPreviousPreparedFile(localTrack, cachedTemp, cacheDir)) {
            "Switching away from user local media must not delete it"
        }
        check(localTrack.isFile) { "User local MP3 must survive track switch" }
        check(!cleanupPreviousPreparedFile(cachedTemp, cachedTemp, cacheDir)) {
            "Reusing the same prepared file must not delete it"
        }
        check(cachedTemp.isFile) { "Current prepared file must stay when previous == current" }

        // Deletion helper refuses unrelated files even when names match cache entries.
        check(!deleteStreamCacheFile(localTrack, cacheDir)) { "User file deletion must be refused" }
        check(localTrack.isFile) { "User file must remain after refused deletion" }
        check(deleteStreamCacheFile(cachedTemp, cacheDir)) { "Owned cache file should be deletable" }
        check(!cachedTemp.exists()) { "Owned cache file should be gone after deletion" }

        // Shutdown purge deletes direct cache files only, leaving externals and directories intact.
        val shutdownFileA = File(cacheDir, "shutdown-a.mp3").apply { writeText("a") }
        val shutdownFileB = File(cacheDir, "shutdown-b.m4a").apply { writeText("b") }
        check(purgeStreamCacheDir(cacheDir) == 2) { "Purge should report exactly the deleted cache files" }
        check(!shutdownFileA.exists() && !shutdownFileB.exists()) {
            "Shutdown purge should delete all direct cache temp files"
        }
        check(localTrack.isFile) { "Shutdown purge must not touch user library files" }
        check(sibling.isFile) { "Shutdown purge must not touch unrelated sibling files" }
        check(nestedFile.isFile) { "Shutdown purge must not touch nested directory contents" }
        check(purgeStreamCacheDir(cacheDir) == 0) { "Repeated purge should be a safe no-op" }
        check(purgeStreamCacheDir(File(root, "missing-cache")) == 0) {
            "Purging a missing cache directory should be a safe no-op"
        }
    } finally {
        root.deleteRecursively()
    }
}

private fun testTrackSwitchAndShutdownFlow() {
    val root = Files.createTempDirectory("vibemusic-audio-flow-test").toFile()
    try {
        val cacheDir = File(root, "stream-cache").apply { mkdirs() }
        val userMusicDir = File(root, "music").apply { mkdirs() }
        val localA = File(userMusicDir, "local-a.mp3").apply { writeText("a") }
        val localB = File(userMusicDir, "local-b.m4a").apply { writeText("b") }
        val cachedMp3 = File(cacheDir, "prepared.mp3").apply { writeText("cache") }
        val preloadedLocal = localB
        val preloadedCache = File(cacheDir, "preloaded.mp3").apply { writeText("preload") }

        // Local -> local switch: neither user file may be deleted.
        check(!cleanupPreviousPreparedFile(localA, localB, cacheDir)) {
            "Local-to-local switch must not delete the previous local track"
        }
        check(localA.isFile && localB.isFile) { "Both local tracks must survive a track switch" }

        // Stale preload cleanup must ignore local preloads and delete cached preloads.
        check(!deleteStreamCacheFile(preloadedLocal, cacheDir)) {
            "Stale local preload must not be deleted"
        }
        check(preloadedLocal.isFile) { "Local preload must remain on disk" }
        check(deleteStreamCacheFile(preloadedCache, cacheDir)) {
            "Stale cached preload should be deleted"
        }
        check(!preloadedCache.exists()) { "Stale cached preload should be gone" }

        // Cached -> local switch deletes old cache, then shutdown purge keeps local files.
        check(cleanupPreviousPreparedFile(cachedMp3, localB, cacheDir)) {
            "Cached previous track should be cleaned on switch to local"
        }
        check(!cachedMp3.exists()) { "Cached previous track should be deleted" }
        purgeStreamCacheDir(cacheDir)
        check(localA.isFile && localB.isFile) { "Shutdown cleanup must preserve all local media" }
    } finally {
        root.deleteRecursively()
    }
}
