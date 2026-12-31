package com.harroyuz.bemanichartviewer

import com.harroyuz.bemanichartviewer.data.Hit
import com.harroyuz.bemanichartviewer.data.Sequence
import com.harroyuz.bemanichartviewer.data.Style
import com.harroyuz.bemanichartviewer.player.HighwayProjection
import com.harroyuz.bemanichartviewer.player.gtdrPreviewVisibleMs
import com.harroyuz.ddrchartviewer.domain.TimingEvent
import org.junit.Assert.assertEquals
import org.junit.Test

class HighwayProjectionTest {
    private val score = Sequence(listOf(0.0, 4.0, 8.0, 12.0), listOf(
        TimingEvent(0.0, 120.0), TimingEvent(4.0, 240.0)
    ), 16.0, listOf(Hit(3.0, 1, 6.0)))
    private val height = 400f
    private val setting = 550

    @Test fun everyGtdrInstrumentUsesEqualPixelDistanceForEqualSecondsThroughBpmChanges() {
        for (style in listOf(Style.DRUM, Style.GUITAR, Style.BASS)) {
            val before = HighwayProjection(score, style, .5, height, setting, 240.0)
            val across = HighwayProjection(score, style, 1.5, height, setting, 240.0)
            val after = HighwayProjection(score, style, 2.5, height, setting, 240.0)
            val expectedPxPerSecond = height * .85 * setting / 360
            // 3 beats at .5 + 1 sec, 6 beats at 1.5 + 1 sec (across change),
            // 10 beats at 2.5 + 1 sec. All must travel the same distance.
            assertEquals(expectedPxPerSecond, before.distancePx(3.0), .0001)
            assertEquals(expectedPxPerSecond, across.distancePx(6.0), .0001)
            assertEquals(expectedPxPerSecond, after.distancePx(10.0), .0001)
            assertEquals(expectedPxPerSecond,
                HighwayProjection(score, style, 1.5, height, setting, 120.0).distancePx(6.0), .0001)
            // Actual duration of a hold spanning BPM change, not just its beat count.
            assertEquals(expectedPxPerSecond,
                before.distancePx(6.0) - before.distancePx(3.0), .0001)
        }
    }

    @Test fun inverseDragAndVisibleWindowUseSameProjectionAcrossBpmChange() {
        val p = HighwayProjection(score, Style.DRUM, 1.5, height, setting, 240.0)
        val oneSecond = p.distancePx(6.0).toFloat()
        assertEquals(2.5, p.positionAfterDrag(oneSecond, upward = false), .0001)
        assertEquals(2.5, p.positionAfterDrag(-oneSecond, upward = true), .0001)
        assertEquals(.5, p.positionAfterDrag(-oneSecond, upward = false), .0001)
        assertEquals(score.clock.beatAt(1.5 + height / p.pixelsPerUnit), p.maxVisibleBeat(height), .0001)
        assertEquals((height * .88 / p.pixelsPerUnit * 1000).toInt(), gtdrPreviewVisibleMs(setting))
    }

    @Test fun voltexRetainsBeatSpacingAndBeatBasedDrag() {
        val before = HighwayProjection(score, Style.VOLTEX, .5, height, setting, 240.0)
        val after = HighwayProjection(score, Style.VOLTEX, 2.5, height, setting, 240.0)
        val expectedPxPerBeat = height * .85 * (setting / 240.0) / 6
        assertEquals(expectedPxPerBeat * 2, before.distancePx(3.0), .0001)
        assertEquals(expectedPxPerBeat * 2, after.distancePx(8.0), .0001)
        assertEquals(1.5, before.positionAfterDrag(before.distancePx(3.0).toFloat(), false), .0001)
    }
}
