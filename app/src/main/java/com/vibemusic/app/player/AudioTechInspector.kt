package com.vibemusic.app.player

import android.content.Context
import android.media.MediaMetadataRetriever
import android.net.Uri
import com.vibemusic.app.data.local.TrackEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

data class AudioTechInfo(
    val formatLabel: String,
    val bitrateKbps: Int,
    val sampleRateHz: Int,
    val channels: Int,
    val fileSizeMb: Float,
    val mimeType: String,
    val filePath: String
) {
    val badgeText: String
        get() = buildString {
            append(formatLabel)
            if (bitrateKbps > 0) append(" • $bitrateKbps kbps")
            if (sampleRateHz > 0) {
                val khz = sampleRateHz / 1000f
                val formatted = if (sampleRateHz % 1000 == 0) "${sampleRateHz / 1000} kHz" else String.format("%.1f kHz", khz)
                append(" • $formatted")
            }
        }
}

object AudioTechInspector {

    suspend fun inspect(context: Context, track: TrackEntity): AudioTechInfo = withContext(Dispatchers.IO) {
        if (track.id <= 0L && track.filePath.isBlank()) {
            return@withContext AudioTechInfo(
                formatLabel = "ПОТОК",
                bitrateKbps = 0,
                sampleRateHz = 0,
                channels = 2,
                fileSizeMb = 0f,
                mimeType = "audio/stream",
                filePath = track.uri
            )
        }

        val file = track.filePath.takeIf { it.isNotBlank() }?.let(::File)
        val ext = file?.extension?.uppercase()?.takeIf { it.isNotBlank() } ?: "AUDIO"
        val sizeMb = if (file != null && file.exists()) file.length() / (1024f * 1024f) else 0f

        var bitrateKbps = 0
        var sampleRateHz = 0
        var channels = 2
        var mimeType = ""

        val mmr = MediaMetadataRetriever()
        try {
            val loaded = runCatching {
                if (file != null && file.exists()) {
                    mmr.setDataSource(file.absolutePath)
                } else {
                    mmr.setDataSource(context, Uri.parse(track.uri))
                }
                true
            }.getOrDefault(false)

            if (loaded) {
                bitrateKbps = (mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_BITRATE)?.toIntOrNull() ?: 0) / 1000
                sampleRateHz = mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_SAMPLERATE)?.toIntOrNull() ?: 0
                mimeType = mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_MIMETYPE).orEmpty()
                val ch = mmr.extractMetadata(34)?.toIntOrNull() // METADATA_KEY_NUM_TRACKS / channels fallback
                if (ch != null && ch in 1..8) channels = ch
            }
        } finally {
            runCatching { mmr.release() }
        }

        if (bitrateKbps == 0 && sizeMb > 0f && track.durationMs > 1000L) {
            val bits = (file?.length() ?: 0L) * 8L
            bitrateKbps = ((bits / (track.durationMs / 1000.0)) / 1000.0).toInt().coerceIn(32, 3000)
        }

        val formatLabel = when {
            ext != "AUDIO" -> ext
            mimeType.contains("flac", true) -> "FLAC"
            mimeType.contains("mp4", true) || mimeType.contains("m4a", true) -> "M4A"
            mimeType.contains("mpeg", true) -> "MP3"
            mimeType.contains("ogg", true) || mimeType.contains("opus", true) -> "OPUS"
            else -> "AUDIO"
        }

        AudioTechInfo(
            formatLabel = formatLabel,
            bitrateKbps = bitrateKbps,
            sampleRateHz = sampleRateHz,
            channels = channels,
            fileSizeMb = sizeMb,
            mimeType = mimeType.ifBlank { "audio/${formatLabel.lowercase()}" },
            filePath = track.filePath.ifBlank { track.uri }
        )
    }
}
