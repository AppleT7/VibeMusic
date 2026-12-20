package com.vibemusic.app.player

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SharedEqPresetsTest {
    @Test
    fun sixSharedProfilesExposeTheSameNamesUsedByOtherClients() {
        assertEquals(
            listOf("Ровный", "Бас", "Меньше баса", "Вокал", "Рок", "Высокие"),
            SharedEqPresets.all.map { it.name }
        )
        assertEquals(
            listOf("flat", "bass", "bassCut", "vocal", "rock", "treble"),
            SharedEqPresets.all.map { it.id }
        )
    }

    @Test
    fun standardTargetFrequenciesPreserveTheOriginalProfileValuesInMillibels() {
        SharedEqPresets.all.forEach { preset ->
            val mapped = SharedEqPresets.mapToFrequencies(
                preset,
                SharedEqPresets.targetFrequenciesHz.map(Int::toDouble)
            )
            assertEquals(10, mapped.size)
            preset.gainsDb.forEachIndexed { index, gain ->
                assertEquals((gain * 100f).toInt().toShort(), mapped[index])
            }
        }
    }

    @Test
    fun bassProfileMapsToTheActualVlcTenBandFrequencyGrid() {
        val bass = SharedEqPresets.all.first { it.id == "bass" }
        val mapped = SharedEqPresets.mapToFrequencies(
            bass,
            listOf(60.0, 170.0, 310.0, 600.0, 1000.0, 3000.0, 6000.0, 12000.0, 14000.0, 16000.0)
        )
        assertEquals(
            listOf(400, 210, 70, 0, 0, 0, 60, 100, 100, 100),
            mapped.map { it.toInt() }
        )
    }

    @Test
    fun mappingSupportsDeviceSpecificBandCountsAndNonStandardCentres() {
        val vocal = SharedEqPresets.all.first { it.id == "vocal" }
        val mapped = SharedEqPresets.mapToFrequencies(
            vocal,
            listOf(90.0, 450.0, 1800.0, 7200.0, 15000.0)
        )
        assertEquals(5, mapped.size)
        assertTrue(mapped.all { it.toInt() in -1200..1200 })
    }

    @Test
    fun outOfRangeAndInvalidFrequenciesDoNotThrow() {
        val treble = SharedEqPresets.all.first { it.id == "treble" }
        assertEquals((-100).toShort(), SharedEqPresets.levelMbAt(treble, 1.0))
        assertEquals(500.toShort(), SharedEqPresets.levelMbAt(treble, 32000.0))
        assertEquals((-100).toShort(), SharedEqPresets.levelMbAt(treble, Double.NaN))
    }
}
