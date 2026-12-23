package com.harroyuz.bemanichartviewer

import com.harroyuz.bemanichartviewer.data.*
import com.harroyuz.bemanichartviewer.score.*
import com.harroyuz.ddrchartviewer.data.remote.bjm.DdrMusicProto
import org.json.JSONObject
import java.io.File

/** Offline audit of public song DBs. The generated scores only exercise keys, never a player's data. */
internal object ScoreAudit {
    @JvmStatic
    fun main(args: Array<String>) {
        val dir = File(args.single())
        fun bytes(name: String) = File(dir, name).readBytes()
        fun text(name: String) = File(dir, name).readText()
        val ddr = bytes("MDX_mdb_3.bin")
        audit(BjmDatabase.decode(Game.DDR, 3, ddr), 0..8, Catalogs.dance(text("dance.js"), DdrMusicProto.decode(ddr)))
        audit(BjmDatabase.decode(Game.GTDR, 11, bytes("M32_mdb_11.bin"), bytes("M32_hot_11.bin")),
            1..12, Catalogs.band(text("gtdr.json")))
        val tracks = File(dir, "voltex.jsonl").readLines().flatMap { Catalogs.voltPage(JSONObject(it).getJSONArray("items")) }
        audit(BjmDatabase.decode(Game.SDVX, 7, bytes("KFC_mdb_7.bin")), 0..5, tracks)
    }

    private fun audit(database: BjmDatabase, slots: IntRange, tracks: List<Track>) {
        val game = database.game
        val rows = database.music.keys.flatMap { id ->
            slots.map { slot -> database.chart(id, slot) }.filter { it.level > 0 }.map {
                ResultRow(it, 9900, 5, 3)
            }
        }
        val board = ScoreBoard(ScoreSnapshot(game, rows, 0), tracks)
        val linked = board.entries.filter { it.localKey != null }
        val mismatches = linked.filter { normalize(it.row.chart.title) != it.track!!.sortTitle }
        val levels = linked.count { if (game == Game.DDR) it.row.chart.level / 100 != it.sheet!!.level / 100 else it.row.chart.level != it.sheet!!.level }
        println("$game songs=${database.music.size} charts=${rows.size} catalog=${tracks.sumOf { it.sheets.size }} linked=${board.linked.size} distinct=${linked.size} differentTitles=${mismatches.size} differentLevels=$levels")
        println("$game pools=${database.music.values.groupingBy { it.pool }.eachCount()}")
        println("Unmatched: " + board.entries.filter { it.localKey == null }.map { it.row.chart.title }.distinct().take(6))
        println("Title differences: " + mismatches.map { it.row.chart.title + " / " + it.track!!.title }.distinct().take(8))
        check(board.linked.size == linked.size && board.linked.size > 4000)
        check(linked.all { it.row.chart.label == it.sheet!!.label })
    }
}
