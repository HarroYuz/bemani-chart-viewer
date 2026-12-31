package com.harroyuz.bemanichartviewer.data

import java.io.Serializable
import com.harroyuz.bemanichartviewer.score.ChartKey
import com.harroyuz.bemanichartviewer.score.ResultRow
import com.harroyuz.bemanichartviewer.score.ScoreBoard
import com.harroyuz.bemanichartviewer.score.key
import java.text.Normalizer
import java.util.Locale

internal enum class Game(val title: String, val modes: List<Style>, val source: String) {
    IIDX("IIDX", emptyList(), "Textage"),
    DDR("DDR", listOf(Style.SP, Style.DP), "3icecream"),
    GTDR("GTDR", listOf(Style.DRUM, Style.GUITAR, Style.BASS), "GDData"),
    SDVX("SDVX", listOf(Style.VOLTEX), "sdvx.dev"),
}

internal enum class Style(val label: String, val code: String = "", val track: String = "") {
    SP("SP"), DP("DP"), DRUM("鼓", "d", "drum"), GUITAR("吉他", "g", "guitar"),
    BASS("贝斯", "b", "bass"), VOLTEX("SDVX")
}

internal data class Sheet(
    val style: Style,
    val code: String,
    val label: String,
    val level: Int, // Hundredths for stable sorting and exact filters. Negative means unrated.
    val caption: String,
    val audio: Boolean = false,
    val allParts: Boolean = false,
    val mixed: Boolean = false,
    val peak: String = "",
    val info: String = "",
    val radar: List<Int> = emptyList(),
    val mainBpm: Double? = null, // Optional DDR difficulty-slot metadata.
)

internal fun normalize(text: String) = Normalizer.normalize(text, Normalizer.Form.NFKC)
    .lowercase(Locale.ROOT).filterNot { it.isWhitespace() }

/** The public DDR lists differ in quotation marks, zero-width breaks and one transcribed title. */
internal fun danceTitle(text: String) = normalize(text)
    .replace('’', '\'').replace('“', '"').replace('”', '"').replace("\u200b", "")
    .let { if (it == "qipchãq") "qipchāq" else it }

internal class Track(
    val id: String,
    val title: String,
    val artist: String,
    val version: String,
    val versionOrder: Int,
    val sheets: List<Sheet>,
    val bpm: String = "",
    val tag: String = "",
    val jacket: String? = null,
    aliases: String = "",
    val bjmId: Int? = null,
    val bjmSeries: Int? = null,
) {
    val search = normalize("$title|$artist|$aliases")
    val sortTitle = normalize(title)
}

internal enum class Order(val label: String) { TITLE("曲名"), LEVEL("难度"), VERSION("版本") }
internal enum class PlayFilter(val label: String) {
    ALL("全部"), PLAYED("已玩"), UNPLAYED("未玩"), PASSED("已通关"), FAILED("未通关"), COMBO("全连"), BEST("Best");

    fun matches(row: ResultRow?, targets: Set<ChartKey>) = when (this) {
        ALL -> true
        PLAYED -> row != null
        UNPLAYED -> row == null
        PASSED -> row?.passed == true
        FAILED -> row?.passed == false
        COMBO -> row?.combo == true
        BEST -> row != null && row.key in targets
    }
}

internal data class Filters(
    val favorites: Boolean = false,
    val play: PlayFilter = PlayFilter.ALL,
    val levels: List<Int> = emptyList(),
    val difficulties: List<String> = emptyList(),
    val versions: List<String> = emptyList(),
    val tag: String = "",
    val peak: String = "",
    val music: MusicFilter = MusicFilter.ALL,
    val fractions: List<String> = emptyList(),
) : Serializable {
    fun match(song: Track, sheet: Sheet, stars: Set<String>, local: MusicAvailability = MusicAvailability.EMPTY,
              board: ScoreBoard? = null): Boolean =
        (play == PlayFilter.ALL || (board != null && play.matches(board.linked[sheet.key(song.id)], board.targets))) &&
        (!favorites || song.id in stars) &&
        (levels.isEmpty() || sheet.level / 100 in levels && sheet.level >= 0) &&
        (difficulties.isEmpty() || sheet.label in difficulties) &&
        (versions.isEmpty() || song.version in versions) &&
        (tag.isEmpty() || tag == song.tag) &&
        (peak.isEmpty() || peak == sheet.peak) &&
        music.matches(sheet.audio, sheet.mixed, song.id, local) &&
        (fractions.isEmpty() || sheet.fraction in fractions)
}
internal val Sheet.fraction get() = if ('.' in caption) "." + caption.substringAfter('.') else "无定数"

internal data class Match(val song: Track, val hits: List<Sheet>)
internal fun browse(
    catalog: List<Track>, style: Style, query: String, filters: Filters,
    stars: Set<String>, order: Order, descending: Boolean, local: MusicAvailability = MusicAvailability.EMPTY,
    board: ScoreBoard? = null,
): List<Match> {
    val words = query.trim().split(Regex("\\s+")).map(::normalize)
    val matches = catalog.mapNotNull { song ->
        if (words.any { it !in song.search }) return@mapNotNull null
        val hits = song.sheets.filter { it.style == style && filters.match(song, it, stars, local, board) }
        if (hits.isEmpty()) null else Match(song, hits)
    }
    val comparator = when (order) {
        Order.TITLE -> compareBy<Match> { it.song.sortTitle }
        Order.LEVEL -> compareBy { match -> match.hits.maxOf { it.level } }
        Order.VERSION -> compareBy { it.song.versionOrder }
    }
    return matches.sortedWith((if (descending) comparator.reversed() else comparator)
        .thenBy { it.song.sortTitle }.thenBy { it.song.id })
}
