package com.harroyuz.bemanichartviewer.player

import android.content.Context
import android.content.Intent
import android.net.Uri
import com.harroyuz.bemanichartviewer.data.VideoLinks
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaDataSource
import android.media.MediaPlayer
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.edit
import androidx.core.net.toUri
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.harroyuz.bemanichartviewer.data.Music
import com.harroyuz.bemanichartviewer.data.AudioFiles
import com.harroyuz.bemanichartviewer.data.audioId
import com.harroyuz.bemanichartviewer.data.musicUrl
import com.harroyuz.bemanichartviewer.data.focusCurrentInstrument
import com.harroyuz.bemanichartviewer.data.isMix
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

internal fun calibrationOrigin(chartSeconds: Double, videoMs: Int, delayMs: Int): Int =
    (chartSeconds * 1000).roundToLong().minus(videoMs.toLong()).minus(delayMs.toLong())
        .coerceIn(Int.MIN_VALUE.toLong() + 1, Int.MAX_VALUE.toLong()).toInt()

internal fun chartPosition(audioMs: Int, start: Double, delayMs: Int) = start + (audioMs + delayMs) / 1000.0

internal fun Music.Excerpt.entry(position: Double, delayMs: Int): Double {
    val current = musicPosition(position, startMs / 1000.0, delayMs)
    return if (current in 0L until lengthMs.toLong()) position
    else ((startMs + delayMs) / 1000.0 - .6).coerceAtLeast(0.0)
}

internal fun timingKey(songKey: String, music: Music?): String {
    val id = when (music) {
        is Music.Recording -> music.id.toString()
        is Music.CommunityTrack -> music.number.toString()
        is Music.Video -> music.id
        is Music.Link -> audioId(music.url) + if (music.backing) "-backing" else "-mix"
        is Music.Excerpt -> music.file
        is Music.Ensemble -> music.id
        is Music.Instrument -> music.style.code
        null -> "silent"
    }
    val scope = (music as? Music.Link)?.chartScope ?: songKey
    return "$scope-${music?.preferenceKey}-$id"
}

