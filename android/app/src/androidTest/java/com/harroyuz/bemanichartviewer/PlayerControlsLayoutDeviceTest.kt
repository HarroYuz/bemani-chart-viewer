package com.harroyuz.bemanichartviewer

import android.content.Intent
import android.os.SystemClock
import android.view.MotionEvent
import androidx.test.platform.app.InstrumentationRegistry
import com.harroyuz.bemanichartviewer.data.Music
import org.junit.Assert.*
import org.junit.Test

class PlayerControlsLayoutDeviceTest {
    @Test fun headerCountsAndPermanentMusicRowKeepTheirHeightAcrossStates() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val activity = instrumentation.startActivitySync(Intent(instrumentation.targetContext,
            PlayerControlsFixtureActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) as PlayerControlsFixtureActivity
        try {
            val density = activity.resources.displayMetrics.density
            fun layout() {
                instrumentation.waitForIdleSync()
                Thread.sleep(120)
                instrumentation.waitForIdleSync()
            }
            val deadline = SystemClock.elapsedRealtime() + 5000
            while (activity.musicBounds == null && SystemClock.elapsedRealtime() < deadline) Thread.sleep(50)
            layout()
            val initial = requireNotNull(activity.musicBounds).height
            val header = requireNotNull(activity.headerBounds).height
            assertEquals(40f, initial / density, 1f)
            assertEquals(42f, header / density, 1f)

            fun check() {
                layout()
                assertEquals(initial, requireNotNull(activity.musicBounds).height, 1f)
                assertEquals(header, requireNotNull(activity.headerBounds).height, 1f)
                // Six-digit note counts must not wrap even in a narrow 320dp viewport.
                assertTrue(requireNotNull(activity.statsBounds).height / density <= 24f)
            }
            val fake = Music.CommunityTrack(12345678)
            instrumentation.runOnMainSync { activity.passed = 123456; activity.transport.select(fake, prepare = false) }
            check() // selected but disabled
            instrumentation.runOnMainSync { activity.transport.select(fake); activity.transport.progress(fake, 55) }
            check() // loading: synthetic transport has no media effects
            instrumentation.runOnMainSync { activity.transport.preview(true) }
            check() // silent preview
            instrumentation.runOnMainSync { activity.transport.preview(false); activity.transport.fail() }
            check() // failure
            instrumentation.runOnMainSync {
                activity.transport.select(Music.Video("SYNTHETIC_1", "TEST"), prepare = false)
            }
            check() // video calibration shortcut instead of music toggle

            // Click actual left source label; it opens the chooser state, rather than a separate right button.
            val bounds = requireNotNull(activity.musicBounds)
            val location = IntArray(2)
            instrumentation.runOnMainSync { activity.window.decorView.getLocationOnScreen(location) }
            val x = location[0] + bounds.left + 16 * density
            val y = location[1] + bounds.center.y
            val time = SystemClock.uptimeMillis()
            MotionEvent.obtain(time, time, MotionEvent.ACTION_DOWN, x, y, 0).also {
                try { instrumentation.sendPointerSync(it) } finally { it.recycle() }
            }
            MotionEvent.obtain(time, time + 80, MotionEvent.ACTION_UP, x, y, 0).also {
                try { instrumentation.sendPointerSync(it) } finally { it.recycle() }
            }
            layout()
            instrumentation.runOnMainSync { assertTrue(activity.transport.showSources) }
        } finally {
            instrumentation.runOnMainSync { activity.finish() }
        }
    }
}
