package com.vibemusic.app.player

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class SleepTimerState(
    val isActive: Boolean = false,
    val remainingSeconds: Long = 0L,
    val stopAtEndOfTrack: Boolean = false
)

class SleepTimerManager(
    private val scope: CoroutineScope,
    private val onVolumeFactor: (Float) -> Unit = {},
    private val dispatcher: CoroutineDispatcher = Dispatchers.Main,
    private val delayFn: suspend (Long) -> Unit = { delay(it) },
    private val onTimerFinished: () -> Unit
) {
    private var timerJob: Job? = null

    private val _state = MutableStateFlow(SleepTimerState())
    val state: StateFlow<SleepTimerState> = _state.asStateFlow()

    fun startTimerMinutes(minutes: Int) {
        cancel()
        if (minutes <= 0) return
        val totalSeconds = minutes * 60L
        _state.value = SleepTimerState(isActive = true, remainingSeconds = totalSeconds)
        timerJob = scope.launch(dispatcher) {
            var left = totalSeconds
            while (left > 0) {
                delayFn(1000L)
                left--
                _state.value = SleepTimerState(isActive = true, remainingSeconds = left)
                if (left in 1L..15L) {
                    onVolumeFactor((left / 15f).coerceIn(0.05f, 1.0f))
                } else if (left > 15L) {
                    onVolumeFactor(1.0f)
                }
            }
            _state.value = SleepTimerState()
            onTimerFinished()
            onVolumeFactor(1.0f)
        }
    }

    fun setStopAtEndOfTrack() {
        cancel()
        _state.value = SleepTimerState(isActive = true, stopAtEndOfTrack = true)
    }

    fun onTrackEndedIfNeeded(): Boolean {
        if (_state.value.isActive && _state.value.stopAtEndOfTrack) {
            _state.value = SleepTimerState()
            onTimerFinished()
            onVolumeFactor(1.0f)
            return true
        }
        return false
    }

    fun cancel() {
        timerJob?.cancel()
        timerJob = null
        _state.value = SleepTimerState()
        onVolumeFactor(1.0f)
    }
}
