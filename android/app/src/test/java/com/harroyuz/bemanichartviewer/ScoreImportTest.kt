package com.harroyuz.bemanichartviewer

import com.harroyuz.bemanichartviewer.data.*
import com.harroyuz.bemanichartviewer.score.*
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class ScoreImportTest {
    @get:Rule val temp = TemporaryFolder()
    private val dance = Track("d", "My, \"song\"", "Artist", "A20", 17, listOf(
        Sheet(Style.SP, "3", "EXP", 1840, "18.40"),
        Sheet(Style.DP, "7", "EXP", 1750, "17.50"),
    ), bjmId = 38572)
    private val band = Track("0305", "DAY DREAM", "Artist", "", 1,
        listOf(Sheet(Style.BASS, "mst", "MAS", 965, "9.65")))
    private val voltex = Track("1910", "VOLAQUAS", "Artist", "", 1,
        listOf(Sheet(Style.VOLTEX, "maximum", "MXM", 1930, "19.3")))

    @Test fun csvCanUseBomCrLfDoubledQuotesAndExactUniqueTitles() {
        val file = "\uFEFFgame,title,style,difficulty,grade,score,clear,flare\r\n" +
            "DDR,\"My, \"\"song\"\"\",DP,EXP,AA-,901000,CLEAR,EX\r\n"
        val row = ScoreImport.parse(file, Game.DDR, listOf(dance), 5).rows.single()
        assertEquals(Style.DP, row.style)
        assertEquals(Pool.GOLD, row.chart.pool)
        assertEquals("7", row.key.code)
        assertEquals(1016, row.rating)
        assertEquals(1700, row.chart.level)
        assertEquals(3, row.grade)
        assertTrue(runCatching { ScoreImport.parse(file, Game.DDR, listOf(dance, dance), 5) }.isFailure)
    }

    @Test fun decimalPercentUsesExactHundredthsAndRequiresKnownPool() {
        val header = "song_id,style,difficulty,achievement,grade,clear,group\n"
        val input = header + "305,BASS,MAS,98.25%,SS,FC,OTHER"
        val row = ScoreImport.parse(input, Game.GTDR, listOf(band), 1).rows.single()
        assertEquals(9825, row.points)
        assertEquals(18962, row.rating)
        assertEquals("0305", row.key.id)
        val invalid = listOf(input.replace("OTHER", "?"), input.replace("98.25", "98.256"),
            input.replace("98.25", "101"), input.replace("BASS", "SP"))
        invalid.forEach { assertTrue(runCatching { ScoreImport.parse(it, Game.GTDR, listOf(band), 1) }.isFailure) }
    }

    @Test fun validJsonHasPersonalRadarInHundredthsAndDistinctChartRadar() {
        val data = """{"game":"SDVX","player_radar":[1,2,3,4,5,6],
            "scores":[{"song_id":1910,"difficulty":"MXM","score":9900000,"grade":"S","clear":"UC"}]}"""
        val snapshot = ScoreImport.parse(data, Game.SDVX, listOf(voltex), 9)
        assertEquals(listOf(1,2,3,4,5,6), snapshot.radar)
        assertEquals(425, snapshot.rows.single().rating)
        assertTrue(runCatching { ScoreImport.parse(data, Game.GTDR, listOf(band), 9) }.isFailure)
        assertTrue(runCatching { ScoreImport.parse(data.replace("5,6", "5"), Game.SDVX, listOf(voltex), 9) }.isFailure)
        val song = Catalogs.voltPage(org.json.JSONArray("""[{"id":1910,"title_name":"VOLAQUAS",
          "difficulty":[{"difstr":"maximum","difnum":"19.3","radar":{"tricky":57,"one_hand":105,
          "hand_trip":59,"tsumami":51,"peak":125,"notes":163}}]}]""")).single()
        assertEquals(listOf(163, 125, 51, 57, 59, 105), song.sheets.single().radar)
        assertEquals("NOTES", song.sheets.single().peak)
    }

    @Test fun localAndTwoAccountsAreIsolatedAndReopenAfterColdStart() {
        val root = temp.newFolder("scores")
        val file = "song_id,style,difficulty,grade,score,clear,flare\n38572,SP,EXP,AAA,990000,PFC,EX"
        val data = ScoreImport.parse(file, Game.DDR, listOf(dance), 456L)
        val first = ScoreFiles(root)
        first.save(data, null)
        first.save(data.copy(updated = 900L), "player/one")
        first.save(data.copy(updated = 901L), "player/two")
        val second = ScoreFiles(root)
        assertEquals(data, second.read(Game.DDR, null))
        assertEquals(900L, second.read(Game.DDR, "player/one")!!.updated)
        assertEquals(901L, second.read(Game.DDR, "player/two")!!.updated)
        assertNull(second.read(Game.GTDR, null))
        assertNull(second.read(Game.DDR, "player/unknown"))
        assertTrue(root.listFiles()!!.none { it.name.contains("player") })
        second.save(data.copy(updated = 910L), "player/one")
        assertEquals(910L, first.read(Game.DDR, "player/one")!!.updated)
        assertEquals(3, root.listFiles()!!.size)
        assertTrue(runCatching { ScoreImport.parse(file + "\n38572,SP,EXP,AAA,1000001,PFC,EX",
            Game.DDR, listOf(dance), 789) }.exceptionOrNull()!!.message!!.contains("第 2 条"))
        assertEquals(data, second.read(Game.DDR, null))
    }

    @Test fun malformedSnapshotIsNeverReturnedAsAnEmptyImport() {
        val root = temp.newFolder("scores")
        File(root, "DDR-file.dat").writeBytes(byteArrayOf(1, 2))
        assertTrue(runCatching { ScoreFiles(root).read(Game.DDR, null) }.isFailure)
        listOf("", "[]", "{}", "garbage", "song_id,song_id\n1,2").forEach {
            assertTrue(runCatching { ScoreImport.parse(it, Game.DDR, listOf(dance), 100) }.isFailure)
        }
    }

    @Test fun scoreFilterWorksPerDifficultyAndDoesNotCrossStyles() {
        val file = "song_id,style,difficulty,grade,score,clear,flare\n38572,SP,EXP,AAA,990000,PFC,EX"
        val catalog = listOf(dance)
        val board = ScoreBoard(ScoreImport.parse(file, Game.DDR, catalog, 4), catalog)
        fun browseMode(mode: Style, filter: PlayFilter) =
            browse(catalog, mode, "", Filters(play = filter), emptySet(), Order.TITLE, false, board = board)
        assertEquals(1, browseMode(Style.SP, PlayFilter.COMBO).size)
        assertEquals(1, browseMode(Style.SP, PlayFilter.BEST).size)
        assertTrue(browseMode(Style.DP, PlayFilter.PLAYED).isEmpty())
        assertEquals(1, browseMode(Style.DP, PlayFilter.UNPLAYED).size)
    }
}
