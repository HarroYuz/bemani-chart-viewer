package com.harroyuz.bemanichartviewer.score

import com.harroyuz.bemanichartviewer.data.Game
import com.harroyuz.bemanichartviewer.data.Sheet
import com.harroyuz.bemanichartviewer.data.Style
import com.harroyuz.bemanichartviewer.data.Track
import com.harroyuz.bemanichartviewer.data.normalize
import com.harroyuz.bemanichartviewer.data.danceTitle
import java.util.Locale

internal data class ChartKey(val id: String, val style: Style, val code: String)
internal fun Sheet.key(id: String) = ChartKey(id, style, code)

internal enum class Pool { CLASSIC, WHITE, GOLD, HOT, OTHER, BEST, REMOVED, UNRATED }

internal fun dancePool(series: Int) = when (series) {
    in 1..13 -> Pool.CLASSIC
    in 14..17 -> Pool.WHITE
    in 18..Int.MAX_VALUE -> Pool.GOLD
    else -> Pool.UNRATED
}

internal data class ScoreChart(
    val key: ChartKey,
    val title: String,
    val artist: String,
    val label: String,
    val level: Int, // Hundredths, even for integral DDR levels.
    val pool: Pool,
)

/** The grade and lamp numbers belong to the game, never to an IIDX enum. GTDR stores % × 100. */
internal data class ResultRow(
    val chart: ScoreChart,
    val points: Int,
    val grade: Int,
    val clear: Int,
    val time: Long = 0,
    val flare: Int = 0,
    val auto: Boolean = false,
) {
    val key get() = chart.key
    val style get() = key.style
    val game get() = when (style) {
        Style.SP, Style.DP -> Game.DDR
        Style.DRUM, Style.GUITAR, Style.BASS -> Game.GTDR
        Style.VOLTEX -> Game.SDVX
    }

    init {
        require(time >= 0 && chart.level in 0..3000 && chart.key.id.isNotBlank()) { "成绩曲目信息无效" }
        require(when (game) {
            Game.DDR -> points in 0..1_000_000 && grade in 0..15 && clear in 0..10 && flare in 0..10
            Game.GTDR -> points in -1..10_000 && grade in 0..6 && clear in 0..4
            Game.SDVX -> points in 0..10_000_000 && grade in 0..10 && clear in 0..6
            else -> false
        }) { "${game.title} 分数、评级或通关标记超出范围" }
    }

    val passed get() = !auto && clear >= if (game == Game.DDR) 3 else 2
    val combo get() = !auto && when (game) {
        Game.DDR -> clear >= 7
        Game.GTDR -> clear >= 3
        else -> clear >= 5
    }
    val rank get() = grades.getValue(game)[grade]
    val lamp get() = if (auto) "AUTO" else lamps.getValue(game)[clear]
    val flareText get() = flareNames[flare]
    val scoreText get() = when {
        points < 0 -> "—"
        game == Game.GTDR -> points.fixed(2) + "%"
        else -> "%,d".format(Locale.US, points)
    }
    val levelText get() = when {
        chart.level == 0 -> "—"
        game == Game.GTDR -> chart.level.fixed(2)
        chart.level % 100 == 0 -> (chart.level / 100).toString()
        else -> chart.level.fixed(2).trimEnd('0')
    }

    // Floor once per chart. Keep GTDR in 0.01 Skill and VOLFORCE in 0.001 VF.
    val rating: Int = when (game) {
        Game.DDR -> if (passed) Flare.value(chart.level / 100, flare) else 0
        Game.GTDR -> if (passed) (chart.level * points.coerceAtLeast(0) * 20L / 10_000).toInt() else 0
        Game.SDVX -> (chart.level.toLong() * points * vfClear[clear] * vfGrade[grade] * 20 /
            (100L * 10_000_000 * 100 * 100)).toInt()
        else -> 0
    }
}

internal val grades = mapOf(
    Game.DDR to listOf("AAA", "AA+", "AA", "AA−", "A+", "A", "A−", "B+", "B", "B−", "C+", "C", "C−", "D+", "D", "E"),
    Game.GTDR to listOf("E", "D", "C", "B", "A", "S", "SS"),
    Game.SDVX to listOf("—", "D", "C", "B", "A", "A+", "AA", "AA+", "AAA", "AAA+", "S"),
)
internal val lamps = mapOf(
    Game.DDR to listOf("NO PLAY", "FAILED", "ASSIST", "CLEAR", "—", "—", "LIFE 4", "FC", "GFC", "PFC", "MFC"),
    Game.GTDR to listOf("NO PLAY", "FAILED", "CLEAR", "FC", "EXC"),
    Game.SDVX to listOf("NO PLAY", "PLAYED", "COMPLETE", "HARD", "MAXXIVE", "UC", "PUC"),
)
internal val flareNames = listOf("NORMAL", "I", "II", "III", "IV", "V", "VI", "VII", "VIII", "IX", "EX")
private val vfClear = intArrayOf(0, 50, 100, 102, 104, 106, 110)
private val vfGrade = intArrayOf(0, 80, 82, 85, 88, 91, 94, 97, 100, 102, 105)

