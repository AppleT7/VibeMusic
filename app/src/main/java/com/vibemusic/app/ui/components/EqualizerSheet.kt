package com.vibemusic.app.ui.components

import android.media.audiofx.PresetReverb
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.filled.Save
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.abs
import kotlin.math.roundToInt
import com.vibemusic.app.data.prefs.UserPreferencesState
import com.vibemusic.app.player.EqualizerManager
import com.vibemusic.app.player.EqualizerState
import com.vibemusic.app.player.SharedEqPresets
import com.vibemusic.app.ui.theme.SpotifyCard
import com.vibemusic.app.ui.theme.SpotifyGreen
import com.vibemusic.app.ui.theme.SpotifyTextPrimary
import com.vibemusic.app.ui.theme.SpotifyTextSecondary

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EqualizerSheet(
    state: EqualizerState,
    prefs: UserPreferencesState,
    playbackSpeed: Float,
    pitch: Float,
    dspMode: String,
    onApplyDspMode: (String) -> Unit,
    onSpeedPitchChange: (Float, Float) -> Unit,
    onCrossfadeChange: (Int) -> Unit,
    onSkipSilenceChange: (Boolean) -> Unit,
    onNormalizeVolumeChange: (Boolean) -> Unit,
    onAutoDeviceEqChange: (Boolean) -> Unit,
    onSaveDeviceProfile: () -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = Color(0xFF1E1E1E)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 12.dp)
                .padding(bottom = 32.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Звук, DSP и Эквалайзер", style = MaterialTheme.typography.titleLarge)
                if (state.isAvailable) {
                    Switch(
                        checked = state.isEnabled,
                        onCheckedChange = { EqualizerManager.setEnabled(it) },
                        colors = SwitchDefaults.colors(checkedThumbColor = Color.Black, checkedTrackColor = SpotifyGreen)
                    )
                }
            }

            Spacer(Modifier.height(10.dp))

            // Active output device profile banner
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(SpotifyCard)
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                    Icon(Icons.Default.Headphones, contentDescription = null, tint = SpotifyGreen, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(8.dp))
                    Column {
                        Text("Устройство: ${state.activeDeviceName}", style = MaterialTheme.typography.labelMedium, color = SpotifyTextPrimary, fontWeight = FontWeight.Bold)
                        Text(
                            if (prefs.autoDeviceEq) "Авто-профиль по устройству вкл." else "Общий профиль",
                            style = MaterialTheme.typography.labelMedium,
                            color = SpotifyTextSecondary
                        )
                    }
                }
                Switch(
                    checked = prefs.autoDeviceEq,
                    onCheckedChange = onAutoDeviceEqChange,
                    colors = SwitchDefaults.colors(checkedThumbColor = Color.Black, checkedTrackColor = SpotifyGreen)
                )
            }

            Spacer(Modifier.height(12.dp))

            // 1-click DSP Sound Effects
            Text("Эффекты в 1 клик", style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(6.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf("Обычный", "Slowed + Reverb", "Nightcore", "1.2x", "3D Space").forEach { mode ->
                    FilterChip(
                        selected = dspMode == mode,
                        onClick = { onApplyDspMode(mode) },
                        label = { Text(mode) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = SpotifyGreen,
                            selectedLabelColor = Color.Black
                        )
                    )
                }
            }

            Spacer(Modifier.height(8.dp))

            // Speed & Pitch
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("Скорость", style = MaterialTheme.typography.labelMedium, color = SpotifyTextPrimary, modifier = Modifier.weight(0.24f))
                Slider(
                    value = playbackSpeed,
                    onValueChange = { onSpeedPitchChange(it, pitch) },
                    valueRange = 0.5f..2.0f,
                    colors = SliderDefaults.colors(thumbColor = SpotifyGreen, activeTrackColor = SpotifyGreen),
                    modifier = Modifier.weight(0.60f)
                )
                Text("${String.format("%.2f", playbackSpeed)}x", style = MaterialTheme.typography.labelMedium, color = SpotifyGreen, modifier = Modifier.weight(0.16f))
            }
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("Тон (Pitch)", style = MaterialTheme.typography.labelMedium, color = SpotifyTextPrimary, modifier = Modifier.weight(0.24f))
                Slider(
                    value = pitch,
                    onValueChange = { onSpeedPitchChange(playbackSpeed, it) },
                    valueRange = 0.65f..1.45f,
                    colors = SliderDefaults.colors(thumbColor = SpotifyGreen, activeTrackColor = SpotifyGreen),
                    modifier = Modifier.weight(0.60f)
                )
                Text("${String.format("%.2f", pitch)}x", style = MaterialTheme.typography.labelMedium, color = SpotifyGreen, modifier = Modifier.weight(0.16f))
            }

            Spacer(Modifier.height(8.dp))

            // Crossfade, Skip Silence, Normalize Volume
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("Кроссфейд", style = MaterialTheme.typography.labelMedium, color = SpotifyTextPrimary, modifier = Modifier.weight(0.24f))
                Slider(
                    value = prefs.crossfadeSeconds.toFloat(),
                    onValueChange = { onCrossfadeChange(it.toInt()) },
                    valueRange = 0f..12f,
                    steps = 11,
                    colors = SliderDefaults.colors(thumbColor = SpotifyGreen, activeTrackColor = SpotifyGreen),
                    modifier = Modifier.weight(0.60f)
                )
                Text(if (prefs.crossfadeSeconds == 0) "Выкл" else "${prefs.crossfadeSeconds}с", style = MaterialTheme.typography.labelMedium, color = SpotifyTextSecondary, modifier = Modifier.weight(0.16f))
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Пропуск тишины (Skip Silence)", style = MaterialTheme.typography.bodyMedium, color = SpotifyTextPrimary)
                Switch(
                    checked = prefs.skipSilence,
                    onCheckedChange = onSkipSilenceChange,
                    colors = SwitchDefaults.colors(checkedThumbColor = Color.Black, checkedTrackColor = SpotifyGreen)
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Выравнивание громкости", style = MaterialTheme.typography.bodyMedium, color = SpotifyTextPrimary)
                Switch(
                    checked = prefs.normalizeVolume,
                    onCheckedChange = onNormalizeVolumeChange,
                    colors = SwitchDefaults.colors(checkedThumbColor = Color.Black, checkedTrackColor = SpotifyGreen)
                )
            }

            Spacer(Modifier.height(10.dp))

            if (!state.isAvailable) {
                Text(
                    "Запустите любой трек, чтобы активировать полосы эквалайзера и Bass Boost.",
                    style = MaterialTheme.typography.bodyMedium
                )
            } else {
                Text("Общие пресеты VibeMusic", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(6.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    SharedEqPresets.all.forEach { preset ->
                        FilterChip(
                            selected = state.dspPresetName == "VibeMusic: ${preset.name}",
                            onClick = { EqualizerManager.applySharedEqPreset(preset) },
                            label = { Text(preset.name) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = SpotifyGreen,
                                selectedLabelColor = Color.Black
                            )
                        )
                    }
                }

                Spacer(Modifier.height(10.dp))
                Text("AutoEQ под наушники", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(6.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    EqualizerManager.autoEqProfiles.forEach { profile ->
                        FilterChip(
                            selected = state.dspPresetName == profile.name,
                            onClick = { EqualizerManager.applyAutoEqProfile(profile) },
                            label = { Text(profile.name) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = SpotifyGreen,
                                selectedLabelColor = Color.Black
                            )
                        )
                    }
                }

                if (state.presets.isNotEmpty()) {
                    Spacer(Modifier.height(8.dp))
                    Text("Системные пресеты", style = MaterialTheme.typography.labelMedium)
                    Spacer(Modifier.height(4.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        state.presets.forEachIndexed { idx, name ->
                            FilterChip(
                                selected = state.currentPresetIndex == idx,
                                onClick = { EqualizerManager.applyPreset(idx) },
                                label = { Text(name) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = SpotifyGreen,
                                    selectedLabelColor = Color.Black
                                )
                            )
                        }
                    }
                }

                Spacer(Modifier.height(10.dp))

                // Bass Boost & 3D Virtualizer
                Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text("Bass", style = MaterialTheme.typography.labelMedium, color = SpotifyGreen, modifier = Modifier.weight(0.22f))
                    Slider(
                        value = state.bassBoostStrength.toFloat(),
                        onValueChange = { EqualizerManager.setBassBoost(it.toInt().toShort()) },
                        valueRange = 0f..1000f,
                        colors = SliderDefaults.colors(thumbColor = SpotifyGreen, activeTrackColor = SpotifyGreen),
                        modifier = Modifier.weight(0.62f)
                    )
                    Text("${state.bassBoostStrength / 10}%", style = MaterialTheme.typography.labelMedium, color = SpotifyTextSecondary, modifier = Modifier.weight(0.16f))
                }

                Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text("3D Сцена", style = MaterialTheme.typography.labelMedium, color = SpotifyGreen, modifier = Modifier.weight(0.22f))
                    Slider(
                        value = state.virtualizerStrength.toFloat(),
                        onValueChange = { EqualizerManager.setVirtualizer(it.toInt().toShort()) },
                        valueRange = 0f..1000f,
                        colors = SliderDefaults.colors(thumbColor = SpotifyGreen, activeTrackColor = SpotifyGreen),
                        modifier = Modifier.weight(0.62f)
                    )
                    Text("${state.virtualizerStrength / 10}%", style = MaterialTheme.typography.labelMedium, color = SpotifyTextSecondary, modifier = Modifier.weight(0.16f))
                }

                // Reverb
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf(
                        PresetReverb.PRESET_NONE to "Без реверба",
                        PresetReverb.PRESET_SMALLROOM to "Комната",
                        PresetReverb.PRESET_LARGEHALL to "Зал",
                        PresetReverb.PRESET_PLATE to "Студия"
                    ).forEach { (preset, label) ->
                        FilterChip(
                            selected = state.reverbPreset == preset,
                            onClick = { EqualizerManager.setReverbPreset(preset) },
                            label = { Text(label) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = SpotifyGreen,
                                selectedLabelColor = Color.Black
                            )
                        )
                    }
                }

                Spacer(Modifier.height(10.dp))

                ParametricEqCurveEditor(
                    state = state,
                    hapticsEnabled = prefs.hapticsEnabled,
                    onBandLevelChange = { idx, levelMb -> EqualizerManager.setBandLevel(idx, levelMb) },
                    onResetFlat = {
                        state.bands.forEach { b -> EqualizerManager.setBandLevel(b.index, 0) }
                    }
                )

                Spacer(Modifier.height(12.dp))
                OutlinedButton(
                    onClick = onSaveDeviceProfile,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Default.Save, contentDescription = null, tint = SpotifyGreen, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Сохранить настройки для «${state.activeDeviceName}»", color = SpotifyTextPrimary)
                }
            }
        }
    }
}

