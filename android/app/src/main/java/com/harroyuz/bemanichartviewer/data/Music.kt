package com.harroyuz.bemanichartviewer.data

import com.harroyuz.iidxchartviewer.domain.model.IidxChart

/**
 * startMs is the chart time corresponding to sample zero, including any silent count-in.
 * A negative value means the player must enter the recording partway through.
 */
internal sealed interface Music {
    val startMs: Int
    val label: String
    data class Recording(val id: Int, val seconds: Int, val measuredStartMs: Int? = null) : Music {
        override val startMs get() = measuredStartMs ?: 0
        override val label get() = "在线混音"
        val url get() = "https://smashcustommusic.net/brstm/$id&noIncrement=1"
    }
    data class CommunityTrack(val number: Int) : Music {
        override val startMs get() = 0
        override val label get() = "社区音源"
        val url get() = Community.page(number)
        val cacheId by lazy { audioId(url) }
    }
    data class Video(val id: String, val chart: String, val skipMs: Int = 0) : Music {
        override val startMs get() = -skipMs
        override val label get() = "YouTube"
    }
    data class Link(
        val url: String, val backing: Boolean, override val startMs: Int = 0,
        val band: String? = null, val instrument: Style? = null, val adjustmentMs: Int = 0,
        val focus: Style? = null, // A full ensemble may feature the current instrument; not a single stem.
        val chartScope: String? = null, // User-confirmed local audio for this particular style/difficulty.
        val bandAccompaniment: Boolean = false,
        val ensembleBacking: Boolean = false,
    ) : Music {
        override val label get() = when {
            chartScope != null -> "本谱面自选"
            backing && ensembleBacking -> "三轨 + 伴奏"
            backing -> "${instrument?.label ?: "当前乐器"} + 伴奏"
            bandAccompaniment -> "仅伴奏"
            else -> "自选音乐"
        }
    }
    data class Instrument(val id: String, val style: Style, override val startMs: Int) : Music {
        override val label get() = "${style.label}整曲分轨"
    }
    data class Ensemble(val id: String, override val startMs: Int, val focus: Style? = null) : Music {
        override val label get() = "整曲三轨合奏"
    }
    data class Excerpt(val file: String, override val startMs: Int, val lengthMs: Int) : Music {
        override val label get() = "官网试听 ${lengthMs / 1000} 秒"
    }
}

/** Stable local-audio binding including both selected instrument and difficulty. */
internal fun chartAudioScope(songKey: String, style: Style, chartCode: String): String? =
    if (songKey.startsWith("GTDR-") && style in Game.GTDR.modes && chartCode.isNotBlank())
        "$songKey-${style.name}-$chartCode"
    else null

/** Only a chart with an actual selected instrument receives a focused ensemble.
 * Cross-game mappings have no instrument cue and retain the original balanced mix. */
internal fun focusCurrentInstrument(choices: List<Music>): List<Music> {
    val instruments = choices.filterIsInstance<Music.Instrument>()
    return choices.map { cue ->
        if (cue is Music.Ensemble && cue.focus == null) {
            val selected = instruments.firstOrNull { it.id == cue.id && it.style in Game.GTDR.modes }
            cue.copy(focus = selected?.style)
        } else cue
    }
}

internal enum class MusicFilter(val label: String) {
    ALL("全部"), AVAILABLE("有在线音乐"), MIX("有混音"), VIDEO("有录制"), CACHED("已缓存"),
    MISSING_MIX("缺整曲"), RELEASE_PAGE("有原曲页"), BILIBILI("有 B 站页");

    fun matches(available: Boolean, mixed: Boolean, id: String, music: MusicAvailability) = when (this) {
        ALL -> true
        AVAILABLE -> available || mixed || id in music.custom || id in music.videos
        VIDEO -> id in music.videos
        MIX -> mixed || music.custom[id] == true
        CACHED -> id in music.local
        MISSING_MIX -> !mixed && music.custom[id] != true
        RELEASE_PAGE -> id in music.releases
        BILIBILI -> id in music.bilibili
    }

    fun matches(chart: IidxChart, music: MusicAvailability): Boolean {
        if (this == ALL) return true
        val id = MusicIndex.slug(chart) ?: chart.id
        val source = MusicIndex.lookup(Game.IIDX, id)
        return matches(source != null, source.isMix, id, music)
    }
}

/** Persist a role, never translated labels or the current instrument's display name. */
internal val Music.preferenceKey get() = when (this) {
    is Music.Recording -> "mix"
    is Music.CommunityTrack -> "ziv-$number"
    is Music.Video -> "youtube-$id"
    is Music.Ensemble -> "ensemble"
    is Music.Instrument -> "instrument"
    is Music.Excerpt -> "excerpt"
    is Music.Link -> if (chartScope != null) "chart-local" else if (bandAccompaniment) "band-backing" else "link"
}

internal val Music.badge get() = when (this) {
    is Music.Recording -> "混音"
    is Music.CommunityTrack -> "社区"
    is Music.Video -> "录制"
    is Music.Ensemble -> "合奏"
    is Music.Excerpt -> "试听"
    is Music.Instrument -> "分轨"
    is Music.Link -> if (chartScope != null) "本谱面" else "自选"
}

internal val Music?.isMix get() = this is Music.Recording || this is Music.CommunityTrack

/** Stable catalog IDs only. A title search is too ambiguous for covers and alternate edits. */
internal object MusicIndex {
    private val tracks = musicMappings()
    fun timedKeys(game: Game) = recordings[game].orEmpty().keys + tracks[game].orEmpty().keys
    fun keys(game: Game) = timedKeys(game) + Community.entries(game).keys
    fun lookup(game: Game, key: String): Music? {
        val other = Community.get(game, key)
        return recordings[game]?.get(key) ?: other?.tracks?.firstOrNull() ?: tracks[game]?.get(key)
            ?: other?.videos?.firstOrNull()
    }
    fun options(game: Game, key: String, chart: String = "") = buildList<Music> {
        val other = Community.get(game, key)
        recordings[game]?.get(key)?.let(::add)
        other?.let { addAll(it.tracks) }
        tracks[game]?.get(key)?.let(::add)
        other?.let { addAll(it.videos.sortedByDescending { video -> video.chart == chart }) }
    }
    fun slug(chart: IidxChart) = chart.textageUrl?.substringBefore('?')?.substringAfterLast('/')?.removeSuffix(".html")
    fun iidx(chart: IidxChart) = slug(chart)?.let { lookup(Game.IIDX, it) }
}
