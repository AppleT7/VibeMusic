package com.vibemusic.app.player

import kotlin.math.ln
import kotlin.math.roundToInt

data class SharedEqPreset(
    val id: String,
    val name: String,
    val gainsDb: List<Float>
)

/**
 * Common target curves shared with the PWA and iOS clients.
 * Android's AudioEffect equalizer exposes a device-dependent number of bands
 * and centre frequencies, so values are interpolated onto the active device.
 */
object SharedEqPresets {
    val targetFrequenciesHz = listOf(31, 62, 125, 250, 500, 1000, 2000, 4000, 8000, 16000)

    val all = listOf(
        SharedEqPreset("flat", "Ровный", listOf(0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f)),
        SharedEqPreset("bass", "Бас", listOf(5f, 4f, 3f, 1f, 0f, 0f, 0f, 0f, 1f, 1f)),
        SharedEqPreset("bassCut", "Меньше баса", listOf(-5f, -4f, -3f, -1f, 0f, 0f, 0f, 0f, 0f, 0f)),
        SharedEqPreset("vocal", "Вокал", listOf(-2f, -1f, 0f, 2f, 4f, 4f, 2f, 0f, -1f, -2f)),
        SharedEqPreset("rock", "Рок", listOf(4f, 3f, -1f, -3f, -1f, 2f, 4f, 4f, 2f, 2f)),
        SharedEqPreset("treble", "Высокие", listOf(-1f, -1f, -1f, 0f, 0f, 1f, 2f, 3f, 4f, 5f))
    )

    /** Returns target gain in millibels for the requested centre frequency. */
    fun levelMbAt(preset: SharedEqPreset, frequencyHz: Double): Short {
        require(preset.gainsDb.size == targetFrequenciesHz.size) {
            "Shared EQ preset must contain ten frequency points"
        }
        if (!frequencyHz.isFinite() || frequencyHz <= 0.0 || frequencyHz <= targetFrequenciesHz.first()) {
            return (preset.gainsDb.first() * 100f).roundToInt().toShort()
        }
        if (frequencyHz >= targetFrequenciesHz.last()) {
            return (preset.gainsDb.last() * 100f).roundToInt().toShort()
        }

        val targetLog = ln(frequencyHz)
        for (index in 0 until targetFrequenciesHz.lastIndex) {
            val leftHz = targetFrequenciesHz[index].toDouble()
            val rightHz = targetFrequenciesHz[index + 1].toDouble()
            if (frequencyHz <= rightHz) {
                val t = (targetLog - ln(leftHz)) / (ln(rightHz) - ln(leftHz))
                val db = preset.gainsDb[index] + (preset.gainsDb[index + 1] - preset.gainsDb[index]) * t.toFloat()
                // Keep the same 0.1 dB interpolation precision used by the
                // Desktop/VLC profiles, then convert dB to millibels.
                val roundedDb = (db * 10f).roundToInt() / 10f
                return (roundedDb * 100f).roundToInt().toShort()
            }
        }
        return (preset.gainsDb.last() * 100f).roundToInt().toShort()
    }

    fun mapToFrequencies(preset: SharedEqPreset, frequenciesHz: List<Double>): List<Short> =
        frequenciesHz.map { levelMbAt(preset, it) }
}
