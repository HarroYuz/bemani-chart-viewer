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

/** Debug-only offline fixture. Upper WebView displays an actual local iframe; lower Canvas
 * deliberately attempts to paint through it and must be clipped by the production viewport. */
class CalibrationFixtureActivity : ComponentActivity() {
    @Volatile var videoBounds: Rect? = null
    @Volatile var chartBounds: Rect? = null
    @Volatile var frameVisible = false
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
                                    view.postVisualStateCallback(1, object : WebView.VisualStateCallback() {
                                        override fun onComplete(requestId: Long) { frameVisible = true }
                                    })
                                }
                            }
                            loadDataWithBaseURL("https://${context.packageName}/", """
                              <!doctype html><html><head><meta name="viewport" content="width=device-width,initial-scale=1">
                              <style>html,body,iframe{margin:0;border:0;width:100%;height:100%;display:block}</style></head>
                              <body><iframe title="Offline fixture" srcdoc="<body style='margin:0;background:#26b66b;height:100vh'></body>"></iframe></body>
                              </html>
                            """.trimIndent(), "text/html", "UTF-8", null)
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
