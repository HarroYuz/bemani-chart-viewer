package com.harroyuz.bemanichartviewer

import com.harroyuz.bemanichartviewer.data.*
import com.harroyuz.ddrchartviewer.data.remote.bjm.DdrMusicProto
import com.harroyuz.iidxchartviewer.data.remote.textage.TextageParser
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/**
 * Offline coverage of bundled full-mix candidates. Neither video listings, key sounds nor
 * previews imply a full mix. This does not check playback or inspect user audio and caches.
 * Input: Textage's catalog scripts, dance.js, MDX_mdb_3.bin, gtdr.json and voltex.jsonl.
 */
internal object BgmCoverage {
    private const val HEADER = "game\tid\ttitle\tartist\tversion\ttag\tmix_count\tyoutube_count\tkey_parts\texcerpt"

    @JvmStatic fun main(args: Array<String>) = runBlocking {
        require(args.size == 2) { "Expected a catalog directory and an output directory" }
        val input = File(args[0])
        val output = File(args[1])
        val textage = listOf("titletbl", "actbl", "cstbl", "cstbl1", "cstbl2", "cltbl", "stepup", "datatbl", "scrlist")
            .joinToString("\n") { File(input, "$it.js").readText(charset("windows-31j")) }
        val charts = TextageParser.parseCatalog(textage) { _, _, _ -> }
        require(charts.size >= 7000) { "Incomplete Textage catalog" }
        // Only charts with a playable Textage page have a stable music key.
        val textageTracks = charts.mapNotNull { chart -> MusicIndex.slug(chart)?.let { it to chart } }
            .distinctBy { it.first }.sortedBy { it.first }
        val iidx = textageTracks.map { (id, chart) ->
            Row(Game.IIDX, id, chart.title, chart.composer, chart.version, chart.arcadeStatus.name)
        }
        val credits = DdrMusicProto.decode(File(input, "MDX_mdb_3.bin").readBytes())
        val rows = iidx +
            Catalogs.dance(File(input, "dance.js").readText(), credits).map { row(Game.DDR, it) } +
            Catalogs.band(File(input, "gtdr.json").readText()).map { row(Game.GTDR, it) } +
            voltex(File(input, "voltex.jsonl").readLines()).map { row(Game.SDVX, it) }
        require(rows.distinctBy { it.game to it.id }.size == rows.size) { "Duplicate catalog keys" }
        val ordered = rows.sortedWith(compareBy<Row> { it.game }.thenBy { it.id })
        val missing = ordered.filter { it.mixes == 0 }
        val summary = Game.entries.map { game ->
            val all = ordered.filter { it.game == game }
            require(all.isNotEmpty()) { "Empty $game catalog" }
            val gaps = missing.filter { it.game == game }
            listOf(game, all.size, all.size - gaps.size, gaps.size, gaps.count { it.videos > 0 },
                gaps.count { it.keys.isNotEmpty() }, gaps.count { it.excerpt },
                gaps.count { it.videos == 0 && it.keys.isEmpty() && !it.excerpt }).joinToString("\t")
        }
        require(output.isDirectory || output.mkdirs()) { "Cannot create $output" }
        fun write(name: String, header: String, lines: List<String>) {
            File(output, name).bufferedWriter().use { writer ->
                writer.appendLine(header)
                lines.forEach { writer.appendLine(it) }
            }
        }
        write("all.tsv", HEADER, ordered.map { it.tsv() })
        write("missing.tsv", HEADER, missing.map { it.tsv() })
        // Keep separate edits with the same title distinguishable during review.
        write("iidx.tsv", "id\ttitle\tsubtitle\tartist\tversion\tsource_label", textageTracks.map { (id, chart) ->
            fields(id, chart.title, chart.subtitle, chart.composer, chart.version, chart.sourceLabel)
        })
        val columns = "game\ttotal\twith_mix\tmissing_mix\tmissing_with_youtube\tmissing_with_keys\tmissing_with_excerpt\tmissing_without_fallback"
        write("summary.tsv", columns, summary)
        val subtitles = textageTracks.associate { (id, chart) -> id to chart.subtitle }
        val entries = JSONArray()
        missing.forEach { row ->
            val subtitle = if (row.game == Game.IIDX) subtitles[row.id].orEmpty() else ""
            entries.put(row.json(subtitle))
        }
        val data = entries.toString()
        File(output, "missing.json").writeText(data)
        val template = requireNotNull(javaClass.getResourceAsStream("/music-search.html")).bufferedReader().use { it.readText() }
        File(output, "music-search.html").writeText(template.replace("__SONG_DATA__", data.replace("<", "\\u003c")))
        println(columns)
        summary.forEach(::println)
    }

    internal fun voltex(pages: List<String>): List<Track> {
        var offset = 0
        var total: Int? = null
        val tracks = pages.filter { it.isNotBlank() }.flatMap { line ->
            val page = JSONObject(line)
            val items = page.getJSONArray("items")
            val pageTotal = page.getInt("total")
            if (total == null) total = pageTotal
            require(pageTotal in 1..20000 && pageTotal == total && page.getInt("offset") == offset && items.length() > 0) {
                "Unexpected SDVX page at $offset"
            }
            offset += items.length()
            Catalogs.voltPage(items)
        }
        require(offset == total) { "Incomplete SDVX catalog" }
        return tracks
    }

    internal fun row(game: Game, track: Track): Row {
        val stems = if (game == Game.GTDR) track.sheets.filter { it.audio } else emptyList()
        val parts = stems.map { it.style.track }.distinct().joinToString(",")
        // Catalogs.band excludes long songs from ensemble playback even with all three stems.
        return Row(game, track.id, track.title, track.artist, track.version, track.tag, parts,
            allParts = stems.any { it.allParts })
    }

    internal class Row(
        val game: Game, val id: String, val title: String, val artist: String,
        val version: String, val tag: String, parts: String = "", allParts: Boolean = false,
    ) {
        private val options = MusicIndex.options(game, id)
        val mixes = options.count { it.isMix }
        val videos = options.count { it is Music.Video }
        val excerpt = options.any { it is Music.Excerpt }
        val keys = if (options.any { it is Music.Ensemble }) "ensemble" else parts
        private val reportKeys = if (allParts) "ensemble" else keys

        fun tsv() = fields(game, id, title, artist, version, tag, mixes, videos, keys, if (excerpt) 1 else 0)

        fun json(subtitle: String): JSONObject {
            val pages = SongPages.get("$game-$id").map { page ->
                JSONObject().put("label", page.label).put("url", page.url).put("release", page.site.release)
            }
            return JSONObject().put("game", game.name).put("id", id)
                .put("title", "$title $subtitle".trim()).put("artist", artist)
                .put("version", version).put("youtube", videos).put("keys", reportKeys)
                .put("keyParts", keys).put("pages", JSONArray(pages))
        }
    }

    private fun fields(vararg values: Any) = values.joinToString("\t") {
        it.toString().replace('\t', ' ').replace('\n', ' ').replace('\r', ' ')
    }
}
