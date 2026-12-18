package com.vibemusic.app.player

import android.content.Context
import android.media.AudioFormat
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.nio.ByteOrder
import kotlin.math.abs
import kotlin.math.sin
import kotlin.math.sqrt

object WaveformExtractor {

    const val BUCKETS = 64

    suspend fun extractWaveform(context: Context, uriString: String, fallbackSeed: String): List<Float> =
        withContext(Dispatchers.IO) {
            val decoded = runCatching { extractPcmBuckets(context, uriString) }.getOrNull()
            if (decoded != null && decoded.size == BUCKETS) {
                decoded
            } else {
                deterministicWaveform(fallbackSeed)
            }
        }

    fun parseJson(json: String?): List<Float>? {
        if (json.isNullOrBlank()) return null
        return runCatching {
            val list = json.removeSurrounding("[", "]")
                .split(",")
                .mapNotNull { it.trim().toFloatOrNull()?.coerceIn(0.12f, 1.0f) }
            if (list.size == BUCKETS) list else null
        }.getOrNull()
    }

    fun toJson(bars: List<Float>): String =
        bars.joinToString(prefix = "[", postfix = "]", separator = ",") { String.format("%.3f", it) }

    fun deterministicWaveform(seed: String): List<Float> {
        val h = seed.hashCode()
        return List(BUCKETS) { i ->
            val phase = (i * 0.34) + ((h and 0xFF) / 40.0)
            val env = sin(i.toDouble() / BUCKETS * Math.PI) * 0.35 + 0.45
            val wave = abs(sin(phase) * 0.35 + sin(phase * 2.3 + 1.1) * 0.25)
            (env + wave).toFloat().coerceIn(0.16f, 1.0f)
        }
    }

    private fun extractPcmBuckets(context: Context, uriString: String): List<Float>? {
        if (uriString.startsWith("http", ignoreCase = true)) return null
        val extractor = MediaExtractor()
        var codec: MediaCodec? = null
        try {
            val uri = Uri.parse(uriString)
            if (uri.scheme == "file") {
                val path = uri.path ?: return null
                if (!File(path).exists()) return null
                extractor.setDataSource(path)
            } else {
                extractor.setDataSource(context, uri, null)
            }

            var audioTrack = -1
            var format: MediaFormat? = null
            for (i in 0 until extractor.trackCount) {
                val f = extractor.getTrackFormat(i)
                val mime = f.getString(MediaFormat.KEY_MIME).orEmpty()
                if (mime.startsWith("audio/")) {
                    audioTrack = i
                    format = f
                    break
                }
            }
            if (audioTrack < 0 || format == null) return null
            val mime = format.getString(MediaFormat.KEY_MIME) ?: return null
            val durationUs = if (format.containsKey(MediaFormat.KEY_DURATION)) {
                format.getLong(MediaFormat.KEY_DURATION)
            } else 0L
            if (durationUs <= 0L) return null

            extractor.selectTrack(audioTrack)
            codec = MediaCodec.createDecoderByType(mime)
            codec.configure(format, null, null, 0)
            codec.start()

            val buckets = FloatArray(BUCKETS) { 0f }
            val info = MediaCodec.BufferInfo()
            val stepUs = (durationUs / BUCKETS).coerceAtLeast(10_000L)

            // Fast seek-sampling across all 64 positions (~150-300ms total even on 5-min tracks)
            for (b in 0 until BUCKETS) {
                val targetUs = b * stepUs
                extractor.seekTo(targetUs, MediaExtractor.SEEK_TO_CLOSEST_SYNC)
                codec.flush()

                var maxAmp = 0.08f
                var decodedFrames = 0
                var loopGuard = 0
                while (decodedFrames < 2 && loopGuard < 14) {
                    loopGuard++
                    val inIdx = codec.dequeueInputBuffer(4000)
                    if (inIdx >= 0) {
                        val inBuf = codec.getInputBuffer(inIdx) ?: break
                        val size = extractor.readSampleData(inBuf, 0)
                        if (size < 0) {
                            codec.queueInputBuffer(inIdx, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                        } else {
                            codec.queueInputBuffer(inIdx, 0, size, extractor.sampleTime, 0)
                            extractor.advance()
                        }
                    }
                    val outIdx = codec.dequeueOutputBuffer(info, 4000)
                    if (outIdx >= 0) {
                        val outBuf = codec.getOutputBuffer(outIdx)
                        if (outBuf != null && info.size > 0) {
                            outBuf.position(info.offset)
                            outBuf.limit(info.offset + info.size)
                            val shortBuf = outBuf.order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()
                            var sumSq = 0.0
                            var count = 0
                            while (shortBuf.hasRemaining()) {
                                val s = shortBuf.get().toDouble() / 32768.0
                                sumSq += s * s
                                count++
                            }
                            if (count > 0) {
                                val rms = sqrt(sumSq / count).toFloat()
                                maxAmp = maxOf(maxAmp, (rms * 2.4f).coerceIn(0.12f, 1.0f))
                            }
                            decodedFrames++
                        }
                        codec.releaseOutputBuffer(outIdx, false)
                        if ((info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) break
                    }
                }
                buckets[b] = maxAmp
            }

            val peak = buckets.maxOrNull()?.coerceAtLeast(0.25f) ?: 1f
            return buckets.map { (it / peak).coerceIn(0.15f, 1.0f) }
        } finally {
            runCatching { codec?.stop() }
            runCatching { codec?.release() }
            runCatching { extractor.release() }
        }
    }
}
