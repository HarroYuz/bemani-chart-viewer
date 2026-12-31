package com.harroyuz.bemanichartviewer

import com.harroyuz.bemanichartviewer.data.*
import com.harroyuz.ddrchartviewer.domain.TimingEvent
import org.junit.Assert.*
import org.junit.Test

class GtdrNoteComparisonTest {
    // Entirely artificial note patterns. These are counterexamples to a general subset
    // guarantee, not empirical claims about the distribution of actual GITADORA charts.
    private val header = "#BPM 120\n#WAVZZ bgm.ogg\n#00001: ZZ\n"

    @Test fun drumLaneChangesAreDistinctAndSimultaneousExtraHitsAreReported() {
        val low = header + "#00011: 01000000\n#00012: 00010000"
        val high = header + "#00011: 01000000\n#00013: 01010000"
        val comparison = compareGtdrDtx(low, high, Style.DRUM)
        assertEquals(2, comparison.lowerOnsets)
        assertEquals(3, comparison.higherOnsets)
        assertEquals(1, comparison.matched)
        assertEquals(2, comparison.timingMatched)
        assertEquals(1, comparison.lowerOnly) // low snare vs high bass drum
        assertEquals(2, comparison.higherOnly)
        assertEquals(1, comparison.higherOnlyNearRetained) // high bass at the retained hi-hat
        assertFalse(comparison.lowerIsSubset)
    }

    @Test fun exactFretMasksIncludeOpenStrumAndExcludeWailForBothInstruments() {
        for ((style, channels) in listOf(
            Style.GUITAR to listOf("21", "23", "20", "28"),
            Style.BASS to listOf("A1", "A3", "A0", "A8"),
        )) {
            val (single, chord, open, wail) = channels
            val low = header + "#000$single: 01\n#000$open: 0001\n#000$wail: 01"
            val high = header + "#000$chord: 01\n#000$open: 0001"
            val comparison = compareGtdrDtx(low, high, style)
            assertEquals(2, comparison.lowerOnsets)
            assertEquals(2, comparison.higherOnsets)
            assertEquals(1, comparison.matched) // identical open strum, not the different chord
            assertEquals(2, comparison.timingMatched)
            assertEquals(1, comparison.lowerOnly)
            assertEquals(1, comparison.higherOnly)
            assertFalse(comparison.lowerIsSubset)
        }
    }

    @Test fun anchorsAndToleranceAlignOnsetsWithoutReusingTheSameHigherStrike() {
        fun chart(anchor: Double, starts: List<Double>): Sequence = Sequence(
            listOf(0.0, 4.0), listOf(TimingEvent(0.0, 60.0)), 8.0,
            starts.map { Hit(anchor + it, 1) }, bgmBeat = anchor)
        val low = chart(1.0, listOf(0.0, .004, .1))
        val high = chart(2.0, listOf(.002, .120))
        val result = compareGtdrOnsets(low, high, Style.DRUM, toleranceMs = 5.0)
        assertEquals(1, result.matched)
        assertEquals(2, result.lowerOnly)
        assertEquals(1, result.higherOnly)
        assertEquals(2, compareGtdrOnsets(low, high, Style.DRUM, toleranceMs = 25.0).matched)
        assertEquals(0, compareGtdrOnsets(low, high, Style.DRUM, toleranceMs = 0.0).matched)
    }

    @Test fun actualSubsetStillHasUnmatchedHigherHitsAtTheSameInstant() {
        val low = header + "#00011: 01"
        val high = low + "\n#00012: 01"
        val result = compareGtdrDtx(low, high, Style.DRUM)
        assertTrue(result.lowerIsSubset)
        assertEquals(1, result.higherOnly)
        assertEquals(1, result.higherOnlyNearRetained)
    }
}
