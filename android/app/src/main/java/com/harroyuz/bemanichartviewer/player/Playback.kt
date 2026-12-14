package com.harroyuz.bemanichartviewer.player

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaDataSource
import android.media.MediaPlayer
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.edit
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.harroyuz.bemanichartviewer.data.Music
import com.harroyuz.bemanichartviewer.data.AudioFiles
import com.harroyuz.bemanichartviewer.data.audioId
import com.harroyuz.bemanichartviewer.data.musicUrl
import com.harroyuz.bemanichartviewer.data.preferenceKey
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.isActive
import kotlin.math.roundToLong

/** Android's Ogg extractor needs random access for accurate Opus seeks. Never write audio to disk. */
internal class AudioBuffer(private val bytes: ByteArray) : MediaDataSource() {
    override fun getSize() = bytes.size.toLong()
    override fun readAt(position: Long, buffer: ByteArray, offset: Int, size: Int): Int {
        if (size == 0) return 0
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

internal fun chartPosition(audioMs: Int, start: Double, delayMs: Int) = start + (audioMs + delayMs) / 1000.0

internal fun Music.Excerpt.entry(position: Double, delayMs: Int): Double {
    val current = musicPosition(position, startMs / 1000.0, delayMs)
    return if (current in 0L until lengthMs.toLong()) position
    else ((startMs + delayMs) / 1000.0 - .6).coerceAtLeast(0.0)
}

internal fun timingKey(songKey: String, music: Music?): String {
    val id = when (music) {
        is Music.Recording -> music.id.toString()
        is Music.Link -> audioId(music.url) + if (music.backing) "-backing" else "-mix"
        is Music.Excerpt -> music.file
        is Music.Ensemble -> music.id
        is Music.Instrument -> music.style.code
        null -> "silent"
    }
    return "$songKey-${music?.preferenceKey}-$id"
}

/** One clock for all four games. All positions, including DDR stops, are in chart seconds. */
internal class Transport(
    context: Context, val start: Double, val duration: Double, val choices: List<Music>,
    initialPosition: Double = start, val songKey: String,
) {
    val loop = Practice()
    private val prefs = context.getSharedPreferences("music-trim", 0)
    private val links = context.getSharedPreferences("music-sources", 0)
    private fun custom(url: String, backing: Boolean, adjustment: Int): Music.Link {
        val keys = choices.filterIsInstance<Music.Instrument>().firstOrNull()
        val ensemble = choices.filterIsInstance<Music.Ensemble>().firstOrNull()
        return Music.Link(url, backing && keys != null, keys?.startMs ?: 0, keys?.id,
            if (ensemble == null) keys?.style else null, adjustment.coerceIn(-10000, 10000))
    }
    var link by mutableStateOf(links.getString("url-$songKey", null)?.let(::musicUrl)?.let {
        custom(it, links.getBoolean("backing-$songKey", false), links.getInt("adjust-$songKey", 0))
    })
        private set
    var music by mutableStateOf<Music?>(
        (choices + listOfNotNull(link)).firstOrNull { it.preferenceKey == links.getString("source-$songKey", null) }
            ?: choices.firstOrNull() ?: link
    )
        private set
    var showSources by mutableStateOf(false)
    var showTiming by mutableStateOf(false)
    var calibration by mutableIntStateOf(0)
        private set
    var percent by mutableIntStateOf(-1)
        private set
    var originMs by mutableIntStateOf(music?.startMs ?: 0)
        private set
    var confident by mutableStateOf(true)
        private set
    fun sourceDialog() {
        pause()
        showSources = true
    }
    fun saveLink(url: String, backing: Boolean, adjustment: Int) {
        val parsed = musicUrl(url) ?: return
        link?.url?.takeIf { it != parsed }?.let(AudioFiles::forget)
        link = custom(parsed, backing, adjustment)
        links.edit {
            putString("url-$songKey", parsed)
            putBoolean("backing-$songKey", backing)
            putInt("adjust-$songKey", adjustment)
        }
        select(link)
    }
    fun removeLink() {
        if (music == link) select(choices.firstOrNull(), prepare = false)
        link?.url?.let(AudioFiles::forget)
        link = null
        links.edit {
            remove("url-$songKey")
            remove("backing-$songKey")
            remove("adjust-$songKey")
        }
        showSources = false
    }
    fun select(next: Music?, prepare: Boolean = true) {
        showSources = false
        if (music != next) {
            enabled = false
            release()
            failed = false
            music = next
            trim = prefs.getInt(trimKey, 0).coerceIn(-10000, 10000)
            links.edit { putString("source-$songKey", next?.preferenceKey) }
        }
        if (prepare && next != null && !enabled) toggleMusic()
    }
    fun progress(cue: Music, value: Int) {
        if (enabled && music == cue) percent = value
    }
    private val trimKey get() = timingKey(songKey, music)
    fun savedStart() = prefs.getInt("origin-$trimKey", Int.MIN_VALUE).takeUnless { it == Int.MIN_VALUE }
    var trim by mutableIntStateOf(prefs.getInt(trimKey, 0).coerceIn(-10000, 10000))
        private set
    var position by mutableDoubleStateOf(initialPosition.coerceIn(start, duration))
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
    private var previewReturn: Double? = null
    val previewing get() = previewReturn != null

    private fun saveOrigin() {
        val cue = music
        if (cue is Music.Recording || cue is Music.Link && !cue.backing) {
            val base = originMs - ((cue as? Music.Link)?.adjustmentMs ?: 0)
            prefs.edit { putInt("origin-$trimKey", base) }
        }
    }

    fun adjust(ms: Int) {
        val next = ms.coerceIn(-10000, 10000)
        if (next == trim) return
        // Re-seek the same chart time without requiring another tap on Play.
        if (playing) rewind(position)
        trim = next
        if (ready) saveOrigin()
        prefs.edit { putInt(trimKey, trim) }
    }

    fun measureAgain() {
        release()
        prefs.edit { remove("origin-$trimKey") }
        percent = -1
        calibration++
    }

    /** IIDX previews speed/lane settings from the beginning without playing music or changing the loop. */
    fun preview(value: Boolean) {
        if (previewing == value) return
        pause()
        if (value) {
            previewReturn = position
            position = start
            playing = true
        } else {
            position = requireNotNull(previewReturn)
            previewReturn = null
        }
    }

    fun toggleMusic(delayMs: Int = trim) {
        val cue = music ?: return
        if (previewing) return
        val resume = playing
        percent = -1
        failed = false
        enabled = !enabled
        if (!enabled) release()
        else if (cue is Music.Excerpt && loop.region.a == null) seek(cue.entry(position, delayMs))
        playing = resume
    }

    fun attach(cue: Music, readyAudio: ReadyAudio) {
        val source = readyAudio.data
        if (!enabled || cue != music) { source.close(); return }
        originMs = readyAudio.originMs
        confident = readyAudio.confident
        if (confident) saveOrigin()
        val p = MediaPlayer()
        player = p
        p.setAudioAttributes(attrs)
        p.setDataSource(source)
        p.setOnErrorListener { current, _, _ ->
            if (current === player) fail()
            true
        }
        p.setOnPreparedListener {
            if (it === player) {
                ready = true
                if (playing && !previewing && !requestFocus()) fail()
            }
        }
        p.setOnCompletionListener { if (it === player && started) ended = true }
        p.setOnSeekCompleteListener {
            if (it === player && seeking) {
                seeking = false
                if (playing && !previewing) {
                    try {
                        it.start()
                        started = true
                    } catch (_: IllegalStateException) {
                        fail()
                    }
                }
            }
        }
        p.prepareAsync()
    }

    fun fail() {
        val keepReading = playing && !previewing
        when (val source = music) {
            is Music.Link -> AudioFiles.forget(source.url)
            is Music.Recording -> AudioFiles.forget(source.url)
            else -> Unit
        }
        failed = true
        enabled = false
        release()
        playing = keepReading
    }

    private fun requestFocus(): Boolean {
        if (!focused) focused = audio.requestAudioFocus(focus) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
        return focused
    }

    fun toggle() {
        if (playing) return pause()
        // While a remote track buffers, silent chart playback can already begin.
        // The prepared listener acquires focus, then advance() seeks to the current chart time.
        if (position >= duration) position = start
        if (ready && !previewing && !requestFocus()) fail()
        playing = true
    }

    fun seek(value: Double) {
        pause()
        position = value.coerceIn(start, duration)
    }

    fun rewind(target: Double) {
        if (started) runCatching { player?.pause() }
        started = false
        seeking = false
        ended = false
        position = target.coerceIn(start, duration)
    }

    fun pause() {
        playing = false
        rewind(position)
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
        val origin = originMs / 1000.0
        val desired = musicPosition(position, origin, delayMs)
        val next = when {
            previewing || !ready || p == null || desired < 0 || ended -> position + delta
            seeking -> position
            !started && desired >= p.duration -> position + delta
            !started -> {
                seeking = true
                p.seekTo(desired, MediaPlayer.SEEK_CLOSEST)
                position
            }
            // Let the audio clock drive the chart. Never integrate time spent buffering.
            else -> chartPosition(p.currentPosition, origin, delayMs)
        }
        if (!previewing) loop.region.restartAt(next)?.let { rewind(it); return }
        position = next.coerceIn(start, duration)
        if (position >= duration) pause()
    }
}

@Composable
internal fun rememberTransport(
    chart: Any, duration: Double, choices: List<Music>, songKey: String, start: Double = 0.0,
    initialPosition: Double = start, delayMs: Int? = null, title: String, notes: () -> IntArray,
): Transport {
    val context = LocalContext.current
    val transport = remember(chart, choices, context, songKey) {
        Transport(context, start, duration, choices, initialPosition, songKey)
    }
    val music = transport.music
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
    LaunchedEffect(transport, transport.enabled, music, transport.calibration) {
        if (transport.enabled && music != null) {
            try {
                AudioFiles.rememberTitle(songKey, title)
                if (music is Music.Ensemble) AudioFiles.rememberTitle("GTDR-${music.id}", title)
                val loaded = music.openAudio(songKey, transport.savedStart(), notes) { transport.progress(music, it) }
                transport.attach(music, loaded)
            } catch (e: CancellationException) {
                // A decoder timeout should allow retry, leaving a chart must simply cancel the work.
                currentCoroutineContext().ensureActive()
                transport.fail()
            } catch (e: Exception) {
                currentCoroutineContext().ensureActive()
                if (com.harroyuz.bemanichartviewer.BuildConfig.DEBUG) {
                    android.util.Log.w("ChartMusic", "Audio unavailable: ${e.javaClass.simpleName} at ${e.stackTrace.firstOrNull()}")
                }
                transport.fail()
            }
        }
    }
    val delay = (delayMs ?: 0) + transport.trim
    LaunchedEffect(transport, transport.playing, delay) {
        if (!transport.playing) return@LaunchedEffect
        var last = withFrameNanos { it }
        while (isActive && transport.playing) {
            val now = withFrameNanos { it }
            try {
                transport.advance(((now - last) / 1e9).coerceIn(0.0, .25), delay)
            } catch (_: IllegalStateException) {
                transport.fail()
            }
            last = now
        }
    }
    if (transport.showSources) MusicSources(transport)
    if (transport.showTiming) MusicTiming(transport, title, delayMs ?: 0)
    return transport
}
