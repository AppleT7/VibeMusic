package com.vibemusic.app.player

import com.vibemusic.app.data.local.TrackEntity
import com.vibemusic.app.data.local.TrackSource

enum class MixedRepeatMode {
    OFF,
    ALL,
    ONE
}

data class MixedFileRepairPlan(
    val demoteToSyncedIds: List<Long>,
    val missingLocalIds: List<Long>,
    val healthyCount: Int
)

/**
 * Pure Kotlin queue navigator for mixed DOWNLOADED + LOCAL + SYNCED queues.
 * Prevents dead stops when a playlist contains cloud-only SYNCED placeholders
 * alongside offline audio files.
 */
object MixedQueueNavigator {

    fun nextIndex(
        queue: List<TrackEntity>,
        currentIndex: Int,
        repeatMode: MixedRepeatMode,
        shuffle: Boolean = false,
        isPlayable: (TrackEntity) -> Boolean
    ): Int? {
        if (queue.isEmpty()) return null
        val safeCur = currentIndex.coerceIn(0, queue.lastIndex)

        if (repeatMode == MixedRepeatMode.ONE) {
            return if (isPlayable(queue[safeCur])) safeCur else findFirstPlayable(queue, safeCur + 1, true, isPlayable)
        }

        if (shuffle && queue.size > 1) {
            val candidates = queue.indices.filter { it != safeCur && isPlayable(queue[it]) }
            if (candidates.isNotEmpty()) {
                return candidates[(safeCur + 1) % candidates.size]
            }
            return if (repeatMode == MixedRepeatMode.ALL && isPlayable(queue[safeCur])) safeCur else null
        }

        val allowWrap = repeatMode == MixedRepeatMode.ALL
        return findFirstPlayable(queue, safeCur + 1, allowWrap, isPlayable)
            ?: if (repeatMode == MixedRepeatMode.ALL && isPlayable(queue[safeCur])) safeCur else null
    }

    fun previousIndex(
        queue: List<TrackEntity>,
        currentIndex: Int,
        repeatMode: MixedRepeatMode,
        isPlayable: (TrackEntity) -> Boolean
    ): Int? {
        if (queue.isEmpty()) return null
        val safeCur = currentIndex.coerceIn(0, queue.lastIndex)

        if (repeatMode == MixedRepeatMode.ONE) {
            return if (isPlayable(queue[safeCur])) safeCur else findPreviousPlayable(queue, safeCur - 1, true, isPlayable)
        }

        val allowWrap = repeatMode == MixedRepeatMode.ALL
        return findPreviousPlayable(queue, safeCur - 1, allowWrap, isPlayable)
            ?: if (repeatMode == MixedRepeatMode.ALL && isPlayable(queue[safeCur])) safeCur else null
    }

    fun buildRepairPlan(
        tracks: List<TrackEntity>,
        fileExists: (String) -> Boolean
    ): MixedFileRepairPlan {
        val demoteIds = mutableListOf<Long>()
        val missingLocal = mutableListOf<Long>()
        var healthy = 0

        for (track in tracks) {
            when (track.source) {
                TrackSource.SYNCED -> {
                    // Already metadata-only cloud placeholder.
                }
                TrackSource.DOWNLOADED -> {
                    val exists = track.filePath.isNotBlank() && fileExists(track.filePath)
                    if (exists) {
                        healthy++
                    } else {
                        demoteIds += track.id
                    }
                }
                TrackSource.LOCAL -> {
                    val isContentUri = track.uri.startsWith("content://", ignoreCase = true)
                    val exists = isContentUri || (track.filePath.isNotBlank() && fileExists(track.filePath))
                    if (exists) {
                        healthy++
                    } else {
                        missingLocal += track.id
                    }
                }
            }
        }

        return MixedFileRepairPlan(
            demoteToSyncedIds = demoteIds,
            missingLocalIds = missingLocal,
            healthyCount = healthy
        )
    }

    private fun findFirstPlayable(
        queue: List<TrackEntity>,
        startIndex: Int,
        allowWrap: Boolean,
        isPlayable: (TrackEntity) -> Boolean
    ): Int? {
        for (i in startIndex until queue.size) {
            if (isPlayable(queue[i])) return i
        }
        if (allowWrap) {
            for (i in 0 until startIndex.coerceAtMost(queue.size)) {
                if (isPlayable(queue[i])) return i
            }
        }
        return null
    }

    private fun findPreviousPlayable(
        queue: List<TrackEntity>,
        startIndex: Int,
        allowWrap: Boolean,
        isPlayable: (TrackEntity) -> Boolean
    ): Int? {
        for (i in startIndex downTo 0) {
            if (isPlayable(queue[i])) return i
        }
        if (allowWrap) {
            for (i in queue.lastIndex downTo (startIndex + 1).coerceAtLeast(0)) {
                if (isPlayable(queue[i])) return i
            }
        }
        return null
    }
}
