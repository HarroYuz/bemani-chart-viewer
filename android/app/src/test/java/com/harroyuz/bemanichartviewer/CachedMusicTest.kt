package com.harroyuz.bemanichartviewer

import com.harroyuz.bemanichartviewer.data.Music
import com.harroyuz.bemanichartviewer.data.Style
import com.harroyuz.bemanichartviewer.player.cachedChoices
import com.harroyuz.bemanichartviewer.player.cachedMusic
import com.harroyuz.bemanichartviewer.player.customAudioLink
import com.harroyuz.bemanichartviewer.player.backingInstrument
import com.harroyuz.bemanichartviewer.player.backingKeys
import com.harroyuz.bemanichartviewer.player.bandAudioCue
import com.harroyuz.bemanichartviewer.data.preferenceKey
import org.junit.Assert.*
import org.junit.Test

class CachedMusicTest {
    private val ensemble = Music.Ensemble("0305", 500)
    private val drums = Music.Instrument("0305", Style.DRUM, 500)
    private val backing = Music.Link("content://fixture/bgm", true, 500, "0305", Style.DRUM)
    private val preview = Music.Excerpt("small", 84000, 10000)
    private val video = Music.Video("example0001", "MAS")
    private val recording = Music.Recording(1, 90)
    private val community = Music.CommunityTrack(42)

    @Test fun neverAutoLoadsVideoOrUncachedAudio() {
        assertTrue(cachedChoices(video, null, listOf(video)) { true }.isEmpty())
        assertTrue(cachedChoices(recording, backing, listOf(video, community, preview)) { false }.isEmpty())
        assertFalse(cachedMusic(video, { true }, { true }))
    }

    @Test fun fullSongsWinOverShortExcerptsWithUserPreferenceFirst() {
        val options = listOf(preview, drums, recording, ensemble, community, community, video)
        val result = cachedChoices(community, null, options) { true }
        assertEquals(listOf(community, recording, ensemble, drums, preview), result)
        assertEquals(listOf(preview), cachedChoices(video, null, options) { it == preview })
        assertEquals(listOf(preview, recording), cachedChoices(preview, null, listOf(recording)) { true })
    }

    @Test fun aBackingNeedsOnlyTheCorrespondingInstrumentAndFallsBackToBgm() {
        assertFalse(cachedMusic(backing, { true }, { false }))
        assertFalse(cachedMusic(backing, { false }, { true }))
        assertFalse(cachedMusic(backing, { true }, { it == ensemble }))
        assertTrue(cachedMusic(backing, { true }, { it == drums }))
        val options = listOf(ensemble, drums)
        assertEquals(backing, cachedChoices(backing, backing, options) { cue ->
            cachedMusic(cue, { true }, { it == drums })
        }.first())
        assertEquals(backing.copy(backing = false), cachedChoices(backing, backing, options) { cue ->
            cachedMusic(cue, { true }, { false })
        }.single())
        assertTrue(cachedChoices(backing, backing, options) { cue ->
            cachedMusic(cue, { false }, { false })
        }.isEmpty())
    }

    @Test fun songPreferenceUsesCurrentStyleEvenWhenThreePartsExist() {
        for (style in listOf(Style.DRUM, Style.GUITAR, Style.BASS)) {
            val stem = drums.copy(style = style)
            val cue = customAudioLink(backing.url, true, -350, listOf(ensemble, stem))
            assertEquals(stem, cue.backingInstrument())
            assertEquals(-350, cue.adjustmentMs)
            assertTrue(cachedMusic(cue, { true }, { it == stem }))
            assertFalse(cachedMusic(cue, { true }, { it == ensemble }))
            val alone = customAudioLink(backing.url, false, -350, listOf(ensemble, stem))
            assertNull(alone.backingInstrument())
            assertTrue(cachedMusic(alone, { true }, { false }))
        }
        val noCurrentStem = customAudioLink(backing.url, true, 750, listOf(ensemble))
        assertFalse(noCurrentStem.backing)
        assertEquals(750, noCurrentStem.adjustmentMs)
    }

    @Test fun independentlyChooseOneOrThreeStemsAndAccompaniment() {
        val options = listOf(ensemble.copy(focus = Style.DRUM), drums)
        val selectedOne = bandAudioCue(options, false, backing.url, -250) as Music.Link
        val selectedThree = bandAudioCue(options, true, backing.url, -250) as Music.Link
        assertEquals(drums, selectedOne.backingKeys())
        assertEquals(options.first(), selectedThree.backingKeys())
        assertEquals(-250, selectedThree.adjustmentMs)
        assertEquals("band-backing", selectedThree.preferenceKey)
        assertEquals("link", backing.preferenceKey)
        assertEquals(drums, bandAudioCue(options, false, null, -250))
        assertEquals(options.first(), bandAudioCue(options, true, null, -250))
        assertFalse(cachedMusic(selectedThree, { true }, { it == drums }))
        assertTrue(cachedMusic(selectedThree, { true }, { it == options.first() }))
        assertFalse(cachedMusic(selectedOne, { false }, { true }))
        assertEquals(selectedOne.copy(backing = false), cachedChoices(selectedOne, null, options) {
            cachedMusic(it, { true }, { false })
        }.first())
        val bass = drums.copy(style = Style.BASS)
        val bassCue = bandAudioCue(listOf(ensemble.copy(focus = Style.BASS), bass),
            false, backing.url, -250) as Music.Link
        assertEquals(bass, bassCue.backingKeys())
    }
}
