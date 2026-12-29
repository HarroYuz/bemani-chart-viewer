package com.harroyuz.bemanichartviewer

import com.harroyuz.bemanichartviewer.data.Filters
import com.harroyuz.bemanichartviewer.data.Game
import com.harroyuz.bemanichartviewer.data.MusicFilter
import com.harroyuz.bemanichartviewer.data.PlayFilter
import com.harroyuz.bemanichartviewer.ui.BrowserFilterSection
import com.harroyuz.bemanichartviewer.ui.browserFilterSections
import com.harroyuz.bemanichartviewer.ui.browserFilterSummary
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BrowserFiltersTest {
    @Test
    fun everySupportedGameRetainsItsFilterChoices() {
        val common = setOf(
            BrowserFilterSection.PLAY, BrowserFilterSection.MUSIC, BrowserFilterSection.DIFFICULTY,
            BrowserFilterSection.LEVEL, BrowserFilterSection.VERSION,
        )
        assertEquals(common + BrowserFilterSection.FRACTION,
            browserFilterSections(Game.DDR, Filters(), true).toSet())
        assertEquals(common, browserFilterSections(Game.GTDR, Filters(), true).toSet())
        assertEquals(common + BrowserFilterSection.PEAK,
            browserFilterSections(Game.SDVX, Filters(), true).toSet())
        assertFalse(BrowserFilterSection.PLAY in browserFilterSections(Game.DDR, Filters(), false))
        assertTrue(BrowserFilterSection.PLAY in browserFilterSections(Game.DDR, Filters(play = PlayFilter.BEST), false))
    }

    @Test
    fun perSectionResetDoesNotDiscardOtherCriteria() {
        val filters = Filters(favorites = true, play = PlayFilter.COMBO,
            levels = listOf(3, 7), difficulties = listOf("BAS", "EXP"),
            versions = listOf("A", "WORLD"), tag = "稼动中", peak = "NOTES",
            music = MusicFilter.CACHED, fractions = listOf(".2"))
        val expected = mapOf(
            BrowserFilterSection.PLAY to filters.copy(play = PlayFilter.ALL),
            BrowserFilterSection.MUSIC to filters.copy(music = MusicFilter.ALL),
            BrowserFilterSection.DIFFICULTY to filters.copy(difficulties = emptyList()),
            BrowserFilterSection.LEVEL to filters.copy(levels = emptyList()),
            BrowserFilterSection.VERSION to filters.copy(versions = emptyList()),
            BrowserFilterSection.FRACTION to filters.copy(fractions = emptyList()),
            BrowserFilterSection.PEAK to filters.copy(peak = ""),
        )
        BrowserFilterSection.entries.forEach {
            assertEquals(expected.getValue(it), it.reset(filters))
        }
    }

    @Test
    fun collapsedSummaryIncludesAllActiveFiltersAndCorrectSectionLabels() {
        assertEquals("", browserFilterSummary(Filters()))
        val filters = Filters(favorites = true, play = PlayFilter.BEST,
            levels = listOf(7, 3), difficulties = listOf("EXP"), versions = listOf("V1"),
            tag = "长曲", peak = "NOTES", music = MusicFilter.AVAILABLE, fractions = listOf(".1"))
        val summary = browserFilterSummary(filters)
        listOf("已收藏", "长曲", "Best", "有在线音乐", "难度 EXP", "等级 3/7",
            "小数定数 .1", "雷达：NOTES", "版本 1 项").forEach {
            assertTrue("summary missing $it", summary.contains(it))
        }
        assertEquals("3.xx/7.xx", BrowserFilterSection.LEVEL.summary(filters, Game.GTDR))
        assertEquals("3/7", BrowserFilterSection.LEVEL.summary(filters, Game.DDR))
        assertEquals("全部", BrowserFilterSection.VERSION.summary(Filters(), Game.SDVX))
    }
}
