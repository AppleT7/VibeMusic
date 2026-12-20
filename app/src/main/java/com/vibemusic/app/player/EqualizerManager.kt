package com.vibemusic.app.player

import android.media.audiofx.BassBoost
import android.media.audiofx.Equalizer
import android.media.audiofx.LoudnessEnhancer
import android.media.audiofx.PresetReverb
import android.media.audiofx.Virtualizer
import android.util.Log
import com.vibemusic.app.data.prefs.AppPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject

data class EqBand(
    val index: Short,
    val centerFreqHz: Int,
    val levelMb: Short
)

data class AutoEqProfile(
    val name: String,
    val bassBoost: Short,
    val virtualizer: Short,
    val bandsRatio: List<Float>
)

data class EqualizerState(
    val isAvailable: Boolean = false,
    val isEnabled: Boolean = false,
    val minLevelMb: Short = -1500,
    val maxLevelMb: Short = 1500,
    val bands: List<EqBand> = emptyList(),
    val presets: List<String> = emptyList(),
    val currentPresetIndex: Int = -1,
    val bassBoostStrength: Short = 0,
    val virtualizerStrength: Short = 0,
    val reverbPreset: Short = PresetReverb.PRESET_NONE,
    val loudnessGainMb: Int = 0,
    val normalizeEnabled: Boolean = false,
    val activeDeviceName: String = "Динамик",
    val activeDeviceKey: String = "speaker",
    val autoDeviceEqEnabled: Boolean = true,
    val dspPresetName: String = "Стандарт"
)

object EqualizerManager {
    private var equalizer: Equalizer? = null
    private var bassBoost: BassBoost? = null
    private var virtualizer: Virtualizer? = null
    private var presetReverb: PresetReverb? = null
    private var loudnessEnhancer: LoudnessEnhancer? = null
    private var currentSessionId: Int = 0

    private var desiredEnabled: Boolean = false
    private var desiredBands: MutableMap<Short, Short> = mutableMapOf()
    private var desiredBassBoost: Short = 0
    private var desiredVirtualizer: Short = 0
    private var desiredReverbPreset: Short = PresetReverb.PRESET_NONE
    private var desiredLoudnessMb: Int = 0
    private var desiredNormalize: Boolean = false
    private var currentDeviceName: String = "Динамик"
    private var currentDeviceKey: String = "speaker"
    private var currentAutoDeviceEq: Boolean = true
    private var currentDspPresetName: String = "Стандарт"
    private var boundPrefs: AppPreferences? = null

    @Synchronized
    fun restoreGlobalFromPrefs(prefs: AppPreferences) {
        boundPrefs = prefs
        val raw = prefs.state.value.savedGlobalEqJson
        if (raw.isBlank()) return
        runCatching {
            val obj = JSONObject(raw)
            desiredEnabled = obj.optBoolean("enabled", false)
            desiredBassBoost = obj.optInt("bass", 0).toShort()
            desiredVirtualizer = obj.optInt("virt", 0).toShort()
            desiredReverbPreset = obj.optInt("reverb", PresetReverb.PRESET_NONE.toInt()).toShort()
            currentDspPresetName = obj.optString("name", "Стандарт")
            val bandsArr = obj.optJSONArray("bands")
            desiredBands.clear()
            if (bandsArr != null) {
                for (i in 0 until bandsArr.length()) {
                    desiredBands[i.toShort()] = bandsArr.optInt(i, 0).toShort()
                }
            }
            applyDesiredToActiveEffects()
        }
    }

    private fun persistGlobalToPrefs() {
        val prefs = boundPrefs ?: return
        runCatching {
            val bandsArr = JSONArray()
            val eq = equalizer
            if (eq != null) {
                for (i in 0 until eq.numberOfBands) {
                    bandsArr.put((desiredBands[i.toShort()] ?: eq.getBandLevel(i.toShort())).toInt())
                }
            } else {
                desiredBands.entries.sortedBy { it.key }.forEach { bandsArr.put(it.value.toInt()) }
            }
            val obj = JSONObject().apply {
                put("enabled", desiredEnabled)
                put("bass", desiredBassBoost.toInt())
                put("virt", desiredVirtualizer.toInt())
                put("reverb", desiredReverbPreset.toInt())
                put("name", currentDspPresetName)
                put("bands", bandsArr)
            }
            prefs.setSavedGlobalEqJson(obj.toString())
        }
    }

