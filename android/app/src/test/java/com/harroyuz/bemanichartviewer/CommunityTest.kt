package com.harroyuz.bemanichartviewer

import com.harroyuz.bemanichartviewer.data.*
import com.harroyuz.bemanichartviewer.player.*
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class CommunityTest {
    @Test fun catalogResourcesHaveBoundedAlternativesAndStableIdentifiers() {
        val unavailable = setOf(
            1888, 2064, 2073, 3138, 3171, 6597, 6672, 6685, 8080, 8229, 8975, 18104,
            21910, 25586, 26117, 36476, 36638, 36639, 39831, 40801, 40995, 44629, 54418,
        )
        val videos = mutableSetOf<String>()
        for (game in Game.entries) {
            val items = Community.entries(game)
            assertTrue(game.toString(), items.size > 250)
            for ((id, row) in items) {
                assertTrue(id.matches(Regex("[a-zA-Z0-9_-]+")))
                assertTrue(row.tracks.isNotEmpty() || row.videos.isNotEmpty())
                assertTrue(row.tracks.size <= 3)
                assertEquals(row.tracks.distinct(), row.tracks)
                assertNotNull(MusicIndex.lookup(game, id))
                assertTrue(row.videos.all { VideoLinks.validId(it.id) && videos.add(it.id) })
                assertTrue(row.tracks.none { it.number in unavailable })
                assertEquals(row.tracks, MusicIndex.options(game, id).filterIsInstance<Music.CommunityTrack>())
            }
        }
    }

    @Test fun shorterArcadeEditsAreNotMatchedToLongerChartsWithTheSameName() {
        val ddr = Community.get(Game.DDR, "PD9lP16dllbPqbdIO0Ii0I8D1I90QIIl")!!
        assertEquals(11, ddr.tracks.first().number)
        assertTrue(fitsChart(95142, intArrayOf(92000)))
        assertFalse(fitsChart(95142, intArrayOf(117000)))
        val drum = Community.get(Game.GTDR, "1008")!!
        assertTrue(drum.tracks.isEmpty())
        assertTrue(drum.videos.isNotEmpty())
        assertEquals(32580, Community.get(Game.SDVX, "1547")!!.tracks.first().number)
    }

    @Test fun pastedCommunityPageMustIdentifyOneExactItem() {
        assertEquals(53166, Community.itemNumber(Community.page(53166)))
        assertEquals(53166, Community.itemNumber(Community.page(53166) + "#notes"))
        assertNull(Community.itemNumber(Community.archive(53166)))
        assertNull(Community.itemNumber(Community.page(53166).replace(".com/", ".com.evil.invalid/")))
        assertNull(Community.itemNumber(Community.page(0)))
        assertNull(Community.itemNumber(Community.page(12) + "&simfileid=13"))
        assertNull(Community.itemNumber("content://example/123"))
    }

    @Test fun oneSourceTwoGamesDifferentStartTimesAndOneCacheKey() {
        assertEquals(-1700, CommunityTiming.start(53105, "GTDR-0619"))
        assertEquals(12, CommunityTiming.start(53105, "DDR-qoD0olPq6qbOi6bbPllOib0q1i16iI1O"))
        assertEquals(58135, Community.get(Game.IIDX, "aa_amuro")!!.tracks.first().number)
        assertEquals(12, CommunityTiming.start(58135, "IIDX-aa_amuro"))
        assertEquals(12, CommunityTiming.start(32580, "SDVX-1547"))
        val gd = Community.get(Game.GTDR, "0305")!!.tracks.first()
        val ii = Community.get(Game.IIDX, "daydream")!!.tracks.first()
        assertEquals(gd, ii)
        assertEquals(gd.cacheId, ii.cacheId)
        assertEquals(-332, CommunityTiming.start(gd.number, "GTDR-0305"))
        assertEquals(2668, CommunityTiming.start(ii.number, "IIDX-daydream"))
        assertNull(CommunityTiming.start(gd.number, "DDR-0305"))
        assertNotEquals(timingKey("GTDR-0305", gd), timingKey("IIDX-daydream", ii))
        assertNotEquals(timingKey("GTDR-0305", gd), timingKey("GTDR-0305", Music.CommunityTrack(23)))
        val snapshot = MusicAvailability.create(Game.GTDR, Style.BASS, setOf(gd.cacheId), emptyMap(), emptyMap<String, Any>())
        assertTrue(MusicFilter.CACHED.matches(false, false, "0305", snapshot))
        assertTrue(MusicFilter.MIX.matches(false, gd.isMix, "0305", snapshot))
        assertEquals("社区 · 已存", snapshot.badge("0305", null))
    }

    @Test fun videosAreSortedForDifficultyAndNeverEnterTheAudioCache() {
        val clips = MusicIndex.options(Game.SDVX, "1910", "MXM").filterIsInstance<Music.Video>()
        assertEquals("MXM", clips.first().chart)
        assertEquals("EXH", MusicIndex.options(Game.SDVX, "1910", "EXH").filterIsInstance<Music.Video>().first().chart)
        assertTrue(clips.all { !it.isMix && AudioFiles.url(it) == null })
        val added = mapOf("video-SDVX-user" to VideoLinks.watch(clips.first()))
        val snapshot = MusicAvailability.create(Game.SDVX, Style.VOLTEX, emptySet(), emptyMap(), added)
        for (id in listOf("1910", "user")) {
            assertTrue(MusicFilter.VIDEO.matches(false, false, id, snapshot))
            assertFalse(MusicFilter.CACHED.matches(false, false, id, snapshot))
        }
        assertFalse(MusicFilter.MIX.matches(false, false, "user", snapshot))
        assertFalse(MusicFilter.VIDEO.matches(true, true, "no-video", snapshot))
    }

    @Test fun watchLinksPreserveCountInAndRejectLookalikesAndPlaylists() {
        val id = "b9SepXWzCV4"
        for ((url, skip) in listOf(
            "https://youtu.be/$id?si=abcd&t=93" to 93000,
            "https://m.youtube.com/watch?v=$id&t=1m33s" to 93000,
            "https://www.youtube.com/watch?v=$id#t=2m" to 120000,
            "https://www.youtube-nocookie.com/embed/$id?start=75" to 75000,
            "https://youtube.com/shorts/$id" to 0,
        )) {
            val clip = checkNotNull(VideoLinks.parse(url))
            assertEquals(id, clip.id)
            assertEquals(-skip, clip.startMs)
            assertEquals(clip, VideoLinks.parse(VideoLinks.watch(clip)))
            assertNull(musicUrl(url))
        }
        for (url in listOf("https://youtube.com.example.org/watch?v=$id", "https://youtube.com/playlist?list=$id",
            "https://youtu.be/short", "https://www.youtube.com/watch?v=$id&v=99999999999",
            "http://youtu.be/$id", "https://youtu.be/$id/evil", "https://user:pass@youtu.be/$id",
            "https://youtube.com/watch?v=ab%22cdedfhik", "content://downloads/file")) {
            assertNull(url, VideoLinks.parse(url))
        }
        assertNull(musicUrl("https://foo.googlevideo.com/videoplayback"))
        assertNull(musicUrl("content://downloads/file"))
    }

    private fun page(links: String, canonical: String = Community.page(456)) = """
        <meta property="og:url" content="$canonical"/>
        <a href="/simfiles/unrelated/b.ogg">outside of the table</a>
        <table><tr><th>Simfile File Download</th></tr>
        <tr><td><a href="download.php?type=ddrsimfile&amp;simfileid=456">ZIP</a></td></tr>
        <tr><td>$links</td></tr></table>
    """.trimIndent()

    @Test fun onlyTheOfferedAudioInTheRequestedItemMayBeLoaded() {
        val item = Community.offer(456, page("""<a href="/simfiles/a/My%20Song.mp3">MP3</a> (2.5 MiB)
            <a href="/simfiles/a/film.mp4">Video</a>"""))
        assertEquals("My Song.mp3", item.name)
        assertTrue(item.zip)
        assertEquals(2621440L, item.bytes)
        assertEquals("https://zenius-i-vanisher.com/simfiles/a/My%20Song.mp3", item.uri)
        for (bad in listOf("https://other.invalid/simfiles/a/song.mp3", "/outside/other.ogg", "/simfiles/a/movie.mkv",
            "http://zenius-i-vanisher.com/simfiles/a/b.mp3", "/simfiles/music%2Ffilm.ogg", "/simfiles/a.ogg?x=1")) {
            assertTrue(bad, runCatching { Community.offer(456, page("""<a href="$bad">MP3</a>""")) }.isFailure)
        }
        val good = """<a href="/simfiles/a/track.ogg">OGG</a>"""
        assertTrue(runCatching { Community.offer(456, page(good, Community.page(12))) }.isFailure)
        assertTrue(runCatching { Community.offer(456, page("$good (19 MiB)")) }.isFailure)
        assertTrue(runCatching { Community.offer(456, page(good + good)) }.isFailure)
        assertTrue(runCatching { Community.offer(456, "<h1>Permission required</h1>") }.isFailure)
    }

    private fun archive(vararg files: Pair<String, ByteArray>): ByteArrayInputStream {
        val result = ByteArrayOutputStream()
        ZipOutputStream(result).use { zip ->
            for ((name, data) in files) {
                zip.putNextEntry(ZipEntry(name))
                zip.write(data)
                zip.closeEntry()
            }
        }
        return ByteArrayInputStream(result.toByteArray())
    }

    @Test fun singleSongPackageStopsAfterTheAudioBeforeAnyMovieData() {
        val expected = ByteArray(4132) { (it / 3).toByte() }
        val movie = ByteArray(230_000).also { java.util.Random(11L).nextBytes(it) }
        val input = archive("song/banner.png" to ByteArray(2048), "song/notes.sm" to ByteArray(2000),
            "song/music.mp3" to expected, "song/bg.mp4" to movie)
        val progress = mutableListOf<Int>()
        assertArrayEquals(expected, readAudioEntry(input, "music.mp3", 4100, progress::add))
        assertEquals(100, progress.last())
        assertTrue(input.available() > movie.size * 9 / 10)
        val wrongOrder = archive("song/bg.avi" to movie, "song/music.mp3" to expected)
        assertTrue(runCatching { readAudioEntry(wrongOrder, "music.mp3", 0) {} }.isFailure)
        assertTrue(wrongOrder.available() > movie.size * 9 / 10)
        val tooBig = archive("a.png" to ByteArray(3 * 1024 * 1024 + 1), "music.mp3" to expected)
        assertTrue(runCatching { readAudioEntry(tooBig, "music.mp3", 0) {} }.isFailure)
    }

    @Test fun signaturesRejectHtmlAndCommonVideoContainers() {
        fun header(text: String) = text.toByteArray().copyOf(2048)
        assertFalse(isSoundFile(header("<html>")))
        assertFalse(isSoundFile(header("\u0000\u0000\u0000 ftypisom")))
        assertFalse(isSoundFile(header("OggS\u0000theora")))
        assertFalse(isSoundFile(header("ID3")))
        assertTrue(isSoundFile(header("OggS\u0000OpusHead")))
        assertTrue(isSoundFile(header("OggS\u0000\u0001vorbis")))
        assertTrue(isSoundFile(ByteArray(2048).apply { this[0] = -1; this[1] = 0xfb.toByte(); this[2] = 0x90.toByte() }))
    }

    @Test fun videoClockStopsAtBufferingAndNeverRunsFarPastTheLastSample() {
        var now = 100L
        val clock = RecordingClock { now }
        clock.sample(5000, 1.0)
        now += 90L
        assertEquals(5090, clock.position())
        now += 3000L
        assertEquals(5210, clock.position())
        clock.sample(5010, 0.0)
        now += 5000L
        assertEquals(5010, clock.position())
        clock.sample(1234, 1.5)
        now += 100L
        assertEquals(1384, clock.position())
    }

    @Test fun personalRecordingsMayHaveLongerIntrosThanGameMusic() = runBlocking {
        val notes = IntArray(88) { 2000 + it * 412 + ((it * it * 13) % 53) * 4 }
        val attacks = DoubleArray(16500)
        notes.forEach { attacks[(it + 22480) / 4] = 1.0 }
        val result = Alignment.match(attacks, notes, allowIntro = true)
        assertEquals(-22480, result.startMs)
        assertTrue(result.confident)
        assertTrue(Alignment.match(attacks, notes).startMs >= -8000)
        assertFalse(fitsChart(160000, notes))
        assertTrue(fitsChart(41000, notes))
        assertFalse(fitsChart(8000, notes))
    }
}
