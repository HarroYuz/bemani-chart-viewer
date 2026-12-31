package com.harroyuz.ddrchartviewer.domain

enum class PlayMode(val lanes: Int) { SP(4), DP(8) }

enum class Difficulty(val shortName: String) {
    BEGINNER("BEGINNER"), BASIC("BASIC"), DIFFICULT("DIFFICULT"), EXPERT("EXPERT"), CHALLENGE("CHALLENGE");
    companion object {
        fun fromSlot(slot: Int) = entries[if (slot <= 4) slot else slot - 4]
    }
}

data class ChartRef(val songId: String, val slot: Int, val level: Int, val constant: Double?, val mainBpm: Double? = null) {
    val key get() = "$songId/$slot"
    val mode get() = if (slot <= 4) PlayMode.SP else PlayMode.DP
    val difficulty get() = Difficulty.fromSlot(slot)
}

data class Song(
    val id: String, val title: String, val aliases: String, val version: Int,
    val deleted: Boolean, val charts: List<ChartRef>, val artist: String = "",
) {
    fun chartsFor(mode: PlayMode) = charts.filter { it.mode == mode }.sortedBy { it.slot }
}

data class Catalog(val songs: List<Song>, val updatedAt: Long, val sourceUpdatedAt: Long = 0, val artistsUpdatedAt: Long = 0)
data class BjmMusic(val id: Int, val title: String, val artist: String, val series: Int, val levels: List<Int>) {
    // The music database has a DP-BEGINNER placeholder; score/chart slots do not.
    fun level(slot: Int): Int = levels.getOrElse(if (slot >= 5) slot + 1 else slot) { 0 }
}

data class TimingEvent(val beat: Double, val value: Double)
enum class NoteKind { TAP, HOLD, ROLL, SHOCK, LIFT, FAKE }
data class Note(val beat: Double, val lane: Int, val kind: NoteKind, val endBeat: Double = beat)
data class ChartData(
    val title: String, val artist: String, val mode: PlayMode, val notes: List<Note>,
    val bpms: List<TimingEvent>, val stops: List<TimingEvent>, val delays: List<TimingEvent>,
    val offset: Double, val endBeat: Double, val mainBpm: Double? = null,
) {
    val timeline by lazy { Timeline(bpms, stops, delays, offset, endBeat) }
    /** Explicit third-party metadata is relevant only if the chart actually changes tempo. */
    internal val mainBpmForSpeed: Double?
        get() = mainBpm?.takeIf { it.isFinite() && it > 0 && timeline.activeBpms.size > 1 }
    internal val speedReferenceBpm: Double
        get() = timeline.activeBpms.singleOrNull() ?: mainBpmForSpeed ?: bpms.maxOf { it.value }
}