    val autoEqProfiles = listOf(
        AutoEqProfile("Flat", 0, 0, listOf(0f, 0f, 0f, 0f, 0f)),
        AutoEqProfile("Galaxy Buds", 350, 200, listOf(0.25f, 0.05f, -0.10f, 0.20f, 0.30f)),
        AutoEqProfile("AirPods", 450, 150, listOf(0.35f, 0.10f, 0f, 0.25f, 0.20f)),
        AutoEqProfile("Машина (Bass)", 750, 250, listOf(0.65f, 0.20f, -0.15f, 0.15f, 0.45f)),
        AutoEqProfile("Вокал", 100, 100, listOf(-0.15f, 0.10f, 0.45f, 0.35f, 0.15f)),
        AutoEqProfile("V-Shape", 600, 350, listOf(0.55f, 0.10f, -0.25f, 0.25f, 0.50f))
    )

    private val _state = MutableStateFlow(EqualizerState())
    val state: StateFlow<EqualizerState> = _state.asStateFlow()

    @Synchronized
    fun attachToSession(audioSessionId: Int) {
        if (audioSessionId <= 0) return
        if (audioSessionId == currentSessionId && equalizer != null) return
        releaseEffectsOnly()
        currentSessionId = audioSessionId
        runCatching {
            val eq = Equalizer(100, audioSessionId)
            eq.enabled = desiredEnabled
            if (desiredBands.isNotEmpty()) {
                val range = eq.bandLevelRange
                desiredBands.forEach { (idx, lvl) ->
                    if (idx < eq.numberOfBands) {
                        eq.setBandLevel(idx, lvl.coerceIn(range[0], range[1]))
                    }
                }
            }
            equalizer = eq

            runCatching {
                val bb = BassBoost(100, audioSessionId)
                bb.enabled = desiredEnabled && desiredBassBoost > 0
                if (bb.strengthSupported && desiredBassBoost > 0) {
                    bb.setStrength(desiredBassBoost)
                }
                bassBoost = bb
            }

            runCatching {
                val virt = Virtualizer(100, audioSessionId)
                virt.enabled = desiredEnabled && desiredVirtualizer > 0
                if (virt.strengthSupported && desiredVirtualizer > 0) {
                    virt.setStrength(desiredVirtualizer)
                }
                virtualizer = virt
            }

            runCatching {
                val rev = PresetReverb(100, audioSessionId)
                rev.preset = desiredReverbPreset
                rev.enabled = desiredReverbPreset != PresetReverb.PRESET_NONE
                presetReverb = rev
            }

            runCatching {
                val le = LoudnessEnhancer(audioSessionId)
                val gain = if (desiredNormalize) maxOf(desiredLoudnessMb, 450) else desiredLoudnessMb
                le.setTargetGain(gain)
                le.enabled = desiredNormalize || desiredLoudnessMb > 0
                loudnessEnhancer = le
            }

            refreshState(eq)
        }.onFailure {
            Log.e("EqualizerManager", "Failed to attach Equalizer to session $audioSessionId", it)
            _state.value = EqualizerState(isAvailable = false)
        }
    }

    @Synchronized
    fun setEnabled(enabled: Boolean) {
        desiredEnabled = enabled
        val eq = equalizer ?: return
        runCatching {
            eq.enabled = enabled
            if (enabled) {
                val range = eq.bandLevelRange
                desiredBands.forEach { (idx, lvl) ->
                    if (idx < eq.numberOfBands) {
                        eq.setBandLevel(idx, lvl.coerceIn(range[0], range[1]))
                    }
                }
            }
            bassBoost?.let { bb ->
                bb.enabled = enabled && desiredBassBoost > 0
                if (bb.enabled && bb.strengthSupported) bb.setStrength(desiredBassBoost)
            }
            virtualizer?.let { v ->
                v.enabled = enabled && desiredVirtualizer > 0
                if (v.enabled && v.strengthSupported) v.setStrength(desiredVirtualizer)
            }
            refreshState(eq)
            persistGlobalToPrefs()
        }
    }

