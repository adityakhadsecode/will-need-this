package com.willneedthis.app.core.audio

import android.content.Context
import android.net.Uri
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

/**
 * One app-wide player for voice notes and saved audio, so starting a clip anywhere stops
 * the previous one. All calls must come from the main thread (ExoPlayer's requirement).
 */
@Singleton
class VoicePlayer @Inject constructor(@ApplicationContext private val context: Context) {

    data class State(
        val key: String? = null,
        val isPlaying: Boolean = false,
        val positionMs: Long = 0,
        val durationMs: Long = 0,
    ) {
        val progress: Float get() = if (durationMs > 0) (positionMs.toFloat() / durationMs).coerceIn(0f, 1f) else 0f
    }

    private val _state = MutableStateFlow(State())
    val state: StateFlow<State> = _state.asStateFlow()

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var player: ExoPlayer? = null
    private var ticker: Job? = null

    fun toggle(key: String, path: String) {
        val p = ensurePlayer()
        if (_state.value.key == key) {
            if (p.isPlaying) {
                p.pause()
            } else {
                if (p.playbackState == Player.STATE_ENDED) p.seekTo(0)
                p.play()
            }
            return
        }
        p.setMediaItem(MediaItem.fromUri(Uri.fromFile(File(path))))
        p.prepare()
        p.play()
        _state.value = State(key = key, isPlaying = true)
    }

    fun seekTo(key: String, path: String, fraction: Float) {
        if (_state.value.key != key) toggle(key, path)
        val p = player ?: return
        val duration = p.duration.takeIf { it > 0 } ?: _state.value.durationMs
        if (duration > 0) {
            p.seekTo((duration * fraction.coerceIn(0f, 1f)).toLong())
            publish()
        }
    }

    fun stop() {
        player?.stop()
        ticker?.cancel()
        _state.value = State()
    }

    fun release() {
        stop()
        player?.release()
        player = null
    }

    private fun ensurePlayer(): ExoPlayer = player ?: ExoPlayer.Builder(context)
        .setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(C.USAGE_MEDIA)
                .setContentType(C.AUDIO_CONTENT_TYPE_SPEECH)
                .build(),
            true,
        )
        .setHandleAudioBecomingNoisy(true)
        .build()
        .also { created ->
            created.addListener(object : Player.Listener {
                override fun onIsPlayingChanged(isPlaying: Boolean) {
                    publish()
                    if (isPlaying) startTicker() else ticker?.cancel()
                }

                override fun onPlaybackStateChanged(playbackState: Int) {
                    if (playbackState == Player.STATE_ENDED) {
                        _state.update { it.copy(isPlaying = false, positionMs = it.durationMs) }
                    } else {
                        publish()
                    }
                }
            })
            player = created
        }

    private fun startTicker() {
        ticker?.cancel()
        ticker = scope.launch {
            while (isActive) {
                publish()
                delay(50)
            }
        }
    }

    private fun publish() {
        val p = player ?: return
        _state.update {
            it.copy(
                isPlaying = p.isPlaying,
                positionMs = p.currentPosition.coerceAtLeast(0),
                durationMs = p.duration.takeIf { d -> d > 0 } ?: it.durationMs,
            )
        }
    }
}
