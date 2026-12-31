package com.harroyuz.bemanichartviewer.player

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Color as AndroidColor
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebResourceResponse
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
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.foundation.background
import androidx.compose.ui.graphics.Color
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

internal class CalibrationVideoState(initial: Int) {
    val clock = RecordingClock()
    var ms by mutableIntStateOf(initial)
    var duration by mutableIntStateOf(0)
    var ready by mutableStateOf(false)
    var playing by mutableStateOf(false)
    var settled by mutableStateOf(false)
    var error by mutableStateOf<String?>(null)
    var status by mutableStateOf("正在加载视频…")
    var toggle: () -> Unit = {}
    var seek: (Int) -> Unit = {}
    var retry: () -> Unit = {}
}

private fun stamp(ms: Int) = String.format(Locale.ROOT, "%02d:%02d.%03d",
    ms / 60000, ms / 1000 % 60, kotlin.math.abs(ms % 1000))


/** Reserve the player's documented minimum before giving the chart the remaining space. */
internal data class CalibrationLayout(val sideBySide: Boolean, val videoHeightDp: Float, val fitsVideo: Boolean)

internal fun calibrationLayout(widthDp: Float, heightDp: Float, online: Boolean): CalibrationLayout {
    val sideBySide = widthDp >= 520f && heightDp < 580f
    val minVideo = if (online) 202f else 112f
    val fits = if (online) {
        if (sideBySide) (widthDp - 8f) * .47f >= minVideo && heightDp >= minVideo + 116f
        else widthDp >= minVideo && heightDp >= minVideo + 44f
    } else true
    val preferred = if (sideBySide) heightDp - 116f else heightDp * .32f
    return CalibrationLayout(sideBySide, preferred.coerceIn(minVideo, 260f), fits)
}

/** The actual chart drawing (including Canvas overflow and AndroidView siblings) cannot escape its slot. */
@Composable
internal fun CalibrationChartViewport(modifier: Modifier = Modifier, content: @Composable (Modifier) -> Unit) {
    Box(modifier.clipToBounds().background(Color(0xFF0B0E1B))) {
        content(Modifier.fillMaxSize().clipToBounds())
    }
}

/** Keep real WebView UA, app-origin referrer and normal official content rendering. Shared by
 * offline instrumentation fixture and production. No JavaScript interface or downloaded media. */
