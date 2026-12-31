package com.harroyuz.bemanichartviewer.data

import com.harroyuz.ddrchartviewer.domain.TimingEvent
import org.json.JSONObject

internal object Voltex {
    private val buttons = mapOf(3 to 0, 4 to 1, 5 to 2, 6 to 3, 2 to 4, 7 to 5)
    private data class Meter(val count: Int, val unit: Double)

    fun parse(source: String): Sequence {
        val root = JSONObject(source)
        require(root.has("tracks")) { "sdvx.dev 暂未提供这张谱面" }
        val resolution = root.optInt("beat_resolution", 48).also { require(it in 1..10000) }
        val finish = root.getJSONObject("end_position")
        val last = finish.getInt("measure").also { require(it in 1..5000) }
        val meters = root.getJSONArray("beat_info").mapRows {
            val count = it.getInt("numerator").also { n -> require(n in 1..256) }
            val den = it.getInt("denominator").also { n -> require(n in 1..256) }
            it.getInt("measure") to Meter(count, 4.0 / den)
        }.toMap()
        val bars = ArrayList<Double>(last)
        val units = DoubleArray(last)
        var meter = Meter(4, 1.0)
        var start = 0.0
        for (i in 1..last) {
            meter = meters[i] ?: meter
            bars += start
            units[i - 1] = meter.unit
            start += meter.count * meter.unit
        }
        fun beat(m: Int, b: Int, cell: Int): Double {
            require(m in 1..last && b > 0 && cell >= 0) { "谱面拍号超出范围" }
            return bars[m - 1] + (b - 1) * units[m - 1] + cell.toDouble() / resolution
        }
        fun position(obj: JSONObject) = beat(obj.getInt("measure"), obj.getInt("beat"), obj.getInt("cell"))
        val tempos = root.getJSONArray("bpm_info").mapRows { TimingEvent(position(it), it.getDouble("bpm")) }
            .sortedBy { it.beat }
        val tracks = root.getJSONObject("tracks")
        val hits = mutableListOf<Hit>()
        val lasers = mutableListOf<Laser>()
        for (track in 1..8) {
            val notes = tracks.optJSONArray(track.toString()) ?: continue
            var previous: Triple<Double, Float, Boolean>? = null
            for (i in 0 until notes.length()) {
                val note = notes.getJSONObject(i)
                val time = note.getJSONArray("time")
                val at = beat(time.getInt(0), time.getInt(1), time.getInt(2))
                val lane = buttons[track]
                if (lane != null) {
                    val length = note.getInt("hold_len").also { require(it >= 0) }
                    hits += Hit(at, 1 shl lane, at + length.toDouble() / resolution)
                } else {
                    val flag = note.getInt("flag")
                    val offset = note.getDouble("offset").toFloat().also { require(it.isFinite()) }
                    val x = if (note.optBoolean("is_out_of_bounds")) offset * 2 - .5f else offset
                    // Consecutive points at the same tick are a slam, not duplicate samples.
                    if (flag != 1) previous?.let { (from, px, phraseStart) ->
                        require(at >= from)
                        lasers += Laser(track == 1, from, px, at, x, phraseStart, flag == 2)
                    }
                    previous = if (flag == 2) null else Triple(at, x, flag == 1)
                }
            }
        }
        val end = maxOf(position(finish), hits.maxOfOrNull { it.end } ?: 0.0, lasers.maxOfOrNull { it.end } ?: 0.0)
        return Sequence(bars, tempos, end, hits.sortedBy { it.beat }, lasers.sortedBy { it.start })
    }
}
