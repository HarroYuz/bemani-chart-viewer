package com.harroyuz.bemanichartviewer

import com.harroyuz.bemanichartviewer.data.*
import com.harroyuz.bemanichartviewer.score.*
import com.harroyuz.bemanichartviewer.ui.destinationFor
import com.harroyuz.bemanichartviewer.ui.tabs
import com.harroyuz.iidxchartviewer.app.AppDestination.*
import org.junit.Assert.*
import org.junit.Test

class ScoreBoardTest {
    @Test fun tabsStayValidAcrossEveryGameSwitch() {
        assertEquals(listOf(CATALOG, HISTORY, RADAR, SETTINGS), Game.IIDX.tabs())
        assertEquals(listOf(CATALOG, HISTORY, BEST, SETTINGS), Game.DDR.tabs())
        assertEquals(Game.DDR.tabs(), Game.GTDR.tabs())
        assertEquals(listOf(CATALOG, HISTORY, BEST, RADAR, SETTINGS), Game.SDVX.tabs())
        Game.entries.forEach { game ->
            assertEquals(SETTINGS, game.tabs().last())
            Game.entries.flatMap { it.tabs() }.forEach { current ->
                val next = game.destinationFor(current)
                assertTrue(next in game.tabs())
                if (current in game.tabs()) assertEquals(current, next)
            }
        }
        assertEquals(BEST, Game.DDR.destinationFor(RADAR))
        assertEquals(RADAR, Game.IIDX.destinationFor(BEST))
    }

    private fun score(
        id: Int, style: Style, pool: Pool, level: Int = 1800, code: String = "3",
        points: Int = 990000, clear: Int = 3, grade: Int = 0,
    ) = ResultRow(ScoreChart(ChartKey(id.toString(), style, code), "Song $id", "Artist", "EXP", level, pool),
        points, grade, clear, flare = if (style == Style.SP || style == Style.DP) 10 else 0)

    private fun board(game: Game, rows: List<ResultRow>, catalog: List<Track> = emptyList()) =
        ScoreBoard(ScoreSnapshot(game, rows, 10), catalog)

    @Test fun flareUsesOfficialLevelsOnlyAndTakesThirtyPerEraPerStyle() {
        val rows = listOf(Pool.CLASSIC, Pool.WHITE, Pool.GOLD).flatMapIndexed { group, pool ->
            (1..31).map { score(group * 100 + it, Style.SP, pool, points = 900000 + it) }
        }
        val dp = score(1, Style.DP, Pool.CLASSIC, code = "7")
        val failed = score(333, Style.SP, Pool.GOLD, 1900, clear = 1)
        val assist = failed.copy(clear = 2)
        val duplicate = rows[1].copy(points = 999990)
        val b = board(Game.DDR, rows + dp + failed + assist + duplicate)
        val single = b.rankings.getValue(Division.SP)
        assertEquals(90, single.best.size)
        assertEquals(30, single.targets.getValue(Pool.GOLD).size)
        assertEquals(1040 * 90, single.total)
        assertEquals("WORLD", Flare.name(single.total))
        assertEquals(1040, b.rankings.getValue(Division.DP).total)
        assertFalse(rows.first().key in b.targets)
        assertFalse(failed.key in b.targets)
        assertEquals(duplicate, single.targets.getValue(Pool.CLASSIC).first().row)
        assertEquals(0, Flare.value(20, 2))
        assertEquals(Pool.WHITE, dancePool(17))
        assertEquals(Pool.GOLD, dancePool(18))
    }

    @Test fun skillTakesOnePerSongAcrossGuitarAndBassButKeepsDrumsIndependent() {
        val d = score(305, Style.DRUM, Pool.OTHER, 999, "mst", 9525, 3, 6)
        val g = score(305, Style.GUITAR, Pool.OTHER, 996, "mst", 9000, 2, 5)
        val b = score(305, Style.BASS, Pool.OTHER, 965, "mst", 9825, 3, 6)
        val extra = listOf(Pool.CLASSIC, Pool.REMOVED).mapIndexed { i, pool ->
            score(90 + i, Style.GUITAR, pool, 999, "mst", 10000, 4, 6)
        }
        val board = board(Game.GTDR, extra + listOf(d, g, b, b.copy(auto = true), d.copy(clear = 1)))
        assertEquals("190.30", Game.GTDR.ratingText(d.rating))
        assertEquals("95.25%", d.scoreText)
        assertEquals(19030, board.rankings.getValue(Division.DM).total)
        assertEquals(18962, board.rankings.getValue(Division.GF).total)
        assertEquals(setOf(b.key, d.key), board.targets)
    }

