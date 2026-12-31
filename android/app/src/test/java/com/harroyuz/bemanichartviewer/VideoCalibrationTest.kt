package com.harroyuz.bemanichartviewer

import com.harroyuz.bemanichartviewer.player.calibrationOrigin
import com.harroyuz.bemanichartviewer.player.musicPosition
import com.harroyuz.bemanichartviewer.player.chartPosition
import org.junit.Assert.assertEquals
import org.junit.Test

class VideoCalibrationTest {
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
