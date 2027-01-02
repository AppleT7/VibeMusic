package com.vibemusic.desktop.core

/**
 * Pure state-transition policy for Desktop sleep timer.
 * Tap cycle: off (0) -> 15 -> 30 -> 60 -> end-of-track (-1) -> off (0).
 */
data class DesktopSleepTimerState(
    val minutes: Int = 0,
    val stopAtEndOfTrack: Boolean = false
)

object DesktopSleepTimerPolicy {
    private val presets = listOf(0, 15, 30, 60, -1)

    fun nextCycle(current: DesktopSleepTimerState): DesktopSleepTimerState {
        val token = if (current.stopAtEndOfTrack) -1 else current.minutes
        val idx = presets.indexOf(token).coerceAtLeast(0)
        val next = presets[(idx + 1) % presets.size]
        return if (next == -1) {
            DesktopSleepTimerState(minutes = 0, stopAtEndOfTrack = true)
        } else {
            DesktopSleepTimerState(minutes = next, stopAtEndOfTrack = false)
        }
    }

    fun consumeEndOfTrack(current: DesktopSleepTimerState): Pair<Boolean, DesktopSleepTimerState> {
        return if (current.stopAtEndOfTrack) {
            true to DesktopSleepTimerState(minutes = 0, stopAtEndOfTrack = false)
        } else {
            false to current
        }
    }

    fun shouldPauseOnCountdownExpiry(
        current: DesktopSleepTimerState,
        scheduledMinutes: Int
    ): Boolean = !current.stopAtEndOfTrack && scheduledMinutes > 0 && current.minutes == scheduledMinutes

    /**
     * Pure sleep-fade multiplier for step [step] of [totalSteps] (step 0 -> 1.0f, final step -> 0.0f).
     */
    fun fadeFactor(step: Int, totalSteps: Int): Float {
        if (totalSteps <= 0) return 1f
        val clampedStep = step.coerceIn(0, totalSteps)
        return ((totalSteps - clampedStep).toFloat() / totalSteps.toFloat()).coerceIn(0f, 1f)
    }

    /**
     * Combines crossfade output volume with active sleep-timer fade factor without losing base volume.
     */
    fun applyFadeToVolume(crossfadeVolume: Int, sleepFadeFactor: Float): Int =
        (crossfadeVolume.coerceIn(0, 100) * sleepFadeFactor.coerceIn(0f, 1f)).toInt().coerceIn(0, 100)
}

/**
 * Pure predicate deciding whether a window-level Ctrl shortcut should fire.
 * Protects text fields from losing Ctrl+Left/Right word-jump or Ctrl+M/L/F shortcuts.
 */
object DesktopShortcutRouter {
    fun shouldHandleCtrlShortcut(
        actionKey: String,
        isCtrlPressed: Boolean,
        isTextInputFocused: Boolean
    ): Boolean {
        if (!isCtrlPressed) return false
        if (isTextInputFocused) return false
        return actionKey in setOf("P", "LEFT", "RIGHT", "UP", "DOWN", "M", "L", "F")
    }
}

/**
 * Unified strict semantic version comparator shared with Android, PWA, and iOS.
 * Accepts optional leading 'v'/'V' and 2..4 numeric dot-separated segments; rejects prereleases/garbage.
 */
object DesktopVersionComparator {
    private val STRICT_SEMVER = Regex("^v?(\\d+(?:\\.\\d+){1,3})$", RegexOption.IGNORE_CASE)

    fun parse(raw: String?): List<Long>? {
        val match = STRICT_SEMVER.matchEntire(raw?.trim().orEmpty()) ?: return null
        val nums = match.groupValues[1].split('.').mapNotNull { it.toLongOrNull() }
        return if (nums.size in 2..4) nums else null
    }

    fun isNewerVersion(candidate: String?, current: String?): Boolean {
        val next = parse(candidate) ?: return false
        val installed = parse(current) ?: return false
        for (i in 0 until maxOf(next.size, installed.size)) {
            val a = next.getOrElse(i) { 0L }
            val b = installed.getOrElse(i) { 0L }
            if (a != b) return a > b
        }
        return false
    }
}
