package com.vibemusic.app.data.remote

/**
 * Pure URL / candidate scoring rules for Innertube streams.
 * Kept free of Android dependencies so they can be covered by JVM unit tests.
 */
internal object StreamCandidatePolicy {
    private const val N_PARAM_PENALTY = 1_000_000

    /**
     * YouTube direct media URLs carrying an unsolved `n=` throttling parameter
     * fail mid-stream without a JS player transform, so they are heavily deprioritized.
     */
    fun hasNParam(url: String): Boolean {
        val query = url.substringAfter('?', "").substringBefore('#')
        if (query.isEmpty()) return false
        return query.split('&').any { it.startsWith("n=") && it.length > 2 }
    }

    fun isHlsUrl(url: String): Boolean =
        url.contains(".m3u8", ignoreCase = true) || url.contains("/playlist/", ignoreCase = true)

    fun scoreAudioCandidate(mimeType: String, url: String, bitrate: Int): Int? {
        if (!mimeType.startsWith("audio/")) return null
        val isM4a = mimeType.contains("mp4a", ignoreCase = true) ||
            mimeType.contains("audio/mp4", ignoreCase = true)
        if (!isM4a) return null
        if (!url.startsWith("http")) return null
        return bitrate - if (hasNParam(url)) N_PARAM_PENALTY else 0
    }

    /** Playback-only policy: keep M4A scoring unchanged, but also accept WebM/Opus. */
    fun scorePlaybackAudioCandidate(mimeType: String, url: String, bitrate: Int): Int? {
        scoreAudioCandidate(mimeType, url, bitrate)?.let { return it }
        val isWebmOpus = mimeType.startsWith("audio/webm", ignoreCase = true) &&
            mimeType.contains("opus", ignoreCase = true)
        if (!isWebmOpus || !url.startsWith("http")) return null
        return bitrate - if (hasNParam(url)) N_PARAM_PENALTY else 0
    }

    fun scoreAdaptiveVideoCandidate(mimeType: String, url: String, height: Int): Int? {
        if (!mimeType.startsWith("video/") || !url.startsWith("http") || height !in 240..720) return null
        var score = height
        if (mimeType.contains("mp4", ignoreCase = true)) score += 400
        if (mimeType.contains("avc1", ignoreCase = true)) score += 600
        if (height in 360..720) score += 200
        if (hasNParam(url)) score -= N_PARAM_PENALTY
        return score
    }

    fun scoreMuxedVideoCandidate(mimeType: String, url: String, height: Int): Int? {
        if (!url.startsWith("http") || height > 720) return null
        var score = height
        if (mimeType.contains("mp4", ignoreCase = true)) score += 500
        if (hasNParam(url)) score -= N_PARAM_PENALTY
        return score
    }
}
