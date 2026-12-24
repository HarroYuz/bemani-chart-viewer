package com.harroyuz.bemanichartviewer

import android.graphics.BitmapFactory
import androidx.test.platform.app.InstrumentationRegistry
import com.harroyuz.bemanichartviewer.data.Style
import com.harroyuz.bemanichartviewer.score.ChartKey
import com.harroyuz.bemanichartviewer.score.Pool
import com.harroyuz.bemanichartviewer.score.ResultRow
import com.harroyuz.bemanichartviewer.score.ScoreChart
import com.harroyuz.bemanichartviewer.ui.danceRankDrawable
import com.harroyuz.bemanichartviewer.ui.flareDrawable
import org.junit.Assert.*
import org.junit.Test

class ScoreBadgeDeviceTest {
    private val resources = InstrumentationRegistry.getInstrumentation().targetContext.resources
    private val chart = ScoreChart(ChartKey("1", Style.SP, "3"), "Song", "Artist", "EXP", 1800, Pool.GOLD)

    private fun assertImage(name: String, id: Int?) {
        val resource = requireNotNull(id)
        assertEquals(name, resources.getResourceEntryName(resource))
        val image = requireNotNull(BitmapFactory.decodeResource(resources, resource))
        assertTrue(image.width > 0 && image.height > 0 && image.hasAlpha())
        image.recycle()
    }

    @Test fun everyDanceGradeHasTheRightWordmark() {
        val labels = listOf("aaa", "aa_plus", "aa", "aa_minus", "a_plus", "a", "a_minus", "b_plus",
            "b", "b_minus", "c_plus", "c", "c_minus", "d_plus", "d", "e")
        labels.forEachIndexed { grade, label ->
            assertImage("grade_$label", ResultRow(chart, 990000, grade, 3).danceRankDrawable())
        }
    }

    @Test fun normalIsUnbadgedAndMedalsOnlyAppearOnDanceCharts() {
        val row = ResultRow(chart, 990000, 1, 7)
        assertNull(row.flareDrawable())
        for (level in 1..10) {
            val name = if (level == 10) "ex" else level.toString()
            assertImage("flare_$name", row.copy(flare = level).flareDrawable())
        }
        for (style in listOf(Style.DRUM, Style.BASS, Style.GUITAR, Style.VOLTEX)) {
            val song = chart.copy(key = ChartKey("1", style, "test"))
            val other = ResultRow(song, 9000, 1, 2)
            assertNull(other.danceRankDrawable())
            assertNull(other.flareDrawable())
        }
    }
}