/** One clock for all four games. All positions, including DDR stops, are in chart seconds. */
internal class Transport(
    context: Context, val start: Double, val duration: Double, val choices: List<Music>,
    initialPosition: Double = start, val songKey: String, val title: String = "",
    val chartScope: String? = null, val artist: String = "",
) {
    private val prefs = context.getSharedPreferences("music-trim", 0)
    private val links = context.getSharedPreferences("music-sources", 0)
    private val selectionKey = "source-${chartScope ?: songKey}"
    private val songSelectionKey = "source-$songKey"
    private fun persistSelection(cue: Music?) {
        links.edit {
            if ((cue as? Music.Link)?.chartScope != null) {
                putString(selectionKey, cue?.preferenceKey)
            } else {
                putString(songSelectionKey, cue?.preferenceKey)
                // Current chart should follow the newest song-level choice unless its own
                // explicitly selected difficulty-specific file is restored.
                if (selectionKey != songSelectionKey) remove(selectionKey)
            }
        }
    }
    private fun custom(url: String, backing: Boolean, adjustment: Int): Music.Link =
        customAudioLink(url, backing, adjustment, choices)
    private val resolver = context.applicationContext.contentResolver
    private val legacyBacking = songKey.startsWith("GTDR-") && links.getBoolean("backing-$songKey", false)
    private val legacyLinkSelection = links.getString(songSelectionKey, null) == "link" && legacyBacking
    var bandEnsemble by mutableStateOf(links.getBoolean("band-ensemble-$songKey",
        links.getString(songSelectionKey, null) == "ensemble" ||
            (links.getString(songSelectionKey, null) == null && choices.firstOrNull() is Music.Ensemble)))
        private set
    var bandAccompaniment by mutableStateOf(links.getBoolean("band-accompaniment-$songKey", legacyBacking))
        private set
    var bandUrl by mutableStateOf(links.getString("band-url-$songKey", null)
        ?: links.getString("url-$songKey", null)?.takeIf { legacyBacking })
        private set
    var bandHistory by mutableStateOf(links.getStringSet("band-history-$songKey", emptySet()).orEmpty().toSet() + listOfNotNull(bandUrl))
        private set
    var bandOffset by mutableIntStateOf(links.getInt("band-adjust-$songKey",
        if (legacyBacking) links.getInt("adjust-$songKey", 0) else 0))
        private set
    val bandCue get() = bandAudioCue(choices, bandEnsemble, bandUrl?.takeIf { bandAccompaniment }, bandOffset)
    private val initialPreference get() =
        if (legacyLinkSelection && !links.contains("band-ensemble-$songKey") && bandCue is Music.Link) "band-backing"
        else links.getString(songSelectionKey, null)
    var recording by mutableStateOf(links.getString("video-$songKey", null)?.let(VideoLinks::parse))
        private set
    var link by mutableStateOf(links.getString("url-$songKey", null)?.let { value ->
        musicUrl(value) ?: value.takeIf { it.startsWith("content://") }
    }?.let {
        custom(it, false, links.getInt("adjust-$songKey", 0))
    })
        private set
    var chartLink by mutableStateOf(chartScope?.let { scope ->
        links.getString("chart-url-$scope", null)?.takeIf { it.startsWith("content://") }?.let {
            Music.Link(it, false, adjustmentMs = links.getInt("chart-adjust-$scope", 0), chartScope = scope)
        }
    })
        private set
    var music by mutableStateOf<Music?>(
        initialAudio(choices + listOfNotNull(bandCue as? Music.Link), recording, link, chartLink,
            links.getString(selectionKey, null), chartScope != null, initialPreference)
    )
        private set
    init {
        if (legacyBacking && !links.contains("band-ensemble-$songKey")) links.edit {
            putBoolean("band-ensemble-$songKey", bandEnsemble)
            putBoolean("band-accompaniment-$songKey", bandAccompaniment)
            putString("band-url-$songKey", bandUrl)
            putInt("band-adjust-$songKey", bandOffset)
            putStringSet("band-history-$songKey", bandHistory)
            if (legacyLinkSelection) putString(songSelectionKey, "band-backing")
        }
    }
    private val attempted = mutableSetOf<Music>()
    private var manualChoice = false
    private var interacted = false
    private var cached: List<Music>? = null
    val localOnly get() = cached != null

    /** Never initiate a remote request or move the playhead on entering a chart. */
    suspend fun enableCached() {
        val preferred = music?.takeIf { it == chartLink || links.getString(selectionKey, null) == it.preferenceKey || initialPreference == it.preferenceKey }
        val custom = link
        val candidates = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            cachedChoices(preferred, custom, listOfNotNull(chartLink) + choices, ::availableLocally)
        }
        if (interacted || enabled || previewing || candidates.isEmpty()) return
        cached = candidates
        changeCandidate(candidates.first())
        enabled = true
    }

    var showSources by mutableStateOf(false)
    var showTiming by mutableStateOf(false)
    var showVideoCalibration by mutableStateOf(false)
        private set
    private var videoDocumentMime: Pair<String, Boolean>? = null
    val videoCalibrationAvailable: Boolean
        get() = when (val cue = music) {
            is Music.Video -> true
            is Music.Link -> !cue.backing && cue.url.startsWith("content://") &&
                (videoDocumentMime?.takeIf { it.first == cue.url }?.second
                    ?: runCatching { resolver.getType(cue.url.toUri())?.startsWith("video/") == true }
                        .getOrDefault(false).also { videoDocumentMime = cue.url to it })
            else -> false
        }

    fun openVideoCalibration() {
        if (!videoCalibrationAvailable) return
        interacted = true
        pause()
        showTiming = false
        showSources = false
        showVideoCalibration = true
    }

    fun closeVideoCalibration() { showVideoCalibration = false }

    fun saveVideoCalibration(chartSeconds: Double, videoMs: Int, audioOffsetMs: Int = 0) {
        if (!showVideoCalibration || !videoCalibrationAvailable) return
        val cue = music ?: return
        val aligned = calibrationOrigin(chartSeconds, videoMs - audioOffsetMs, modeDelay + trim)
        val base = aligned - ((cue as? Music.Link)?.adjustmentMs ?: 0)
        prefs.edit { putInt("origin-$trimKey", base) }
        originMs = aligned
        confident = true
        if (cue !is Music.Video && enabled) {
            release()
            calibration++
        }
        position = chartSeconds.coerceIn(start, duration)
        closeVideoCalibration()
    }

    fun calibrationVideoMs(chartSeconds: Double, audioOffsetMs: Int = 0): Int {
        val origin = savedStart()?.plus((music as? Music.Link)?.adjustmentMs ?: 0) ?: originMs
        return (musicPosition(chartSeconds, origin / 1000.0, modeDelay + trim) + audioOffsetMs)
            .coerceIn(0L, 172_800_000L).toInt()
    }
    var calibration by mutableIntStateOf(0)
        private set
    var percent by mutableIntStateOf(-1)
        private set
    var originMs by mutableIntStateOf(music?.startMs ?: 0)
        private set
    var confident by mutableStateOf(true)
        private set
    var openSongSearch = false
        private set
    fun findSong() {
        sourceDialog()
        openSongSearch = true
    }
    fun sourceDialog() {
        openSongSearch = false
        interacted = true
        pause()
        showSources = true
    }
    fun saveVideo(input: String) {
        val video = VideoLinks.parse(input) ?: return
        recording = video
        links.edit { putString("video-$songKey", VideoLinks.watch(video)) }
        if (video.skipMs > 0) {
            prefs.edit { putInt("origin-${timingKey(songKey, video)}", video.startMs) }
            if (music == video) originMs = video.startMs
        }
        select(video)
    }

    fun removeVideo() {
        if (music == recording) select(if (chartScope != null) chartLink else choices.firstOrNull() ?: link, prepare = false)
        recording = null
        links.edit { remove("video-$songKey") }
        showSources = false
    }

    private fun dropLink(url: String, bindingKey: String = "url-$songKey") {
        AudioFiles.forget(url)
        if (url.startsWith("content://") && links.all.none { (key, value) ->
                ((key.startsWith("url-") || key.startsWith("chart-url-") || key.startsWith("band-url-")) &&
                    key != bindingKey && value == url) || (key.startsWith("band-history-") && (value as? Set<*>)?.contains(url) == true)
            }) {
            runCatching { resolver.releasePersistableUriPermission(url.toUri(), Intent.FLAG_GRANT_READ_URI_PERMISSION) }
        }
    }

    fun saveLink(url: String, backing: Boolean, adjustment: Int, document: Uri? = null) {
        val parsed = if (document == null) musicUrl(url) ?: return else {
            require(document.scheme == "content")
            videoDocumentMime = null
            // Only a system document picker result can grant access. Pasted content URIs are not accepted.
            runCatching { resolver.takePersistableUriPermission(document, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
            document.toString()
        }
        link?.url?.takeIf { it != parsed }?.let(::dropLink)
        link = custom(parsed, false, adjustment)
        links.edit {
            putString("url-$songKey", parsed)
            putBoolean("backing-$songKey", false)
            putInt("adjust-$songKey", adjustment)
        }
        select(link)
    }
    /** The source was explicitly confirmed as separate backing in the band dialog. */
    fun saveBandMix(ensemble: Boolean, accompaniment: Boolean, url: String?, adjustment: Int, document: Uri?) {
        val selected = if (document == null) url?.let(::musicUrl) else {
            require(document.scheme == "content")
            runCatching { resolver.takePersistableUriPermission(document, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
            document.toString()
        }
        val nextUrl = if (accompaniment) selected ?: bandUrl else bandUrl
        require(!accompaniment || nextUrl != null)
        val next = bandAudioCue(choices, ensemble, nextUrl?.takeIf { accompaniment }, adjustment) ?: return
        // Changing the selected accompaniment is not cache cleanup; preserve previously
        // imported/cached candidates and their document permissions for later selection.
        bandEnsemble = ensemble
        bandAccompaniment = accompaniment
        bandUrl = nextUrl
        bandHistory = bandHistory + listOfNotNull(nextUrl)
        bandOffset = adjustment.coerceIn(-10000, 10000)
        links.edit {
            putBoolean("band-ensemble-$songKey", ensemble)
            putBoolean("band-accompaniment-$songKey", accompaniment)
            putString("band-url-$songKey", nextUrl)
            putStringSet("band-history-$songKey", bandHistory)
            putInt("band-adjust-$songKey", bandOffset)
        }
        select(next)
        // Raw mode selected here is local-only. A local document may need a first import,
        // so the combination path enforces the cached stem internally instead.
        if (next !is Music.Link && enabled) cached = listOf(next)
    }

    /** The user chooses a local audio/recording they know corresponds to this difficulty.
     * Keep it separate from the existing whole-song links and never imply verification. */
    fun saveChartLink(document: Uri) {
        val scope = chartScope ?: return
        require(document.scheme == "content")
        videoDocumentMime = null
        runCatching { resolver.takePersistableUriPermission(document, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
        val key = "chart-url-$scope"
        val url = document.toString()
        chartLink?.url?.takeIf { it != url }?.let { dropLink(it, key) }
        chartLink = Music.Link(url, false, chartScope = scope)
        links.edit { putString(key, url); putInt("chart-adjust-$scope", 0) }
        select(chartLink)
    }

    fun removeChartLink() {
        val scope = chartScope ?: return
        val previous = chartLink ?: return
        if (music == previous) select(null, prepare = false)
        dropLink(previous.url, "chart-url-$scope")
        chartLink = null
        links.edit {
            remove("chart-url-$scope")
            remove("chart-adjust-$scope")
        }
        showSources = false
    }

    fun removeLink() {
        if (music is Music.Link && (music as Music.Link).chartScope == null && !(music as Music.Link).bandAccompaniment)
            select(if (chartScope != null) chartLink else choices.firstOrNull() ?: recording, prepare = false)
        link?.url?.let(::dropLink)
        link = null
        links.edit {
            remove("url-$songKey")
            remove("backing-$songKey")
            remove("adjust-$songKey")
        }
        showSources = false
    }
    fun select(next: Music?, prepare: Boolean = true) {
        interacted = true
        showSources = false
        if (music != next) {
            enabled = false
            release()
            failed = false
            music = next
            trim = prefs.getInt(trimKey, 0).coerceIn(-10000, 10000)
            persistSelection(next)
        }
        if (prepare && next != null) persistSelection(next)
        if (prepare && next is Music.Video) openVideoCalibration()
        else if (prepare && next != null && !enabled) toggleMusic(manual = true)
    }
    /** The first tap prefers any cached cut. Selecting a particular entry always tries that cut first. */
    suspend fun preferCached(cue: Music): Boolean {
        if (localOnly || (cue as? Music.Link)?.chartScope != null || !cue.isMix || manualChoice || attempted.isNotEmpty() || music != cue) return false
        val saved = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            (listOf(cue) + choices).firstOrNull {
                it.isMix && (RecentWave.has(it) || AudioFiles.buffered(it) || AudioFiles.url(it)?.let(AudioFiles.bgm::has) == true)
            }
        }
        if (saved != null && saved != cue && enabled && music == cue) {
            changeCandidate(saved)
            return true
        }
        return false
    }

    private fun changeCandidate(next: Music) {
        if (player != null) {
            val resume = playing
            release()
            playing = resume
        }
        music = next
        percent = -1
        trim = prefs.getInt(trimKey, 0).coerceIn(-10000, 10000)
    }

    fun nextCandidate(cue: Music): Boolean {
        if (((cue as? Music.Link)?.chartScope != null && !localOnly) || !enabled || music != cue || (!localOnly && !cue.isMix)) return false
        attempted.add(cue)
        // An automatic retry stays offline. A manual retry may try another complete mix.
        val next = if (localOnly) cached.orEmpty().firstOrNull { it !in attempted }
            else choices.firstOrNull { it.isMix && it !in attempted }
        if (next == null) return false
        changeCandidate(next)
        return true
    }

    val alternate get() = attempted.isNotEmpty()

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
    var modeDelay = 0
    var foreground = true
    private var seeking = false
    private var started = false
    private var ended = false
    private var focused = false
    private var previewReturn: Double? = null
    val previewing get() = previewReturn != null

    private fun saveOrigin() {
        val cue = music
        if (cue is Music.Recording || cue is Music.CommunityTrack || cue is Music.Link && !cue.backing) {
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
        if (ready) {
            saveOrigin()
        }
        prefs.edit { putInt(trimKey, trim) }
    }

    var remeasure: Music? = null
        private set
    fun measureAgain() {
        release()
        remeasure = music
        manualChoice = true
        attempted.clear()
        prefs.edit { remove("origin-$trimKey") }
        percent = -1
        calibration++
    }

    /** IIDX previews speed/lane settings from the beginning without playing music or changing the saved position. */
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

    fun toggleMusic(delayMs: Int = trim, manual: Boolean = false) {
        val cue = music ?: return
        if (previewing) return
        if (cue is Music.Video) { openVideoCalibration(); return }
        interacted = true
        cached = null
        val resume = playing
        if (!enabled && manual) persistSelection(cue)
        attempted.clear()
        manualChoice = manual
        percent = -1
        failed = false
        enabled = !enabled
        if (!enabled) release()
        else if (cue is Music.Excerpt) seek(cue.entry(position, delayMs))
        playing = resume
    }

    fun attach(cue: Music, readyAudio: ReadyAudio) {
        val source = readyAudio.data
        if (!enabled || cue != music) { source.close(); return }
        remeasure = null
        originMs = readyAudio.originMs
        confident = readyAudio.confident
        if (confident) saveOrigin()
        val p = MediaPlayer()
        player = p
        p.setAudioAttributes(attrs)
        p.setDataSource(source)
        p.setOnErrorListener { current, _, _ ->
            if (current === player && (ready || !nextCandidate(cue))) fail()
            true
        }
        p.setOnPreparedListener {
            if (it === player) {
                ready = true
                if (cue.isMix && !localOnly && manualChoice) persistSelection(cue)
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
            is Music.CommunityTrack -> AudioFiles.forget(source.url)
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

    private fun rewind(target: Double) {
        if (started) {
            runCatching { player?.pause() }
        }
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
            previewing || !ready || ended -> position + delta
            desired < 0 -> position + delta
            p == null -> position + delta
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
        position = next.coerceIn(start, duration)
        if (position >= duration) pause()
    }
}

@Composable
internal fun rememberTransport(
    chart: Any, duration: Double, choices: List<Music>, songKey: String, start: Double = 0.0,
    initialPosition: Double = start, delayMs: Int? = null, title: String, chartScope: String? = null,
    artist: String = "", notes: () -> IntArray,
): Transport {
    val context = LocalContext.current
    val transport = remember(chart, choices, context, songKey, chartScope, title, artist) {
        Transport(context, start, duration, focusCurrentInstrument(choices), initialPosition, songKey, title, chartScope, artist)
    }
    val music = transport.music
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(transport, lifecycle) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_PAUSE) {
                transport.foreground = false
                transport.closeVideoCalibration()
                transport.pause()
            }
            if (event == Lifecycle.Event.ON_RESUME) transport.foreground = true
        }
        lifecycle.addObserver(observer)
        onDispose {
            lifecycle.removeObserver(observer)
            transport.release()
        }
    }
    LaunchedEffect(transport) { transport.enableCached() }
    LaunchedEffect(transport, transport.enabled, music, transport.calibration) {
        if (transport.enabled && music != null && music !is Music.Video) {
            try {
                if (transport.preferCached(music)) return@LaunchedEffect
                AudioFiles.rememberTitle(songKey, title)
                if (music is Music.Ensemble) AudioFiles.rememberTitle("GTDR-${music.id}", title)
                val loaded = music.openAudio(songKey, transport.savedStart(), notes,
                    remeasure = transport.remeasure == music, localOnly = transport.localOnly) { transport.progress(music, it) }
                transport.attach(music, loaded)
            } catch (e: CancellationException) {
                // A decoder timeout should allow retry, leaving a chart must simply cancel the work.
                currentCoroutineContext().ensureActive()
                if (transport.enabled && transport.music == music && !transport.nextCandidate(music)) transport.fail()
            } catch (e: Exception) {
                currentCoroutineContext().ensureActive()
                if (com.harroyuz.bemanichartviewer.BuildConfig.DEBUG) {
                    android.util.Log.w("ChartMusic", "Audio unavailable: ${e.javaClass.simpleName} at ${e.stackTrace.firstOrNull()}")
                }
                if (transport.enabled && transport.music == music && !transport.nextCandidate(music)) transport.fail()
            }
        }
    }
    SideEffect { transport.modeDelay = delayMs ?: 0 }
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
