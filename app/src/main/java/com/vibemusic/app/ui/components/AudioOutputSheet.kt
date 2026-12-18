package com.vibemusic.app.ui.components

import android.content.Context
import android.content.Intent
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Build
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BluetoothAudio
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.filled.Speaker
import androidx.compose.material.icons.filled.SpeakerGroup
import androidx.compose.material.icons.filled.Usb
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.vibemusic.app.ui.theme.SpotifyGreen
import com.vibemusic.app.ui.theme.SpotifyTextPrimary
import com.vibemusic.app.ui.theme.SpotifyTextSecondary
import kotlinx.coroutines.delay

data class AudioOutputRouteItem(
    val id: Int,
    val name: String,
    val subtitle: String,
    val type: Int,
    val isBluetoothOrHeadset: Boolean,
    val isActive: Boolean
)

@Composable
fun rememberActiveAudioOutputIcon(): ImageVector {
    val context = LocalContext.current
    var tick by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(2500L)
            tick++
        }
    }
    return remember(tick) {
        val am = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
        val outs = am?.getDevices(AudioManager.GET_DEVICES_OUTPUTS).orEmpty()
        when {
            outs.any {
                it.type == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP ||
                    it.type == AudioDeviceInfo.TYPE_BLUETOOTH_SCO ||
                    (Build.VERSION.SDK_INT >= 31 && it.type == AudioDeviceInfo.TYPE_BLE_HEADSET)
            } -> Icons.Default.BluetoothAudio
            outs.any {
                it.type == AudioDeviceInfo.TYPE_WIRED_HEADPHONES ||
                    it.type == AudioDeviceInfo.TYPE_WIRED_HEADSET ||
                    it.type == AudioDeviceInfo.TYPE_USB_HEADSET
            } -> Icons.Default.Headphones
            else -> Icons.Default.Speaker
        }
    }
}

private fun queryOutputRoutes(am: AudioManager): List<AudioOutputRouteItem> {
    val devices = am.getDevices(AudioManager.GET_DEVICES_OUTPUTS)
    val hasBt = devices.any {
        it.type == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP ||
            it.type == AudioDeviceInfo.TYPE_BLUETOOTH_SCO ||
            (Build.VERSION.SDK_INT >= 31 && it.type == AudioDeviceInfo.TYPE_BLE_HEADSET)
    }
    val hasWired = devices.any {
        it.type == AudioDeviceInfo.TYPE_WIRED_HEADPHONES ||
            it.type == AudioDeviceInfo.TYPE_WIRED_HEADSET ||
            it.type == AudioDeviceInfo.TYPE_USB_HEADSET ||
            it.type == AudioDeviceInfo.TYPE_USB_DEVICE
    }

    val list = mutableListOf<AudioOutputRouteItem>()
    val seen = HashSet<String>()

    for (d in devices) {
        val (label, sub, isExternal) = when (d.type) {
            AudioDeviceInfo.TYPE_BLUETOOTH_A2DP ->
                Triple(d.productName?.toString()?.takeIf { it.isNotBlank() } ?: "Bluetooth аудио", "Беспроводные наушники / колонка", true)
            AudioDeviceInfo.TYPE_BLUETOOTH_SCO ->
                Triple(d.productName?.toString()?.takeIf { it.isNotBlank() } ?: "Bluetooth гарнитура", "Bluetooth SCO", true)
            AudioDeviceInfo.TYPE_WIRED_HEADPHONES,
            AudioDeviceInfo.TYPE_WIRED_HEADSET ->
                Triple("Проводные наушники", "Мини-джек / переходник", true)
            AudioDeviceInfo.TYPE_USB_HEADSET,
            AudioDeviceInfo.TYPE_USB_DEVICE ->
                Triple(d.productName?.toString()?.takeIf { it.isNotBlank() } ?: "USB аудио / ЦАП", "USB Type-C устройство", true)
            AudioDeviceInfo.TYPE_BUILTIN_SPEAKER ->
                Triple("Динамик телефона", "Встроенный стереодинамик", false)
            else -> {
                if (Build.VERSION.SDK_INT >= 31 && (d.type == AudioDeviceInfo.TYPE_BLE_HEADSET || d.type == AudioDeviceInfo.TYPE_BLE_SPEAKER)) {
                    Triple(d.productName?.toString()?.takeIf { it.isNotBlank() } ?: "LE Audio устройство", "Bluetooth Low Energy", true)
                } else {
                    continue
                }
            }
        }
        val key = "${d.type}_$label"
        if (!seen.add(key)) continue
        val active = when (d.type) {
            AudioDeviceInfo.TYPE_BLUETOOTH_A2DP -> hasBt
            AudioDeviceInfo.TYPE_WIRED_HEADPHONES,
            AudioDeviceInfo.TYPE_WIRED_HEADSET,
            AudioDeviceInfo.TYPE_USB_HEADSET -> !hasBt && hasWired
            AudioDeviceInfo.TYPE_BUILTIN_SPEAKER -> !hasBt && !hasWired
            else -> false
        }
        list.add(
            AudioOutputRouteItem(
                id = d.id,
                name = label,
                subtitle = sub,
                type = d.type,
                isBluetoothOrHeadset = isExternal,
                isActive = active
            )
        )
    }

    if (list.isEmpty()) {
        list.add(
            AudioOutputRouteItem(
                id = 0,
                name = "Динамик телефона",
                subtitle = "Стандартный вывод",
                type = AudioDeviceInfo.TYPE_BUILTIN_SPEAKER,
                isBluetoothOrHeadset = false,
                isActive = true
            )
        )
    }
    return list.sortedByDescending { it.isActive }
}

