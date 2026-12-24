package com.harroyuz.bemanichartviewer.score

import com.harroyuz.bemanichartviewer.data.Game
import com.harroyuz.ddrchartviewer.data.remote.bjm.ProtoReader
import org.json.JSONObject
import java.nio.ByteBuffer

internal object BjmScores {
    fun request(version: Int? = null): ByteArray {
        if (version == null) return ByteArray(5)
        require(version in 1..127)
        return byteArrayOf(0, 0, 0, 0, 2, 16, version.toByte())
    }

    fun checkStatus(value: String?) {
        val status = value?.trim()?.toIntOrNull() ?: error("BJM 响应缺少有效的 gRPC 状态")
        check(status == 0) {
            val hint = if (status == 7 || status == 16) "请重新登录" else "已保留本地成绩"
            "BJM 成绩请求失败（gRPC $status），$hint"
        }
    }

    /** Decode unary binary gRPC-Web. A status trailer is not another score message. */
    fun message(body: ByteArray): ByteArray {
        val input = ByteBuffer.wrap(body)
        var result: ByteArray? = null
        while (input.hasRemaining()) {
            require(input.remaining() >= 5) { "BJM 响应帧头截断" }
            val flag = input.get().toInt() and 255
            val size = input.int
            require(size in 0..input.remaining()) { "BJM 响应帧体截断" }
            val payload = ByteArray(size).also { input.get(it) }
            when (flag) {
                0 -> {
                    require(result == null) { "BJM 返回了多条消息" }
                    result = payload
                }
                128 -> {
                    val status = payload.decodeToString().lineSequence()
                        .firstOrNull { it.substringBefore(':').trim().equals("grpc-status", true) }
                        ?.substringAfter(':')
                    checkStatus(status)
                    require(!input.hasRemaining()) { "BJM 状态帧后仍有数据" }
                }
                else -> error("不支持的 BJM 响应格式")
            }
        }
        return requireNotNull(result) { "BJM 响应为空" }
    }

    fun decode(body: ByteArray, database: BjmDatabase): List<ResultRow> {
        val result = mutableListOf<ResultRow>()
        records(message(body)) { reader ->
            val fields = LongArray(16)
            reader.fields { f, w ->
                if (f in 1..15 && w == 0) { fields[f] = reader.varint(); true } else false
            }
            fromFields(fields, database)?.let { result += it }
        }
        return result
    }

    fun fromFields(fields: LongArray, database: BjmDatabase): ResultRow? {
        fun number(i: Int) = fields[i].toInt().also { require(it.toLong() == fields[i]) { "成绩字段越界" } }
        val row = when (database.game) {
            Game.DDR -> ResultRow(database.chart(number(1), number(2)), number(5), number(3),
                number(4), fields[6], number(7))
            Game.GTDR -> {
                val lamp = when {
                    number(15) != 0 -> 4
                    number(14) != 0 -> 3
                    number(13) != 0 -> 2
                    else -> 1
                }
                if (number(10) == -2) return null
                ResultRow(database.chart(number(1), number(2)), number(10), number(11), lamp, auto = number(12) != 0)
            }
            Game.SDVX -> ResultRow(database.chart(number(1), number(2)), number(3), number(5), number(4), fields[6])
            else -> error("IIDX 使用独立成绩库")
        }
        return row.takeIf { it.points > 0 || it.clear != 0 }
    }

    data class Profile(val radar: List<Int> = emptyList(), val vf: Double? = null)

    fun profile(body: ByteArray): Profile {
        val input = ProtoReader(message(body))
        val radar = mutableListOf<Int>()
        var vf: Double? = null
        input.fields { f, w ->
            when {
                f == 12 && w == 1 -> vf = input.double().takeIf { it.isFinite() && it > 0 }
                f == 16 -> input.readInts(w, radar)
                else -> return@fields false
            }
            true
        }
        return Profile(radar.takeIf { it.size == 6 && it.all { v -> v in 0..100_000 } }.orEmpty(), vf)
    }

    /** Public resources come from assets.bjmania.com. Only the supplied RPC function uses cookies. */
    fun fetch(
        game: Game, readAsset: (String) -> ByteArray, rpc: (String, ByteArray) -> ByteArray,
        progress: (String) -> Unit, now: () -> Long = System::currentTimeMillis,
    ): ScoreSnapshot {
        val method = when (game) {
            Game.DDR -> "GetDdrScores"
            Game.GTDR -> "GetGitadoraMBestScoreEx"
            Game.SDVX -> "GetSdvxScores"
            else -> error("IIDX 使用独立成绩库")
        }
        progress("读取 BJM 曲目表")
        val (database, version) = musicDatabase(game, readAsset)
        progress("读取 ${game.title} 成绩")
        val rows = decode(rpc(method, request()), database)
        require(rows.isNotEmpty()) { "BJM 没有返回 ${game.title} 成绩，已保留本地数据" }
        val user = if (game == Game.SDVX) {
            progress("读取个人雷达")
            try {
                profile(rpc("GetSdvxProfile", request(version)))
            } catch (e: java.util.concurrent.CancellationException) {
                throw e
            } catch (_: Exception) {
                // A missing profile must not prevent a valid Best 50 import.
                Profile()
            }
        } else Profile()
        return ScoreSnapshot(game, rows, now(), user.radar, user.vf)
    }

    fun musicDatabase(game: Game, readAsset: (String) -> ByteArray): Pair<BjmDatabase, Int> {
        val key = when (game) {
            Game.DDR -> "MDX"
            Game.GTDR -> "M32"
            Game.SDVX -> "KFC"
            else -> error("IIDX 使用独立成绩库")
        }
        val metadata = JSONObject(readAsset("ver.json").decodeToString()).getJSONObject(key)
        fun latest(tag: String) = metadata.getJSONObject(tag).keys().asSequence()
            .mapNotNull { it.toIntOrNull() }.maxOrNull() ?: error("BJM 曲库缺少版本")
        val version = latest("mdb")
        val bytes = readAsset("${key}_mdb_$version.bin")
        val hot = if (game == Game.GTDR) readAsset("M32_hot_${latest("hot")}.bin") else null
        return BjmDatabase.decode(game, version, bytes, hot) to version
    }
}
