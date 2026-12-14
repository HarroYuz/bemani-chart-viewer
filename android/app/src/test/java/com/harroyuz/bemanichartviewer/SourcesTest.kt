package com.harroyuz.bemanichartviewer

import com.harroyuz.bemanichartviewer.data.*
import com.harroyuz.bemanichartviewer.player.musicPosition
import com.harroyuz.bemanichartviewer.player.Region
import com.harroyuz.ddrchartviewer.data.remote.bjm.DdrMusicProto
import com.harroyuz.ddrchartviewer.data.remote.icecream.IceCreamParser
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import java.io.File

class SourcesTest {
    @Test fun loopsUseSecondsAndCanBeClearedOrRestarted() {
        val first = Region().mark(1.8)
        assertEquals(Region(.2), first.mark(.2))
        assertNull(first.mark(1.9).b)
        val loop = first.mark(4.0)
        assertNull(loop.restartAt(3.99))
        assertEquals(1.8, loop.restartAt(4.0)!!, .001)
        assertEquals(1.8, loop.restartAt(4.1)!!, .001)
        assertEquals(Region(), loop.mark(5.0))
    }


    @Test fun bandCreditsUseTheCorrectInstrumentBlocks() {
        val song = Catalogs.band("""{"count":1,"songs":{"999999":{"title_name":"DAY DREAM","first_ver":[4,3],
            "charts":{"d":["mst"],"g":["mst"],"b":["mst"]},"audio":["d","g"],
            "xg_diff_list":[0,635,805,905,996,0,705,790,935,999,0,625,785,855,965]}}}""").single()
        assertEquals(listOf("9.99", "9.96", "9.65"), song.sheets.map { it.caption })
        val f = Filters(music = MusicFilter.AVAILABLE, difficulties = listOf("MAS"))
        assertTrue(browse(listOf(song), Style.BASS, "", f, emptySet(), Order.LEVEL, true).isEmpty())
        assertEquals(1, browse(listOf(song), Style.DRUM, "ｄａｙ dream", f, emptySet(), Order.LEVEL, false).size)
    }

    @Test fun allFiveFretsAreDistinctAndNoWailsBecomeChords() {
        for (style in listOf(Style.GUITAR, Style.BASS)) {
            val all = (0..255).mapNotNull { Dtx.mask(it, style) }
            assertEquals((0..31).toList(), all.sorted())
        }
        assertNull(Dtx.mask(0x28, Style.GUITAR))
        assertNull(Dtx.mask(0xA8, Style.BASS))
        assertEquals(1, Dtx.mask(0x24, Style.GUITAR))
        assertEquals(4, Dtx.mask(0xA1, Style.BASS))
        assertEquals(16, Dtx.mask(0xCE, Style.BASS))
        assertEquals(24, Dtx.mask(0xAC, Style.GUITAR))
        assertEquals(9, (0..255).mapNotNull { Dtx.mask(it, Style.DRUM) }.distinct().size)
    }

    @Test fun dtxCarriesBarLengthAcrossMeasuresAndPairsLongNotes() {
        val score = Dtx.parse("""#BPM 120
            #BPM01 60
            #00001: 00ZZ
            #00002: 0.75
            #00108: 0001
            #00126: 01
            #0012C: 01
            #00128: 01
            #0022C: 01
            #00220: 0001""", Style.GUITAR)
        assertEquals(listOf(0.0, 3.0, 6.0), score.bars)
        assertEquals(.75, score.musicStart!!, 1e-6)
        assertEquals(Hit(3.0, 3, 6.0), score.hits.first())
        assertTrue(score.hits[1].wail)
        assertEquals(0, score.hits.last().lanes)
        assertEquals(3.75, score.clock.timeAt(6.0), 1e-6)
        assertEquals(1, score.barAt(5.99))
        assertEquals(2, score.barAt(6.0))
    }

