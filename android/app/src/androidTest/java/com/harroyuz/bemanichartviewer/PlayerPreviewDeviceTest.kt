package com.harroyuz.bemanichartviewer

import android.view.View
import androidx.test.platform.app.InstrumentationRegistry
import com.harroyuz.bemanichartviewer.player.Transport
import com.harroyuz.bemanichartviewer.player.claimScreenAwake
import org.junit.Assert.*
import org.junit.Test

class PlayerPreviewDeviceTest {
    @Test fun previewPreservesPositionAndScreenFlagIsScoped() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        instrumentation.runOnMainSync {
            val context = instrumentation.targetContext
            val transport = Transport(context, 0.0, 30.0, emptyList(), songKey = "TEST-preview-stat")
            val view = View(context)
            try {
                transport.seek(12.0)
                transport.preview(true)
                assertTrue(transport.previewing)
                assertTrue(transport.playing)
                assertEquals(0.0, transport.position, 0.0)
                val release = claimScreenAwake(view)
                assertTrue(view.keepScreenOn)
                transport.advance(.25, 0)
                assertEquals(.25, transport.position, .0001)
                transport.preview(false)
                release()
                assertFalse(view.keepScreenOn)
                assertFalse(transport.playing)
                assertFalse(transport.previewing)
                assertEquals(12.0, transport.position, .0001)
                // Releasing the player won't disable a pre-existing keep-screen-on requirement.
                view.keepScreenOn = true
                claimScreenAwake(view).invoke()
                assertTrue(view.keepScreenOn)
            } finally {
                transport.release()
            }
        }
    }
}
