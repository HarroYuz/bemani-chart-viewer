package com.harroyuz.bemanichartviewer.data

import kotlin.math.abs

/**
 * Offline onset comparison for two charts of the SAME song and instrument.
 *
 * Each chart is aligned to its own BGM marker. A drum strike is matched by lane,
 * including simultaneous independent strikes. A guitar/bass chord is matched by
 * its exact fret mask (open strum = 0); a subset of the pressed frets is NOT a
 * match. Wail gestures and sustain lengths are not key-sound onsets.
 *
 * This tests the subset assumption of a practice algorithm; it says nothing
 * about isolating sample waveforms from an already merged instrument track.
 */
internal data class GtdrOnsetComparison(
    val lowerOnsets: Int,
    val higherOnsets: Int,
    val matched: Int,
    val timingMatched: Int,
    val higherOnlyNearRetained: Int,
) {
    val lowerOnly get() = lowerOnsets - matched
    val higherOnly get() = higherOnsets - matched
    val lowerIsSubset get() = lowerOnly == 0
}

/** Parse only supplied DTX text; no fetching or audio processing. */
internal fun compareGtdrDtx(
    lower: String, higher: String, style: Style, toleranceMs: Double = 5.0,
): GtdrOnsetComparison =
    compareGtdrOnsets(Dtx.parse(lower, style), Dtx.parse(higher, style), style, toleranceMs)

internal fun compareGtdrOnsets(
    lower: Sequence, higher: Sequence, style: Style, toleranceMs: Double = 5.0,
): GtdrOnsetComparison {
    require(style in Game.GTDR.modes && toleranceMs.isFinite() && toleranceMs in 0.0..1000.0)
    fun onsets(chart: Sequence): Map<Int, List<Double>> {
        val origin = requireNotNull(chart.musicStart) { "缺少 BGM 起点，无法比较谱面" }
        return chart.hits.asSequence().filterNot { it.wail }.flatMap { hit ->
            val ms = (chart.clock.timeAt(hit.beat) - origin) * 1000.0
            if (style == Style.DRUM) {
                require(hit.lanes in 1..511)
                (0..8).asSequence().filter { hit.lanes and (1 shl it) != 0 }.map { it to ms }
            } else {
                require(hit.lanes in 0..31)
                sequenceOf(hit.lanes to ms)
            }
        }.groupBy({ it.first }, { it.second }).mapValues { (_, times) -> times.sorted() }
    }

    val low = onsets(lower)
    val high = onsets(higher)
    val retained = mutableListOf<Double>()
    val highOnly = mutableListOf<Double>()
    for (key in low.keys + high.keys) {
        val a = low[key].orEmpty()
        val b = high[key].orEmpty()
        // Greedy monotone one-to-one matching on sorted times maximizes matches within tolerance.
        // In particular, a single high note cannot satisfy two close low notes.
        var i = 0
        var j = 0
        while (i < a.size && j < b.size) {
            when {
                a[i] < b[j] - toleranceMs -> i++
                b[j] < a[i] - toleranceMs -> highOnly.add(b[j++])
                else -> { retained.add(b[j]); i++; j++ }
            }
        }
        while (j < b.size) highOnly.add(b[j++])
    }
    val retainedTimes = retained.sorted()
    // Extra high-difficulty strikes near a retained one cannot be assumed separable in one PCM stem.
    val overlapping = highOnly.count { ms ->
        val at = retainedTimes.binarySearch(ms)
        if (at >= 0) true else {
            val insert = -at - 1
            (insert > 0 && abs(retainedTimes[insert - 1] - ms) <= toleranceMs) ||
                (insert < retainedTimes.size && abs(retainedTimes[insert] - ms) <= toleranceMs)
        }
    }
    // Timing-only overlap is useful independently of lane/chord overlap: a changed
    // fret mask may use the same underlying sound, and is not evidence of a new sample.
    val allLow = low.values.flatten().sorted()
    val allHigh = high.values.flatten().sorted()
    var i = 0
    var j = 0
    var timingMatched = 0
    while (i < allLow.size && j < allHigh.size) {
        when {
            allLow[i] < allHigh[j] - toleranceMs -> i++
            allHigh[j] < allLow[i] - toleranceMs -> j++
            else -> { timingMatched++; i++; j++ }
        }
    }
    return GtdrOnsetComparison(allLow.size, allHigh.size, retained.size, timingMatched, overlapping)
}