    @Test fun voltexMapsMeterChangesHoldsSlamsAndLaserBreaks() {
        val score = Voltex.parse("""{"beat_resolution":48,"end_position":{"measure":3,"beat":1,"cell":0},
            "bpm_info":[{"measure":1,"beat":1,"cell":0,"bpm":120},{"measure":2,"beat":1,"cell":0,"bpm":60}],
            "beat_info":[{"measure":2,"numerator":7,"denominator":8}],"tracks":{
            "1":[{"time":[1,1,0],"flag":1,"offset":0},{"time":[1,1,0],"flag":2,"offset":1},
                 {"time":[2,1,0],"flag":1,"offset":0,"is_out_of_bounds":true},{"time":[2,2,0],"flag":2,"offset":0.5}],
            "2":[{"time":[2,3,12],"hold_len":48}],"6":[{"time":[1,1,24],"hold_len":0}]}}""")
        assertEquals(7.5, score.end, 0.0)
        assertEquals(5.5, score.duration, .0001)
        assertEquals(Hit(.5, 8), score.hits.first())
        assertEquals(Hit(5.25, 16, 6.25), score.hits.last())
        assertEquals(2, score.lasers.size)
        assertEquals(Laser(true, 0.0, 0f, 0.0, 1f), score.lasers.first())
        assertEquals(-.5f, score.lasers.last().from, 0f)
    }

    @Test fun musicSeeksIncludeTheChartAnchorAndOptionalDelay() {
        assertEquals(-1000L, musicPosition(0.0, 1.0, 0))
        assertEquals(0L, musicPosition(1.1, 1.0, 100))
        assertEquals(25025L, musicPosition(26.0, 1.0, -25))
    }

    @Test fun filtersCannotMatchDifferentSheetsOfOneSong() {
        val easy = Sheet(Style.SP,"1","BAS",325,"3.25")
        val hard = Sheet(Style.SP,"3","EXP",1200,"12.00")
        val song = Track("a","Title","Artist","WORLD",20,listOf(easy,hard))
        fun hits(f: Filters) = browse(listOf(song), Style.SP, "ti art", f, setOf("a"), Order.TITLE, false)
        assertTrue(hits(Filters(difficulties = listOf("BAS"), levels = listOf(12))).isEmpty())
        assertEquals(listOf(hard), hits(Filters(favorites = true, fractions = listOf(".00"))).single().hits)
    }
}

/** Optional offline integration check. No third-party binaries, account data or audio are fixtures in Git. */
object SourceAudit {
    @JvmStatic fun main(args: Array<String>) {
        val directory = File(args.single())
        fun read(name: String) = File(directory, name).readText()
        val dance = Catalogs.dance(read("ice.js"), DdrMusicProto.decode(File(directory, "MDX.bin").readBytes()))
        val band = Catalogs.band(read("mdb.json"))
        val volt = listOf("smus.json", "smus3.json").flatMap { Catalogs.voltPage(JSONObject(read(it)).getJSONArray("items")) }
        for (catalog in listOf(dance, band, volt)) {
            check(catalog.isNotEmpty())
            val sheets = catalog.flatMap { it.sheets }
            println("songs=${catalog.size} artists=${catalog.count { it.artist.isNotBlank() }} sheets=${sheets.size} audio=${sheets.count { it.audio }}")
        }
        for (slot in 0..8) {
            val chart = IceCreamParser.chart(read("icechart.json"), slot)
            check(chart.notes.isNotEmpty() && chart.timeline.duration > 60)
        }
        for (style in Game.GTDR.modes) {
            val chart = Dtx.parse(read("0305-${style.code}_mst.dtx"), style)
            check(chart.musicStart == 0.0)
            if (style == Style.DRUM) check(chart.clock.timeAt(chart.hits.first().beat) == 3.0)
            println("$style ${chart.duration}s hits=${chart.hits.size} holds=${chart.hits.count { it.end > it.beat }}")
        }
        for (file in listOf("schart", "s1200", "s2100", "s2374")) {
            val chart = Voltex.parse(read("$file.json"))
            check(chart.lasers.isNotEmpty() && chart.hits.isNotEmpty())
            println("$file ${chart.duration}s hits=${chart.hits.size} laserSegments=${chart.lasers.size}")
        }
    }
}
