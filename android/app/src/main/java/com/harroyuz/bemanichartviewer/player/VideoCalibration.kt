package com.harroyuz.bemanichartviewer.player

import android.annotation.SuppressLint
import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.SystemClock
import android.view.ViewGroup
import android.graphics.Color as AndroidColor
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebResourceResponse
import android.webkit.WebChromeClient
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
    var needsTap by mutableStateOf(false)
    var error by mutableStateOf<String?>(null)
    var status by mutableStateOf("正在加载视频…")
    var toggle: () -> Unit = {}
    var seek: (Int) -> Unit = {}
    var retry: () -> Unit = {}

    fun resetVideo(problem: String? = null) {
        ready = false
        playing = false
        settled = false
        duration = 0
        needsTap = false
        clock.sample(ms, 0.0)
        error = problem
        status = problem ?: "正在加载视频…"
    }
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
    // AndroidView's WRAP_CONTENT default lets WebView compute an iframe height of zero
    // even when Compose has measured the video slot to an exact, nonzero size.
    layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
    setBackgroundColor(AndroidColor.rgb(25, 27, 36))
    webChromeClient = WebChromeClient()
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
                                YouTubeCalibration(cue, media, Modifier.fillMaxSize()) {
                                    transport.closeVideoCalibration()
                                    transport.findSong()
                                }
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
                    if ((cue is Music.Video && media.error == null) || (cue is Music.Link && media.error != null)) {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            if (cue is Music.Video && !media.ready) {
                                CircularProgressIndicator(Modifier.size(14.dp), strokeWidth = 2.dp)
                                Spacer(Modifier.width(6.dp))
                            }
                            Text(media.error ?: media.status, modifier = Modifier.weight(1f),
                                color = if (media.error != null) MaterialTheme.colorScheme.error
                                else MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 11.sp, maxLines = 2)
                            if (media.needsTap) TextButton({ media.retry() }, modifier = Modifier.height(30.dp),
                                contentPadding = PaddingValues(horizontal = 4.dp)) { Text("重试", fontSize = 11.sp) }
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

/** Check only an absent network. A VPN or unvalidated connection can still work. */
private fun offline(context: Context): Boolean = runCatching {
    val manager = context.getSystemService(ConnectivityManager::class.java) ?: return false
    val network = manager.activeNetwork ?: return true
    manager.getNetworkCapabilities(network)?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) == false
}.getOrDefault(false)

private class VideoAttempt(val state: CalibrationVideoState) {
    var active = true
    val watchdog = CalibrationWatchdog(SystemClock.elapsedRealtime())
    fun fail(reason: String) {
        if (!active) return
        active = false
        state.resetVideo(reason)
    }
}

