package com.harroyuz.bemanichartviewer.player

import com.harroyuz.bemanichartviewer.data.Sequence
import com.harroyuz.ddrchartviewer.domain.ChartData
import com.harroyuz.ddrchartviewer.domain.NoteKind
import kotlin.math.ceil
import kotlin.math.floor

/** Count parsed playable heads, not frame-by-frame score (or SDVX hold/laser combo ticks). */
internal class PlayerNoteIndex(times: List<Double>) {
    private val sorted = times.sorted().toDoubleArray()
    val total: Int get() = sorted.size

    /** O(log n) at every player frame; count simultaneous heads and never count hold tails again. */
    fun passedAt(seconds: Double): Int {
        var low = 0
        var high = sorted.size
        while (low < high) {
            val mid = (low + high) ushr 1
            if (sorted[mid] <= seconds + 1e-9) low = mid + 1 else high = mid
        }
        return low
    }
}

internal fun Sequence.playerNoteIndex(): PlayerNoteIndex = PlayerNoteIndex(
    hits.filterNot { it.wail }.map { clock.timeAt(it.beat) } + lasers.map { clock.timeAt(it.start) },
)

internal fun ChartData.playerNoteIndex(): PlayerNoteIndex =
    PlayerNoteIndex(notes.filterNot { it.kind == NoteKind.FAKE }.map { timeline.timeAt(it.beat) })

internal fun danceMeasureCount(endBeat: Double): Int = ceil(endBeat / 4).toInt().coerceAtLeast(1)
internal fun danceMeasureAt(beat: Double, total: Int): Int =
    (floor(beat.coerceAtLeast(0.0) / 4).toInt() + 1).coerceIn(1, total)