@Composable
private fun ParametricEqCurveEditor(
    state: EqualizerState,
    hapticsEnabled: Boolean,
    onBandLevelChange: (Short, Short) -> Unit,
    onResetFlat: () -> Unit
) {
    val bands = state.bands
    if (bands.isEmpty()) return

    val haptics = LocalHapticFeedback.current
    var activeIdx by remember { mutableIntStateOf(-1) }
    val latestBands by rememberUpdatedState(bands)
    val latestMin by rememberUpdatedState(state.minLevelMb)
    val latestMax by rememberUpdatedState(state.maxLevelMb)
    val latestOnChange by rememberUpdatedState(onBandLevelChange)

    val nodeColors = listOf(
        Color(0xFFFF5252),
        Color(0xFFFF9800),
        Color(0xFFFFCC00),
        SpotifyGreen,
        Color(0xFF38BDF8),
        Color(0xFFA855F7)
    )

    val activeBand = bands.getOrNull(activeIdx)
    val activeReadout = if (activeBand != null) {
        val fText = if (activeBand.centerFreqHz >= 1000) "${activeBand.centerFreqHz / 1000} kHz" else "${activeBand.centerFreqHz} Hz"
        String.format("%s • %+.1f дБ", fText, activeBand.levelMb / 100f)
    } else {
        "Потяните точки или проведите линию"
    }

    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("Кривая эквалайзера", style = MaterialTheme.typography.titleMedium)
                Text(
                    text = activeReadout,
                    style = MaterialTheme.typography.labelMedium,
                    color = if (activeBand != null) SpotifyGreen else SpotifyTextSecondary
                )
            }
            TextButton(onClick = {
                if (hapticsEnabled) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onResetFlat()
            }) {
                Text("Сброс 0 дБ", color = SpotifyGreen, fontWeight = FontWeight.Bold)
            }
        }

        Spacer(Modifier.height(6.dp))

        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(210.dp)
                .clip(RoundedCornerShape(18.dp))
                .background(Color(0xFF101218))
                .border(1.dp, Color.White.copy(alpha = 0.12f), RoundedCornerShape(18.dp))
                .pointerInput(bands.size) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        down.consume()

                        val curBands = latestBands
                        if (curBands.isEmpty()) return@awaitEachGesture

                        val padX = 24.dp.toPx()
                        val padTop = 22.dp.toPx()
                        val padBot = 28.dp.toPx()
                        val usableW = (size.width - padX * 2f).coerceAtLeast(1f)
                        val usableH = (size.height - padTop - padBot).coerceAtLeast(1f)
                        val stepX = if (curBands.size > 1) usableW / (curBands.size - 1) else 0f

                        fun mapPointerToBandAndApply(pos: Offset, snapZero: Boolean) {
                            val idx = if (curBands.size <= 1 || stepX <= 0f) 0
                            else (((pos.x - padX) / stepX).roundToInt()).coerceIn(0, curBands.lastIndex)
                            if (idx != activeIdx) {
                                activeIdx = idx
                                if (hapticsEnabled) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            }
                            val frac = ((pos.y - padTop) / usableH).coerceIn(0f, 1f)
                            val minVal = latestMin.toFloat()
                            val maxVal = latestMax.toFloat()
                            var targetMb = (maxVal - frac * (maxVal - minVal)).roundToInt()
                            if (snapZero && abs(targetMb) <= 85) {
                                if (curBands[idx].levelMb.toInt() != 0 && hapticsEnabled) {
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                }
                                targetMb = 0
                            }
                            val clamped = targetMb.coerceIn(latestMin.toInt(), latestMax.toInt()).toShort()
                            latestOnChange(curBands[idx].index, clamped)
                        }

                        mapPointerToBandAndApply(down.position, snapZero = true)

                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == down.id } ?: event.changes.firstOrNull() ?: break
                            if (!change.pressed) {
                                change.consume()
                                activeIdx = -1
                                break
                            }
                            change.consume()
                            mapPointerToBandAndApply(change.position, snapZero = true)
                        }
                    }
                }
        ) {
            val padX = 24.dp.toPx()
            val padTop = 22.dp.toPx()
            val padBot = 28.dp.toPx()
            val usableW = (size.width - padX * 2f).coerceAtLeast(1f)
            val usableH = (size.height - padTop - padBot).coerceAtLeast(1f)
            val minVal = state.minLevelMb.toFloat()
            val maxVal = state.maxLevelMb.toFloat()
            val range = (maxVal - minVal).coerceAtLeast(1f)
            val zeroY = padTop + ((maxVal - 0f) / range) * usableH

            // Horizontal dB grid lines
            val dashEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f), 0f)
            listOf(1f, 0.75f, 0.5f, 0.25f, 0f).forEach { norm ->
                val y = padTop + norm * usableH
                val isZero = abs(norm - 0.5f) < 0.02f
                drawLine(
                    color = if (isZero) Color.White.copy(alpha = 0.28f) else Color.White.copy(alpha = 0.07f),
                    start = Offset(10.dp.toPx(), y),
                    end = Offset(size.width - 10.dp.toPx(), y),
                    strokeWidth = if (isZero) 1.4.dp.toPx() else 1.dp.toPx(),
                    pathEffect = if (isZero) null else dashEffect
                )
            }

            val pts = bands.mapIndexed { idx, band ->
                val x = if (bands.size == 1) size.width / 2f else padX + idx * (usableW / (bands.size - 1))
                val y = padTop + ((maxVal - band.levelMb.toFloat()) / range) * usableH
                Offset(x, y)
            }

            // Vertical frequency guide lines
            pts.forEach { p ->
                drawLine(
                    color = Color.White.copy(alpha = 0.06f),
                    start = Offset(p.x, padTop),
                    end = Offset(p.x, padTop + usableH),
                    strokeWidth = 1.dp.toPx()
                )
            }

            // Smooth cubic spline across EQ nodes (plus edge extensions)
            val curvePath = Path()
            val fillPath = Path()
            val first = pts.first()
            val last = pts.last()

            curvePath.moveTo(0f, first.y)
            curvePath.lineTo(first.x, first.y)
            fillPath.moveTo(0f, zeroY)
            fillPath.lineTo(0f, first.y)
            fillPath.lineTo(first.x, first.y)

            for (i in 1 until pts.size) {
                val prev = pts[i - 1]
                val cur = pts[i]
                val midX = (prev.x + cur.x) / 2f
                curvePath.cubicTo(midX, prev.y, midX, cur.y, cur.x, cur.y)
                fillPath.cubicTo(midX, prev.y, midX, cur.y, cur.x, cur.y)
            }
            curvePath.lineTo(size.width, last.y)
            fillPath.lineTo(size.width, last.y)
            fillPath.lineTo(size.width, zeroY)
            fillPath.close()

            drawPath(
                path = fillPath,
                brush = Brush.verticalGradient(
                    colors = listOf(SpotifyGreen.copy(alpha = 0.34f), SpotifyGreen.copy(alpha = 0.08f), Color.Transparent),
                    startY = padTop,
                    endY = padTop + usableH
                )
            )
            drawPath(
                path = curvePath,
                color = SpotifyGreen.copy(alpha = 0.28f),
                style = Stroke(width = 7.dp.toPx(), cap = StrokeCap.Round)
            )
            drawPath(
                path = curvePath,
                color = SpotifyGreen,
                style = Stroke(width = 2.6.dp.toPx(), cap = StrokeCap.Round)
            )

            // Draw nodes + frequency labels + live dB badges
            val labelPaint = android.graphics.Paint().apply {
                isAntiAlias = true
                textAlign = android.graphics.Paint.Align.CENTER
                textSize = 10.sp.toPx()
                color = android.graphics.Color.argb(190, 210, 215, 225)
            }
            val numPaint = android.graphics.Paint().apply {
                isAntiAlias = true
                textAlign = android.graphics.Paint.Align.CENTER
                textSize = 10.sp.toPx()
                isFakeBoldText = true
                color = android.graphics.Color.BLACK
            }
            val dbPaint = android.graphics.Paint().apply {
                isAntiAlias = true
                textAlign = android.graphics.Paint.Align.CENTER
                textSize = 9.5.sp.toPx()
                isFakeBoldText = true
                color = android.graphics.Color.WHITE
            }

            pts.forEachIndexed { idx, p ->
                val band = bands[idx]
                val isSelected = idx == activeIdx
                val c = nodeColors[idx % nodeColors.size]
                val nodeRadius = if (isSelected) 13.dp.toPx() else 10.dp.toPx()

                if (isSelected) {
                    drawCircle(
                        color = c.copy(alpha = 0.35f),
                        radius = 21.dp.toPx(),
                        center = p
                    )
                }
                drawCircle(color = c, radius = nodeRadius, center = p)
                drawCircle(
                    color = Color.White.copy(alpha = if (isSelected) 0.95f else 0.45f),
                    radius = nodeRadius,
                    center = p,
                    style = Stroke(width = 1.8.dp.toPx())
                )

                val fText = if (band.centerFreqHz >= 1000) "${band.centerFreqHz / 1000}k" else "${band.centerFreqHz}"
                drawContext.canvas.nativeCanvas.drawText(fText, p.x, size.height - 8.dp.toPx(), labelPaint)
                drawContext.canvas.nativeCanvas.drawText("${idx + 1}", p.x, p.y + 3.5.dp.toPx(), numPaint)

                val dbInt = (band.levelMb / 100f).roundToInt()
                if (isSelected || dbInt != 0) {
                    val dbText = if (dbInt > 0) "+$dbInt" else "$dbInt"
                    drawContext.canvas.nativeCanvas.drawText(dbText, p.x, (p.y - nodeRadius - 5.dp.toPx()).coerceAtLeast(12.dp.toPx()), dbPaint)
                }
            }
        }
    }
}
