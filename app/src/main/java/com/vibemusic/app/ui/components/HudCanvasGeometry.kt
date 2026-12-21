package com.vibemusic.app.ui.components

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.vibemusic.app.data.prefs.HudElements

internal val HUD_MIN_TOUCH_DP: Dp = 44.dp

/** Unified 1:1 geometry used by both the HUD editor and the live CUSTOM_HUD player. */
internal fun hudElementBaseSize(id: String): Pair<Dp, Dp> {
    if (id.startsWith(HUD_CUSTOM_PREFIX)) {
        val custom = HudCustomButtonStore.getById(id)
        return when (custom?.style) {
            HudCustomWidgetStyle.SLIDER_H -> 240.dp to 46.dp
            HudCustomWidgetStyle.SLIDER_V -> 48.dp to 170.dp
            HudCustomWidgetStyle.PILL -> 124.dp to 44.dp
            HudCustomWidgetStyle.CIRCLE, null -> 52.dp to 52.dp
        }
    }
    return when (id) {
        HudElements.ARTWORK -> 128.dp to 128.dp
        HudElements.VINYL_DISC -> 156.dp to 156.dp
        HudElements.VISUALIZER_RING -> 160.dp to 160.dp
        HudElements.VISUALIZER_BAR -> 300.dp to 64.dp
        HudElements.TITLE_ARTIST -> 320.dp to 56.dp
        HudElements.SEEKBAR -> 320.dp to 56.dp
        HudElements.VOLUME_SLIDER -> 260.dp to 46.dp
        HudElements.LYRICS_CARD -> 310.dp to 60.dp
        HudElements.TIME_PILL -> 116.dp to 34.dp
        HudElements.QUALITY_BADGE -> 92.dp to 32.dp
        HudElements.PLAY_PAUSE -> 72.dp to 72.dp
        HudElements.PREV_BTN, HudElements.NEXT_BTN -> 54.dp to 54.dp
        HudElements.LYRICS_PILL, HudElements.SPEED_BTN -> 108.dp to 46.dp
        else -> 50.dp to 50.dp
    }
}
