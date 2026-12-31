package com.harroyuz.bemanichartviewer

import com.harroyuz.bemanichartviewer.player.CalibrationWatchdog
import org.junit.Assert.*
import org.junit.Test

class CalibrationWatchdogTest {
    private fun CalibrationWatchdog.frame(
        at: Long, mode: Int, position: Int = 0, duration: Int = 123_000, blocked: Boolean = false
    ) = sample(at, 2, true, mode, position, duration, blocked)

    @Test fun startupReportsLastStageAndHandshakeWithoutMetadataExpires() {
        val watch = CalibrationWatchdog(0)
        assertNull(watch.failure(17_999))
        assertTrue(watch.failure(18_000)!!.contains("API"))
        watch.sample(18_000, 1, false, -1, 0, 0, false)
        assertTrue(watch.failure(18_000)!!.contains("iframe"))
        watch.frame(19_000, -1, duration = 0)
        watch.frame(39_000, -1, duration = 0)
        assertTrue(watch.failure(39_000)!!.contains("视频信息"))
    }

    @Test fun lateCallbacksCannotOverwriteNewSamplesOrASeek() {
        val watch = CalibrationWatchdog(0)
        watch.frame(0, 2)
        val stale = watch.poll(0)!!
        assertNull(watch.poll(1_799))
        val next = watch.poll(1_800)!!
        assertFalse(watch.accept(stale))
        assertTrue(watch.accept(next))
        assertFalse(watch.accept(next))
        val beforeSeek = watch.poll(2_000)!!
        watch.command(2_001, false)
        assertFalse(watch.accept(beforeSeek))
        watch.sample(5_900, 2, false, -1, 0, 0, false)
        assertTrue(watch.failure(6_000)!!.contains("停止响应"))
    }

    @Test fun queuedOrUnstartedRepliesDoNotAcknowledgePlay() {
        val watch = CalibrationWatchdog(0)
        watch.frame(0, 5)
        watch.command(100, true)
        watch.frame(2_100, -1)
        assertNull(watch.failure(2_100))
        assertTrue(watch.needsTap)
        watch.frame(15_100, 5)
        assertTrue(watch.failure(15_100)!!.contains("未开始"))
        assertFalse(watch.settled)
    }

    @Test fun playingBufferingAndLostPlaybackHaveBoundedStalls() {
        for (mode in listOf(1, 3, -1, 5)) {
            val watch = CalibrationWatchdog(0)
            watch.frame(0, 1)
            watch.frame(1_000, 1, 1_000)
            watch.frame(12_900, mode, 1_000)
            assertNull(watch.failure(12_900))
            assertTrue(watch.failure(13_000)!!.contains("停滞"))
        }
    }

    @Test fun blockedPlayCanWaitForRealUserGestureAndPauseCanWaitForCalibration() {
        val watch = CalibrationWatchdog(0)
        watch.frame(0, 5)
        watch.command(100, true)
        watch.frame(200, -1, blocked = true)
        watch.frame(60_000, 5, blocked = true)
        assertTrue(watch.needsTap)
        assertFalse(watch.settled)
        assertNull(watch.failure(60_000))
        watch.frame(60_100, 1, 700)
        assertFalse(watch.needsTap)
        watch.frame(60_200, 2, 700)
        assertFalse(watch.settled)
        watch.frame(60_400, 2, 700)
        assertTrue(watch.settled)
        watch.frame(160_400, 2, 700)
        assertNull(watch.failure(160_400))
    }
}