@Composable internal fun YouTubeCalibration(
    cue: Music.Video, state: CalibrationVideoState, modifier: Modifier, changeSource: (() -> Unit)? = null
) {
    val context = LocalContext.current
    var attempt by remember(cue, state) { mutableIntStateOf(0) }
    DisposableEffect(cue, state) {
        state.retry = { state.resetVideo(); attempt++ }
        onDispose { state.retry = {} }
    }
    val problem = state.error
    if (problem != null) {
        // Remove and destroy the failed player. Never obscure a live iframe or intercept its taps.
        Column(modifier.background(MaterialTheme.colorScheme.surfaceVariant).padding(10.dp),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
            Text(problem, fontSize = 13.sp, color = MaterialTheme.colorScheme.error)
            Row {
                TextButton({ state.retry() }) { Text("重试") }
                if (changeSource != null) TextButton(changeSource) { Text("换源") }
            }
        }
        return
    }
    val session = remember(cue, state, attempt) { VideoAttempt(state) }
    val noNetwork = remember(session) { offline(context) }
    val view = remember(session) {
        if (noNetwork) null else runCatching { calibrationWebView(context).apply {
            webViewClient = object : WebViewClient() {
                override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                    if (!request.isForMainFrame) return false
                    if (session.active && request.hasGesture() && request.url.scheme == "https") {
                        openPage(context, request.url.toString())
                    }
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
                    if (playerRequest(request)) session.fail("YouTube 网络加载失败（WebView ${error.errorCode}）")
                }
                override fun onReceivedHttpError(view: WebView, request: WebResourceRequest, errorResponse: WebResourceResponse) {
                    if (playerRequest(request)) session.fail("YouTube 请求失败（HTTP ${errorResponse.statusCode}）")
                }
                override fun onPageCommitVisible(view: WebView, url: String) {
                    if (session.active && !state.ready) state.status = "网页已显示，等待 YouTube API…"
                }
                override fun onRenderProcessGone(view: WebView, detail: RenderProcessGoneDetail): Boolean {
                    session.fail(if (detail.didCrash()) "WebView 渲染进程崩溃" else "WebView 渲染进程被系统结束")
                    return true
                }
            }
        } }.getOrNull()
    }
    if (view == null) {
        LaunchedEffect(session) {
            session.fail(if (noNetwork) "当前未联网，请连接网络后重试" else "设备 WebView 不可用，请更新 Android System WebView")
        }
        return
    }
    key(view) {
        AndroidView(factory = { view }, modifier = modifier.clipToBounds(),
            update = { if (session.active) it.keepScreenOn = state.playing },
            onRelease = { session.active = false; runCatching { it.destroy() } })
    }
    val watchdog = session.watchdog
    DisposableEffect(view) {
        val origin = "https://${context.packageName.lowercase(Locale.ROOT)}"
        fun command(play: Boolean, script: String) {
            if (!session.active || !state.ready) return
            watchdog.command(SystemClock.elapsedRealtime(), play)
            state.settled = false
            runCatching { view.evaluateJavascript(script, null) }
                .onFailure { session.fail("WebView 无法控制视频，请重试") }
        }
        state.toggle = {
            if (state.playing) command(false, "if(ok)p.pauseVideo();")
            else command(true, "if(ok){blocked=false;p.playVideo();}")
        }
        state.seek = { ms -> command(false, "if(ok){p.seekTo(${ms / 1000.0},true);p.pauseVideo();}") }
        runCatching { view.loadDataWithBaseURL("$origin/", recordingPage(cue.id, origin, state.ms), "text/html", "UTF-8", null) }
            .onFailure { session.fail("WebView 无法加载 YouTube 页面，请重试") }
        onDispose {
            session.active = false
            state.toggle = {}; state.seek = {}
            if (state.error == null) state.resetVideo()
        }
    }
    LaunchedEffect(view) {
        while (isActive && session.active) {
            val now = SystemClock.elapsedRealtime()
            val failure = watchdog.failure(now)
            if (failure != null) {
                session.fail(if (offline(context)) "网络已断开，请连接网络后重试" else failure)
                break
            }
            val ticket = watchdog.poll(now)
            if (ticket != null) runCatching {
                view.evaluateJavascript("window.sample ? window.sample() : null") { raw ->
                    if (!session.active || !watchdog.accept(ticket)) return@evaluateJavascript
                    val result = runCatching { JSONArray(raw) }.getOrNull() ?: return@evaluateJavascript
                    val error = result.optInt(0)
                    if (error != 0) {
                        session.fail(youtubeCalibrationError(error))
                        return@evaluateJavascript
                    }
                    val stage = result.optInt(6)
                    val mode = result.optInt(2, -1)
                    val ms = (result.optDouble(3, 0.0) * 1000).toInt().coerceAtLeast(0)
                    val duration = (result.optDouble(5, 0.0) * 1000).toInt().coerceAtLeast(0)
                    state.ready = result.optBoolean(1)
                    watchdog.sample(SystemClock.elapsedRealtime(), stage, state.ready, mode, ms, duration, result.optBoolean(7))
                    state.settled = watchdog.settled
                    state.playing = state.ready && mode == 1
                    if (!state.ready) {
                        if (stage >= 1) state.status = "API 已加载，等待播放器响应…"
                        return@evaluateJavascript
                    }
                    state.duration = duration
                    state.needsTap = watchdog.needsTap
                    state.status = when {
                        result.optBoolean(7) -> "自动播放已被阻止，请点视频内的播放按钮"
                        watchdog.needsTap -> "播放未启动，请直接点视频内的播放按钮"
                        mode == 1 -> "正在播放"
                        mode == 3 -> "视频缓冲中…"
                        mode == 2 && duration > 0 -> "已暂停，可校时"
                        else -> "播放器已连接，请点视频内的播放"
                    }
                    // Do not lose the saved starting position to a placeholder zero during loading.
                    if (mode in 0..2) {
                        state.ms = ms
                        state.clock.sample(ms, if (state.playing) result.optDouble(4, 1.0) else 0.0)
                    }
                }
            }.onFailure { session.fail("WebView 无法读取视频状态，请重试") }
            delay(180)
        }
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