    @Synchronized
    fun setBandLevel(bandIndex: Short, levelMb: Short) {
        val eq = equalizer ?: return
        runCatching {
            val range = eq.bandLevelRange
            val clamped = levelMb.coerceIn(range[0], range[1])
            desiredBands[bandIndex] = clamped
            if (!eq.enabled) {
                desiredEnabled = true
                eq.enabled = true
            }
            eq.setBandLevel(bandIndex, clamped)
            currentDspPresetName = "Свой"
            refreshState(eq, presetOverride = -1)
            persistGlobalToPrefs()
        }
    }

    @Synchronized
    fun setBassBoost(strength: Short) {
        val clamped = strength.coerceIn(0, 1000)
        desiredBassBoost = clamped
        val eq = equalizer
        runCatching {
            bassBoost?.let { bb ->
                if (!desiredEnabled && clamped > 0) {
                    desiredEnabled = true
                    eq?.enabled = true
                }
                bb.enabled = desiredEnabled && clamped > 0
                if (bb.strengthSupported) bb.setStrength(clamped)
            }
        }
        if (eq != null) refreshState(eq)
        persistGlobalToPrefs()
    }

    @Synchronized
    fun setVirtualizer(strength: Short) {
        val clamped = strength.coerceIn(0, 1000)
        desiredVirtualizer = clamped
        val eq = equalizer
        runCatching {
            virtualizer?.let { v ->
                if (!desiredEnabled && clamped > 0) {
                    desiredEnabled = true
                    eq?.enabled = true
                }
                v.enabled = desiredEnabled && clamped > 0
                if (v.strengthSupported) v.setStrength(clamped)
            }
        }
        if (eq != null) refreshState(eq)
        persistGlobalToPrefs()
    }

    @Synchronized
    fun setReverbPreset(preset: Short) {
        desiredReverbPreset = preset
        runCatching {
            presetReverb?.let { rev ->
                rev.preset = preset
                rev.enabled = preset != PresetReverb.PRESET_NONE
            }
        }
        equalizer?.let { refreshState(it) }
        persistGlobalToPrefs()
    }

    @Synchronized
    fun setNormalizeVolume(enabled: Boolean, extraGainMb: Int = desiredLoudnessMb) {
        desiredNormalize = enabled
        desiredLoudnessMb = extraGainMb.coerceIn(0, 1500)
        runCatching {
            loudnessEnhancer?.let { le ->
                val target = if (enabled) maxOf(desiredLoudnessMb, 450) else desiredLoudnessMb
                le.setTargetGain(target)
                le.enabled = enabled || desiredLoudnessMb > 0
            }
        }
        equalizer?.let { refreshState(it) }
    }

    @Synchronized
    fun applyAutoEqProfile(profile: AutoEqProfile) {
        val eq = equalizer
        if (eq != null) {
            runCatching {
                desiredEnabled = true
                eq.enabled = true
                val range = eq.bandLevelRange
                val maxAmp = (range[1].toInt()).coerceAtLeast(1000)
                val n = eq.numberOfBands.toInt()
                desiredBands.clear()
                for (i in 0 until n) {
                    val ratioIdx = (i * profile.bandsRatio.size) / n.coerceAtLeast(1)
                    val ratio = profile.bandsRatio.getOrElse(ratioIdx) { 0f }
                    val lvl = (maxAmp * ratio).toInt().coerceIn(range[0].toInt(), range[1].toInt()).toShort()
                    desiredBands[i.toShort()] = lvl
                    eq.setBandLevel(i.toShort(), lvl)
                }
            }
        }
        desiredBassBoost = profile.bassBoost
        desiredVirtualizer = profile.virtualizer
        currentDspPresetName = profile.name
        bassBoost?.let { bb ->
            runCatching {
                bb.enabled = profile.bassBoost > 0
                if (bb.strengthSupported) bb.setStrength(profile.bassBoost)
            }
        }
        virtualizer?.let { v ->
            runCatching {
                v.enabled = profile.virtualizer > 0
                if (v.strengthSupported) v.setStrength(profile.virtualizer)
            }
        }
        eq?.let { refreshState(it, presetOverride = -1) } ?: run {
            _state.value = _state.value.copy(
                bassBoostStrength = desiredBassBoost,
                virtualizerStrength = desiredVirtualizer,
                dspPresetName = currentDspPresetName
            )
        }
        persistGlobalToPrefs()
    }

