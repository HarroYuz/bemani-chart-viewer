package com.harroyuz.bemanichartviewer

import com.harroyuz.bemanichartviewer.data.Game
import com.harroyuz.bemanichartviewer.data.Music
import com.harroyuz.bemanichartviewer.data.Style
import com.harroyuz.bemanichartviewer.data.focusCurrentInstrument
import com.harroyuz.bemanichartviewer.player.BandMix
import com.harroyuz.bemanichartviewer.player.PcmWriter
import com.harroyuz.bemanichartviewer.player.RecentWave
import com.harroyuz.bemanichartviewer.player.cachedChoices
import com.harroyuz.bemanichartviewer.player.cachedMusic
import com.harroyuz.bemanichartviewer.player.timingKey
import com.harroyuz.bemanichartviewer.player.waveKey
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import java.nio.ShortBuffer

class BandFocusTest {
    @Test fun eachSelectedInstrumentDominatesBothOtherStemsWithoutOverload() {
        val styles = Game.GTDR.modes
        for ((selected, style) in styles.withIndex()) {
            val mix = BandMix(style)
            for (part in styles.indices) {
                // Three isolated frames, then a worst-case full-scale coherent stereo frame.
                val signal = ShortArray(8)
                signal[part * 2] = 20_000
                signal[part * 2 + 1] = -20_000
                signal[6] = Short.MAX_VALUE
                signal[7] = Short.MIN_VALUE
                mix.add(ShortBuffer.wrap(signal))
                mix.finishPart()
            }
            val wave = mix.wav()
            assertEquals(4, wave.frames)
            for (part in styles.indices) {
                val expected = if (part == selected) 10_000 else 5_000
                assertEquals(expected, wave.sample(part, 0))
                assertEquals(-expected, wave.sample(part, 1))
            }
            assertTrue(wave.sample(3, 0) in 32_000..32_767)
            assertTrue(wave.sample(3, 1) in -32_768..-32_000)
        }
    }

    @Test fun transportCueUsesMatchingInstrumentButKeepsOtherGamesAndTimingNeutral() {
        val ensemble = Music.Ensemble("9999", 725)
        val neutral = listOf(ensemble)
        assertEquals(neutral, focusCurrentInstrument(neutral))
        for (style in Game.GTDR.modes) {
            val selected = Music.Instrument(ensemble.id, style, ensemble.startMs)
            val unrelated = Music.Ensemble("8888", 90)
            val full = Music.Recording(1, 90)
            val choices = focusCurrentInstrument(listOf(ensemble, unrelated, full, selected))
            val focused = ensemble.copy(focus = style)
            assertEquals(listOf(focused, unrelated, full, selected), choices)
            // A different gain should never move the music start or invalidate saved calibration.
            assertEquals(timingKey("GTDR-9999", ensemble), timingKey("GTDR-9999", focused))
            assertNotEquals(ensemble.waveKey, focused.waveKey)
        }
    }

    @Test fun cachedMixIsSeparatedByFocusAndDeletingRawKeysClearsFocusedMix() = runBlocking {
        val neutral = Music.Ensemble("9999", 725)
        val drums = neutral.copy(focus = Style.DRUM)
        val guitar = neutral.copy(focus = Style.GUITAR)
        var count = 0
        suspend fun load(cue: Music.Ensemble) = RecentWave.get(cue.waveKey) {
            count++
            PcmWriter(8000).apply { append(count, -count) }.wave()
        }
        RecentWave.clear()
        try {
            assertSame(load(drums), load(drums))
            assertTrue(RecentWave.has(drums))
            assertFalse(RecentWave.has(guitar))
            assertFalse(RecentWave.has(neutral))
            assertEquals(2, load(guitar).sample(0, 0))
            RecentWave.forgetKeys("8888")
            assertTrue(RecentWave.has(guitar))
            RecentWave.forgetKeys(neutral.id)
            assertFalse(RecentWave.has(guitar))
            assertEquals(3, load(guitar).sample(0, 0))
            RecentWave.forgetKeys(null)
            assertFalse(RecentWave.has(guitar))
        } finally {
            RecentWave.clear()
        }
    }

    @Test fun separateBackingKeepsEnsembleFocusAndSingleStemOfflineFallback() {
        val drums = Music.Instrument("9999", Style.DRUM, 725)
        val ensemble = Music.Ensemble("9999", 725, focus = Style.DRUM)
        val backing = Music.Link("https://example.invalid/bgm", true, 725, "9999", focus = Style.DRUM)
        assertTrue(cachedMusic(backing, { true }, { it == ensemble }))
        assertFalse(cachedMusic(backing, { true }, { it == drums }))
        val fallback = cachedChoices(backing, backing, listOf(ensemble, drums)) {
            cachedMusic(it, { true }, { key -> key == drums })
        }
        assertEquals(listOf(backing.copy(instrument = Style.DRUM, focus = null), drums), fallback)
    }
}