internal fun Int.fixed(places: Int): String = toString().padStart(places + 1, '0').let {
    it.dropLast(places) + "." + it.takeLast(places)
}
internal fun Game.ratingText(value: Int): String = when (this) {
    Game.GTDR -> value.fixed(2)
    Game.SDVX -> value.fixed(3)
    else -> value.toString()
}

internal data class ScoreSnapshot(
    val game: Game,
    val rows: List<ResultRow>,
    val updated: Long,
    val radar: List<Int> = emptyList(), // Personal radar in hundredths. Empty means unavailable.
    val accountVf: Double? = null,
) {
    init {
        require(rows.isNotEmpty() && rows.all { it.game == game }) { "没有可导入的 ${game.title} 成绩" }
        require(radar.isEmpty() || (game == Game.SDVX && radar.size == 6 && radar.all { it in 0..100_000 }))
    }
}

internal data class Entry(val row: ResultRow, val track: Track?, val sheet: Sheet?) {
    val localKey = if (track != null && sheet != null) sheet.key(track.id) else null
    val search = normalize("${row.chart.title}|${row.chart.artist}|${row.key.id}|${track?.search.orEmpty()}")
}

/** A GF pool combines guitar and bass. DDR keeps SP and DP target lists independent. */
internal enum class Division(val title: String, val styles: List<Style>, val limit: Int, val pools: List<Pool>) {
    SP("SP", listOf(Style.SP), 30, listOf(Pool.CLASSIC, Pool.WHITE, Pool.GOLD)),
    DP("DP", listOf(Style.DP), 30, SP.pools),
    DM("DM · 鼓", listOf(Style.DRUM), 25, listOf(Pool.HOT, Pool.OTHER)),
    GF("GF · 吉他 / 贝斯", listOf(Style.GUITAR, Style.BASS), 25, DM.pools),
    VF("VOLFORCE", listOf(Style.VOLTEX), 50, listOf(Pool.BEST)),
    ;
    companion object {
        fun forStyle(style: Style) = entries.first { style in it.styles }
    }
}

internal data class Ranking(val division: Division, val targets: Map<Pool, List<Entry>>) {
    val best = targets.values.flatten()
    val total = best.sumOf { it.row.rating }
    val capacity = division.limit * division.pools.size
}

private val resultOrder = compareByDescending<ResultRow> { it.rating }
    .thenBy { it.auto }.thenByDescending { it.points }.thenByDescending { it.clear }
    .thenByDescending { it.time }.thenBy { it.key.id }.thenBy { it.style }.thenBy { it.key.code }

internal class ScoreBoard(val snapshot: ScoreSnapshot, tracks: List<Track>) {
    val entries: List<Entry>
    val rankings: Map<Division, Ranking>
    val targets: Set<ChartKey>
    val linked: Map<ChartKey, ResultRow>

    init {
        val game = snapshot.game
        val byId = tracks.associateBy { it.id }
        val dance = if (game == Game.DDR) tracks.groupBy { it.bjmId } else emptyMap()
        val byTitle = if (game == Game.DDR) tracks.groupBy { danceTitle(it.title) } else emptyMap()
        val resolved = snapshot.rows.sortedWith(resultOrder).distinctBy { it.key }.map { row ->
            val key = row.key
            val song = byId[key.id] ?: if (game == Game.DDR) {
                val candidates = dance[key.id.toIntOrNull()]?.takeIf { key.id.toIntOrNull() != null }
                    ?: byTitle[danceTitle(row.chart.title)].orEmpty().filter {
                        it.bjmId == null && (it.artist.isBlank() || normalize(it.artist) == normalize(row.chart.artist))
                    }
                candidates.singleOrNull() ?: candidates.singleOrNull { it.tag != "删除曲" }
            } else null
            val sheet = song?.sheets?.singleOrNull {
                it.style == key.style && it.code == key.code &&
                    (game != Game.DDR || it.level / 100 == row.chart.level / 100)
            }
            Entry(row, song, sheet)
        }
        // Two database entries may share a title. Ambiguous links must not label the wrong chart.
        val ambiguous = resolved.mapNotNull { it.localKey }.groupingBy { it }.eachCount().filterValues { it > 1 }.keys
        entries = if (ambiguous.isEmpty()) resolved else resolved.map {
            if (it.localKey in ambiguous) Entry(it.row, null, null) else it
        }
        linked = entries.mapNotNull { entry -> entry.localKey?.let { it to entry.row } }.toMap()
        rankings = game.modes.map(Division::forStyle).distinct().associateWith { division ->
            Ranking(division, division.pools.associateWith { pool ->
                val eligible = entries.filter {
                    it.row.style in division.styles && it.row.chart.pool == pool && it.row.rating > 0
                }
                (if (game == Game.GTDR) eligible.distinctBy { it.row.key.id } else eligible).take(division.limit)
            })
        }
        targets = rankings.values.flatMap { it.best }.mapTo(mutableSetOf()) { it.row.key }
    }
}
