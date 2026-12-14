package com.harroyuz.bemanichartviewer.player

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaDataSource
import android.media.MediaPlayer
import androidx.compose.runtime.*
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.harroyuz.bemanichartviewer.data.LibraryStore
import com.harroyuz.bemanichartviewer.data.Sequence
import com.harroyuz.bemanichartviewer.data.Sheet
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.isActive
import kotlin.math.roundToLong

/** Android's Ogg extractor needs random access for accurate Opus seeks. Never write audio to disk. */
internal class AudioBuffer(private val bytes: ByteArray) : MediaDataSource() {
    override fun getSize() = bytes.size.toLong()
    override fun readAt(position: Long, buffer: ByteArray, offset: Int, size: Int): Int {
        if (position < 0 || position >= bytes.size) return -1
        val from = position.toInt()
        val count = minOf(size, bytes.size - from)
        bytes.copyInto(buffer, offset, from, from + count)
        return count
    }
    override fun close() = Unit
}

internal fun musicPosition(chartSeconds: Double, start: Double, delayMs: Int) =
    ((chartSeconds - start) * 1000).roundToLong() - delayMs

internal class Transport(context: Context, val score: Sequence) {
    val loop = Practice()
    var position by mutableDoubleStateOf(0.0)
        private set
    var playing by mutableStateOf(false)
        private set
    var enabled by mutableStateOf(false)
        private set
    var ready by mutableStateOf(false)
        private set
    var failed by mutableStateOf(false)
        private set
    private val audio = context.getSystemService(AudioManager::class.java)
    private val attrs = AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA)
        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build()
    private val focus = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
        .setAudioAttributes(attrs).setOnAudioFocusChangeListener { if (it < 0) pause() }.build()
    private var player: MediaPlayer? = null
    private var seeking = false
    private var started = false
    private var ended = false
    private var focused = false

    fun toggleMusic() {
        pause()
        failed = false
        enabled = !enabled
        if (!enabled) release()
    }

    fun attach(bytes: ByteArray) {
        val p = MediaPlayer()
        player = p
        p.setAudioAttributes(attrs)
        p.setDataSource(AudioBuffer(bytes))
        p.setOnErrorListener { current, _, _ ->
            if (current === player) fail()
            true
        }
        p.setOnPreparedListener { if (it === player) ready = true }
        p.setOnCompletionListener { if (it === player && started) ended = true }
        p.setOnSeekCompleteListener {
            if (it === player && seeking) {
                seeking = false
                if (playing) {
                    started = true
                    it.start()
                }
            }
        }
        p.prepareAsync()
    }

    fun fail() {
        failed = true
        enabled = false
        release()
    }

    fun toggle() {
        if (playing) return pause()
        if (enabled && !ready) return
        if (position >= score.duration) position = 0.0
        if (ready) {
            focused = audio.requestAudioFocus(focus) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
            if (!focused) fail()
        }
        playing = true
    }

    fun seek(value: Double) {
        pause()
        position = value.coerceIn(0.0, score.duration)
    }

    fun rewind(target: Double) {
        if (started) player?.pause()
        started = false
        seeking = false
        ended = false
        position = target
    }

    fun pause() {
        playing = false
        if (started) runCatching { player?.pause() }
        seeking = false
        started = false
        ended = false
        if (focused) audio.abandonAudioFocusRequest(focus)
        focused = false
    }

    fun release() {
        pause()
        ready = false
        val old = player
        player = null
        old?.release()
    }

    fun advance(delta: Double, delayMs: Int) {
        if (!playing) return
        val p = player
        val start = score.musicStart
        val desired = if (start == null) -1 else musicPosition(position, start, delayMs)
        val next = when {
            !ready || p == null || desired < 0 || ended -> position + delta
            seeking -> position
            !started && desired >= p.duration -> position + delta
            !started -> {
                seeking = true
                p.seekTo(desired, MediaPlayer.SEEK_CLOSEST)
                position
            }
            // Let the audio clock drive the chart. A seek never integrates the time spent buffering.
            else -> start!! + (p.currentPosition + delayMs) / 1000.0
        }
        loop.region.restartAt(next)?.let { rewind(it); return }
        position = next.coerceIn(0.0, score.duration)
        if (position >= score.duration) pause()
    }
}

@Composable
internal fun PlaybackEffects(transport: Transport, store: LibraryStore, songId: String, sheet: Sheet, delayMs: Int) {
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(transport, lifecycle) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_PAUSE) transport.pause()
        }
        lifecycle.addObserver(observer)
        onDispose {
            lifecycle.removeObserver(observer)
            transport.release()
        }
    }
    LaunchedEffect(transport.enabled) {
        if (transport.enabled) {
            try {
                transport.attach(store.audio(songId, sheet.style))
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                transport.fail()
            }
        }
    }
    LaunchedEffect(transport.playing, delayMs) {
        if (!transport.playing) return@LaunchedEffect
        var last = withFrameNanos { it }
        while (isActive && transport.playing) {
            val now = withFrameNanos { it }
            try {
                transport.advance((now - last) / 1e9, delayMs)
            } catch (_: IllegalStateException) {
                transport.fail()
            }
            last = now
        }
    }
}
