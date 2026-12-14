package com.harroyuz.bemanichartviewer

import com.harroyuz.bemanichartviewer.data.*
import com.harroyuz.ddrchartviewer.data.remote.icecream.IceCreamParser
import com.harroyuz.iidxchartviewer.data.remote.textage.TextageParser
import com.harroyuz.iidxchartviewer.data.remote.textage.buildTextageChartUrl
import kotlinx.coroutines.runBlocking
import java.io.File
import kotlin.math.roundToInt

/** Offline audit using real chart parsers. No media, network requests or account data. */
object MusicAudit {
    @JvmStatic fun main(args: Array<String>) = runBlocking {
        val root = File(args.single())
        val sjis = charset("windows-31j")
        val scripts = listOf(File(root, "bms2jsh.js").readText(sjis))
        val catalog = TextageParser.parseCatalog(
            listOf("titletbl", "actbl", "datatbl").joinToString("\n") { File(root, "$it.js").readText(sjis) }
        ) { _, _, _ -> }
        val charts = catalog.groupBy(MusicIndex::slug)
        val times = mutableMapOf<Pair<Game, String>, IntArray>()
        fun ms(seconds: Double) = (seconds * 1000).roundToInt()
        fun read(game: Game, id: String): IntArray = times.getOrPut(game to id) {
            val result = when (game) {
                Game.IIDX -> {
                    val html = File(root, "iidx/$id.html").readText(sjis)
                    charts[id].orEmpty().flatMap { chart ->
                        val url = buildTextageChartUrl(requireNotNull(chart.textageUrl), chart)
                        val data = TextageParser.parseChart(chart, html, scripts, url)
                        if (data.parsed) data.notes.map { ms(data.noteStartSeconds(it).toDouble()) } else emptyList()
                    }
                }
                Game.DDR -> {
                    val json = File(root, "ddr/$id.json").readText()
                    (0..8).flatMap { slot ->
                        val chart = runCatching { IceCreamParser.chart(json, slot) }.getOrNull()
                        chart?.notes?.map { ms(chart.timeline.timeAt(it.beat)) }.orEmpty()
                    }
                }
                Game.GTDR -> {
                    val dtx = Dtx.parse(File(root, "gtdr/$id.dtx").readText(), Style.DRUM)
                    val start = requireNotNull(dtx.musicStart)
                    dtx.hits.map { ms(dtx.clock.timeAt(it.beat) - start) }
                }
                Game.SDVX -> {
                    val chart = Voltex.parse(File(root, "sdvx/$id.json").readText())
                    chart.hits.map { ms(chart.clock.timeAt(it.beat)) }
                }
            }
            check(result.isNotEmpty()) { "No timing events for $game/$id" }
            result.filter { it > 0 }.distinct().sorted().toIntArray()
        }

        for (game in Game.entries) {
            var ensembles = 0
            var excerpts = 0
            var mixes = 0
            var minimum = 1.0
            for (key in MusicIndex.timedKeys(game)) {
                val notes = read(game, key)
                for (source in MusicIndex.options(game, key)) {
                    when (source) {
                        is Music.Recording -> {
                            mixes++
                            check(notes.last() - source.seconds * 1000 in -5000..4000) {
                                "Check recording length for $game/$key"
                            }
                        }
                        is Music.Excerpt -> {
                            excerpts++
                            check(source.startMs + source.lengthMs <= notes.last())
                        }
                        is Music.Ensemble -> {
                            ensembles++
                            val drum = read(Game.GTDR, source.id)
                            // Check early, middle and late phrases separately, allowing for different parts.
                            val agreement = notes.map { note ->
                                val start = note - source.startMs - 35
                                val index = drum.binarySearch(start).let { if (it < 0) -it - 1 else it }
                                if (index < drum.size && drum[index] <= start + 70) 1.0 else 0.0
                            }
                            minimum = minOf(minimum, agreement.average())
                            check(agreement.average() > .50) { "Weak timing match for $game/$key" }
                            for (i in 0..2) {
                                val part = agreement.subList(i * notes.size / 3, (i + 1) * notes.size / 3)
                                check(part.average() > .30) { "Check drift for $game/$key in section $i" }
                            }
                        }
                        is Music.CommunityTrack, is Music.Video -> Unit
                        else -> error("Unexpected static source for $game/$key")
                    }
                }
            }
            val percent = if (ensembles > 0) "${(100 * minimum).toInt()}%" else "n/a"
            println("$game songs=${MusicIndex.timedKeys(game).size} mixes=$mixes parts=$ensembles clips=$excerpts minAgreement=$percent")
        }
        println("Verified ${times.size} distinct chart sources")
    }
}