    @Test fun hotAndOtherHaveSeparateCapsAndAutomaticResultsDoNotCount() {
        val rows = (0 until 75).map {
            score(it, Style.DRUM, if (it < 26) Pool.HOT else Pool.OTHER, 999, "ext", 9000 + it, 2, 5)
        }
        val ranking = board(Game.GTDR, rows + rows.first().copy(points = 10000, auto = true)).rankings.getValue(Division.DM)
        assertEquals(50, ranking.best.size)
        assertEquals(25, ranking.targets.getValue(Pool.HOT).size)
        assertTrue(ranking.best.none { it.row.auto || it.row.key == rows.first().key })
    }

    @Test fun volforceUsesNablaCoefficientsFloorsPerChartAndCountsMultipleChartsOfOneSong() {
        val mxm = score(1910, Style.VOLTEX, Pool.BEST, 1930, "maximum", 9_900_000, 5, 10)
        val exh = score(1910, Style.VOLTEX, Pool.BEST, 1700, "exhaust", 9_850_000, 3, 9)
        assertEquals(425, mxm.rating)
        assertEquals(348, exh.rating)
        assertEquals(202, mxm.copy(clear = 1, points = 10_000_000).rating)
        assertEquals(445, mxm.copy(clear = 6, points = 10_000_000).rating)
        val low = (1..51).map { score(it, Style.VOLTEX, Pool.BEST, 300, "novice", 10_000_000, 2, 8) }
        val result = board(Game.SDVX, low + listOf(mxm, mxm, exh))
        val ranking = result.rankings.getValue(Division.VF)
        assertEquals(50, ranking.best.size)
        assertTrue(mxm.key in result.targets && exh.key in result.targets)
        assertEquals("3.653", Game.SDVX.ratingText(ranking.total))
    }

    @Test fun multipleIdsResolvingToOneLocalSheetMustRemainUnlinkedInBothDirections() {
        val first = score(1, Style.SP, Pool.CLASSIC)
        val second = first.copy(chart = first.chart.copy(key = first.key.copy(id = "2")))
        val t = Track("target", first.chart.title, "", "", 17, listOf(Sheet(Style.SP, "3", "EXP", 1800, "18")))
        val b = board(Game.DDR, listOf(first, second), listOf(t))
        assertTrue(b.linked.isEmpty())
        assertTrue(b.entries.all { it.sheet == null })
        assertEquals(2, b.entries.size)
    }

    @Test fun ddrMatchesIgnoreConstantsButNeverDisambiguateByALooseTitle() {
        val sheet = Sheet(Style.SP, "3", "EXP", 1855, "18.55")
        fun track(id: String, level: Int, tag: String = "") = Track(id, "Song 12", "Artist", "", 17,
            listOf(sheet.copy(level = level)), tag = tag, bjmId = 12)
        val row = score(12, Style.SP, Pool.GOLD)
        val active = track("abc", 1855)
        assertTrue(board(Game.DDR, listOf(row), listOf(active, track("def", 1855))).linked.isEmpty())
        assertTrue(board(Game.DDR, listOf(row), listOf(track("def", 1745))).linked.isEmpty())
        val b = board(Game.DDR, listOf(row), listOf(active, track("def", 1800, "删除曲")))
        assertEquals(row, b.linked[sheet.key(active.id)])
        assertTrue(Filters(play = PlayFilter.BEST).match(active, sheet, emptySet(), board = b))
        assertFalse(Filters(play = PlayFilter.UNPLAYED).match(active, sheet, emptySet(), board = b))
        assertFalse(Filters(play = PlayFilter.COMBO).match(active, sheet, emptySet(), board = b))
        assertTrue(Filters(play = PlayFilter.PASSED).match(active, sheet, emptySet(), board = b))
    }
}
