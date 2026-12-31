package com.harroyuz.bemanichartviewer

import com.harroyuz.bemanichartviewer.data.Game
import com.harroyuz.bemanichartviewer.data.Sheet
import com.harroyuz.bemanichartviewer.data.Style
import com.harroyuz.bemanichartviewer.data.Track
import com.harroyuz.bemanichartviewer.ui.bcvDifficultyMotionKey
import com.harroyuz.bemanichartviewer.ui.bcvSongMotionKey
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class BcvBrowseMotionTest {
    private fun sheet(style: Style, code: String) = Sheet(style, code, code, 500, "5.00")
    private fun track(id: String, title: String) = Track(id, title, "", "", 0, listOf(sheet(Style.DRUM, "EXT")))

    @Test fun sharedKeysSurviveTitleChangesAndSeparateGameAndSong() {
        val original = track("001", "old title")
        val updated = track("001", "new title")
        assertEquals(bcvSongMotionKey(Game.GTDR, original), bcvSongMotionKey(Game.GTDR, updated))
        assertNotEquals(bcvSongMotionKey(Game.GTDR, original), bcvSongMotionKey(Game.DDR, original))
        assertNotEquals(bcvSongMotionKey(Game.GTDR, original), bcvSongMotionKey(Game.GTDR, track("002", "old title")))
    }

    @Test fun simultaneousDifficultyChipsNeverShareAcrossInstrumentsOrLevels() {
        val songKey = bcvSongMotionKey(Game.GTDR, track("001", "test"))
        val sameDifficulty = sheet(Style.DRUM, "EXT")
        assertEquals(bcvDifficultyMotionKey(songKey, sameDifficulty),
            bcvDifficultyMotionKey(songKey, sameDifficulty.copy(level = 800)))
        assertNotEquals(bcvDifficultyMotionKey(songKey, sameDifficulty),
            bcvDifficultyMotionKey(songKey, sheet(Style.GUITAR, "EXT")))
        assertNotEquals(bcvDifficultyMotionKey(songKey, sameDifficulty),
            bcvDifficultyMotionKey(songKey, sheet(Style.DRUM, "MAS")))
    }
}
