package com.vibemusic.app.ui.components

import android.content.Context
import android.media.AudioManager
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.automirrored.filled.VolumeDown
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Equalizer
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Forward10
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.filled.Lyrics
import androidx.compose.material.icons.filled.NightsStay
import androidx.compose.material.icons.filled.Radio
import androidx.compose.material.icons.filled.Replay10
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Spa
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Waves
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.UUID
import kotlin.math.roundToInt

const val HUD_CUSTOM_PREFIX = "custom_"

enum class HudCustomAction(val label: String, val defaultIcon: String) {
    VOLUME_SLIDER("Ползунок громкости", "volume_up"),
    VOLUME_UP("Громче (+)", "volume_up"),
    VOLUME_DOWN("Тише (-)", "volume_down"),
    SEEK_FWD_15("Вперёд +15с", "fwd"),
    SEEK_BACK_15("Назад -15с", "back"),
    TOGGLE_FAVORITE("Любимое", "favorite"),
    OPEN_EQUALIZER("Эквалайзер", "eq"),
    OPEN_LYRICS("Текст песни", "lyrics"),
    OPEN_QUEUE("Очередь", "queue"),
    OPEN_TIMER("Таймер сна", "timer"),
    OPEN_AUDIO_OUTPUT("Вывод звука", "headphones"),
    START_MY_WAVE("Моя волна", "wave"),
    DOWNLOAD_TRACK("Скачать", "download"),
    SHARE_TRACK("Поделиться", "share"),
    CYCLE_SPEED("Скорость", "speed"),
    OPEN_CAR_MODE("За рулём", "car"),
    OPEN_AMBIENT("Фоновые звуки", "ambient")
}

enum class HudCustomWidgetStyle(val label: String) {
    CIRCLE("Круг"),
    PILL("Капсула"),
    SLIDER_H("Ползунок (гориз.)"),
    SLIDER_V("Ползунок (верт.)")
}

data class HudCustomWidget(
    val id: String,
    val label: String,
    val iconKey: String,
    val action: HudCustomAction,
    val style: HudCustomWidgetStyle,
    val colorHex: Long? = null
) {
    fun normalized(): HudCustomWidget {
        val safeId = if (id.startsWith(HUD_CUSTOM_PREFIX)) id else "$HUD_CUSTOM_PREFIX$id"
        val cleanLabel = label.trim().replace("|", " ").replace("\n", " ").take(24)
            .ifEmpty { action.label.take(24) }
        val cleanIcon = iconKey.trim().ifEmpty { action.defaultIcon }
        return copy(id = safeId, label = cleanLabel, iconKey = cleanIcon)
    }
}

object HudCustomButtonCodec {
    fun encodeList(list: List<HudCustomWidget>): String =
        list.joinToString("\n") { raw ->
            val w = raw.normalized()
            listOf(
                "cw1",
                w.id,
                w.label,
                w.iconKey,
                w.action.name,
                w.style.name,
                w.colorHex?.toString(16) ?: ""
            ).joinToString("|")
        }

    fun decodeList(raw: String?): List<HudCustomWidget> {
        if (raw.isNullOrBlank()) return emptyList()
        return raw.lines().mapNotNull { line ->
            val parts = line.split("|")
            if (parts.size < 7 || parts[0] != "cw1") return@mapNotNull null
            val id = parts[1].trim().takeIf { it.startsWith(HUD_CUSTOM_PREFIX) && it.length > HUD_CUSTOM_PREFIX.length }
                ?: return@mapNotNull null
            val action = runCatching { HudCustomAction.valueOf(parts[4]) }.getOrNull() ?: return@mapNotNull null
            val style = runCatching { HudCustomWidgetStyle.valueOf(parts[5]) }.getOrNull() ?: return@mapNotNull null
            val color = parts[6].takeIf { it.isNotBlank() }?.toLongOrNull(16)
            HudCustomWidget(
                id = id,
                label = parts[2],
                iconKey = parts[3],
                action = action,
                style = style,
                colorHex = color
            ).normalized()
        }
    }

