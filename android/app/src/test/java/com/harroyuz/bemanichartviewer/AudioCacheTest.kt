package com.harroyuz.bemanichartviewer

import com.harroyuz.bemanichartviewer.data.*
import com.harroyuz.bemanichartviewer.player.timingKey
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import javax.crypto.spec.SecretKeySpec

class AudioCacheTest {
    @get:Rule val temp = TemporaryFolder()
    private val key = SecretKeySpec(ByteArray(32) { it.toByte() }, "AES")
    private var tick = 1_800_000_000_000L
    private val data = ByteArray(1024) { (it * 27).toByte() }
    private val one = data.size + 28L
    private fun storage(limit: Long = DEFAULT_BGM_LIMIT) = BgmCache(temp.root, { key }, limit) {
        tick += 2000L
        tick
    }

    @Test fun freshInstallDefaultsToOneGiB() {
        assertEquals(1_073_741_824L, storage().limit)
        assertEquals("1 GB", formatBytes(DEFAULT_BGM_LIMIT))
        assertEquals("0 B", formatBytes(0))
        assertEquals("1.5 MB", formatBytes(1536 * 1024L))
    }

    @Test fun diskRoundTripIsEncryptedAuthenticatedAndReusedAfterRestart() {
        val url = "https://example.org/demo.mp3?token=secret"
        val cache = storage()
        assertTrue(cache.put(url, "DDR-dance", data))
        val file = File(temp.root, "regular").listFiles()!!.single()
        assertFalse(file.name.contains("secret"))
        assertFalse(file.readBytes().copyOfRange(12, data.size + 12).contentEquals(data))
        assertArrayEquals(data, storage().get(url))
        val copy = file.readBytes()
        copy[123] = (copy[123].toInt() xor 1).toByte()
        file.writeBytes(copy)
        assertNull(storage().get(url))
        assertFalse(file.exists())
    }

    @Test fun unavailableKeyDoesNotDiscardGoodCopy() {
        val cache = storage()
        cache.put("url", "GTDR-2105", data)
        val unavailable = BgmCache(temp.root, { error("locked") })
        assertNull(unavailable.get("url"))
        assertArrayEquals(data, storage().get("url"))
    }

    @Test fun readsAndRamHitsRefreshRecencyAcrossRestart() {
        val cache = storage(one * 2)
        cache.put("first", "DDR-first", data)
        cache.put("second", "IIDX-second", data)
        cache.get("first")
        val cold = storage(one * 2)
        cold.put("third", "SDVX-3", data)
        assertNull(cold.get("second"))
        assertTrue(cold.has("first"))
        cold.touch("first", "IIDX-first")
        cold.put("fourth", "GTDR-1234", data)
        assertFalse(cold.has("third"))
        assertEquals(setOf("DDR-first", "IIDX-first"), cold.entries().first { it.id == audioId("first") }.owners.toSet())
    }

    @Test fun favoritePromotionAndDemotionPreserveBytesAndApplyQuota() {
        val cache = storage(one)
        cache.put("a", "SDVX-6", data)
        cache.updatePins(setOf("SDVX-6"))
        assertTrue(cache.entries().single().favorite)
        cache.put("b", "DDR-other", data)
        assertEquals(2, cache.entries().size)
        assertEquals(one, cache.entries().filterNot { it.favorite }.sumOf { it.bytes })
        cache.resize(0)
        assertTrue(cache.has("a"))
        assertFalse(cache.has("b"))
        cache.updatePins(emptySet())
        assertFalse(cache.has("a"))
    }

    @Test fun favoriteOfAnotherGameProtectsSharedUrlBeforeThatChartHasBeenPlayed() {
        val cache = storage(0)
        cache.updatePins(setOf("IIDX-elecreat"), setOf("shared"))
        assertTrue(cache.put("shared", "SDVX-1316", data))
        cache.touch("shared", "IIDX-elecreat")
        cache.updatePins(setOf("SDVX-1316"))
        assertTrue(cache.entries().single().favorite)
        cache.clear(false)
        assertArrayEquals(data, cache.get("shared"))
        cache.clear(true)
        assertNull(cache.get("shared"))
    }

