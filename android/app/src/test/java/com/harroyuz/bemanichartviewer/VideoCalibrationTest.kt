package com.harroyuz.bemanichartviewer

import com.harroyuz.bemanichartviewer.player.calibrationLayout
import com.harroyuz.bemanichartviewer.player.calibrationOrigin
import com.harroyuz.bemanichartviewer.player.musicPosition
import com.harroyuz.bemanichartviewer.player.chartPosition
import com.harroyuz.bemanichartviewer.player.recordingPage
import com.harroyuz.bemanichartviewer.player.youtubeCalibrationError
import org.jsoup.Jsoup
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.assertFalse
import org.junit.Test

class VideoCalibrationTest {
    @Test fun compactPortraitReservesActualYoutubeViewportBeforeChart() {
        for (height in listOf(470f, 540f, 620f, 790f)) {
            val layout = calibrationLayout(340f, height, online = true)
            assertTrue(layout.fitsVideo)
            assertFalse(layout.sideBySide)
            assertTrue(layout.videoHeightDp >= 202f)
            assertTrue(layout.videoHeightDp <= 260f)
        }
    }

    @Test fun landscapeKeepsVideoBesideChartInsteadOfRejectingIt() {
        val layout = calibrationLayout(710f, 340f, online = true)
        assertTrue(layout.fitsVideo)
        assertTrue(layout.sideBySide)
        assertTrue(layout.videoHeightDp >= 202f)
        assertFalse(calibrationLayout(180f, 640f, online = true).fitsVideo)
    }

    @Test fun officialIframeExistsWithoutWaitingForExternalApiAndUsesClientIdentity() {
        val origin = "https://com.harroyuz.bemanichartviewer"
        val page = Jsoup.parse(recordingPage("SYNTHETIC_1", origin, 12050))
        val iframe = requireNotNull(page.selectFirst("iframe#video"))
        val source = iframe.attr("src")
        assertTrue(source.startsWith("https://www.youtube.com/embed/SYNTHETIC_1?"))
        assertTrue(source.contains("enablejsapi=1"))
        assertTrue(source.contains("controls=1"))
        assertTrue(source.contains("start=12"))
        assertTrue(source.contains("origin=https%3A%2F%2Fcom.harroyuz.bemanichartviewer"))
        assertEquals("strict-origin-when-cross-origin", iframe.attr("referrerpolicy"))
        assertTrue(page.select("script").any { it.data().contains("new YT.Player('video'") })
        assertTrue(iframe.elementSiblingIndex() < page.selectFirst("script")!!.elementSiblingIndex())
    }

    @Test fun distinguishesNetworkScriptAndProviderEmbeddingFailures() {
        assertTrue(youtubeCalibrationError(-1).contains("脚本"))
        assertTrue(youtubeCalibrationError(153).contains("身份"))
        assertTrue(youtubeCalibrationError(101).contains("不允许嵌入"))
        assertTrue(youtubeCalibrationError(150).contains("不允许嵌入"))
    }

    @Test fun signedOffsetMatchesPausedChartAndVideoWithExistingTrim() {
        for (delay in listOf(-150, 0, 125)) {
            for ((chart, video) in listOf(3.25 to 9000, 15.125 to 2500, -0.5 to 1000)) {
                val origin = calibrationOrigin(chart, video, delay)
                assertEquals(video.toLong(), musicPosition(chart, origin / 1000.0, delay))
                assertEquals(chart, chartPosition(video, origin / 1000.0, delay), .001)
            }
        }
    }

    @Test fun linkAdjustmentCanBeRemovedForStorageAndRestoredOnAudioLoad() {
        val adjustment = 450
        val origin = calibrationOrigin(3.5, 10_000, 125)
        val stored = origin - adjustment
        assertEquals(10_000L, musicPosition(3.5, (stored + adjustment) / 1000.0, 125))
    }
}
