package com.harroyuz.bemanichartviewer

import androidx.test.platform.app.InstrumentationRegistry
import com.harroyuz.bemanichartviewer.data.Music
import com.harroyuz.bemanichartviewer.player.Transport
import com.harroyuz.bemanichartviewer.player.CalibrationVideoState
import org.junit.Assert.*
import org.junit.Test
import java.util.UUID
import java.util.concurrent.FutureTask
import java.util.concurrent.TimeUnit

/** No WebView/network needed: the main player never enables YouTube audio. */
class RecordingDeviceTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private fun <T> main(block: () -> T): T {
        val action = FutureTask { block() }
        instrumentation.runOnMainSync(action)
        return action.get(8, TimeUnit.SECONDS)
    }

    @Test fun failureAndRetryClearPlaybackButPreserveTheCalibrationPosition() = main {
        val state = CalibrationVideoState(42_500)
        state.ready = true
        state.playing = true
        state.settled = true
        state.duration = 90_000
        state.resetVideo("未联网")
        assertFalse(state.ready || state.playing || state.settled)
        assertEquals("未联网", state.error)
        assertEquals(42_500, state.clock.position())
        state.resetVideo()
        assertNull(state.error)
        assertFalse(state.ready || state.playing || state.settled)
        assertEquals(0, state.duration)
        assertEquals(42_500, state.ms)
    }

    @Test fun videoCalibrationSavesAnchorWithoutEnablingHiddenPlayback() {
        val context = instrumentation.targetContext
        val clip = Music.Video("LOCAL_test1", "TEST", 12000)
        val key = "TEST-recording-${UUID.randomUUID()}"
        main {
            val t = Transport(context, 0.0, 100.0, listOf(clip), songKey = key)
            try {
                t.toggleMusic()
                assertTrue(t.showVideoCalibration)
                assertFalse(t.enabled)
                assertFalse(t.playing)
                t.saveVideoCalibration(5.25, 17_250)
                assertFalse(t.showVideoCalibration)
                assertEquals(-12000, t.savedStart())
                assertEquals(17_250, t.calibrationVideoMs(5.25))
                assertFalse(t.enabled)
                assertFalse(t.playing)
                t.toggle()
                t.advance(.1, 0)
                assertTrue(t.playing)
                assertFalse(t.enabled)
                assertEquals(5.35, t.position, .001)
                val reopened = Transport(context, 0.0, 100.0, listOf(clip), songKey = key)
                assertEquals(17_250, reopened.calibrationVideoMs(5.25))
                reopened.release()
            } finally {
                t.release()
            }
        }
    }
}
