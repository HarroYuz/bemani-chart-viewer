package com.harroyuz.bemanichartviewer

import android.os.Bundle
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.viewinterop.AndroidView
import com.harroyuz.bemanichartviewer.player.CalibrationChartViewport
import com.harroyuz.bemanichartviewer.player.CalibrationVideoState
import com.harroyuz.bemanichartviewer.player.YouTubeCalibration
import com.harroyuz.bemanichartviewer.data.Music
import com.harroyuz.bemanichartviewer.player.calibrationWebView
import com.harroyuz.bemanichartviewer.player.recordingPage

/** Debug-only offline fixture. Upper WebView displays an actual local iframe; lower Canvas
 * deliberately attempts to paint through it and must be clipped by the production viewport. */
class CalibrationFixtureActivity : ComponentActivity() {
    @Volatile var videoBounds: Rect? = null
    @Volatile var chartBounds: Rect? = null
    @Volatile var frameVisible = false
    @Volatile var frameSized = false
    internal var liveState: CalibrationVideoState? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val live = intent.getBooleanExtra("liveYoutube", false)
        if (live) liveState = CalibrationVideoState(0)
        setContent {
            Column(Modifier.fillMaxSize()) {
                Box(Modifier.fillMaxWidth().weight(.45f).clipToBounds()
                    .onGloballyPositioned { videoBounds = it.boundsInWindow() }) {
                    if (live) {
                        YouTubeCalibration(Music.Video("jNQXAC9IVRw", "CALIBRATION-FIXTURE"),
                            requireNotNull(liveState), Modifier.fillMaxSize())
                    } else AndroidView(factory = { context ->
                        calibrationWebView(context).apply {
                            settings.blockNetworkLoads = true
                            webViewClient = object : WebViewClient() {
                                override fun onPageFinished(view: WebView, url: String) {
                                    view.evaluateJavascript("""
                                        (function() {
                                            var frame = document.getElementById("video");
                                            return frame.clientWidth >= 200 && frame.clientHeight >= 200 &&
                                                Math.abs(frame.clientHeight - window.innerHeight) <= 1;
                                        })()
                                    """.trimIndent()) { result ->
                                        frameSized = result == "true"
                                        view.postVisualStateCallback(1, object : WebView.VisualStateCallback() {
                                            override fun onComplete(requestId: Long) { frameVisible = true }
                                        })
                                    }
                                }
                            }
                            // Keep the production iframe, CSS and document mode. Replace only the external content.
                            val origin = "https://${context.packageName}"
                            val local = recordingPage("SYNTHETIC_1", origin).substringBefore("<script")
                                .replace(Regex("src=\"[^\"]+\""),
                                    "srcdoc=\"<body style='margin:0;background:#26b66b;height:100vh'></body>\"") +
                                "</body></html>"
                            check("youtube.com" !in local)
                            loadDataWithBaseURL("$origin/", local, "text/html", "UTF-8", null)
                        }
                    }, modifier = Modifier.fillMaxSize(), onRelease = { it.destroy() })
                }
                CalibrationChartViewport(Modifier.fillMaxWidth().weight(.55f)
                    .onGloballyPositioned { chartBounds = it.boundsInWindow() }) { bounded ->
                    Canvas(bounded) {
                        drawRect(Color(0xFFE0229B), Offset(0f, -size.height), Size(size.width, size.height * 2))
                    }
                }
            }
        }
    }
}