    @Synchronized
    fun applySharedEqPreset(preset: SharedEqPreset) {
        val eq = equalizer ?: return
        runCatching {
            if (!eq.enabled) {
                desiredEnabled = true
                eq.enabled = true
            }

            val range = eq.bandLevelRange
            val frequenciesHz = (0 until eq.numberOfBands).map { index ->
                eq.getCenterFreq(index.toShort()).toDouble() / 1000.0
            }
            val levels = SharedEqPresets.mapToFrequencies(preset, frequenciesHz)
            desiredBands.clear()
            for (index in 0 until eq.numberOfBands) {
                val bandIndex = index.toShort()
                val level = levels[index].coerceIn(range[0], range[1])
                desiredBands[bandIndex] = level
                eq.setBandLevel(bandIndex, level)
            }

            // Shared sound profiles include their own bass shape; keep Android's
            // optional Bass Boost and Virtualizer effects from double-applying it.
            desiredBassBoost = 0
            desiredVirtualizer = 0
            bassBoost?.let { effect ->
                effect.enabled = false
                if (effect.strengthSupported) effect.setStrength(0)
            }
            virtualizer?.let { effect ->
                effect.enabled = false
                if (effect.strengthSupported) effect.setStrength(0)
            }

            currentDspPresetName = "VibeMusic: ${preset.name}"
            refreshState(eq, presetOverride = -1)
            persistGlobalToPrefs()
        }
    }

    @Synchronized
    fun applyPreset(presetIndex: Int) {
        val eq = equalizer ?: return
        runCatching {
            if (!eq.enabled) {
                desiredEnabled = true
                eq.enabled = true
            }
            eq.usePreset(presetIndex.toShort())
            desiredBands.clear()
            for (i in 0 until eq.numberOfBands) {
                desiredBands[i.toShort()] = eq.getBandLevel(i.toShort())
            }
            currentDspPresetName = eq.getPresetName(presetIndex.toShort())
            refreshState(eq, presetOverride = presetIndex)
            persistGlobalToPrefs()
        }
    }

    @Synchronized
    fun applyAudioDeviceProfile(deviceKey: String, deviceLabel: String, prefs: AppPreferences) {
        currentDeviceKey = deviceKey
        currentDeviceName = deviceLabel
        currentAutoDeviceEq = prefs.state.value.autoDeviceEq
        if (!currentAutoDeviceEq) {
            equalizer?.let { refreshState(it) } ?: run {
                _state.value = _state.value.copy(activeDeviceName = deviceLabel, activeDeviceKey = deviceKey)
            }
            return
        }
        runCatching {
            val mapJson = JSONObject(prefs.state.value.perDeviceEqJson)
            val saved = mapJson.optJSONObject(deviceKey)
            if (saved != null) {
                desiredEnabled = saved.optBoolean("enabled", false)
                desiredBassBoost = saved.optInt("bass", 0).toShort()
                desiredVirtualizer = saved.optInt("virt", 0).toShort()
                desiredReverbPreset = saved.optInt("reverb", PresetReverb.PRESET_NONE.toInt()).toShort()
                currentDspPresetName = saved.optString("name", deviceLabel)
                val bandsArr = saved.optJSONArray("bands")
                desiredBands.clear()
                if (bandsArr != null) {
                    for (i in 0 until bandsArr.length()) {
                        desiredBands[i.toShort()] = bandsArr.optInt(i, 0).toShort()
                    }
                }
                applyDesiredToActiveEffects()
            } else {
                // Default sensible profile per output type if never customized
                equalizer?.let { refreshState(it) } ?: run {
                    _state.value = _state.value.copy(activeDeviceName = deviceLabel, activeDeviceKey = deviceKey)
                }
            }
        }
    }

