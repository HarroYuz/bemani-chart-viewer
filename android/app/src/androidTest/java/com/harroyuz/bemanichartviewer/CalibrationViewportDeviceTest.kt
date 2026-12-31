package com.harroyuz.bemanichartviewer

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Color
import android.os.Handler
import android.os.Looper
import android.view.PixelCopy
import android.view.MotionEvent
import android.os.SystemClock
import org.junit.Assume.assumeTrue
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.*
import org.junit.Test
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/** Pixel-level assertion on the actual native WebView and Compose chart drawing, no network. */
class CalibrationViewportDeviceTest {
    @Test fun upperIframePaintsAndOverflowingChartCannotCoverIt() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val activity = instrumentation.startActivitySync(Intent(instrumentation.targetContext,
            CalibrationFixtureActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) as CalibrationFixtureActivity
        try {
            val deadline = android.os.SystemClock.elapsedRealtime() + 15_000
            while ((!activity.frameVisible || activity.videoBounds == null || activity.chartBounds == null)
                && android.os.SystemClock.elapsedRealtime() < deadline) Thread.sleep(100)
            assertTrue("Offline WebView has committed a drawable frame", activity.frameVisible)
            assertTrue("The iframe fills its measured slot and respects the minimum size", activity.frameSized)
            val top = requireNotNull(activity.videoBounds)
            val chart = requireNotNull(activity.chartBounds)
            assertTrue(top.bottom <= chart.top + 1)
            // Wait for one subsequent hardware-rendered frame after visual-state commit.
            instrumentation.waitForIdleSync()
            Thread.sleep(350)
            val done = CountDownLatch(1)
            var result = PixelCopy.ERROR_UNKNOWN
            lateinit var bitmap: Bitmap
            instrumentation.runOnMainSync {
                val decor = activity.window.decorView
                bitmap = Bitmap.createBitmap(decor.width, decor.height, Bitmap.Config.ARGB_8888)
                PixelCopy.request(activity.window, bitmap, { result = it; done.countDown() }, Handler(Looper.getMainLooper()))
            }
            assertTrue(done.await(10, TimeUnit.SECONDS))
            assertEquals(PixelCopy.SUCCESS, result)
            fun near(actual: Int, expected: Int): Boolean =
                kotlin.math.abs(Color.red(actual) - Color.red(expected)) < 12 &&
                    kotlin.math.abs(Color.green(actual) - Color.green(expected)) < 12 &&
                    kotlin.math.abs(Color.blue(actual) - Color.blue(expected)) < 12
            val topColor = Color.rgb(38, 182, 107)
            val chartColor = Color.rgb(224, 34, 155)
            val x = ((top.left + top.right) / 2).toInt()
            assertTrue("Upper iframe center is visibly green: expected native rendered content",
                near(bitmap.getPixel(x, ((top.top + top.bottom) / 2).toInt()), topColor))
            assertTrue("Upper iframe lower edge is not painted over by chart",
                near(bitmap.getPixel(x, (top.bottom - 8).toInt()), topColor))
            assertTrue("Chart actually paints inside its own slot",
                near(bitmap.getPixel(x, ((chart.top + chart.bottom) / 2).toInt()), chartColor))
            bitmap.recycle()
        } finally {
            instrumentation.runOnMainSync { activity.finish() }
        }
    }

