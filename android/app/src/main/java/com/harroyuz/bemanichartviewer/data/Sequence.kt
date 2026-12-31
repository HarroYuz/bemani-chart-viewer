package com.harroyuz.bemanichartviewer.data

import com.harroyuz.ddrchartviewer.domain.ChartData
import com.harroyuz.ddrchartviewer.domain.Timeline
import com.harroyuz.ddrchartviewer.domain.TimingEvent

internal sealed interface ScoreData
internal class Dance(val chart: ChartData) : ScoreData

// A fret chord is a single hit with multiple lane bits. Zero is an open strum.
internal data class Hit(val beat: Double, val lanes: Int, val end: Double = beat, val wail: Boolean = false)
internal data class Laser(
    val left: Boolean, val start: Double, val from: Float, val end: Double, val to: Float,
    // Optional source flags distinguish touching but separate phrases from a continuous laser.
    val phraseStart: Boolean? = null, val phraseEnd: Boolean? = null,
)
internal class Sequence(
    val bars: List<Double>,
    tempos: List<TimingEvent>,
    val end: Double,
    val hits: List<Hit>,
    val lasers: List<Laser> = emptyList(),
    val bgmBeat: Double? = null,
) : ScoreData {
    init {
        require(hits.isNotEmpty() || lasers.isNotEmpty()) { "数据源没有提供可播放的音符" }
        require(end.isFinite() && end > 0 && bars.first() == 0.0)
    }
    val clock = Timeline(tempos, emptyList(), emptyList(), 0.0, end)
    val duration = maxOf(clock.timeAt(end), 1.0)
    val musicStart = bgmBeat?.let(clock::timeAt)
    fun barAt(beat: Double): Int {
        val match = bars.binarySearch(beat)
        return if (match >= 0) match else (-match - 2).coerceAtLeast(0)
    }
}
