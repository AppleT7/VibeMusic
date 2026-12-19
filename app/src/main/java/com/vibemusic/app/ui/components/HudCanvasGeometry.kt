package com.vibemusic.app.ui.components

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.vibemusic.app.data.prefs.HudElements

internal val HUD_MIN_TOUCH_DP: Dp = 44.dp

/** Unified 1:1 geometry used by both the HUD editor and the live CUSTOM_HUD player. */
internal fun hudElementBaseSize(id: String): Pair<Dp, Dp> = when (id) {
    HudElements.ARTWORK -> 128.dp to 128.dp
    HudElements.VISUALIZER_RING -> 160.dp to 160.dp
    HudElements.TITLE_ARTIST -> 320.dp to 56.dp
    HudElements.SEEKBAR -> 320.dp to 56.dp
    HudElements.PLAY_PAUSE -> 68.dp to 68.dp
    HudElements.PREV_BTN, HudElements.NEXT_BTN -> 54.dp to 54.dp
    HudElements.LYRICS_PILL, HudElements.SPEED_BTN -> 108.dp to 46.dp
    else -> 50.dp to 50.dp
}
