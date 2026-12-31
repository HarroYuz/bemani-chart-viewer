package com.harroyuz.bemanichartviewer.player

import android.annotation.SuppressLint
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.VideoView
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.net.toUri
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.harroyuz.bemanichartviewer.data.Music
import com.harroyuz.bemanichartviewer.data.VideoLinks
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import org.json.JSONArray
import java.util.Locale

private class CalibrationVideoState(initial: Int) {
    val clock = RecordingClock()
    var ms by mutableIntStateOf(initial)
    var duration by mutableIntStateOf(0)
    var ready by mutableStateOf(false)
    var playing by mutableStateOf(false)
    var settled by mutableStateOf(false)
    var error by mutableStateOf<String?>(null)
    var toggle: () -> Unit = {}
    var seek: (Int) -> Unit = {}
}

private fun stamp(ms: Int) = String.format(Locale.ROOT, "%02d:%02d.%03d",
    ms / 60000, ms / 1000 % 60, kotlin.math.abs(ms % 1000))


/** Reserve the player's documented minimum before giving the chart the remaining space. */
internal data class CalibrationLayout(val sideBySide: Boolean, val videoHeightDp: Float, val fitsVideo: Boolean)

internal fun calibrationLayout(widthDp: Float, heightDp: Float, online: Boolean): CalibrationLayout {
    val sideBySide = widthDp >= 520f && heightDp < 580f
    val minVideo = if (online) 202f else 112f
    val fits = if (online) {
        if (sideBySide) (widthDp - 8f) * .47f >= minVideo && heightDp >= minVideo + 44f
        else widthDp >= minVideo && heightDp >= minVideo + 44f
    } else true
    val preferred = if (sideBySide) heightDp - 100f else heightDp * .32f
    return CalibrationLayout(sideBySide, preferred.coerceIn(minVideo, 260f), fits)
}

