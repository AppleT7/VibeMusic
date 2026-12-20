package com.vibemusic.desktop.core

/**
 * Allows one public community play increment per selected playback attempt.
 * VLC may emit another "playing" event after pause/resume; the same attempt must
 * never be counted twice. A new queue selection receives a new attempt ID.
 */
internal class CommunityPlayCountGate {
    private var countedAttemptId: Long = -1L

    fun shouldCount(attemptId: Long, provider: String?, trackId: String?): Boolean {
        if (attemptId <= 0L || attemptId == countedAttemptId) return false
        if (provider != "community") return false
        val id = trackId?.lowercase().orEmpty()
        if (!COMMUNITY_UUID.matches(id)) return false
        countedAttemptId = attemptId
        return true
    }

    private companion object {
        val COMMUNITY_UUID = Regex("^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$")
    }
}
