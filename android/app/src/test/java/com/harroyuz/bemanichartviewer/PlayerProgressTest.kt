package com.harroyuz.bemanichartviewer

import com.harroyuz.bemanichartviewer.data.Hit
import com.harroyuz.bemanichartviewer.data.Laser
import com.harroyuz.bemanichartviewer.data.Sequence
import com.harroyuz.bemanichartviewer.player.danceMeasureAt
import com.harroyuz.bemanichartviewer.player.danceMeasureCount
import com.harroyuz.bemanichartviewer.player.playerNoteIndex
import com.harroyuz.ddrchartviewer.domain.ChartData
import com.harroyuz.ddrchartviewer.domain.Note
import com.harroyuz.ddrchartviewer.domain.NoteKind
import com.harroyuz.ddrchartviewer.domain.PlayMode
import com.harroyuz.ddrchartviewer.domain.TimingEvent
import org.junit.Assert.assertEquals
import org.junit.Test

class PlayerProgressTest {
    @Test fun countsChordOnceAndDistinctDrumHeadsAtSameTime() {
        val seq = Sequence(listOf(0.0, 3.0, 7.0), listOf(TimingEvent(0.0, 120.0)), 11.0,
            listOf(Hit(1.0, 3, 4.0), Hit(1.0, 16), Hit(2.0, 0, wail = true), Hit(3.0, 0)))
        val notes = seq.playerNoteIndex()
        assertEquals(3, notes.total) // chord/long head, separate drum head, open strum; no WAIL or hold tail
        assertEquals(0, notes.passedAt(.49))
        assertEquals(2, notes.passedAt(.5))
        assertEquals(2, notes.passedAt(1.49))
        assertEquals(3, notes.passedAt(1.5))
        assertEquals(1, seq.barAt(2.99) + 1)
        assertEquals(2, seq.barAt(3.0) + 1)
        assertEquals(3, seq.barAt(seq.end) + 1)
    }

    @Test fun countsLaserSegmentsAndHonorsTempoChanges() {
        val seq = Sequence(listOf(0.0, 4.0), listOf(TimingEvent(0.0, 120.0), TimingEvent(4.0, 240.0)), 8.0,
            listOf(Hit(5.0, 1, 6.0)), listOf(Laser(true, 2.0, .2f, 4.0, .8f), Laser(true, 4.0, .8f, 6.0, .2f)))
        val notes = seq.playerNoteIndex()
        assertEquals(3, notes.total)
        assertEquals(1, notes.passedAt(1.5))
        assertEquals(2, notes.passedAt(2.0))
        assertEquals(2, notes.passedAt(2.24))
        assertEquals(3, notes.passedAt(2.25))
    }

    @Test fun ddrFakeIsExcludedAndDelayIsBeforeJudgment() {
        val chart = ChartData("Synthetic", "", PlayMode.SP,
            listOf(Note(1.0, 0, NoteKind.FAKE), Note(2.0, 1, NoteKind.HOLD, 6.0), Note(2.0, 2, NoteKind.TAP)),
            listOf(TimingEvent(0.0, 120.0)), emptyList(), listOf(TimingEvent(2.0, 1.0)), 0.0, 8.0)
        val notes = chart.playerNoteIndex()
        assertEquals(2, notes.total)
        assertEquals(0, notes.passedAt(1.5)) // same displayed beat, still in pre-note DELAY
        assertEquals(2, notes.passedAt(2.0))
        assertEquals(2, notes.passedAt(4.0)) // hold end is not another note
        assertEquals(2, danceMeasureCount(8.0))
        assertEquals(1, danceMeasureAt(-1.0, 2))
        assertEquals(2, danceMeasureAt(4.0, 2))
        assertEquals(2, danceMeasureAt(8.0, 2))
    }
}