/** Independent playheads: the video never advances the chart while the user is calibrating. */
@Composable
internal fun VideoCalibrationDialog(
    transport: Transport,
    chart: @Composable (Double, (Double) -> Unit, Modifier) -> Unit,
) {
    val cue = transport.music ?: return
    if (!transport.videoCalibrationAvailable) return
    var position by remember(transport, cue) { mutableDoubleStateOf(transport.position) }
    var audioOffset by remember(transport, cue) { mutableStateOf<Int?>(if (cue is Music.Video) 0 else null) }
    var offsetError by remember(transport, cue) { mutableStateOf(false) }
    LaunchedEffect(transport, cue) {
        if (cue is Music.Link) {
            try {
                audioOffset = AudioImport.localVideoAudioOffsetMs(cue, transport.songKey)
            } catch (cancelled: kotlinx.coroutines.CancellationException) {
                throw cancelled
            } catch (_: Exception) { offsetError = true }
        }
    }
    val media = remember(transport, cue, audioOffset) {
        CalibrationVideoState(transport.calibrationVideoMs(position, audioOffset ?: 0))
    }
    var anchor by remember(transport, cue) { mutableStateOf<Pair<Double, Int>?>(null) }
    LaunchedEffect(media.playing, media.ms, anchor) {
        val (chartSeconds, videoMs) = anchor ?: return@LaunchedEffect
        do {
            val sample = if (media.playing) media.clock.position() else media.ms
            position = (chartSeconds + (sample - videoMs) / 1000.0).coerceIn(transport.start, transport.duration)
            if (media.playing) withFrameNanos { }
        } while (isActive && media.playing)
    }
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(lifecycle, transport) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_PAUSE) transport.closeVideoCalibration()
        }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }
    Dialog(onDismissRequest = transport::closeVideoCalibration, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        // This LocalView belongs to the Dialog window, not the paused main chart.
        ScreenAwakeWhilePlaying(media.playing)
        Surface(Modifier.fillMaxSize().padding(4.dp), shape = MaterialTheme.shapes.large) {
            BoxWithConstraints(Modifier.fillMaxSize().padding(8.dp)) {
                val layout = calibrationLayout(maxWidth.value, maxHeight.value, cue is Music.Video)
                val videoPanel: @Composable (Modifier) -> Unit = { modifier ->
                    Box(modifier, contentAlignment = Alignment.Center) {
                        when (cue) {
                            is Music.Video -> if (layout.fitsVideo) {
                                YouTubeCalibration(cue, media, Modifier.fillMaxSize())
                            } else {
                                Text("请扩大应用窗口", fontSize = 12.sp)
                            }
                            is Music.Link -> if (audioOffset != null) LocalCalibration(cue, media, Modifier.fillMaxSize())
                                else Text(if (offsetError) "无法读取音轨，请重新选择视频" else "正在读取音轨…", fontSize = 12.sp)
                            else -> Unit
                        }
                    }
                }
                val videoControls: @Composable () -> Unit = {
                    if (media.error != null) {
                        Text(media.error.orEmpty(), color = MaterialTheme.colorScheme.error, fontSize = 12.sp, maxLines = 2)
                    }
                    Row(Modifier.fillMaxWidth().height(40.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(stamp(media.ms), Modifier.weight(1f), fontSize = 12.sp, maxLines = 1)
                        TextButton({ media.seek((media.ms - 50).coerceAtLeast(0)) },
                            enabled = media.ready && media.settled && !media.playing, modifier = Modifier.width(42.dp),
                            contentPadding = PaddingValues(0.dp)) { Text("−50", fontSize = 12.sp) }
                        TextButton({ media.toggle() }, enabled = media.ready, modifier = Modifier.width(42.dp),
                            contentPadding = PaddingValues(0.dp)) { Text(if (media.playing) "暂停" else "播放", fontSize = 12.sp) }
                        TextButton({ media.seek((media.ms + 50).coerceAtMost(media.duration)) },
                            enabled = media.ready && media.settled && !media.playing && media.duration > 0, modifier = Modifier.width(42.dp),
                            contentPadding = PaddingValues(0.dp)) { Text("+50", fontSize = 12.sp) }
                        if (cue is Music.Video) TextButton({ openPage(context, VideoLinks.watch(cue)) },
                            modifier = Modifier.width(42.dp), contentPadding = PaddingValues(0.dp)) { Text("原站", fontSize = 12.sp) }
                    }
                    if (cue is Music.Link) Slider(
                        value = media.ms.toFloat().coerceIn(0f, media.duration.coerceAtLeast(1).toFloat()),
                        onValueChange = { media.seek(it.toInt()) }, enabled = media.ready && !media.playing,
                        valueRange = 0f..media.duration.coerceAtLeast(1).toFloat(), modifier = Modifier.height(32.dp)
                    )
                }
                val chartPanel: @Composable (Modifier) -> Unit = { modifier ->
                    Column(modifier) {
                        Row(Modifier.fillMaxWidth().height(38.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text("谱面 ${"%.3f".format(Locale.ROOT, position)} 秒", Modifier.weight(1f), fontSize = 12.sp, maxLines = 1)
                            TextButton({
                                anchor = if (anchor == null) position to media.ms else null
                            }, enabled = media.ready && media.settled && !media.playing,
                                contentPadding = PaddingValues(horizontal = 6.dp)) {
                                Text(if (anchor == null) "锁定联动" else "解除联动", fontSize = 12.sp)
                            }
                        }
                        chart(position, { if (anchor == null && !media.playing) position = it.coerceIn(transport.start, transport.duration) },
                            Modifier.fillMaxWidth().weight(1f))
                        Slider(value = position.toFloat().coerceIn(transport.start.toFloat(), transport.duration.toFloat()),
                            onValueChange = { position = it.toDouble() }, enabled = anchor == null && !media.playing,
                            valueRange = transport.start.toFloat()..transport.duration.toFloat().coerceAtLeast(transport.start.toFloat() + .001f),
                            modifier = Modifier.height(28.dp))
                    }
                }
                Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Row(Modifier.fillMaxWidth().height(42.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("视频校时", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                        TextButton(transport::closeVideoCalibration, contentPadding = PaddingValues(horizontal = 8.dp)) { Text("取消") }
                        TextButton(
                            onClick = { val fixed = anchor; transport.saveVideoCalibration(fixed?.first ?: position, fixed?.second ?: media.ms, audioOffset ?: 0) },
                            enabled = media.ready && media.settled && !media.playing && media.error == null && audioOffset != null,
                            contentPadding = PaddingValues(horizontal = 8.dp)
                        ) { Text("保存") }
                    }
                    if (layout.sideBySide) {
                        Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Column(Modifier.weight(.47f).fillMaxHeight()) {
                                videoPanel(Modifier.fillMaxWidth().height(layout.videoHeightDp.dp))
                                videoControls()
                            }
                            chartPanel(Modifier.weight(.53f).fillMaxHeight())
                        }
                    } else {
                        videoPanel(Modifier.fillMaxWidth().height(layout.videoHeightDp.dp))
                        videoControls()
                        chartPanel(Modifier.fillMaxWidth().weight(1f))
                    }
                }
            }
        }
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable private fun YouTubeCalibration(cue: Music.Video, state: CalibrationVideoState, modifier: Modifier) {
    val context = LocalContext.current
    val view = remember(cue) {
        runCatching { WebView(context).apply {
            settings.apply {
                javaScriptEnabled = true
                domStorageEnabled = true
                allowContentAccess = false
                allowFileAccess = false
                mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                // Retain the genuine Android WebView UA and require a user's play gesture.
                mediaPlaybackRequiresUserGesture = true
                setSupportMultipleWindows(false)
            }
            webViewClient = object : WebViewClient() {
                override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                    if (!request.isForMainFrame) return false
                    if (request.hasGesture() && request.url.scheme == "https") openPage(context, request.url.toString())
                    return true
                }
                override fun onReceivedError(view: WebView, request: WebResourceRequest, error: WebResourceError) {
                    if (request.isForMainFrame) state.error = "YouTube 加载失败（${error.errorCode}）"
                }
            }
        } }.getOrNull()
    }
    if (view == null) {
        LaunchedEffect(cue) { state.error = "设备 WebView 不可用" }
        return
    }
    AndroidView(factory = { view }, modifier = modifier, update = { it.keepScreenOn = state.playing })
    DisposableEffect(view) {
        val origin = "https://${context.packageName.lowercase(Locale.ROOT)}"
        var disposed = false
        val initial = state.ms
        state.toggle = {
            if (!disposed) view.evaluateJavascript(if (state.playing) "if(ok)p.pauseVideo();" else "if(ok)p.playVideo();", null)
        }
        state.seek = { ms ->
            if (!disposed) {
                state.settled = false
                view.evaluateJavascript("if(ok){p.seekTo(${ms / 1000.0},true);p.pauseVideo();}", null)
            }
        }
        view.loadDataWithBaseURL("$origin/", recordingPage(cue.id, origin, initial), "text/html", "UTF-8", null)
        onDispose {
            disposed = true
            state.toggle = {}; state.seek = {}
            view.stopLoading(); view.onPause(); view.destroy()
        }
    }
    LaunchedEffect(view) {
        var pending = false
        var lastMs = -1
        var disposed = false
        val deadline = android.os.SystemClock.elapsedRealtime() + 18_000L
        try {
            while (isActive && state.error == null) {
                if (!state.ready && android.os.SystemClock.elapsedRealtime() > deadline) {
                    state.error = "YouTube 初始化超时，请在 YouTube 打开"
                    break
                }
                if (!pending) {
                    pending = true
                    view.evaluateJavascript("window.sample ? window.sample() : null") { raw ->
                        pending = false
                        if (disposed) return@evaluateJavascript
                        val result = runCatching { JSONArray(raw) }.getOrNull() ?: return@evaluateJavascript
                        val error = result.optInt(0)
                        if (error != 0) {
                            state.error = "YouTube 播放器错误 $error" + when(error) {
                                101, 150 -> "：视频不允许嵌入"
                                153 -> "：播放器身份验证失败"
                                else -> ""
                            }
                            return@evaluateJavascript
                        }
                        state.ready = result.optBoolean(1)
                        if (!state.ready) return@evaluateJavascript
                        val mode = result.optInt(2, -1)
                        val ms = (result.optDouble(3, 0.0) * 1000).toInt().coerceAtLeast(0)
                        state.duration = (result.optDouble(5, 0.0) * 1000).toInt().coerceAtLeast(0)
                        state.playing = mode == 1
                        // Require two consecutive actual paused samples; never save the
                        // requested seek target or a buffering/unstarted frame as a timestamp.
                        state.settled = mode in listOf(0, 2, 5) && ms == lastMs
                        state.ms = ms
                        state.clock.sample(ms, if (state.playing) result.optDouble(4, 1.0) else 0.0)
                        lastMs = ms
                    }
                }
                delay(180)
            }
        } finally { disposed = true }
    }
}

@Composable private fun LocalCalibration(cue: Music.Link, state: CalibrationVideoState, modifier: Modifier) {
    val context = LocalContext.current
    val view = remember(cue) { VideoView(context) }
    var seekPending by remember(cue) { mutableStateOf(false) }
    AndroidView(factory = { view }, modifier = modifier, update = { it.keepScreenOn = state.playing })
    DisposableEffect(view) {
        val initial = state.ms
        var disposed = false
        view.setOnPreparedListener { player ->
            if (!disposed) {
                state.duration = player.duration.coerceAtLeast(0)
                state.ready = true
                player.setOnSeekCompleteListener {
                    if (!disposed) { seekPending = false; state.ms = view.currentPosition; state.settled = !view.isPlaying }
                }
                if (initial > 0) { seekPending = true; view.seekTo(initial.coerceAtMost(state.duration)) }
                else state.settled = true
            }
        }
        view.setOnErrorListener { _, what, extra -> state.error = "本地视频无法播放（$what/$extra）"; true }
        view.setOnCompletionListener { state.playing = false }
        state.toggle = {
            if (!disposed && state.ready) {
                if (view.isPlaying) view.pause() else view.start()
                state.playing = view.isPlaying
                state.settled = false
            }
        }
        state.seek = { target ->
            if (!disposed && state.ready) {
                view.pause()
                seekPending = true
                state.settled = false
                view.seekTo(target.coerceIn(0, state.duration))
            }
        }
        runCatching { view.setVideoURI(cue.url.toUri()) }.onFailure { state.error = "无法读取本地视频" }
        onDispose {
            disposed = true
            state.toggle = {}; state.seek = {}
            view.stopPlayback()
        }
    }
    LaunchedEffect(view) {
        while (isActive && state.error == null) {
            if (state.ready) {
                state.playing = view.isPlaying
                state.ms = view.currentPosition
                state.clock.sample(state.ms, if (state.playing) 1.0 else 0.0)
                state.settled = !state.playing && !seekPending
            }
            delay(100)
        }
    }
}