    fun addWidget(
        existing: List<HudCustomWidget>,
        widget: HudCustomWidget
    ): List<HudCustomWidget> {
        val clean = widget.normalized()
        return existing.filterNot { it.id == clean.id } + clean
    }

    fun removeWidget(
        existing: List<HudCustomWidget>,
        id: String
    ): List<HudCustomWidget> = existing.filterNot { it.id == id }
}

object HudCustomButtonStore {
    private const val PREF_NAME = "vibemusic_hud_custom_widgets"
    private const val KEY_LIST = "widgets"

    private val _widgets = MutableStateFlow<List<HudCustomWidget>>(emptyList())
    val widgets: StateFlow<List<HudCustomWidget>> = _widgets.asStateFlow()

    @Volatile
    private var loaded = false

    fun ensureLoaded(context: Context) {
        if (loaded) return
        synchronized(this) {
            if (loaded) return
            val sp = context.applicationContext.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
            _widgets.value = HudCustomButtonCodec.decodeList(sp.getString(KEY_LIST, null))
            loaded = true
        }
    }

    fun getById(id: String): HudCustomWidget? = _widgets.value.firstOrNull { it.id == id }

    fun save(context: Context, widget: HudCustomWidget): HudCustomWidget {
        ensureLoaded(context)
        val clean = widget.normalized()
        val updated = HudCustomButtonCodec.addWidget(_widgets.value, clean)
        persist(context, updated)
        return clean
    }

    fun delete(context: Context, id: String) {
        ensureLoaded(context)
        persist(context, HudCustomButtonCodec.removeWidget(_widgets.value, id))
    }

    private fun persist(context: Context, list: List<HudCustomWidget>) {
        _widgets.value = list
        context.applicationContext.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
            .edit().putString(KEY_LIST, HudCustomButtonCodec.encodeList(list)).apply()
        loaded = true
    }
}

val hudCustomIconOptions: List<Pair<String, ImageVector>> = listOf(
    "volume_up" to Icons.AutoMirrored.Filled.VolumeUp,
    "volume_down" to Icons.AutoMirrored.Filled.VolumeDown,
    "eq" to Icons.Default.Equalizer,
    "favorite" to Icons.Default.Favorite,
    "lyrics" to Icons.Default.Lyrics,
    "queue" to Icons.AutoMirrored.Filled.QueueMusic,
    "timer" to Icons.Default.NightsStay,
    "headphones" to Icons.Default.Headphones,
    "wave" to Icons.Default.Waves,
    "download" to Icons.Default.Download,
    "share" to Icons.Default.Share,
    "speed" to Icons.Default.Speed,
    "car" to Icons.Default.DirectionsCar,
    "ambient" to Icons.Default.Spa,
    "fwd" to Icons.Default.Forward10,
    "back" to Icons.Default.Replay10,
    "radio" to Icons.Default.Radio,
    "tune" to Icons.Default.Tune
)

fun hudCustomIconForKey(key: String): ImageVector =
    hudCustomIconOptions.firstOrNull { it.first == key }?.second ?: Icons.Default.Tune

fun adjustMediaVolume(context: Context, deltaSteps: Int) {
    runCatching {
        val am = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        val dir = if (deltaSteps >= 0) AudioManager.ADJUST_RAISE else AudioManager.ADJUST_LOWER
        repeat(kotlin.math.abs(deltaSteps).coerceIn(1, 5)) {
            am.adjustStreamVolume(AudioManager.STREAM_MUSIC, dir, 0)
        }
    }
}

