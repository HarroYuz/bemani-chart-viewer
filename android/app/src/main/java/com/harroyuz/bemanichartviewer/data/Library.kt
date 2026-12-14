package com.harroyuz.bemanichartviewer.data

import java.io.Serializable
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
)

internal fun normalize(text: String) = Normalizer.normalize(text, Normalizer.Form.NFKC)
    .lowercase(Locale.ROOT).filterNot { it.isWhitespace() }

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
) {
    val search = normalize("$title|$artist|$aliases")
    val sortTitle = normalize(title)
}

internal enum class Order(val label: String) { TITLE("曲名"), LEVEL("难度"), VERSION("版本") }
internal data class Filters(
    val favorites: Boolean = false,
    val levels: List<Int> = emptyList(),
    val difficulties: List<String> = emptyList(),
    val versions: List<String> = emptyList(),
    val tag: String = "",
    val peak: String = "",
    val music: MusicFilter = MusicFilter.ALL,
    val fractions: List<String> = emptyList(),
) : Serializable {
    fun match(song: Track, sheet: Sheet, stars: Set<String>, local: MusicAvailability = MusicAvailability.EMPTY): Boolean =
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
): List<Match> {
    val words = query.trim().split(Regex("\\s+")).map(::normalize)
    val matches = catalog.mapNotNull { song ->
        if (words.any { it !in song.search }) return@mapNotNull null
        val hits = song.sheets.filter { it.style == style && filters.match(song, it, stars, local) }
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
