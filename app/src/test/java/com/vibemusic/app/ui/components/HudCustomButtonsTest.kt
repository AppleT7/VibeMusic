package com.vibemusic.app.ui.components

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class HudCustomButtonsTest {

    @Test
    fun codecRoundtripAndPrefixNormalization() {
        val raw = HudCustomWidget(
            id = "vol1",
            label = "Громкость|основная\n",
            iconKey = "volume_up",
            action = HudCustomAction.VOLUME_SLIDER,
            style = HudCustomWidgetStyle.SLIDER_V,
            colorHex = 0xFFFF5500
        )
        val encoded = HudCustomButtonCodec.encodeList(listOf(raw))
        val decoded = HudCustomButtonCodec.decodeList(encoded)
        assertEquals(1, decoded.size)
        val w = decoded[0]
        assertTrue(w.id.startsWith(HUD_CUSTOM_PREFIX))
        assertEquals("Громкость основная", w.label)
        assertEquals(HudCustomAction.VOLUME_SLIDER, w.action)
        assertEquals(HudCustomWidgetStyle.SLIDER_V, w.style)
        assertEquals(0xFFFF5500L, w.colorHex)
    }

    @Test
    fun addUpdateAndRemoveWidgets() {
        val w1 = HudCustomWidget("custom_a", "Эквалайзер", "eq", HudCustomAction.OPEN_EQUALIZER, HudCustomWidgetStyle.CIRCLE)
        val w2 = HudCustomWidget("custom_b", "Громкость", "volume_up", HudCustomAction.VOLUME_SLIDER, HudCustomWidgetStyle.SLIDER_H, 0xFF1ED760)
        var list = HudCustomButtonCodec.addWidget(emptyList(), w1)
        list = HudCustomButtonCodec.addWidget(list, w2)
        assertEquals(2, list.size)

        list = HudCustomButtonCodec.addWidget(list, w1.copy(label = "EQ Про"))
        assertEquals(2, list.size)
        assertEquals("EQ Про", list.firstOrNull { it.id == "custom_a" }?.label)

        list = HudCustomButtonCodec.removeWidget(list, "custom_b")
        assertEquals(1, list.size)
        assertNotNull(list.firstOrNull { it.id == "custom_a" })
    }
}