    /** Opt-in only; exercises official visible player with an ordinary spoken, nonmusic clip. */
    @Test fun liveYoutubeVisiblePlayerClockAndImageAdvance() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        assumeTrue("Pass youtubeCalibrationLive=true to opt in to official YouTube network playback",
            InstrumentationRegistry.getArguments().getString("youtubeCalibrationLive") == "true")
        val activity = instrumentation.startActivitySync(Intent(instrumentation.targetContext,
            CalibrationFixtureActivity::class.java).putExtra("liveYoutube", true)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) as CalibrationFixtureActivity
        try {
            val state = requireNotNull(activity.liveState)
            fun snapshot(): Triple<Boolean, Int, String?> {
                lateinit var result: Triple<Boolean, Int, String?>
                instrumentation.runOnMainSync { result = Triple(state.ready, state.ms, state.error) }
                return result
            }
            val deadline = SystemClock.elapsedRealtime() + 30_000
            while (SystemClock.elapsedRealtime() < deadline && !snapshot().first && snapshot().third == null) Thread.sleep(150)
            assertTrue("YouTube player did not become ready: ${snapshot().third ?: "timeout"}", snapshot().first)
            val top = requireNotNull(activity.videoBounds)
            assertTrue("Embedded player viewport must be at least 200dp", top.width / activity.resources.displayMetrics.density >= 200 &&
                top.height / activity.resources.displayMetrics.density >= 200)
            val decor = activity.window.decorView
            val coords = IntArray(2)
            instrumentation.runOnMainSync { decor.getLocationOnScreen(coords) }
            val x = coords[0] + top.center.x
            val y = coords[1] + top.center.y
            val time = SystemClock.uptimeMillis()
            // Real tap on the visible iframe play control, no hidden JS playback or fetch.
            MotionEvent.obtain(time, time, MotionEvent.ACTION_DOWN, x, y, 0).also { event ->
                try { instrumentation.sendPointerSync(event) } finally { event.recycle() }
            }
            MotionEvent.obtain(time, time + 80, MotionEvent.ACTION_UP, x, y, 0).also { event ->
                try { instrumentation.sendPointerSync(event) } finally { event.recycle() }
            }
            val playDeadline = SystemClock.elapsedRealtime() + 25_000
            val before = snapshot().second
            while (SystemClock.elapsedRealtime() < playDeadline && snapshot().second < before + 500 && snapshot().third == null) Thread.sleep(150)
            assertTrue("Visible YouTube playback clock failed to advance: ${snapshot().third ?: "timed out"}",
                snapshot().second > before + 200)
            fun frame(): Bitmap {
                val done = CountDownLatch(1)
                var status = PixelCopy.ERROR_UNKNOWN
                lateinit var bitmap: Bitmap
                instrumentation.runOnMainSync {
                    bitmap = Bitmap.createBitmap(decor.width, decor.height, Bitmap.Config.ARGB_8888)
                    PixelCopy.request(activity.window, bitmap, { status = it; done.countDown() }, Handler(Looper.getMainLooper()))
                }
                assertTrue("PixelCopy timed out", done.await(10, TimeUnit.SECONDS))
                assertEquals(PixelCopy.SUCCESS, status)
                return bitmap
            }
            val first = frame()
            val clock = snapshot().second
            Thread.sleep(1500)
            val second = frame()
            assertTrue("Clock must still be advancing while visible pixels are sampled", snapshot().second > clock + 200)
            // Sample only the central picture; exclude iframe transport controls and outside chart.
            var changes = 0
            var colored = 0
            var samples = 0
            for (i in 1..18) for (j in 1..12) {
                val sx = (top.left + top.width * (.18f + .64f * i / 19)).toInt()
                val sy = (top.top + top.height * (.22f + .56f * j / 13)).toInt()
                val a = first.getPixel(sx, sy); val b = second.getPixel(sx, sy)
                fun difference(c: Int, d: Int) = kotlin.math.abs(Color.red(c) - Color.red(d)) +
                    kotlin.math.abs(Color.green(c) - Color.green(d)) + kotlin.math.abs(Color.blue(c) - Color.blue(d))
                if (difference(a, b) > 25) changes++
                if (Color.red(b) + Color.green(b) + Color.blue(b) > 90) colored++
                samples++
            }
            first.recycle(); second.recycle()
            assertTrue("Upper iframe picture is not black", colored > samples / 3)
            assertTrue("Upper iframe picture actually changes while its video clock advances", changes > samples / 20)
        } finally {
            instrumentation.runOnMainSync { activity.finish() }
        }
    }
}
