package com.harroyuz.bemanichartviewer

import com.harroyuz.bemanichartviewer.data.*
import com.harroyuz.bemanichartviewer.player.*
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.ShortBuffer
import kotlin.math.abs

class MusicTest {
    @Test fun onlineMusicFilterSeparatesCompleteMixesFromParts() {
        val song = Track("2105", "example", "artist", "", 1,
            listOf(Sheet(Style.DRUM, "ext", "EXT", 930, "9.30", audio = true)))
        val keys = song.sheets.first()
        val mix = keys.copy(audio = false, mixed = true)
        assertTrue(Filters(music = MusicFilter.AVAILABLE).match(song, keys, emptySet()))
        assertFalse(Filters(music = MusicFilter.MIX).match(song, keys, emptySet()))
        assertTrue(Filters(music = MusicFilter.AVAILABLE).match(song, mix, emptySet()))
        assertTrue(Filters(music = MusicFilter.MIX).match(song, mix, emptySet()))
        assertFalse(Filters(music = MusicFilter.MIX).match(song, keys.copy(audio = false), emptySet()))
    }

    @Test fun stableIdsKeepAlternatePartsAndDifferentChartOrigins() {
        assertNull(MusicIndex.lookup(Game.IIDX, "PUNISHER"))
        assertTrue(Music.Ensemble("2146", 1333) in MusicIndex.options(Game.IIDX, "punisher"))
        assertTrue(Music.Ensemble("2146", 0) in MusicIndex.options(Game.SDVX, "380"))
        assertTrue(Music.Ensemble("2146", 0) in MusicIndex.options(Game.DDR, "IIDiDdQ1d6bIqbld9IdO106POdiPO6PO"))
        val choices = MusicIndex.options(Game.SDVX, "1321").filter { it is Music.Recording || it is Music.Ensemble }
        assertEquals(2, choices.size)
        assertEquals(672, (choices.first() as Music.Recording).measuredStartMs)
        assertEquals(-632, (choices.last() as Music.Ensemble).startMs)
        assertEquals(1304, MusicIndex.lookup(Game.GTDR, "2105")?.startMs)
    }

    @Test fun catalogHasOnlyRecognizedKeysAndSafePublicEndpoints() {
        for (game in Game.entries) {
            val sources = recordings.getValue(game)
            assertTrue(sources.isNotEmpty())
            for ((id, mix) in sources) {
                assertEquals(mix, MusicIndex.lookup(game, id))
                assertEquals(mix.url, musicUrl(mix.url))
                assertTrue(mix.seconds in 60..180)
                assertTrue(mix.id > 0)
            }
            for ((id, cue) in musicMappings()[game].orEmpty()) {
                assertTrue(MusicIndex.options(game, id).contains(cue))
                if (cue is Music.Ensemble) assertTrue(cue.id.matches(Regex("[0-9]{4}")))
                if (game == Game.DDR) assertEquals(32, id.length)
                if (game == Game.SDVX) assertTrue(id.toInt() > 0)
            }
        }
    }

    @Test fun officialClipSeeksToTheAudibleSectionOnlyWhenOutsideIt() {
        val cue = MusicIndex.options(Game.IIDX, "volaquas").filterIsInstance<Music.Excerpt>().single()
        assertEquals(84.276, cue.entry(0.0, 0), .0001)
        assertEquals(85.4, cue.entry(85.4, 0), .0001)
        assertEquals(84.376, cue.entry(96.0, 100), .0001)
        assertTrue(cue in MusicIndex.options(Game.SDVX, "1910"))
    }

    @Test fun clockRoundTripsThroughPrerollNegativeOffsetsAndPauses() {
        for (start in listOf(-1.263, 0.0, 1.333, 84.876)) for (delay in listOf(-1000, 0, 275)) {
            val chart = chartPosition(30005, start, delay)
            assertEquals(30005L, musicPosition(chart, start, delay))
        }
        assertEquals(-1304L, musicPosition(0.0, 1.304, 0))
    }

