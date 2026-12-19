package com.vibemusic.app.player

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.media.audiofx.Visualizer
import androidx.core.content.ContextCompat
import androidx.media3.common.C
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

object AudioVisualizerEngine {
    const val BAR_COUNT = 24
    private const val FFT_SIZE = 256

    private val _bars = MutableStateFlow(FloatArray(BAR_COUNT) { 0.08f })
    val bars: StateFlow<FloatArray> = _bars.asStateFlow()

    @Volatile
    var isActiveVisualizer: Boolean = false
        private set

    @Volatile
    private var lastLivePcmMs: Long = 0L

    @Volatile
    private var lastEmitMs: Long = 0L

    private val smoothed = FloatArray(BAR_COUNT) { 0.08f }
    private val re = DoubleArray(FFT_SIZE)
    private val im = DoubleArray(FFT_SIZE)
    private val hann = DoubleArray(FFT_SIZE) { i ->
        0.5 * (1.0 - cos(2.0 * PI * i / (FFT_SIZE - 1)))
    }

    private var visualizer: Visualizer? = null
    private var simJob: Job? = null
    private var lastSessionId: Int = 0

    fun feedPcmBuffer(
        buffer: ByteBuffer,
        sampleRateHz: Int,
        channelCount: Int,
        encoding: Int
    ) {
        if (!isActiveVisualizer) return
        if (encoding != C.ENCODING_PCM_16BIT || channelCount <= 0 || sampleRateHz <= 0) return
        val now = System.currentTimeMillis()
        if (now - lastEmitMs < 32L) return
        lastEmitMs = now

        val dup = buffer.duplicate().order(ByteOrder.LITTLE_ENDIAN)
        val totalShorts = dup.remaining() / 2
        val framesAvailable = totalShorts / channelCount
        if (framesAvailable < 32) return

        val step = (framesAvailable / FFT_SIZE).coerceAtLeast(1)
        for (i in 0 until FFT_SIZE) {
            val frameIdx = i * step
            var sampleNorm = 0.0
            if (frameIdx < framesAvailable) {
                val baseShortIdx = frameIdx * channelCount
                var sum = 0.0
                for (ch in 0 until channelCount) {
                    val bytePos = (baseShortIdx + ch) * 2
                    if (bytePos + 1 < dup.limit()) {
                        sum += dup.getShort(bytePos).toDouble() / 32768.0
                    }
                }
                sampleNorm = sum / channelCount
            }
            re[i] = sampleNorm * hann[i]
            im[i] = 0.0
        }

        fftRadix2(re, im)

        val nyquist = sampleRateHz / 2.0
        val hzPerBin = nyquist / (FFT_SIZE / 2.0)

        synchronized(smoothed) {
            for (band in 0 until BAR_COUNT) {
                val fLow = 50.0 * (8000.0 / 50.0).pow(band.toDouble() / BAR_COUNT)
                val fHigh = 50.0 * (8000.0 / 50.0).pow((band + 1).toDouble() / BAR_COUNT)
                val bStart = (fLow / hzPerBin).toInt().coerceIn(1, (FFT_SIZE / 2) - 1)
                val bEnd = (fHigh / hzPerBin).toInt().coerceIn(bStart, (FFT_SIZE / 2) - 1)

                var peak = 0.0
                for (b in bStart..bEnd) {
                    val mag = hypot(re[b], im[b]) / (FFT_SIZE * 0.25)
                    if (mag > peak) peak = mag
                }

                // Voice presence boost (300 Hz – 3500 Hz) + gentle treble clarity
                val freqMid = (fLow + fHigh) * 0.5
                val boost = when {
                    freqMid in 300.0..3500.0 -> 2.1
                    freqMid > 3500.0 -> 2.4
                    else -> 1.45
                }
                val scaled = sqrt((peak * boost).coerceIn(0.0, 1.0)).toFloat().coerceIn(0.06f, 1.0f)
                val prev = smoothed[band]
                smoothed[band] = if (scaled > prev) {
                    prev * 0.26f + scaled * 0.74f
                } else {
                    prev * 0.70f + scaled * 0.30f
                }
            }
            _bars.value = smoothed.copyOf()
        }
        lastLivePcmMs = now
    }

