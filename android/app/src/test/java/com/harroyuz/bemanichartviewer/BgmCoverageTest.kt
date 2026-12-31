package com.harroyuz.bemanichartviewer

import com.harroyuz.bemanichartviewer.data.*
import org.junit.Assert.*
import org.junit.Test

class BgmCoverageTest {
    @Test fun videoAndKeySoundsAreNotCountedAsFullMixes() {
        val sheets = listOf(
            Sheet(Style.DRUM, "mst", "MAS", 900, "9.00", audio = true),
            Sheet(Style.DRUM, "ext", "EXT", 700, "7.00", audio = true),
            Sheet(Style.GUITAR, "ext", "EXT", 700, "7.00"),
        )
        val song = Track("1008", "Dragon Blade", "", "", 0, sheets)
        val row = BgmCoverage.row(Game.GTDR, song)
        assertEquals(0, row.mixes)
        assertTrue(row.videos > 0)
        assertEquals("drum", row.keys)
        val mix = BgmCoverage.Row(Game.GTDR, "0305", "DAY DREAM", "", "", "")
        assertTrue(mix.mixes > 0)
        assertEquals("0305", mix.tsv().split('\t')[1])
    }

    @Test fun bandReportUsesCatalogEnsembleEligibilityWithoutLosingTheIndividualParts() {
        fun band(long: Boolean) = Catalogs.band(
            """{"count":1,"songs":{"1008":{"title_name":"Dragon Blade","first_ver":[10,9],
                "charts":{"d":["ext"],"g":["ext"],"b":["ext"]},"b_long":$long,
                "audio":["d","g","b"],"xg_diff_list":[0,0,0,700,0,0,0,0,800,0,0,0,0,600,0]}}}"""
        ).single()
        for (long in listOf(false, true)) {
            val track = band(long)
            val row = BgmCoverage.row(Game.GTDR, track)
            val report = row.json("")
            assertEquals(0, row.mixes)
            assertTrue(track.sheets.all { Filters(music = MusicFilter.MISSING_MIX).match(track, it, emptySet()) })
            assertEquals("drum,guitar,bass", row.tsv().split('\t')[8])
            assertEquals(row.keys, report.getString("keyParts"))
            assertEquals(if (long) row.keys else "ensemble", report.getString("keys"))
            assertTrue(report.getJSONArray("pages").length() > 0)
        }
    }

    @Test fun crossGameEnsemblesKeepTheirOriginalRole() {
        val row = BgmCoverage.Row(Game.IIDX, "punisher", "PUNISHER", "TAG×PON", "", "")
        assertEquals("ensemble", row.json("").getString("keys"))
        assertEquals(MusicIndex.options(Game.IIDX, row.id).count {
            it is Music.Recording || it is Music.CommunityTrack
        }, row.mixes)
    }

    @Test fun coverageAgreesWithTheInAppMixFilterForEachIndexedSong() {
        Game.entries.forEach { game ->
            MusicIndex.keys(game).forEach { id ->
                val row = BgmCoverage.Row(game, id, "name\twith\ncontrols", "", "", "")
                val source = MusicIndex.lookup(game, id)
                assertEquals("$game $id", MusicFilter.MIX.matches(source != null, source.isMix, id,
                    MusicAvailability.EMPTY), row.mixes > 0)
                assertEquals("$game $id", MusicFilter.MISSING_MIX.matches(source != null, source.isMix, id,
                    MusicAvailability.EMPTY), row.mixes == 0)
                assertEquals(10, row.tsv().split('\t').size)
                assertFalse(row.tsv().contains('\n'))
            }
        }
    }

    @Test fun incompleteAndReorderedVoltexCatalogsDoNotProducePartialReports() {
        fun page(offset: Int, total: Int = 2) = """{"total":$total,"offset":$offset,"items":[
            {"id":${offset+1},"title_name":"A","artist_name":"B","difficulty":[{"difstr":"maximum","difnum":"18"}]}
        ]}"""
        assertEquals(2, BgmCoverage.voltex(listOf(page(0), page(1))).size)
        // Reject an oversized total before attempting to parse its song records, as LibraryStore does.
        assertThrows(IllegalArgumentException::class.java) {
            BgmCoverage.voltex(listOf("""{"total":20001,"offset":0,"items":[{}]}"""))
        }
        for (input in listOf(emptyList(), listOf(page(0)), listOf(page(1), page(0)),
            listOf(page(0), page(0)), listOf(page(0), page(1, 3)))) {
            assertThrows(IllegalArgumentException::class.java) { BgmCoverage.voltex(input) }
        }
    }
}
