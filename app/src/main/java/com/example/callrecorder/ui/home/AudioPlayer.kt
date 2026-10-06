package com.example.callrecorder.ui.home

import android.media.MediaPlayer
import com.example.callrecorder.data.Recording
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/** Thin MediaPlayer wrapper exposing play/pause/seek state as a StateFlow. Main thread only. */
class AudioPlayer(private val scope: CoroutineScope) {

    data class State(
        val loadedId: Long? = null,
        val isPlaying: Boolean = false,
        val positionMs: Int = 0,
        val durationMs: Int = 0,
        val error: String? = null,
    )

    private val _state = MutableStateFlow(State())
    val state: StateFlow<State> = _state.asStateFlow()

    private var player: MediaPlayer? = null
    private var ticker: Job? = null

    fun load(recording: Recording) {
        release()
        try {
            val mp = MediaPlayer()
            mp.setDataSource(recording.filePath)
            mp.prepare()
            mp.setOnCompletionListener {
                ticker?.cancel()
                _state.update { it.copy(isPlaying = false, positionMs = it.durationMs) }
            }
            player = mp
            _state.value = State(loadedId = recording.id, durationMs = mp.duration)
        } catch (e: Exception) {
            _state.value = State(loadedId = recording.id, error = "Can't play this file (${e.message ?: "unknown error"})")
        }
    }

    fun toggle() {
        val mp = player ?: return
        if (mp.isPlaying) {
            mp.pause()
            ticker?.cancel()
            _state.update { it.copy(isPlaying = false, positionMs = mp.currentPosition) }
        } else {
            mp.start()
            _state.update { it.copy(isPlaying = true) }
            ticker?.cancel()
            ticker = scope.launch {
                while (isActive) {
                    player?.let { p -> _state.update { it.copy(positionMs = p.currentPosition) } }
                    delay(200)
                }
            }
        }
    }

    fun seekTo(ms: Int) {
        val mp = player ?: return
        mp.seekTo(ms)
        _state.update { it.copy(positionMs = ms) }
    }

    fun release() {
        ticker?.cancel()
        ticker = null
        player?.release()
        player = null
        _state.value = State()
    }
}
