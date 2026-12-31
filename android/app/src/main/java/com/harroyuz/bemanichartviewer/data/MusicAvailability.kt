package com.harroyuz.bemanichartviewer.data

/** An immutable snapshot for filtering. No filesystem reads when the user types in search. */
internal data class MusicAvailability(
    val local: Map<String, String> = emptyMap(),
    val custom: Map<String, Boolean> = emptyMap(),
    val videos: Set<String> = emptySet(),
    val releases: Set<String> = emptySet(),
    val bilibili: Set<String> = emptySet(),
) {
    fun badge(id: String, primary: String?): String? {
        val cached = local[id]
        if (cached != null) return "$cached · 已存"
        return primary ?: if (id in custom) "自选" else if (id in videos) "录制" else null
    }

    companion object {
        val EMPTY = MusicAvailability()

        fun create(game: Game, style: Style?, files: Set<String>, parts: Map<String, Set<String>>,
                   links: Map<String, *>): MusicAvailability {
            val local = mutableMapOf<String, String>()
            val custom = mutableMapOf<String, Boolean>()
            fun ensemble(id: String) = Game.GTDR.modes.all { it.code in parts[id].orEmpty() }
            fun cached(cue: Music): Boolean = when (cue) {
                is Music.Ensemble -> ensemble(cue.id)
                is Music.CommunityTrack -> files.isNotEmpty() && cue.cacheId in files
                else -> files.isNotEmpty() && AudioFiles.url(cue)?.let { audioId(it) in files } == true
            }
            val videos = Community.entries(game).filterValues { it.videos.isNotEmpty() }.keys.toMutableSet()
            val videoPrefix = "video-$game-"
            links.keys.filter { it.startsWith(videoPrefix) }.forEach { videos.add(it.removePrefix(videoPrefix)) }
            val prefix = "url-$game-"
            for ((key, value) in links) {
                if (!key.startsWith(prefix) || value !is String) continue
                val id = key.removePrefix(prefix)
                val backing = links["backing-$game-$id"] == true
                custom[id] = !backing
                if (audioId(value) in files) local[id] =
                    if (backing && style?.code !in parts[id].orEmpty()) "仅BGM" else "自选"
            }
            if (game == Game.GTDR) for ((id, codes) in parts) {
                if (style?.code in codes) local[id] = if (ensemble(id)) "合奏" else "分轨"
            }
            if (files.isNotEmpty() || parts.isNotEmpty()) for (id in MusicIndex.keys(game)) {
                val source = MusicIndex.options(game, id).firstOrNull(::cached) ?: continue
                local[id] = source.badge
            }
            return MusicAvailability(local, custom, videos, SongPages.keys(game), SongPages.bilibili(game))
        }
    }
}
