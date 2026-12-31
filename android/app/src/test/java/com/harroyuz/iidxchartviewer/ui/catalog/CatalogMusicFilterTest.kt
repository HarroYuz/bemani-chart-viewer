package com.harroyuz.iidxchartviewer.ui.catalog

import com.harroyuz.bemanichartviewer.data.MusicAvailability
import com.harroyuz.bemanichartviewer.data.MusicFilter
import org.junit.Assert.*
import org.junit.Test

class CatalogMusicFilterTest {
    @Test fun expandedMusicGridRetainsEveryFilterWithRoomForFullLabels() {
        val rows = MusicFilter.entries.chunked(CATALOG_MUSIC_FILTER_COLUMNS)
        assertEquals(4, rows.size)
        assertTrue(rows.all { it.size <= 2 })
        assertEquals(listOf("全部", "有在线音乐", "有混音", "有录制", "已缓存", "缺整曲", "有原曲页", "有 B 站页"),
            rows.flatten().map { it.label })
        assertEquals(MusicFilter.entries, rows.flatten())
    }

    @Test fun selectingEachMusicFilterAndResettingKeepsOriginalMatchingSemantics() {
        val music = MusicAvailability(
            local = mapOf("cached" to "已缓存"),
            custom = mapOf("customMix" to true),
            videos = setOf("video"),
        )
        val tracks = listOf(
            Triple("unavailable", false, false),
            Triple("online", true, false),
            Triple("mix", true, true),
            Triple("video", false, false),
            Triple("cached", true, false),
            Triple("customMix", false, false),
        )
        fun matches(filter: MusicFilter) = tracks.filter { (id, available, mixed) ->
            filter.matches(available, mixed, id, music)
        }.map { it.first }
        assertEquals(listOf("online", "mix", "video", "cached", "customMix"), matches(MusicFilter.AVAILABLE))
        assertEquals(listOf("mix", "customMix"), matches(MusicFilter.MIX))
        assertEquals(listOf("video"), matches(MusicFilter.VIDEO))
        assertEquals(listOf("cached"), matches(MusicFilter.CACHED))
        assertEquals(tracks.map { it.first }, matches(MusicFilter.ALL))
    }
}
