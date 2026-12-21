package com.vibemusic.app.ui.components

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.vibemusic.app.data.prefs.HudElements

internal val HUD_MIN_TOUCH_DP: Dp = 44.dp

/** Unified 1:1 geometry used by both the HUD editor and the live CUSTOM_HUD player. */
internal fun hudElementBaseSize(id: String): Pair<Dp, Dp> = when (id) {
    HudElements.ARTWORK -> 128.dp to 128.dp
    HudElements.VINYL_DISC -> 156.dp to 156.dp
    HudElements.VISUALIZER_RING -> 160.dp to 160.dp
    HudElements.VISUALIZER_BAR -> 300.dp to 64.dp
    HudElements.TITLE_ARTIST -> 320.dp to 56.dp
    HudElements.SEEKBAR -> 320.dp to 56.dp
    HudElements.LYRICS_CARD -> 310.dp to 60.dp
    HudElements.TIME_PILL -> 116.dp to 34.dp
    HudElements.QUALITY_BADGE -> 92.dp to 32.dp
    HudElements.PLAY_PAUSE -> 68.dp to 68.dp
    HudElements.PREV_BTN, HudElements.NEXT_BTN -> 54.dp to 54.dp
    HudElements.LYRICS_PILL, HudElements.SPEED_BTN -> 108.dp to 46.dp
    else -> 50.dp to 50.dp
}
