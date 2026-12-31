package com.harroyuz.bemanichartviewer

import com.harroyuz.bemanichartviewer.data.*
import com.harroyuz.bemanichartviewer.data.SongPages.Site
import okhttp3.HttpUrl.Companion.toHttpUrl
import org.junit.Assert.*
import org.junit.Test

class SongPagesTest {
    @Test fun allReferencesAreDistinctPublicPagesForMissingSongs() {
        val lines = requireNotNull(javaClass.getResourceAsStream("/music/song-pages.tsv")).bufferedReader().use { it.readLines() }
        val keys = lines.groupBy { it.split('\t').take(2) }
        assertEquals(Game.entries.toSet(), keys.keys.map { Game.valueOf(it.first()) }.toSet())
        for ((key, rows) in keys) {
            val (name, id) = key
            val game = Game.valueOf(name)
            val pages = SongPages.get("$game-$id")
            assertEquals(rows.size, pages.distinctBy { it.site }.size)
            assertEquals(pages.any { it.site.release }, id in SongPages.keys(game))
            assertEquals(pages.any { "www.bilibili.com" == it.url.toHttpUrl().host }, id in SongPages.bilibili(game))
            assertFalse("$game-$id", MusicIndex.options(game, id).any { it.isMix })
            for (page in pages) {
                assertTrue(page.url.toHttpUrl().isHttps)
                assertTrue(VideoLinks.isPlatform(page.url.toHttpUrl().host))
                assertNull(VideoLinks.parse(page.url))
                assertNull(musicUrl(page.url))
            }
        }
    }

    @Test fun pagesKeysAndCustomBackingDoNotMasqueradeAsFullMixes() {
        val id = "2003"
        val stock = MusicAvailability.create(Game.GTDR, Style.DRUM, emptySet(), emptyMap(), emptyMap<String, String>())
        fun matches(filter: MusicFilter, snapshot: MusicAvailability = stock) =
            filter.matches(available = false, mixed = false, id = id, music = snapshot)
        assertTrue(matches(MusicFilter.RELEASE_PAGE))
        assertTrue(matches(MusicFilter.MISSING_MIX))
        assertFalse(matches(MusicFilter.MIX))
        assertFalse(matches(MusicFilter.CACHED))
        assertTrue(matches(MusicFilter.MISSING_MIX, stock.copy(custom = mapOf(id to false))))
        assertFalse(matches(MusicFilter.MISSING_MIX, stock.copy(custom = mapOf(id to true))))
        assertFalse(MusicFilter.MISSING_MIX.matches(true, true, id, stock))
        assertFalse(Site.BILI_PLAY.release)
        val sdvx = MusicAvailability.create(Game.SDVX, null, emptySet(), emptyMap(), emptyMap<String, String>())
        assertTrue(MusicFilter.BILIBILI.matches(false, false, "299", sdvx))
        assertTrue(SongPages.get("GTDR-1008").any { it.label == "CDJapan · 第 1 碟第 18 轨" })
        assertTrue(SongPages.get("UNKNOWN-$id").isEmpty())
        assertTrue(SongPages.get("IIDX-_denkou").any { it.url == "https://ototoy.jp/_/default/p/4378789#title-24904172" })
    }

    @Test fun onlyIdentifiersCanBeStoredAndPartsArePreserved() {
        for (site in Site.entries) for (bad in listOf("", "../bad", "https://external.invalid", "a?b", "a#b", "//host")) {
            assertThrows(IllegalArgumentException::class.java) { SongPages.page(site, bad) }
        }
        assertEquals("https://www.bilibili.com/video/BV1D64y1D7hU/?p=7", SongPages.page(Site.BILI_PLAY, "BV1D64y1D7hU:7").url)
        assertThrows(IllegalArgumentException::class.java) { SongPages.page(Site.BILI_PLAY, "BV1D64y1D7hU:0") }
    }

    @Test fun searchEscapesTheWholeTitleWithoutTreatingPunctuationAsParameters() {
        val title = "#&+=? 50% / テスト"
        val search = SongPages.Search("GTDR-0123", title, "A+B")
        assertEquals("GITADORA $title", search.bilibili().toHttpUrl().queryParameter("keyword"))
        assertEquals("GITADORA $title 譜面", search.youtube().toHttpUrl().queryParameter("search_query"))
        assertEquals("$title A+B GITADORA soundtrack", search.web().toHttpUrl().queryParameter("q"))
        assertEquals("$title A+B", search.netease().replace("/#/", "/").toHttpUrl().queryParameter("s"))
        listOf(search.bilibili(), search.netease(), search.web(), search.youtube()).forEach { assertNull(musicUrl(it)) }
    }
}
