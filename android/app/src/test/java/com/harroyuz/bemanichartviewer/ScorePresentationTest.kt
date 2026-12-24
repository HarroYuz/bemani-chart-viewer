package com.harroyuz.bemanichartviewer

import com.harroyuz.bemanichartviewer.data.Game
import com.harroyuz.bemanichartviewer.data.Sheet
import com.harroyuz.bemanichartviewer.data.Style
import com.harroyuz.bemanichartviewer.data.Track
import com.harroyuz.bemanichartviewer.score.*
import com.harroyuz.bemanichartviewer.ui.*
import org.junit.Assert.*
import org.junit.Test

class ScorePresentationTest {
    private fun result(style: Style, clear: Int) = ResultRow(
        ScoreChart(ChartKey("1", style, "test"), "Song", "Artist", "", 900, Pool.BEST),
        points = 9000, grade = 1, clear = clear,
    )

    @Test fun danceCompactComboNamesAndFullNamesStayDistinct() {
        val rows = (7..10).map { result(Style.SP, it) }
        assertEquals(listOf("FC", "GFC", "PFC", "MFC"), rows.map { it.lampName(true) })
        assertEquals(listOf("Good FC", "Great FC", "PFC", "MFC"), rows.map { it.lampName(false) })
        assertEquals("LIFE 4", result(Style.DP, 6).lampName(false))
        assertEquals("IN TARGET", rows.first().targetName())
    }

    @Test fun bandShowsInstrumentSpecificLampsAndAutoTakesPrecedence() {
        listOf(Style.DRUM, Style.GUITAR, Style.BASS).forEach { style ->
            val fc = result(style, 3)
            assertEquals("FULL COMBO", fc.lampName(false))
            assertEquals("FC", fc.lampName(true))
            assertEquals("EXCELLENT", fc.copy(clear = 4).lampName(false))
            assertEquals("EXC", fc.copy(clear = 4).lampName(true))
            assertEquals("AUTO", fc.copy(auto = true).lampName(false))
            assertEquals("90.00%", fc.scoreText)
            assertEquals("BEST 50", fc.targetName())
        }
    }

    @Test fun sdvxKeepsHardAndMaxxiveDistinctInEverySize() {
        val rows = (1..6).map { result(Style.VOLTEX, it) }
        assertEquals(listOf("PLAY", "COMP", "HARD", "MAXX", "UC", "PUC"), rows.map { it.lampName(true) })
        assertEquals(listOf("PLAYED", "COMPLETE", "HARD COMPLETE", "MAXXIVE COMPLETE", "UC", "PUC"),
            rows.map { it.lampName(false) })
        assertEquals("BEST 50", rows.last().targetName())
    }

    @Test fun documentCanBeReadBeforeTheLocalCatalogIsReady() {
        val data = """[{"song_id":1910,"difficulty":"MXM","score":9900000,"grade":"S","clear":"UC"}]"""
        val input = ScoreImport.read(data, Game.SDVX)
        assertFalse(input.bjm)
        val track = Track("1910", "Song", "Artist", "", 1,
            listOf(Sheet(Style.VOLTEX, "maximum", "MXM", 1930, "19.3")))
        val result = ScoreImport.resolve(input, listOf(track), 1) { error("unexpected database lookup") }
        assertEquals("UC", result.rows.single().lamp)
        assertTrue(ScoreImport.read("""[{"music_id":1910,"music_type":4,"score":9900000}]""", Game.SDVX).bjm)
    }
}
