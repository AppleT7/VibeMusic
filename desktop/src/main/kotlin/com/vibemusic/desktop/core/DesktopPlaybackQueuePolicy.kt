package com.vibemusic.desktop.core

import kotlin.random.Random

enum class DesktopRepeatMode {
    ALL,
    ONE,
    OFF
}

/**
 * Pure queue navigation policy shared by the Desktop controller and its
 * hardware/network-independent regression checks.
 *
 * Repeat-one applies to natural track completion only. A user-triggered Next
 * always advances to another item (or stops at the end when repeat-all is off).
 */
object DesktopPlaybackQueuePolicy {
    fun nextIndex(
        queueSize: Int,
        currentIndex: Int,
        shuffle: Boolean,
        repeatMode: DesktopRepeatMode,
        manual: Boolean,
        randomIndex: Int? = null
    ): Int? {
        if (queueSize <= 0) return null
        val current = currentIndex.takeIf { it in 0 until queueSize } ?: 0

        if (!manual && repeatMode == DesktopRepeatMode.ONE) return current

        if (shuffle) {
            if (queueSize == 1) return current
            val candidate = randomIndex
                ?.takeIf { it in 0 until queueSize }
                ?: Random.nextInt(queueSize)
            return if (candidate == current) (current + 1) % queueSize else candidate
        }

        if (current < queueSize - 1) return current + 1
        return if (
            repeatMode == DesktopRepeatMode.ALL ||
            (manual && repeatMode == DesktopRepeatMode.ONE)
        ) 0 else null
    }

    fun previousIndex(
        queueSize: Int,
        currentIndex: Int,
        shuffle: Boolean,
        randomIndex: Int? = null
    ): Int? {
        if (queueSize <= 0) return null
        val current = currentIndex.takeIf { it in 0 until queueSize } ?: 0
        if (shuffle && queueSize > 1) {
            val candidate = randomIndex
                ?.takeIf { it in 0 until queueSize }
                ?: Random.nextInt(queueSize)
            return if (candidate == current) (current - 1 + queueSize) % queueSize else candidate
        }
        return (current - 1 + queueSize) % queueSize
    }
}
