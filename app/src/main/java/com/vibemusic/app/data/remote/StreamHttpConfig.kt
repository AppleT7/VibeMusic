package com.vibemusic.app.data.remote

/**
 * Shared HTTP defaults for media stream probing, playback and downloads.
 * Tracks the exact User-Agent each googlevideo/Innertube URL was resolved with
 * so ExoPlayer and SmartCache don't hit HTTP 403 due to client/UA mismatches.
 */
object StreamHttpConfig {
    const val USER_AGENT =
        "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"

    const val UA_IOS_PRODUCER =
        "com.google.ios.youtubeproducer/0.147.945 (iPhone16,2; U; CPU iOS 18_3_2 like Mac OS X;)"
    const val UA_IOS =
        "com.google.ios.youtube/20.10.4 (iPhone16,2; U; CPU iOS 18_3_2 like Mac OS X;)"
    const val UA_ANDROID_VR =
        "com.google.android.apps.youtube.vr.oculus/1.61.48 (Linux; U; Android 12L; eureka-user Build/SQ3A.220605.009.A1) gzip"
    const val UA_TVHTML5 =
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Safari/537.36"

    private const val MAX_CACHE_ENTRIES = 64
    private val clientParamRegex = Regex("""[?&]c=([^&]+)""", RegexOption.IGNORE_CASE)

    private val streamUserAgents = object : LinkedHashMap<String, String>(MAX_CACHE_ENTRIES, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, String>?): Boolean =
            size > MAX_CACHE_ENTRIES
    }

    fun registerStreamUserAgent(url: String, userAgent: String) {
        if (url.isBlank() || userAgent.isBlank()) return
        synchronized(streamUserAgents) {
            streamUserAgents[url] = userAgent
        }
    }

    fun userAgentForUrl(url: String, fallback: String = USER_AGENT): String {
        if (url.isBlank()) return fallback
        synchronized(streamUserAgents) {
            streamUserAgents[url]?.let { return it }
        }
        if (url.contains("googlevideo.com", ignoreCase = true)) {
            val client = clientParamRegex.find(url)?.groupValues?.getOrNull(1)?.uppercase().orEmpty()
            return when (client) {
                "IOS_PRODUCER" -> UA_IOS_PRODUCER
                "IOS" -> UA_IOS
                "ANDROID_VR" -> UA_ANDROID_VR
                "TVHTML5", "TVHTML5_SIMPLY_EMBEDDED_PLAYER" -> UA_TVHTML5
                else -> fallback
            }
        }
        return fallback
    }
}
