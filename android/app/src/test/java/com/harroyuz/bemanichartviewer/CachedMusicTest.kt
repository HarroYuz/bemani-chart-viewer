package com.harroyuz.bemanichartviewer

import com.harroyuz.bemanichartviewer.data.Music
import com.harroyuz.bemanichartviewer.data.Style
import com.harroyuz.bemanichartviewer.player.cachedChoices
import com.harroyuz.bemanichartviewer.player.cachedMusic
import org.junit.Assert.*
import org.junit.Test

class CachedMusicTest {
    private val ensemble = Music.Ensemble("0305", 500)
    private val drums = Music.Instrument("0305", Style.DRUM, 500)
    private val backing = Music.Link("https://example.invalid/bgm", true, 500, "0305")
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

    @Test fun aBackingNeedsTheCorrespondingKeysAndNeverDownloadsMissingParts() {
        assertFalse(cachedMusic(backing, { true }, { false }))
        assertFalse(cachedMusic(backing, { false }, { true }))
        assertTrue(cachedMusic(backing, { true }, { it == ensemble }))
        val options = listOf(ensemble, drums)
        val partial = cachedChoices(backing, backing, options) { cue ->
            cachedMusic(cue, { true }, { it == drums })
        }
        assertEquals(listOf(backing.copy(instrument = Style.DRUM), drums), partial)
        assertEquals(backing, cachedChoices(null, backing, options) { true }.first())
        assertTrue(cachedChoices(null, backing, listOf(drums.copy(id = "0306"))) { cue ->
            cachedMusic(cue, { true }, { it == drums })
        }.isEmpty())
    }
}