    @Test fun userLinksRequireHttpsAndDoNotIncludeCredentialsOrFragments() {
        assertEquals("https://example.org/a.mp3?v=1", musicUrl(" https://example.org/a.mp3?v=1#track "))
        listOf("", "http://example.org/song", "data:audio/mpeg;base64,ABC", "file:///etc/music",
            "https://me:secret@example.org/song", "https://example.org/" + "a".repeat(2100)).forEach {
            assertNull(musicUrl(it))
        }
    }

    @Test fun memoryCacheReleasesEntriesOnRequest() {
        val ram = MemoryAudio()
        val a = ByteArray(3)
        val b = ByteArray(4)
        ram.put("a", a)
        ram.put("b", b)
        assertSame(a, ram["a"])
        assertEquals(7L, ram.size())
        ram.remove("a")
        assertNull(ram["a"])
        assertSame(b, ram["b"])
        ram.clear()
        assertEquals(0L, ram.size())
    }

    @Test fun threePartsWithDifferentPacketBoundariesShareOneSeekablePcmStream() {
        val mix = BandMix()
        mix.add(ShortBuffer.wrap(shortArrayOf(3000, -3000, 600, -600)))
        mix.finishPart()
        mix.add(ShortBuffer.wrap(shortArrayOf(6000, -6000)))
        mix.add(ShortBuffer.wrap(shortArrayOf(-600, 600)))
        mix.finishPart()
        mix.add(ShortBuffer.wrap(shortArrayOf(9000, -9000, 0, 0)))
        mix.finishPart()
        val wave = mix.wav()
        assertEquals(2, wave.frames)
        assertEquals(6000, wave.sample(0, 0))
        assertEquals(-6000, wave.sample(0, 1))
        assertEquals(0, wave.sample(1, 0))
        val buffer = ByteArray(60)
        assertEquals(52, wave.read(0, buffer, 2, 55))
        assertEquals("RIFF", buffer.decodeToString(2, 6))
        assertEquals("WAVE", buffer.decodeToString(10, 14))
        assertEquals(8, ByteBuffer.wrap(buffer).order(ByteOrder.LITTLE_ENDIAN).getInt(42))
        assertEquals(-1, wave.read(52, buffer, 0, 1))
    }

    @Test fun waveReadsAcrossSecondsAndRejectsMismatchedParts() {
        val writer = PcmWriter(8000)
        repeat(8001) { writer.append(it, -it) }
        val wave = writer.wave()
        val out = ByteArray(8)
        assertEquals(8, wave.read(44L + 7999 * 4, out, 0, out.size))
        val view = ByteBuffer.wrap(out).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()
        assertEquals(7999, view.get().toInt())
        assertEquals(-7999, view.get().toInt())
        assertEquals(8000, view.get().toInt())
        assertEquals(-8000, view.get().toInt())
        val mix = BandMix()
        mix.add(ShortBuffer.allocate(2))
        mix.finishPart()
        mix.add(ShortBuffer.allocate(10000))
        assertThrows(IllegalArgumentException::class.java) { mix.finishPart() }
    }

    @Test fun separateBackingUsesSignedRelativeTimeAndDistinctSampleRates() = runBlocking {
        fun track(rate: Int, frames: Int, amplitude: Int) = PcmWriter(rate).apply {
            repeat(frames) { append(amplitude + it, -amplitude - it) }
        }.wave()
        val backing = track(8000, 16, 3000)
        val positive = overlay(track(16000, 24, 1000), backing, 1)
        assertEquals(48, positive.frames)
        assertEquals(507, positive.sample(15, 0))
        assertEquals(2008, positive.sample(16, 0))
        assertEquals(-2008, positive.sample(16, 1))
        assertEquals(1504, positive.sample(32, 0))
        val negative = overlay(track(8000, 24, 1000), backing, -1)
        assertEquals(2004, negative.sample(0, 0))
        assertEquals(504, negative.sample(8, 0))
    }