    @Test fun independentPoolsCanBeClearedWithoutAffectingOthers() {
        val cache = storage(one)
        cache.updatePins(setOf("SDVX-1", "GTDR-1234"))
        cache.put("a", "SDVX-1", data)
        cache.put("b", "GTDR-1234", data)
        cache.put("c", "DDR-normal", data)
        assertEquals(3, cache.entries().size)
        cache.delete(audioId("a"))
        assertFalse(cache.has("a"))
        assertTrue(cache.has("b"))
        assertTrue(cache.has("c"))
        cache.clear(true)
        assertTrue(cache.has("c"))
        assertEquals(1, cache.entries().size)
        assertThrows(IllegalArgumentException::class.java) { cache.delete("../outside") }
    }

    @Test fun quotaZeroStopsRegularWritesButAllowsAnUnboundedFavoritePool() {
        val cache = storage(0)
        cache.updatePins(setOf("GTDR-2105"))
        assertFalse(cache.put("excluded", "DDR-normal", data))
        repeat(10) { assertTrue(cache.put("track-$it", "GTDR-2105", data)) }
        assertEquals(10, cache.entries().size)
        assertTrue(cache.entries().all { it.favorite })
        cache.resize(one)
        cache.updatePins(emptySet())
        assertEquals(1, cache.entries().size)
        assertTrue(cache.has("track-9"))
    }

    private fun opus(): ByteArray = data.copyOf().apply {
        "OggS".toByteArray().copyInto(this)
        "OpusHead".toByteArray().copyInto(this, 28)
    }

    @Test fun keysSurviveRestartAreGroupedBySongAndCanBePurgedPerSong() {
        val cache = KeyCache(temp.root)
        for (style in Game.GTDR.modes) assertTrue(cache.put("2105", style, opus()))
        cache.put("0305", Style.DRUM, opus())
        val cold = KeyCache(temp.root)
        assertArrayEquals(opus(), cold.get("2105", Style.BASS))
        assertTrue(cold.available(Music.Ensemble("2105", 10)))
        assertFalse(cold.available(Music.Ensemble("0305", 0)))
        assertTrue(cold.available(Music.Instrument("0305", Style.DRUM, 0)))
        assertEquals(3, cold.entries().first().count)
        cold.clear("2105")
        assertNull(cold.get("2105", Style.GUITAR))
        assertNotNull(cold.get("0305", Style.DRUM))
        cold.clear()
        assertTrue(cold.entries().isEmpty())
    }

    @Test fun keysRejectNonInstrumentsTraversalAndPartialOrCorruptedFiles() {
        val cache = KeyCache(temp.root)
        assertThrows(IllegalArgumentException::class.java) { cache.put("../2105", Style.DRUM, opus()) }
        assertThrows(IllegalArgumentException::class.java) { cache.put("2105", Style.SP, opus()) }
        assertThrows(IllegalArgumentException::class.java) { cache.put("2105", Style.DRUM, data) }
        cache.put("2105", Style.GUITAR, opus())
        val f = temp.root.listFiles()!!.single()
        f.writeBytes(f.readBytes().also { it[99] = 0 })
        assertNull(cache.get("2105", Style.GUITAR))
        assertFalse(f.exists())
        cache.put("2105", Style.GUITAR, opus())
        f.writeBytes(ByteArray(7))
        assertNull(cache.get("2105", Style.GUITAR))
    }