    private fun fftRadix2(real: DoubleArray, imag: DoubleArray) {
        val n = real.size
        var j = 0
        for (i in 1 until n) {
            var bit = n shr 1
            while (j and bit != 0) {
                j = j xor bit
                bit = bit shr 1
            }
            j = j xor bit
            if (i < j) {
                val tr = real[i]; real[i] = real[j]; real[j] = tr
                val ti = imag[i]; imag[i] = imag[j]; imag[j] = ti
            }
        }
        var len = 2
        while (len <= n) {
            val ang = -2.0 * PI / len
            val wlenRe = cos(ang)
            val wlenIm = sin(ang)
            var i = 0
            while (i < n) {
                var wRe = 1.0
                var wIm = 0.0
                for (k in 0 until (len / 2)) {
                    val uRe = real[i + k]
                    val uIm = imag[i + k]
                    val vRe = real[i + k + len / 2] * wRe - imag[i + k + len / 2] * wIm
                    val vIm = real[i + k + len / 2] * wIm + imag[i + k + len / 2] * wRe
                    real[i + k] = uRe + vRe
                    imag[i + k] = uIm + vIm
                    real[i + k + len / 2] = uRe - vRe
                    imag[i + k + len / 2] = uIm - vIm
                    val nextWRe = wRe * wlenRe - wIm * wlenIm
                    wIm = wRe * wlenIm + wIm * wlenRe
                    wRe = nextWRe
                }
                i += len
            }
            len = len shl 1
        }
    }

    fun bind(
        context: Context,
        scope: CoroutineScope,
        audioSessionId: Int,
        isPlaying: Boolean,
        enabled: Boolean,
        waveformProvider: () -> List<Float>,
        progressFractionProvider: () -> Float
    ) {
        isActiveVisualizer = enabled && isPlaying
        if (!isActiveVisualizer) {
            releaseVisualizer()
            simJob?.cancel()
            synchronized(smoothed) {
                for (i in smoothed.indices) smoothed[i] = 0.06f
            }
            _bars.value = FloatArray(BAR_COUNT) { 0.06f }
            return
        }

        val hasRecordPerm = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED

        if (hasRecordPerm && audioSessionId > 0) {
            val attached = attachRealVisualizer(audioSessionId)
            if (attached) {
                simJob?.cancel()
                return
            }
        }

        releaseVisualizer()
        if (simJob?.isActive == true) return
        simJob = scope.launch(Dispatchers.Default) {
            var tick = 0
            while (isActiveVisualizer) {
                // Only run waveform fallback if live PCM TeeAudioProcessor hasn't fired recently
                if (System.currentTimeMillis() - lastLivePcmMs > 600L) {
                    val wf = waveformProvider()
                    val frac = progressFractionProvider().coerceIn(0f, 1f)
                    val wfIdx = (frac * (wf.size - 1).coerceAtLeast(1)).toInt()
                    val localEnergy = wf.getOrElse(wfIdx) { 0.65f }
                    val nextBars = FloatArray(BAR_COUNT) { i ->
                        val wave = abs(sin(tick * 0.28 + i * 0.48)).toFloat()
                        val beat = abs(sin(tick * 0.16 + i * 0.22)).toFloat()
                        (0.14f + 0.62f * localEnergy * wave + 0.24f * beat).coerceIn(0.08f, 1.0f)
                    }
                    _bars.value = nextBars
                }
                tick++
                delay(70L)
            }
        }
    }

    private fun attachRealVisualizer(audioSessionId: Int): Boolean {
        if (visualizer != null && lastSessionId == audioSessionId) return true
        releaseVisualizer()
        return runCatching {
            val vis = Visualizer(audioSessionId).apply {
                captureSize = Visualizer.getCaptureSizeRange()[1].coerceAtMost(256)
                setDataCaptureListener(object : Visualizer.OnDataCaptureListener {
                    override fun onWaveFormDataCapture(v: Visualizer?, waveform: ByteArray?, samplingRate: Int) = Unit

                    override fun onFftDataCapture(v: Visualizer?, fft: ByteArray?, samplingRate: Int) {
                        if (fft == null || fft.size < 4) return
                        val out = FloatArray(BAR_COUNT)
                        val bins = (fft.size / 2).coerceAtLeast(BAR_COUNT)
                        val step = (bins / BAR_COUNT).coerceAtLeast(1)
                        for (i in 0 until BAR_COUNT) {
                            val idx = (i * step * 2).coerceIn(0, fft.size - 2)
                            val reVal = fft[idx].toFloat()
                            val imVal = fft[idx + 1].toFloat()
                            val mag = hypot(reVal.toDouble(), imVal.toDouble()).toFloat() / 64f
                            out[i] = mag.coerceIn(0.08f, 1.0f)
                        }
                        _bars.value = out
                    }
                }, Visualizer.getMaxCaptureRate() / 2, false, true)
                enabled = true
            }
            visualizer = vis
            lastSessionId = audioSessionId
            true
        }.getOrDefault(false)
    }

    fun releaseVisualizer() {
        runCatching {
            visualizer?.enabled = false
            visualizer?.release()
        }
        visualizer = null
        lastSessionId = 0
    }
}