    @Test fun recentWaveReusesDecodeAcrossDifficultiesAndEvictsOnChange() = runBlocking {
        RecentWave.clear()
        var count = 0
        suspend fun load(key: String) = RecentWave.get(key) {
            count++
            PcmWriter(8000).apply { append(1, 2) }.wave()
        }
        assertSame(load("a"), load("a"))
        load("b")
        load("a")
        assertEquals(3, count)
        RecentWave.clear()
    }

    @Test fun attacksAlignInEitherDirectionAndSilenceIsNotConfident() = runBlocking {
        val notes = IntArray(73) { 2000 + it * 412 + ((it * it * 13) % 53) * 4 }
        for (lag in listOf(-1192, 0, 1304)) {
            val flux = DoubleArray(9000)
            notes.forEach { flux[(it - lag) / 4] = 1.0 }
            val result = Alignment.match(flux, notes)
            assertTrue(result.confident)
            assertEquals(lag, result.startMs)
        }
        assertFalse(Alignment.match(DoubleArray(9000), notes).confident)
        assertFalse(Alignment.match(DoubleArray(9000) { 1.0 }, IntArray(12)).confident)
    }

    @Test fun wholeSignalAnalysisFindsPulsesWithPreroll() = runBlocking {
        val writer = PcmWriter(8000)
        val notes = IntArray(60) { 1100 + it * 224 + 4 * (it * it % 37) }
        val pulses = notes.map { (it - 612) * 8 }.toSet()
        repeat(16 * 8000) { val v = if (it in pulses) 26000 else 0; writer.append(v, v) }
        val result = Alignment.estimate(writer.wave(), notes)
        assertTrue(result.confident)
        assertTrue(abs(result.startMs - 612) <= 12)
    }

    /** Two synthetic DSP blocks, with independent channel scales and a partial final frame. */
    private fun stream(stereo: Boolean): ByteArray {
        val n = if (stereo) 2 else 1
        val b = ByteBuffer.allocate(352 + n * 16).order(ByteOrder.BIG_ENDIAN)
        b.putInt(0, 0x5253544d).putShort(4, 0xfeff.toShort()).putInt(16, 64).putInt(64, 0x48454144)
        fun ref(at: Int, target: Int) { b.putInt(at + 4, target - 72) }
        ref(72, 96)
        ref(88, 176)
        b.put(96, 2).put(98, n.toByte()).putShort(100, 8000).putInt(108, 18)
        b.putInt(112, 352).putInt(116, 2).putInt(120, 8).putInt(124, 14)
        b.putInt(128, 3).putInt(132, 4).putInt(136, 8)
        b.put(176, n.toByte())
        repeat(n) { c ->
            ref(180 + c * 8, 208 + c * 8)
            ref(208 + c * 8, 256 + c * 32)
            b.putShort(256 + c * 32 + 4, 2048)
            b.put(352 + c * 8, c.toByte())
            b.put(353 + c * 8, 0x1f)
            b.put(359 + c * 8, 0x12)
            b.put(352 + (n + c) * 8, 0x10)
            b.put(353 + (n + c) * 8, 0x12)
        }
        return b.array()
    }

    @Test fun dspAdpcmDecodesStereoPredictorsAndMono() = runBlocking {
        val stereo = Brstm.decode(stream(true))
        assertEquals(18, stereo.frames)
        assertEquals(1, stereo.sample(0, 0))
        assertEquals(-2, stereo.sample(1, 1))
        assertEquals(3, stereo.sample(14, 0))
        assertEquals(7, stereo.sample(15, 1))
        val mono = Brstm.decode(stream(false))
        assertEquals(mono.sample(15, 0), mono.sample(15, 1))
    }

    @Test fun truncatedOrImplausiblyLongStreamsFailBeforeAllocation() {
        for (bad in listOf(stream(true).copyOf(375), stream(false).also { it[96] = 1 },
            stream(true).also { ByteBuffer.wrap(it).putInt(108, Int.MAX_VALUE) })) {
            assertThrows(IllegalArgumentException::class.java) { runBlocking { Brstm.decode(bad) } }
        }
    }
}
