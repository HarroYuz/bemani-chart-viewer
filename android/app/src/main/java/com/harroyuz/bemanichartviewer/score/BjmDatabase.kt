package com.harroyuz.bemanichartviewer.score

import com.harroyuz.bemanichartviewer.data.Catalogs
import com.harroyuz.bemanichartviewer.data.Game
import com.harroyuz.bemanichartviewer.data.Style
import com.harroyuz.ddrchartviewer.data.remote.bjm.DdrMusicProto
import com.harroyuz.ddrchartviewer.data.remote.bjm.ProtoReader

private val bandCodes = listOf("bsc", "adv", "ext", "mst")
private val voltCodes = listOf("novice", "advanced", "exhaust", "infinite", "maximum", "ultimate")
private val danceLabels = listOf("BEG", "BAS", "DIF", "EXP", "CHA", "BAS", "DIF", "EXP", "CHA")

internal fun ProtoReader.readInts(wire: Int, into: MutableList<Int>) {
    when (wire) {
        0 -> into += varint().toInt()
        2 -> {
            val packed = ProtoReader(bytes())
            while (!packed.ended) into += packed.varint().toInt()
        }
        else -> error("BJM 数组格式错误")
    }
}

internal fun records(bytes: ByteArray, read: (ProtoReader) -> Unit) {
    val root = ProtoReader(bytes)
    root.fields { field, wire ->
        // Field 2 is an application-specific enum. A successful BJM reply can contain 1.
        if (field != 1 || wire != 2) false else {
            read(ProtoReader(root.bytes()))
            true
        }
    }
}

private fun Int.zigZag() = (this ushr 1) xor -(this and 1)

internal data class MusicInfo(
    val title: String,
    val artist: String,
    val pool: Pool,
    val levels: List<Int>,
    val infVersion: Int = 0,
)

/** Scores and the three public music databases use different field layouts. Keep the source slot
 * until after lookup, including empty SDVX difficulty messages and GTDR's dummy level slots. */
internal class BjmDatabase(val game: Game, val music: Map<Int, MusicInfo>) {
    init { require(music.isNotEmpty()) { "BJM 曲库为空" } }

    fun chart(id: Int, slot: Int): ScoreChart {
        require(id >= 0 && (id != 0 || game == Game.GTDR)) { "BJM 曲目编号无效" }
        val info = music[id]
        val key: ChartKey
        val label: String
        val index: Int
        when (game) {
            Game.DDR -> {
                require(slot in 0..8) { "DDR 谱面编号无效" }
                key = ChartKey(id.toString(), if (slot <= 4) Style.SP else Style.DP, slot.toString())
                label = danceLabels[slot]
                index = slot
            }
            Game.GTDR -> {
                require(slot in 1..12) { "GTDR 谱面编号无效" }
                val style = when (slot) {
                    in 1..4 -> Style.DRUM
                    in 5..8 -> Style.BASS
                    else -> Style.GUITAR
                }
                val code = bandCodes[(slot - 1) % 4]
                key = ChartKey(id.toString().padStart(4, '0'), style, code)
                label = if (code == "mst") "MAS" else code.uppercase()
                index = when (style) {
                    Style.DRUM -> 5 + slot
                    Style.BASS -> 6 + slot
                    else -> slot - 8
                }
            }
            Game.SDVX -> {
                require(slot in voltCodes.indices) { "SDVX 谱面编号无效" }
                key = ChartKey(id.toString(), Style.VOLTEX, voltCodes[slot])
                label = checkNotNull(Catalogs.voltLabel(key.code, info?.infVersion ?: 0))
                index = slot
            }
            Game.IIDX -> error("IIDX 使用独立成绩库")
        }
        val level = info?.levels?.getOrNull(index)?.takeIf { it in 1..3000 } ?: 0
        return ScoreChart(key, info?.title?.takeIf { it.isNotBlank() } ?: "#$id", info?.artist.orEmpty(),
            label, level, info?.pool ?: Pool.UNRATED)
    }

