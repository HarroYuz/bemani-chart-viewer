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
    data class Link(
        val url: String, val backing: Boolean, override val startMs: Int = 0,
        val band: String? = null, val instrument: Style? = null, val adjustmentMs: Int = 0,
    ) : Music {
        override val label get() = if (backing) "伴奏 + Key 音" else "自选音乐"
    }
    data class Instrument(val id: String, val style: Style, override val startMs: Int) : Music {
        override val label get() = "${style.label}分轨"
    }
    data class Ensemble(val id: String, override val startMs: Int) : Music {
        override val label get() = "三轨合奏"
    }
    data class Excerpt(val file: String, override val startMs: Int, val lengthMs: Int) : Music {
        override val label get() = "官网试听 ${lengthMs / 1000} 秒"
    }
}

internal enum class MusicFilter(val label: String) {
    ALL("全部"), AVAILABLE("有在线音乐"), MIX("有混音"), CACHED("已缓存");

    fun matches(available: Boolean, mixed: Boolean, id: String, music: MusicAvailability) = when (this) {
        ALL -> true
        AVAILABLE -> available || mixed || id in music.custom
        MIX -> mixed || music.custom[id] == true
        CACHED -> id in music.local
    }

    fun matches(chart: IidxChart, music: MusicAvailability): Boolean {
        if (this == ALL) return true
        val id = MusicIndex.slug(chart) ?: chart.id
        val source = MusicIndex.lookup(Game.IIDX, id)
        return matches(source != null, source is Music.Recording, id, music)
    }
}

/** Persist a role, never translated labels or the current instrument's display name. */
internal val Music.preferenceKey get() = when (this) {
    is Music.Recording -> "mix"
    is Music.Ensemble -> "ensemble"
    is Music.Instrument -> "instrument"
    is Music.Excerpt -> "excerpt"
    is Music.Link -> "link"
}

internal val Music.badge get() = when (this) {
    is Music.Recording -> "混音"
    is Music.Ensemble -> "合奏"
    is Music.Excerpt -> "试听"
    is Music.Instrument -> "分轨"
    is Music.Link -> "自选"
}

/** Stable catalog IDs only. A title search is too ambiguous for covers and alternate edits. */
internal object MusicIndex {
    private val tracks = musicMappings()
    fun keys(game: Game) = recordings[game].orEmpty().keys + tracks[game].orEmpty().keys
    fun lookup(game: Game, key: String): Music? = recordings[game]?.get(key) ?: tracks[game]?.get(key)
    fun options(game: Game, key: String) = listOfNotNull(recordings[game]?.get(key), tracks[game]?.get(key))
    fun slug(chart: IidxChart) = chart.textageUrl?.substringBefore('?')?.substringAfterLast('/')?.removeSuffix(".html")
    fun iidx(chart: IidxChart) = slug(chart)?.let { lookup(Game.IIDX, it) }
}
