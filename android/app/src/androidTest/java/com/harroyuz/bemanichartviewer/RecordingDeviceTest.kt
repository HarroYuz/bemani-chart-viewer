package com.harroyuz.bemanichartviewer

import android.annotation.SuppressLint
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.test.platform.app.InstrumentationRegistry
import com.harroyuz.bemanichartviewer.data.Music
import com.harroyuz.bemanichartviewer.player.RecordingPlayer
import com.harroyuz.bemanichartviewer.player.Transport
import org.junit.Assert.*
import org.junit.Test
import java.util.concurrent.CountDownLatch
import java.util.concurrent.FutureTask
import java.util.concurrent.TimeUnit

/** Tests the WebView command and clock bridge using a local, non-networked test double. */
class RecordingDeviceTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private fun <T> main(block: () -> T): T {
        val action = FutureTask { block() }
        instrumentation.runOnMainSync(action)
        return action.get(8, TimeUnit.SECONDS)
    }

    @SuppressLint("SetJavaScriptEnabled")
    @Test fun recordingControlsFollowTheEmbeddedClockAndRespectLifecycle() {
        val loaded = CountDownLatch(1)
        val context = instrumentation.targetContext
        val clip = Music.Video("LOCAL_test1", "TEST", 12000)
        val t = main { Transport(context, 0.0, 100.0, listOf(clip), songKey = "TEST-recording-clock") }
        val view = main {
            WebView(context).apply {
                settings.javaScriptEnabled = true
                settings.blockNetworkLoads = true
                webViewClient = object : WebViewClient() {
                    override fun onPageFinished(view: WebView, url: String) = loaded.countDown()
                }
                loadDataWithBaseURL("https://example.invalid/", """
                    <html><body><script>
                    var ok=true, issue=0;
                    var p={state:5, time:0,
                      seekTo:function(x){this.time=x},
                      playVideo:function(){this.state=1},
                      pauseVideo:function(){this.state=2}};
                    function sample(){return [issue,ok,p.state,p.time,1]}
                    </script></body></html>
                """.trimIndent(), "text/html", "UTF-8", null)
            }
        }
        val session = main { RecordingPlayer(view, clip) }
        fun poll(command: String = "void 0") {
            val done = CountDownLatch(1)
            main {
                view.evaluateJavascript(command, null)
                session.poll(t)
                view.evaluateJavascript("void 0") { done.countDown() }
            }
            assertTrue(done.await(6, TimeUnit.SECONDS))
        }
        try {
            assertTrue(loaded.await(10, TimeUnit.SECONDS))
            main { t.toggleMusic(); t.bindRecording(session) }
            poll()
            main {
                assertTrue(t.ready)
                assertFalse(t.playing)
                t.toggle()
                t.advance(.016, 0)
            }
            poll()
            poll("p.time=17.25")
            main {
                t.advance(.016, 0)
                assertTrue(t.playing)
                assertTrue(t.position in 5.25..5.47)
            }
            poll("p.state=2")
            main {
                assertFalse(t.playing)
                assertEquals(5.25, t.position, .001)
                t.seek(21.0)
                t.toggle()
                t.advance(.016, 0)
            }
            poll()
            main {
                t.advance(.016, 0)
                assertTrue(t.position in 21.0..21.22)
                t.foreground = false
                t.pause()
            }
            poll("p.state=1")
            main { assertFalse(t.playing) }
            poll("issue=150")
            main { assertTrue(t.failed); assertFalse(t.enabled) }
        } finally {
            main { t.release(); t.unbindRecording(session); session.dispose() }
        }
    }
}