@SuppressLint("SetJavaScriptEnabled")
internal fun calibrationWebView(context: Context): WebView = WebView(context).apply {
    setBackgroundColor(AndroidColor.rgb(25, 27, 36))
    settings.apply {
        javaScriptEnabled = true
        domStorageEnabled = true
        allowContentAccess = false
        allowFileAccess = false
        mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
        mediaPlaybackRequiresUserGesture = true
        setSupportMultipleWindows(false)
    }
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
                    Box(modifier.clipToBounds(), contentAlignment = Alignment.Center) {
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
                    // Status occupies its own row; never cover the video surface or its controls.
                    if (cue is Music.Video || media.error != null) {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Text(media.error ?: media.status, modifier = Modifier.weight(1f),
                                color = if (media.error != null) MaterialTheme.colorScheme.error
                                else MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 11.sp, maxLines = 2)
                            if (cue is Music.Video && media.error != null) TextButton({ media.retry() },
                                modifier = Modifier.height(30.dp), contentPadding = PaddingValues(horizontal = 4.dp)) {
                                Text("重试", fontSize = 11.sp)
                            }
                        }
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
                    Column(modifier.clipToBounds()) {
                        Row(Modifier.fillMaxWidth().height(38.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text("谱面 ${"%.3f".format(Locale.ROOT, position)} 秒", Modifier.weight(1f), fontSize = 12.sp, maxLines = 1)
                            TextButton({
                                anchor = if (anchor == null) position to media.ms else null
                            }, enabled = media.ready && media.settled && !media.playing,
                                contentPadding = PaddingValues(horizontal = 6.dp)) {
                                Text(if (anchor == null) "锁定联动" else "解除联动", fontSize = 12.sp)
                            }
                        }
                        CalibrationChartViewport(Modifier.fillMaxWidth().weight(1f)) { bounded ->
                            chart(position, { if (anchor == null && !media.playing) position = it.coerceIn(transport.start, transport.duration) },
                                bounded)
                        }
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
                            Column(Modifier.weight(.47f).fillMaxHeight().clipToBounds()) {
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

@Composable internal fun YouTubeCalibration(cue: Music.Video, state: CalibrationVideoState, modifier: Modifier) {
    val context = LocalContext.current
    var attempt by remember(cue) { mutableIntStateOf(0) }
    var rendererGone by remember(cue, attempt) { mutableStateOf(false) }
    DisposableEffect(cue, state) {
        state.retry = {
            state.error = null
            state.status = "正在重试…"
            state.ready = false
            state.playing = false
            state.settled = false
            attempt++
        }
        onDispose { state.retry = {} }
    }
    val view = remember(cue, attempt) {
        runCatching { calibrationWebView(context).apply {
            webViewClient = object : WebViewClient() {
                override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                    if (!request.isForMainFrame) return false
                    // Only explicit clicks navigate out. The player iframe is never intercepted.
                    if (request.hasGesture() && request.url.scheme == "https") openPage(context, request.url.toString())
                    return true
                }
                private fun playerRequest(request: WebResourceRequest): Boolean {
                    val url = request.url
                    val youtube = url.host == "www.youtube.com" || url.host == "youtube.com"
                    return request.isForMainFrame || youtube && (
                        url.path?.startsWith("/embed/") == true || url.path == "/iframe_api" ||
                            url.path?.contains("www-widgetapi") == true)
                }
                override fun onReceivedError(view: WebView, request: WebResourceRequest, error: WebResourceError) {
                    if (playerRequest(request)) {
                        state.error = "YouTube 网络加载失败（WebView ${error.errorCode}）"
                        state.ready = false
                        state.playing = false
                    }
                }
                override fun onReceivedHttpError(view: WebView, request: WebResourceRequest, errorResponse: WebResourceResponse) {
                    if (playerRequest(request)) {
                        state.error = "YouTube 请求失败（HTTP ${errorResponse.statusCode}）"
                        state.ready = false
                        state.playing = false
                    }
                }
                override fun onPageCommitVisible(view: WebView, url: String) {
                    if (!state.ready && state.error == null) state.status = "网页已显示，等待 YouTube API…"
                }
                override fun onRenderProcessGone(view: WebView, detail: RenderProcessGoneDetail): Boolean {
                    state.error = if (detail.didCrash()) "WebView 渲染进程崩溃" else "WebView 渲染进程被系统结束"
                    state.ready = false
                    state.playing = false
                    rendererGone = true
                    return true // handled: remove the unusable view, allow explicit retry.
                }
            }
        } }.getOrNull()
    }
    if (view == null || rendererGone) {
        LaunchedEffect(cue, attempt, view) {
            if (view == null) state.error = "设备 WebView 不可用，请更新 Android System WebView"
        }
        Column(modifier.background(MaterialTheme.colorScheme.surfaceVariant), horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center) {
            Text(state.error ?: "YouTube 播放器不可用", fontSize = 13.sp)
            TextButton({ state.retry() }) { Text("重试") }
        }
        return
    }
    // Separate status row always explains loading/failure. An official visible iframe stays in
    // the video slot; its own initial preview/controls are not replaced by a placeholder.
    key(view) {
        AndroidView(factory = { view }, modifier = modifier.clipToBounds(),
            update = { it.keepScreenOn = state.playing }, onRelease = { it.destroy() })
    }
    DisposableEffect(view) {
        val origin = "https://${context.packageName.lowercase(Locale.ROOT)}"
        var disposed = false
        val initial = state.ms
        state.toggle = {
            if (!disposed && !rendererGone) view.evaluateJavascript(if (state.playing) "if(ok)p.pauseVideo();" else "if(ok)p.playVideo();", null)
        }
        state.seek = { ms ->
            if (!disposed && !rendererGone) {
                state.settled = false
                view.evaluateJavascript("if(ok){p.seekTo(${ms / 1000.0},true);p.pauseVideo();}", null)
            }
        }
        view.loadDataWithBaseURL("$origin/", recordingPage(cue.id, origin, initial), "text/html", "UTF-8", null)
        onDispose {
            disposed = true
            state.toggle = {}; state.seek = {}
            if (!rendererGone) { view.stopLoading(); view.onPause() }
            // AndroidView.onRelease destroys the view after Compose releases its holder.
        }
    }
    LaunchedEffect(view) {
        var pending = false
        var lastMs = -1
        var disposed = false
        var stage = 0
        var readyAt = 0L
        val deadline = android.os.SystemClock.elapsedRealtime() + 18_000L
        try {
            while (isActive && !rendererGone && state.error == null) {
                val now = android.os.SystemClock.elapsedRealtime()
                if (!state.ready && now > deadline) {
                    state.error = if (stage == 0) "YouTube IFrame API 初始化超时（请检查网络）"
                        else "YouTube iframe 未就绪（请尝试原站）"
                    break
                }
                if (state.ready && state.duration <= 0 && readyAt > 0 && now - readyAt > 12_000L) {
                    state.status = "已连接但未取得视频信息，请点视频内的播放；仍黑屏可打开原站"
                }
                if (!pending) {
                    pending = true
                    view.evaluateJavascript("window.sample ? window.sample() : null") { raw ->
                        pending = false
                        if (disposed || rendererGone) return@evaluateJavascript
                        val result = runCatching { JSONArray(raw) }.getOrNull() ?: return@evaluateJavascript
                        stage = result.optInt(6)
                        val error = result.optInt(0)
                        if (error != 0) {
                            state.error = youtubeCalibrationError(error)
                            state.ready = false
                            state.playing = false
                            return@evaluateJavascript
                        }
                        state.ready = result.optBoolean(1)
                        if (!state.ready) {
                            if (stage == 1) state.status = "API 已加载，等待播放器响应…"
                            return@evaluateJavascript
                        }
                        if (readyAt == 0L) readyAt = android.os.SystemClock.elapsedRealtime()
                        val mode = result.optInt(2, -1)
                        val ms = (result.optDouble(3, 0.0) * 1000).toInt().coerceAtLeast(0)
                        state.duration = (result.optDouble(5, 0.0) * 1000).toInt().coerceAtLeast(0)
                        state.playing = mode == 1
                        state.status = when {
                            result.optBoolean(7) -> "自动播放已被阻止，请点视频内的播放按钮"
                            mode == 1 -> "正在播放"
                            mode == 3 -> "视频缓冲中…"
                            mode == 2 -> "已暂停，可校时"
                            state.duration <= 0 && android.os.SystemClock.elapsedRealtime() - readyAt > 12_000L ->
                                "已连接但未取得视频信息，请点视频内的播放；仍黑屏可打开原站"
                            else -> "播放器已连接，请点视频内的播放"
                        }
                        // A handshake is not proof that a playable frame exists. Wait for real duration
                        // and two stable, paused samples; never save an unstarted black iframe timestamp.
                        state.settled = state.duration > 0 && mode in listOf(0, 2, 5) && ms == lastMs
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

internal fun youtubeCalibrationError(code: Int): String = when (code) {
    -1 -> "YouTube IFrame API 脚本加载失败（请检查网络）"
    -2 -> "YouTube IFrame API 初始化失败"
    5 -> "YouTube 播放器错误 5：HTML5 播放失败"
    100 -> "YouTube 播放器错误 100：视频不存在或不可见"
    101, 150 -> "YouTube 播放器错误 $code：视频不允许嵌入"
    153 -> "YouTube 播放器错误 153：客户端身份验证失败"
    else -> "YouTube 播放器错误 $code"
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