    @Test fun timingKeysSeparateGamesTracksSourcesAndBackingRoles() {
        val link = "https://example.org/audio?token=secret"
        val keys = listOf(
            timingKey("IIDX-1", Music.Link(link, false)),
            timingKey("SDVX-1", Music.Link(link, false)),
            timingKey("GTDR-1", Music.Link(link, true)),
            timingKey("GTDR-1", Music.Link(link, false)),
            timingKey("GTDR-1", Music.Ensemble("2105", 0)),
            timingKey("GTDR-1", Music.Instrument("2105", Style.DRUM, 0)),
            timingKey("GTDR-1", Music.Instrument("2105", Style.GUITAR, 0)),
            timingKey("GTDR-1", Music.Recording(58221, 115)),
            timingKey("GTDR-2", Music.Recording(58221, 115)),
        )
        assertEquals(keys.size, keys.distinct().size)
        assertFalse(keys.any { it.contains("secret") })
        assertEquals(keys[2], timingKey("GTDR-1", Music.Link(link, true, adjustmentMs = -200)))
    }

    @Test fun oneCachedMixIsDiscoverableInEveryMatchingGame() {
        val url = Music.Recording(47128, 123).url
        val files = setOf(audioId(url))
        val keys = mapOf(Game.IIDX to "elecreat", Game.DDR to "OiIOPd80d9PQQIbidO6ObioboO88OD9l", Game.SDVX to "1316")
        for ((game, id) in keys) {
            val snapshot = MusicAvailability.create(game, null, files, emptyMap(), emptyMap<String, Any>())
            assertEquals("混音 · 已存", snapshot.badge(id, "混音"))
            assertTrue(MusicFilter.CACHED.matches(true, true, id, snapshot))
            assertFalse(MusicFilter.CACHED.matches(true, true, "unknown", snapshot))
        }
    }

    @Test fun cachedInstrumentsRequireTheRightPartOrAllThreeForACrossover() {
        val parts = mapOf("2146" to setOf("d", "b"))
        fun snapshot(game: Game, style: Style?) =
            MusicAvailability.create(game, style, emptySet(), parts, emptyMap<String, Any>())
        assertTrue("2146" in snapshot(Game.GTDR, Style.DRUM).local)
        assertFalse("2146" in snapshot(Game.GTDR, Style.GUITAR).local)
        assertFalse("punisher" in snapshot(Game.IIDX, null).local)
        val complete = MusicAvailability.create(Game.IIDX, null, emptySet(),
            mapOf("2146" to setOf("d", "g", "b")), emptyMap<String, Any>())
        assertEquals("合奏", complete.local["punisher"])
    }

    @Test fun customBackingIsNotMisclassifiedAsAFullMix() {
        val url = "https://example.org/backing"
        val local = MusicAvailability.create(Game.GTDR, Style.BASS, setOf(audioId(url)), emptyMap(),
            mapOf("url-GTDR-2105" to url, "backing-GTDR-2105" to true))
        assertFalse(MusicFilter.MIX.matches(false, false, "2105", local))
        assertTrue(MusicFilter.AVAILABLE.matches(false, false, "2105", local))
        assertTrue(MusicFilter.CACHED.matches(false, false, "2105", local))
        assertEquals("仅BGM", local.local["2105"])
    }

    @Test fun chartFileListingDoesNotIncludeScoresCatalogsOrOtherGames() {
        val root = temp.root
        val iidx = File(root, "textage-chart-cache").apply { mkdirs() }
        val others = File(root, "sequences").apply { mkdirs() }
        File(iidx, "punisher.json").writeText("{}")
        File(iidx, "unrelated.tmp").writeText("")
        for (game in listOf(Game.DDR, Game.GTDR, Game.SDVX)) File(others, "$game-1").writeText("")
        File(root, "textage-catalog.tsv").writeText("keep")
        for (game in Game.entries) assertEquals(1, chartFiles(root, game).size)
        CacheManagement(root).clear(CacheGroup.CHARTS, "SDVX")
        assertTrue(chartFiles(root, Game.SDVX).isEmpty())
        assertTrue(File(others, "DDR-1").exists())
        assertTrue(File(root, "textage-catalog.tsv").exists())
    }
}