    @Synchronized
    fun saveCurrentToDeviceProfile(prefs: AppPreferences) {
        runCatching {
            val mapJson = JSONObject(prefs.state.value.perDeviceEqJson)
            val bandsArr = JSONArray()
            val eq = equalizer
            if (eq != null) {
                for (i in 0 until eq.numberOfBands) {
                    bandsArr.put((desiredBands[i.toShort()] ?: eq.getBandLevel(i.toShort())).toInt())
                }
            }
            val profileObj = JSONObject().apply {
                put("enabled", desiredEnabled)
                put("bass", desiredBassBoost.toInt())
                put("virt", desiredVirtualizer.toInt())
                put("reverb", desiredReverbPreset.toInt())
                put("name", currentDspPresetName)
                put("bands", bandsArr)
            }
            mapJson.put(currentDeviceKey, profileObj)
            prefs.setPerDeviceEqJson(mapJson.toString())
        }
    }

    private fun applyDesiredToActiveEffects() {
        val eq = equalizer
        if (eq != null) {
            runCatching {
                eq.enabled = desiredEnabled
                val range = eq.bandLevelRange
                desiredBands.forEach { (idx, lvl) ->
                    if (idx < eq.numberOfBands) {
                        eq.setBandLevel(idx, lvl.coerceIn(range[0], range[1]))
                    }
                }
            }
        }
        bassBoost?.let { bb ->
            runCatching {
                bb.enabled = desiredEnabled && desiredBassBoost > 0
                if (bb.strengthSupported && desiredBassBoost > 0) bb.setStrength(desiredBassBoost)
            }
        }
        virtualizer?.let { v ->
            runCatching {
                v.enabled = desiredEnabled && desiredVirtualizer > 0
                if (v.strengthSupported && desiredVirtualizer > 0) v.setStrength(desiredVirtualizer)
            }
        }
        presetReverb?.let { rev ->
            runCatching {
                rev.preset = desiredReverbPreset
                rev.enabled = desiredReverbPreset != PresetReverb.PRESET_NONE
            }
        }
        eq?.let { refreshState(it) }
    }

    @Synchronized
    fun release() {
        releaseEffectsOnly()
        currentSessionId = 0
    }

    private fun releaseEffectsOnly() {
        runCatching { equalizer?.release() }
        runCatching { bassBoost?.release() }
        runCatching { virtualizer?.release() }
        runCatching { presetReverb?.release() }
        runCatching { loudnessEnhancer?.release() }
        equalizer = null
        bassBoost = null
        virtualizer = null
        presetReverb = null
        loudnessEnhancer = null
    }

    private fun refreshState(eq: Equalizer, presetOverride: Int? = null) {
        val range = eq.bandLevelRange
        val numBands = eq.numberOfBands
        val bands = (0 until numBands).map { i ->
            val idx = i.toShort()
            EqBand(
                index = idx,
                centerFreqHz = eq.getCenterFreq(idx) / 1000,
                levelMb = eq.getBandLevel(idx)
            )
        }
        val numPresets = eq.numberOfPresets
        val presets = (0 until numPresets).map { i ->
            eq.getPresetName(i.toShort())
        }
        _state.value = EqualizerState(
            isAvailable = true,
            isEnabled = eq.enabled,
            minLevelMb = range[0],
            maxLevelMb = range[1],
            bands = bands,
            presets = presets,
            currentPresetIndex = presetOverride ?: eq.currentPreset.toInt(),
            bassBoostStrength = desiredBassBoost,
            virtualizerStrength = desiredVirtualizer,
            reverbPreset = desiredReverbPreset,
            loudnessGainMb = desiredLoudnessMb,
            normalizeEnabled = desiredNormalize,
            activeDeviceName = currentDeviceName,
            activeDeviceKey = currentDeviceKey,
            autoDeviceEqEnabled = currentAutoDeviceEq,
            dspPresetName = currentDspPresetName
        )
    }
}