@Composable
fun HudLiveVolumeSlider(
    accent: Color,
    vertical: Boolean = false,
    interactive: Boolean = true,
    label: String? = null,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val audioManager = remember(context) {
        if (interactive) runCatching { context.getSystemService(Context.AUDIO_SERVICE) as AudioManager }.getOrNull() else null
    }
    val maxVol = remember(audioManager) {
        (audioManager?.getStreamMaxVolume(AudioManager.STREAM_MUSIC) ?: 15).coerceAtLeast(1)
    }
    var volFrac by remember {
        val cur = audioManager?.getStreamVolume(AudioManager.STREAM_MUSIC) ?: (maxVol * 0.65f).roundToInt()
        mutableFloatStateOf((cur.toFloat() / maxVol).coerceIn(0f, 1f))
    }

    if (interactive && audioManager != null) {
        DisposableEffect(audioManager) {
            volFrac = (audioManager.getStreamVolume(AudioManager.STREAM_MUSIC).toFloat() / maxVol).coerceIn(0f, 1f)
            onDispose {}
        }
    }

    val applyVol: (Float) -> Unit = { frac ->
        val clamped = frac.coerceIn(0f, 1f)
        volFrac = clamped
        if (interactive && audioManager != null) {
            val target = (clamped * maxVol).roundToInt().coerceIn(0, maxVol)
            runCatching { audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, target, 0) }
        }
    }

    if (vertical) {
        Box(
            modifier = modifier
                .fillMaxSize()
                .clip(RoundedCornerShape(24.dp))
                .background(Color(0xFF14151B).copy(alpha = 0.78f))
                .border(1.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(24.dp)),
            contentAlignment = Alignment.Center
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
                modifier = Modifier.padding(vertical = 8.dp)
            ) {
                Icon(Icons.AutoMirrored.Filled.VolumeUp, null, tint = accent, modifier = Modifier.size(16.dp))
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .width(36.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Slider(
                        value = volFrac,
                        onValueChange = applyVol,
                        enabled = interactive,
                        colors = SliderDefaults.colors(
                            thumbColor = accent,
                            activeTrackColor = accent,
                            inactiveTrackColor = Color.White.copy(alpha = 0.22f)
                        ),
                        modifier = Modifier
                            .width(120.dp)
                            .graphicsLayer { rotationZ = -90f }
                    )
                }
                Icon(Icons.AutoMirrored.Filled.VolumeDown, null, tint = Color.White.copy(alpha = 0.65f), modifier = Modifier.size(16.dp))
            }
        }
    } else {
        Row(
            modifier = modifier
                .fillMaxSize()
                .clip(RoundedCornerShape(24.dp))
                .background(Color(0xFF14151B).copy(alpha = 0.78f))
                .border(1.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(24.dp))
                .padding(horizontal = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(Icons.AutoMirrored.Filled.VolumeDown, null, tint = Color.White.copy(alpha = 0.72f), modifier = Modifier.size(18.dp))
            Slider(
                value = volFrac,
                onValueChange = applyVol,
                enabled = interactive,
                colors = SliderDefaults.colors(
                    thumbColor = accent,
                    activeTrackColor = accent,
                    inactiveTrackColor = Color.White.copy(alpha = 0.22f)
                ),
                modifier = Modifier.weight(1f)
            )
            Icon(Icons.AutoMirrored.Filled.VolumeUp, null, tint = accent, modifier = Modifier.size(18.dp))
            if (!label.isNullOrBlank()) {
                Text("${(volFrac * 100).roundToInt()}%", color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun HudCustomWidgetBuilderDialog(
    accent: Color,
    initial: HudCustomWidget? = null,
    onDismiss: () -> Unit,
    onSave: (HudCustomWidget) -> Unit
) {
    var label by remember(initial) { mutableStateOf(initial?.label ?: "") }
    var action by remember(initial) { mutableStateOf(initial?.action ?: HudCustomAction.VOLUME_SLIDER) }
    var style by remember(initial) {
        mutableStateOf(
            initial?.style ?: if (action == HudCustomAction.VOLUME_SLIDER) HudCustomWidgetStyle.SLIDER_H else HudCustomWidgetStyle.CIRCLE
        )
    }
    var iconKey by remember(initial) { mutableStateOf(initial?.iconKey ?: action.defaultIcon) }
    var colorHex by remember(initial) { mutableStateOf(initial?.colorHex) }

    val colorSwatches = remember {
        listOf<Long?>(null, 0xFF1ED760L, 0xFFFF5500L, 0xFFFFCC00L, 0xFFFA243CL, 0xFFA238FFL, 0xFF38BDF8L, 0xFFEC4899L, 0xFFFFFFFFL)
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Color(0xFF1A1B23),
        title = {
            Text(
                if (initial == null) "Своя кнопка" else "Настройка кнопки",
                color = Color.White,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = label,
                    onValueChange = { label = it.take(24) },
                    label = { Text("Название (необязательно)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Text("Действие", color = Color.White.copy(alpha = 0.7f), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    HudCustomAction.entries.forEach { act ->
                        FilterChip(
                            selected = action == act,
                            onClick = {
                                action = act
                                iconKey = act.defaultIcon
                                if (act == HudCustomAction.VOLUME_SLIDER && (style == HudCustomWidgetStyle.CIRCLE || style == HudCustomWidgetStyle.PILL)) {
                                    style = HudCustomWidgetStyle.SLIDER_H
                                } else if (act != HudCustomAction.VOLUME_SLIDER && (style == HudCustomWidgetStyle.SLIDER_H || style == HudCustomWidgetStyle.SLIDER_V)) {
                                    style = HudCustomWidgetStyle.CIRCLE
                                }
                            },
                            label = { Text(act.label, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = accent,
                                selectedLabelColor = Color.Black,
                                labelColor = Color.White
                            )
                        )
                    }
                }

                Text("Вид", color = Color.White.copy(alpha = 0.7f), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    val allowedStyles = if (action == HudCustomAction.VOLUME_SLIDER) {
                        listOf(HudCustomWidgetStyle.SLIDER_H, HudCustomWidgetStyle.SLIDER_V)
                    } else {
                        listOf(HudCustomWidgetStyle.CIRCLE, HudCustomWidgetStyle.PILL)
                    }
                    allowedStyles.forEach { st ->
                        FilterChip(
                            selected = style == st,
                            onClick = { style = st },
                            label = { Text(st.label, fontSize = 11.sp) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = accent,
                                selectedLabelColor = Color.Black,
                                labelColor = Color.White
                            )
                        )
                    }
                }

                if (style == HudCustomWidgetStyle.CIRCLE || style == HudCustomWidgetStyle.PILL) {
                    Text("Иконка", color = Color.White.copy(alpha = 0.7f), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        hudCustomIconOptions.forEach { (key, ico) ->
                            val selected = iconKey == key
                            Box(
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(CircleShape)
                                    .background(if (selected) accent else Color.White.copy(alpha = 0.08f))
                                    .clickable { iconKey = key },
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(ico, null, tint = if (selected) Color.Black else Color.White, modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }

                Text("Цвет", color = Color.White.copy(alpha = 0.7f), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    colorSwatches.forEach { hex ->
                        val selected = colorHex == hex
                        val swatchColor = if (hex == null) accent else Color(hex)
                        Box(
                            modifier = Modifier
                                .size(30.dp)
                                .clip(CircleShape)
                                .background(swatchColor)
                                .border(
                                    width = if (selected) 2.5.dp else 1.dp,
                                    color = if (selected) Color.White else Color.White.copy(alpha = 0.25f),
                                    shape = CircleShape
                                )
                                .clickable { colorHex = hex },
                            contentAlignment = Alignment.Center
                        ) {
                            if (hex == null) {
                                Text("Т", color = Color.Black, fontSize = 11.sp, fontWeight = FontWeight.ExtraBold)
                            } else if (selected) {
                                Icon(Icons.Default.Check, null, tint = Color.Black, modifier = Modifier.size(14.dp))
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val widget = HudCustomWidget(
                        id = initial?.id ?: (HUD_CUSTOM_PREFIX + UUID.randomUUID().toString().take(8)),
                        label = label.ifBlank { action.label },
                        iconKey = iconKey,
                        action = action,
                        style = style,
                        colorHex = colorHex
                    ).normalized()
                    onSave(widget)
                },
                colors = ButtonDefaults.buttonColors(containerColor = accent, contentColor = Color.Black)
            ) {
                Icon(Icons.Default.Check, null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("Добавить", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Отмена", color = Color.White.copy(alpha = 0.7f))
            }
        }
    )
}
