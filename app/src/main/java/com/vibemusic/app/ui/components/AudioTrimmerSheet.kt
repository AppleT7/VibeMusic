package com.vibemusic.app.ui.components

import android.content.ContentValues
import android.content.Context
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMuxer
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCut
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RangeSlider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.media3.common.MediaItem
import androidx.media3.exoplayer.ExoPlayer
import com.vibemusic.app.data.local.TrackEntity
import com.vibemusic.app.ui.theme.SpotifyGreen
import com.vibemusic.app.ui.theme.SpotifyTextPrimary
import com.vibemusic.app.ui.theme.SpotifyTextSecondary
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.nio.ByteBuffer

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AudioTrimmerSheet(
    track: TrackEntity,
    onPreviewSeek: (Long) -> Unit,
    onPauseMainPlayer: () -> Unit = {},
    onResultMessage: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val totalMs = track.durationMs.coerceAtLeast(30_000L).toFloat()
    var range by remember(track.id) {
        val defaultEnd = minOf(totalMs, 30_000f)
        mutableStateOf(0f..defaultEnd)
    }
    var isSaving by remember { mutableStateOf(false) }
    var isPreviewPlaying by remember(track.id) { mutableStateOf(false) }
    var previewPosMs by remember(track.id) { mutableLongStateOf(0L) }

    val previewPlayer = remember(track.uri) {
        ExoPlayer.Builder(context).build().apply {
            setMediaItem(MediaItem.fromUri(Uri.parse(track.uri)))
            prepare()
        }
    }

    DisposableEffect(previewPlayer) {
        onDispose {
            runCatching {
                previewPlayer.stop()
                previewPlayer.release()
            }
        }
    }

    LaunchedEffect(isPreviewPlaying, range) {
        if (!isPreviewPlaying) return@LaunchedEffect
        while (isPreviewPlaying) {
            val pos = previewPlayer.currentPosition.coerceAtLeast(0L)
            previewPosMs = pos
            val startMs = range.start.toLong()
            val endMs = range.endInclusive.toLong().coerceAtLeast(startMs + 1000L)
            if (pos >= endMs) {
                previewPlayer.seekTo(startMs)
            }
            delay(65L)
        }
    }

    ModalBottomSheet(
        onDismissRequest = {
            runCatching { previewPlayer.pause() }
            isPreviewPlaying = false
            onDismiss()
        },
        containerColor = Color(0xFF1E1E1E)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 12.dp)
                .padding(bottom = 32.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.ContentCut, contentDescription = null, tint = SpotifyGreen)
                Spacer(Modifier.width(8.dp))
                Text("Обрезка трека / Рингтон", style = MaterialTheme.typography.titleLarge)
            }
            Spacer(Modifier.height(6.dp))
            Text("${track.artist} — ${track.title}", style = MaterialTheme.typography.bodyMedium, color = SpotifyTextSecondary)
            Spacer(Modifier.height(14.dp))

            RangeSlider(
                value = range,
                onValueChange = { next ->
                    val start = next.start
                    val end = next.endInclusive.coerceAtLeast(start + 2_000f)
                    range = start..end.coerceAtMost(totalMs)
                    if (isPreviewPlaying) {
                        val pos = previewPlayer.currentPosition
                        if (pos < range.start.toLong() || pos > range.endInclusive.toLong()) {
                            previewPlayer.seekTo(range.start.toLong())
                        }
                    }
                },
                valueRange = 0f..totalMs,
                colors = SliderDefaults.colors(thumbColor = SpotifyGreen, activeTrackColor = SpotifyGreen)
            )

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("Начало: ${formatDuration(range.start.toLong())}", style = MaterialTheme.typography.labelMedium, color = SpotifyTextPrimary)
                Text(
                    if (isPreviewPlaying) "Идёт: ${formatDuration(previewPosMs)}"
                    else "Длина: ${((range.endInclusive - range.start) / 1000f).toInt()} сек",
                    style = MaterialTheme.typography.labelMedium,
                    color = SpotifyGreen,
                    fontWeight = FontWeight.Bold
                )
                Text("Конец: ${formatDuration(range.endInclusive.toLong())}", style = MaterialTheme.typography.labelMedium, color = SpotifyTextPrimary)
            }

            Spacer(Modifier.height(16.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedButton(
                    onClick = {
                        if (isPreviewPlaying) {
                            previewPlayer.pause()
                            isPreviewPlaying = false
                        } else {
                            onPauseMainPlayer()
                            val startMs = range.start.toLong()
                            onPreviewSeek(startMs)
                            previewPlayer.seekTo(startMs)
                            previewPlayer.play()
                            isPreviewPlaying = true
                        }
                    },
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = if (isPreviewPlaying) Icons.Default.Stop else Icons.Default.PlayArrow,
                        contentDescription = null,
                        tint = SpotifyGreen
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(if (isPreviewPlaying) "Стоп" else "Прослушать", color = SpotifyTextPrimary)
                }
                Button(
                    enabled = !isSaving,
                    onClick = {
                        runCatching { previewPlayer.pause() }
                        isPreviewPlaying = false
                        isSaving = true
                        scope.launch {
                            val res = trimAudioToRingtones(
                                context = context,
                                track = track,
                                startMs = range.start.toLong(),
                                endMs = range.endInclusive.toLong()
                            )
                            isSaving = false
                            res.onSuccess { msg ->
                                onResultMessage(msg)
                                onDismiss()
                            }.onFailure { err ->
                                onResultMessage("Не удалось обрезать: ${err.localizedMessage ?: "формат не поддерживается"}")
                            }
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = SpotifyGreen, contentColor = Color.Black),
                    modifier = Modifier.weight(1f)
                ) {
                    Text(if (isSaving) "Сохранение..." else "В рингтоны", fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

private suspend fun trimAudioToRingtones(
    context: Context,
    track: TrackEntity,
    startMs: Long,
    endMs: Long
): Result<String> = withContext(Dispatchers.IO) {
    runCatching {
        val tempOut = File(context.cacheDir, "ring_${System.currentTimeMillis()}.m4a")
        val extractor = MediaExtractor()
        var muxer: MediaMuxer? = null
        try {
            val uri = Uri.parse(track.uri)
            if (uri.scheme == "file" && !uri.path.isNullOrBlank()) {
                extractor.setDataSource(uri.path!!)
            } else {
                extractor.setDataSource(context, uri, null)
            }

            var audioIdx = -1
            var format: MediaFormat? = null
            for (i in 0 until extractor.trackCount) {
                val f = extractor.getTrackFormat(i)
                val mime = f.getString(MediaFormat.KEY_MIME).orEmpty()
                if (mime.startsWith("audio/")) {
                    audioIdx = i
                    format = f
                    break
                }
            }
            require(audioIdx >= 0 && format != null) { "Аудиодорожка не найдена" }

            extractor.selectTrack(audioIdx)
            val startUs = startMs * 1000L
            val endUs = endMs * 1000L
            extractor.seekTo(startUs, MediaExtractor.SEEK_TO_CLOSEST_SYNC)

            muxer = MediaMuxer(tempOut.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            val outTrackIdx = muxer.addTrack(format)
            muxer.start()

            val buffer = ByteBuffer.allocate(512 * 1024)
            val info = android.media.MediaCodec.BufferInfo()
            while (true) {
                val sampleSize = extractor.readSampleData(buffer, 0)
                if (sampleSize < 0) break
                val sampleTime = extractor.sampleTime
                if (sampleTime > endUs) break
                info.offset = 0
                info.size = sampleSize
                info.presentationTimeUs = (sampleTime - startUs).coerceAtLeast(0L)
                info.flags = extractor.sampleFlags
                muxer.writeSampleData(outTrackIdx, buffer, info)
                extractor.advance()
            }
            muxer.stop()
        } finally {
            runCatching { muxer?.release() }
            runCatching { extractor.release() }
        }

        require(tempOut.exists() && tempOut.length() > 1024) { "Пустой фрагмент" }

        val cleanName = "${track.artist} - ${track.title} (Ringtone)"
            .replace(Regex("[\\\\/:*?\"<>|]"), "_")
            .take(60)
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, "$cleanName.m4a")
            put(MediaStore.MediaColumns.MIME_TYPE, "audio/mp4")
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_RINGTONES)
            }
            put(MediaStore.Audio.Media.IS_RINGTONE, true)
            put(MediaStore.Audio.Media.IS_ALARM, true)
        }
        val uri = context.contentResolver.insert(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, values)
            ?: error("MediaStore отказал в записи")
        context.contentResolver.openOutputStream(uri)?.use { out ->
            tempOut.inputStream().use { inp -> inp.copyTo(out) }
        }
        tempOut.delete()
        runCatching {
            if (android.provider.Settings.System.canWrite(context)) {
                RingtoneManager.setActualDefaultRingtoneUri(context, RingtoneManager.TYPE_RINGTONE, uri)
            }
        }
        "Сохранено в Ringtones: $cleanName.m4a"
    }
}
