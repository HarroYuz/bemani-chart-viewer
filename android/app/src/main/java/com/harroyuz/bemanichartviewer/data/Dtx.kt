package com.harroyuz.bemanichartviewer.data

import com.harroyuz.ddrchartviewer.domain.TimingEvent
import kotlin.math.abs

internal object Dtx {
    // Values are bit masks in B,G,R,Y,P order. 0xC7 is reserved, as are 0xA0..A8 for bass.
    private val guitar = (0x20..0x27) + (0x93..0x9F) + (0xA9..0xAF) + (0xD0..0xD3)
    private val bass = (0xA0..0xA7) + listOf(0xC5, 0xC6) + (0xC8..0xCF) + (0xDA..0xDF) + (0xE1..0xE8)
    private val drums = mapOf(
        0x1A to 0, 0x11 to 1, 0x18 to 1, 0x1B to 2, 0x1C to 2, 0x12 to 3,
        0x14 to 4, 0x13 to 5, 0x15 to 6, 0x17 to 7, 0x16 to 8, 0x19 to 8,
    )
    private val header = Regex("""#(BPM\w{0,2}|WAV\w{2})[:\s]+(.+)""", RegexOption.IGNORE_CASE)
    private val line = Regex("""#(\d{3})([\da-fA-F]{2}):\s*(\S+)""")
    private data class Row(val bar: Int, val channel: Int, val value: String)

    internal fun mask(channel: Int, style: Style): Int? {
        if (style == Style.DRUM) return drums[channel]?.let { 1 shl it }
        val index = (if (style == Style.GUITAR) guitar else bass).indexOf(channel)
        if (index < 0) return null
        return (index and 24) or ((index and 1) shl 2) or (index and 2) or ((index and 4) shr 2)
    }

    fun parse(source: String, style: Style): Sequence {
        require(style in Game.GTDR.modes)
        val headers = mutableMapOf<String, String>()
        val rows = mutableListOf<Row>()
        for (raw in source.removePrefix("\uFEFF").lineSequence()) {
            val text = raw.substringBefore(';').trim()
            val match = line.matchEntire(text)
            if (match != null) {
                val (bar, channel, value) = match.destructured
                rows += Row(bar.toInt(), channel.toInt(16), value.uppercase())
            } else header.matchEntire(text)?.let { headers[it.groupValues[1].uppercase()] = it.groupValues[2] }
        }
        require(rows.isNotEmpty()) { "DTX 谱面为空" }
        val barLengths = rows.filter { it.channel == 2 }.associate { it.bar to it.value.toDouble() * 4 }
        var length = 4.0
        val bars = mutableListOf(0.0)
        for (i in 0..rows.maxOf { it.bar }) {
            length = barLengths[i] ?: length
            require(length > 0 && length.isFinite())
            bars += bars.last() + length
        }
        val longChannel = if (style == Style.GUITAR) 0x2C else 0x2D
        val wailChannel = if (style == Style.GUITAR) 0x28 else 0xA8
        val marks = mutableListOf<Double>()
        val hits = mutableListOf<Hit>()
        val tempos = sortedMapOf(0.0 to headers.getValue("BPM").toDouble())
        var bgm: Double? = null
        for ((bar, channel, value) in rows) {
            val lanes = mask(channel, style)
            if (lanes == null && channel !in listOf(1, 3, 8, longChannel, wailChannel)) continue
            require(value.length % 2 == 0) { "DTX 通道数据不完整" }
            for (i in value.indices step 2) {
                if (value[i] == '0' && value[i+1] == '0') continue
                val beat = bars[bar] + (bars[bar + 1] - bars[bar]) * i / value.length
                val key = value.substring(i, i + 2)
                when (channel) {
                    1 -> if (headers["WAV$key"]?.contains("bgm", true) == true || bgm == null) bgm = beat
                    3 -> tempos[beat] = key.toInt(16).toDouble()
                    8 -> tempos[beat] = headers.getValue("BPM$key").toDouble()
                    longChannel -> if (style != Style.DRUM) marks += beat
                    wailChannel -> if (style != Style.DRUM) hits += Hit(beat, 0, wail = true)
                    else -> if (lanes != null) hits += Hit(beat, lanes)
                }
            }
        }
        val holds = marks.sorted().chunked(2).filter { it.size == 2 }
        val events = hits.sortedBy { it.beat }.map { hit ->
            val hold = if (hit.wail) null else holds.firstOrNull { abs(it[0] - hit.beat) < .0001 }
            if (hold == null) hit else hit.copy(end = hold[1])
        }
        return Sequence(bars.dropLast(1), tempos.map { TimingEvent(it.key, it.value) }, bars.last(), events, bgmBeat = bgm)
    }
}