private fun iconForDeviceType(type: Int): ImageVector = when {
    type == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP ||
        type == AudioDeviceInfo.TYPE_BLUETOOTH_SCO ||
        (Build.VERSION.SDK_INT >= 31 && (type == AudioDeviceInfo.TYPE_BLE_HEADSET || type == AudioDeviceInfo.TYPE_BLE_SPEAKER)) ->
        Icons.Default.BluetoothAudio
    type == AudioDeviceInfo.TYPE_WIRED_HEADPHONES || type == AudioDeviceInfo.TYPE_WIRED_HEADSET ->
        Icons.Default.Headphones
    type == AudioDeviceInfo.TYPE_USB_HEADSET || type == AudioDeviceInfo.TYPE_USB_DEVICE ->
        Icons.Default.Usb
    else -> Icons.Default.Speaker
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AudioOutputSheet(
    onStatusMessage: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val audioManager = remember { context.getSystemService(Context.AUDIO_SERVICE) as AudioManager }
    var routes by remember { mutableStateOf(queryOutputRoutes(audioManager)) }
    val maxVol = remember { audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1) }
    var curVol by remember { mutableIntStateOf(audioManager.getStreamVolume(AudioManager.STREAM_MUSIC)) }

    LaunchedEffect(Unit) {
        while (true) {
            routes = queryOutputRoutes(audioManager)
            curVol = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC)
            delay(1500L)
        }
    }

    fun launchSystemOutputSwitcher() {
        val pkg = context.packageName
        val candidates = listOf(
            Intent("com.android.systemui.action.LAUNCH_MEDIA_OUTPUT_DIALOG").apply {
                setPackage("com.android.systemui")
                putExtra("package_name", pkg)
            },
            Intent("com.android.settings.panel.action.MEDIA_OUTPUT").apply {
                putExtra("com.android.settings.panel.extra.PACKAGE_NAME", pkg)
            },
            Intent(Settings.Panel.ACTION_VOLUME),
            Intent(Settings.ACTION_BLUETOOTH_SETTINGS)
        )
        for (intent in candidates) {
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            val ok = runCatching {
                context.startActivity(intent)
                true
            }.getOrDefault(false)
            if (ok) return
        }
        onStatusMessage("Откройте панель громкости телефона, чтобы переключить вывод")
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = Color(0xFF1A1A22)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 10.dp)
                .padding(bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.SpeakerGroup, contentDescription = null, tint = SpotifyGreen, modifier = Modifier.size(24.dp))
                Spacer(Modifier.width(10.dp))
                Column {
                    Text("Вывод звука", style = MaterialTheme.typography.titleLarge, color = SpotifyTextPrimary, fontWeight = FontWeight.Bold)
                    Text("Наушники, Bluetooth и динамик", style = MaterialTheme.typography.labelMedium, color = SpotifyTextSecondary)
                }
            }

            // Live Media Volume Control
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(Color.White.copy(alpha = 0.05f))
                    .padding(horizontal = 14.dp, vertical = 10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.VolumeUp, contentDescription = null, tint = SpotifyGreen, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Громкость медиа", color = SpotifyTextPrimary, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                    }
                    Text("${(curVol * 100 / maxVol)}%", color = SpotifyGreen, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                }
                Slider(
                    value = curVol.toFloat(),
                    onValueChange = { next ->
                        val v = next.toInt().coerceIn(0, maxVol)
                        curVol = v
                        audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, v, 0)
                    },
                    valueRange = 0f..maxVol.toFloat(),
                    colors = SliderDefaults.colors(
                        thumbColor = SpotifyGreen,
                        activeTrackColor = SpotifyGreen,
                        inactiveTrackColor = Color.White.copy(alpha = 0.14f)
                    )
                )
            }

            Text("Доступные устройства", style = MaterialTheme.typography.labelMedium, color = SpotifyTextSecondary)

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                routes.forEach { dev ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(if (dev.isActive) SpotifyGreen.copy(alpha = 0.14f) else Color.White.copy(alpha = 0.04f))
                            .border(
                                1.dp,
                                if (dev.isActive) SpotifyGreen.copy(alpha = 0.55f) else Color.White.copy(alpha = 0.08f),
                                RoundedCornerShape(14.dp)
                            )
                            .clickable {
                                if (Build.VERSION.SDK_INT >= 31) {
                                    val target = audioManager.availableCommunicationDevices.firstOrNull { it.id == dev.id }
                                        ?: audioManager.getDevices(AudioManager.GET_DEVICES_OUTPUTS).firstOrNull { it.id == dev.id }
                                    if (target != null) {
                                        val ok = runCatching { audioManager.setCommunicationDevice(target) }.getOrDefault(false)
                                        if (ok) {
                                            routes = queryOutputRoutes(audioManager)
                                            onStatusMessage("Вывод: ${dev.name}")
                                            return@clickable
                                        }
                                    }
                                }
                                launchSystemOutputSwitcher()
                            }
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(if (dev.isActive) SpotifyGreen.copy(alpha = 0.2f) else Color.White.copy(alpha = 0.08f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = iconForDeviceType(dev.type),
                                contentDescription = null,
                                tint = if (dev.isActive) SpotifyGreen else SpotifyTextPrimary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = dev.name,
                                color = if (dev.isActive) SpotifyGreen else SpotifyTextPrimary,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = dev.subtitle,
                                color = SpotifyTextSecondary,
                                fontSize = 12.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        if (dev.isActive) {
                            Icon(Icons.Default.CheckCircle, contentDescription = "Активно", tint = SpotifyGreen, modifier = Modifier.size(20.dp))
                        }
                    }
                }
            }

            Button(
                onClick = { launchSystemOutputSwitcher() },
                colors = ButtonDefaults.buttonColors(containerColor = SpotifyGreen, contentColor = Color.Black),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.Default.BluetoothAudio, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Системный выбор вывода (Медиавывод)", fontWeight = FontWeight.Bold)
            }

            OutlinedButton(
                onClick = {
                    runCatching {
                        context.startActivity(Intent(Settings.ACTION_BLUETOOTH_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                    }
                },
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Настройки Bluetooth", color = SpotifyTextPrimary)
            }
        }
    }
}
