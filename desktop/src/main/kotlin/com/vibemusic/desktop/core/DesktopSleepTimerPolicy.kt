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