    companion object {
        fun decode(game: Game, version: Int, bytes: ByteArray, hot: ByteArray? = null): BjmDatabase {
            val music = when (game) {
                Game.DDR -> DdrMusicProto.decode(bytes).associate { song ->
                    song.id to MusicInfo(song.title, song.artist, dancePool(song.series),
                        List(9) { song.level(it) * 100 })
                }
                Game.GTDR -> band(bytes, requireNotNull(hot) { "缺少 GTDR HOT 曲目表" })
                Game.SDVX -> voltex(bytes, version)
                else -> error("IIDX 使用独立成绩库")
            }
            return BjmDatabase(game, music)
        }

        private fun band(bytes: ByteArray, hot: ByteArray): Map<Int, MusicInfo> {
            val ids = mutableListOf<Int>()
            val list = ProtoReader(hot)
            list.fields { f, w -> if (f == 1) { list.readInts(w, ids); true } else false }
            require(ids.isNotEmpty()) { "GTDR HOT 曲目表为空" }
            val hotIds = ids.mapTo(mutableSetOf()) { it.zigZag() }
            val result = mutableMapOf<Int, MusicInfo>()
            records(bytes) { row ->
                var id = 0 // proto3 omits the ID for "I think about you"
                var title = ""
                var alternate = ""
                var artist = ""
                var classic = false
                val areas = mutableListOf<Int>()
                val levels = mutableListOf<Int>()
                row.fields { field, wire ->
                    when {
                        field == 1 && wire == 0 -> id = row.varint().toInt().zigZag()
                        field == 3 -> row.readInts(wire, levels)
                        field == 14 && wire == 2 -> alternate = row.string()
                        field == 18 && wire == 2 -> artist = row.string()
                        field == 38 && wire == 2 -> title = row.string()
                        field == 41 -> row.readInts(wire, areas)
                        field == 45 && wire == 0 -> classic = row.varint() != 0L
                        else -> return@fields false
                    }
                    true
                }
                val pool = when {
                    areas.size >= 3 && areas.take(3).all { it == 1 } -> Pool.REMOVED
                    classic -> Pool.CLASSIC
                    id in hotIds -> Pool.HOT
                    else -> Pool.OTHER
                }
                result[id] = MusicInfo(title.ifBlank { alternate }, artist, pool, levels)
            }
            require(result.keys.any { it in hotIds }) { "GTDR HOT 曲目表与曲库不匹配" }
            return result
        }

        private fun voltex(bytes: ByteArray, version: Int): Map<Int, MusicInfo> {
            val result = mutableMapOf<Int, MusicInfo>()
            records(bytes) { row ->
                var id = 0
                var title = ""
                var artist = ""
                var infVersion = 0
                val levels = mutableListOf<Int>()
                row.fields { field, wire ->
                    when {
                        field == 1 && wire == 0 -> id = row.varint().toInt()
                        field == 2 && wire == 2 -> {
                            val info = ProtoReader(row.bytes())
                            info.fields inner@{ f, w ->
                                when {
                                    f == 2 && w == 2 -> title = info.string()
                                    f == 4 && w == 2 -> artist = info.string()
                                    f == 16 && w == 0 -> infVersion = info.varint().toInt()
                                    else -> return@inner false
                                }
                                true
                            }
                        }
                        field == 3 && wire == 2 -> {
                            val diff = ProtoReader(row.bytes())
                            var level = 0
                            diff.fields { f, w ->
                                if (f == 1 && w == 0) { level = diff.varint().toInt(); true } else false
                            }
                            levels += level * if (version >= 7) 10 else 100
                        }
                        else -> return@fields false
                    }
                    true
                }
                require(id > 0) { "SDVX 曲库编号无效" }
                result[id] = MusicInfo(title, artist, Pool.BEST, levels, infVersion)
            }
            return result
        }
    }
}
