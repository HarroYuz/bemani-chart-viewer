package com.harroyuz.bemanichartviewer.player

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import androidx.core.net.toUri
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.harroyuz.bemanichartviewer.data.Music
import com.harroyuz.bemanichartviewer.data.VideoLinks
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import org.json.JSONArray

internal fun openPage(context: Context, url: String) {
    runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, url.toUri())) }
        .onFailure { Toast.makeText(context, "没有可打开此链接的应用", Toast.LENGTH_SHORT).show() }
}

/** Interpolate only between fresh IFrame API samples. Stop advancing on a network stall. */
internal class RecordingClock(private val now: () -> Long = { System.nanoTime() / 1_000_000 }) {
    private var at = 0L
    private var time = 0
    private var rate = 0.0
    fun sample(ms: Int, speed: Double) {
        time = ms.coerceAtLeast(0)
        rate = if (speed.isFinite()) speed.coerceIn(0.0, 4.0) else 0.0
        at = now()
    }
    fun position() = time + ((now() - at).coerceIn(0L, 210L) * rate).toInt()
}

/** Only the official visible player has access to its media. No JS interface, cookies or bytes cross to the app. */
internal class RecordingPlayer(private val view: WebView, private val cue: Music.Video) {
    val clock = RecordingClock()
    private var closed = false
    private var pending = false
    private var revision = 0
    private var quietUntil = 0L
    private var playingCommand = false
    private var seekAfter: Runnable? = null

    private fun command(js: String, play: Boolean, ignoreMs: Long) {
        if (closed) return
        seekAfter?.let(view::removeCallbacks)
        seekAfter = null
        revision++
        quietUntil = android.os.SystemClock.elapsedRealtime() + ignoreMs
        playingCommand = play
        view.evaluateJavascript("if (ok) { $js }", null)
    }

    fun play(ms: Long) {
        clock.sample(ms.toInt(), 0.0)
        command("p.seekTo(${ms / 1000.0},true);p.playVideo();", true, 2300)
    }
    fun pause() {
        command("p.pauseVideo();", false, 480)
    }
    fun seek(ms: Long) {
        // Coalesce a slider drag into a single network seek.
        if (closed) return
        seekAfter?.let(view::removeCallbacks)
        seekAfter = Runnable {
            clock.sample(ms.toInt(), 0.0)
            command("p.seekTo(${ms / 1000.0},true);p.pauseVideo();", false, 480)
        }.also { view.postDelayed(it, 170) }
    }
    fun poll(t: Transport) {
        if (closed || pending) return
        val request = revision
        pending = true
        view.evaluateJavascript("window.sample ? window.sample() : null") { raw ->
            pending = false
            if (closed || request != revision || raw == null || raw == "null") return@evaluateJavascript
            val data = runCatching { JSONArray(raw) }.getOrNull() ?: return@evaluateJavascript
            if (data.optInt(0) != 0) {
                t.recordingFailed(this)
                return@evaluateJavascript
            }
            if (!data.optBoolean(1)) return@evaluateJavascript
            val state = data.optInt(2, -1)
            val ms = (data.optDouble(3, 0.0) * 1000).coerceIn(0.0, 172_800_000.0).toInt()
            if (android.os.SystemClock.elapsedRealtime() < quietUntil && (state == 1) != playingCommand) {
                if (state == 1 && !playingCommand) view.evaluateJavascript("p.pauseVideo()", null)
                return@evaluateJavascript
            }
            quietUntil = 0L
            clock.sample(ms, if (state == 1) data.optDouble(4, 1.0) else 0.0)
            t.recordingSample(this, cue, state, ms)
        }
    }

    fun dispose() {
        closed = true
        seekAfter?.let(view::removeCallbacks)
        view.stopLoading()
        view.onPause()
        view.destroy()
    }
}

/** Wallpaper, controls and playback are provided by YouTube itself. The watch ID is always validated. */
private fun recordingPage(id: String, origin: String): String {
    require(VideoLinks.validId(id))
    return """
        <!doctype html><html><head>
        <meta name="viewport" content="width=device-width,initial-scale=1">
        <meta name="referrer" content="strict-origin-when-cross-origin">
        <style>html,body,iframe,#video{width:100%;height:100%;margin:0;border:0;background:#000;display:block}</style>
        </head><body><div id="video"></div>
        <script>
        var p=null, ok=false, error=0;
        function onYouTubeIframeAPIReady(){
          p=new YT.Player('video',{width:'100%',height:'100%',videoId:'$id',
            playerVars:{playsinline:1,controls:1,origin:'$origin'},
            events:{onReady:function(){ok=true},onError:function(e){error=e.data||1}}});
        }
        function sample(){
          if(!ok) return [error,false];
          return [error,true,p.getPlayerState(),p.getCurrentTime(),p.getPlaybackRate()];
        }
        </script>
        <script src="https://www.youtube.com/iframe_api" onerror="error=-1"></script>
        </body></html>
    """.trimIndent()
}

@Composable
internal fun RecordingPanel(t: Transport, cue: Music.Video) {
    key(t, cue) { VisibleRecording(t, cue) }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun VisibleRecording(t: Transport, cue: Music.Video) {
    val context = LocalContext.current
    val view = remember {
        runCatching {
            WebView(context).apply {
                settings.apply {
                    javaScriptEnabled = true
                    allowContentAccess = false
                    allowFileAccess = false
                    mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                    mediaPlaybackRequiresUserGesture = false
                    cacheMode = WebSettings.LOAD_NO_CACHE
                    setSupportMultipleWindows(false)
                }
                webViewClient = object : WebViewClient() {
                    override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                        if (!request.isForMainFrame) return false
                        val url = request.url
                        if (request.hasGesture() && url.scheme == "https") openPage(context, url.toString())
                        return true
                    }
                }
            }
        }.getOrNull()
    }
    if (view == null) {
        LaunchedEffect(t, cue) { if (t.music == cue) t.fail() }
        return
    }
    val session = remember(view) { RecordingPlayer(view, cue) }
    AndroidView(factory = { view }, modifier = Modifier.fillMaxWidth().height(200.dp))
    DisposableEffect(session) {
        t.bindRecording(session)
        val origin = "https://${context.packageName}"
        view.loadDataWithBaseURL("$origin/", recordingPage(cue.id, origin), "text/html", "UTF-8", null)
        onDispose {
            t.unbindRecording(session)
            session.dispose()
        }
    }
    LaunchedEffect(session) {
        val until = android.os.SystemClock.elapsedRealtime() + 18_000
        while (isActive && t.enabled && t.music == cue) {
            if (!t.ready && android.os.SystemClock.elapsedRealtime() > until) {
                t.recordingFailed(session)
                break
            }
            session.poll(t)
            delay(if (t.playing) 100 else 240)
        }
    }
}
