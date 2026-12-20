package com.vibemusic.desktop.core

import java.io.File

/**
 * Separates staging test data from the user's production Desktop profile.
 *
 * The staging distribution sets -Dvibemusic.staging=true in its launcher. The normal
 * Desktop distribution keeps the original .vibemusic paths unchanged.
 */
object DesktopAppPaths {
    private val staging: Boolean = System.getProperty("vibemusic.staging") == "true"
    private val homeDir = File(System.getProperty("user.home"))

    val appDataDir: File = File(
        homeDir,
        if (staging) ".vibemusic-staging" else ".vibemusic"
    ).apply { mkdirs() }

    val libraryFile: File
        get() = File(appDataDir, "library.json")

    val streamCacheDir: File = File(appDataDir, "stream-cache").apply { mkdirs() }

    val defaultDownloadDir: File
        get() = File(homeDir, if (staging) "VibeMusic-Staging" else "VibeMusic")

    /** Visible user library location; never hidden under .vibemusic so scanner can index it. */
    val importDir: File
        get() = File(defaultDownloadDir, "Imported").apply { mkdirs() }

    val toolsDir: File
        get() = File(appDataDir, "tools").apply { mkdirs() }
}
