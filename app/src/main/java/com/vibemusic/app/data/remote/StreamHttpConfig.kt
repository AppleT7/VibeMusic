package com.vibemusic.app.data.remote

/**
 * Shared HTTP defaults for media stream probing, playback and downloads.
 * Using one User-Agent everywhere avoids googlevideo rejecting requests when
 * the URL was obtained through an Innertube client.
 */
object StreamHttpConfig {
    const val USER_AGENT =
        "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"
}
