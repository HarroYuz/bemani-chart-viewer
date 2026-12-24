package com.harroyuz.iidxchartviewer.data.remote.bjm

import com.harroyuz.iidxchartviewer.data.text.decodeHtmlEntities
import com.harroyuz.iidxchartviewer.domain.model.BjmMusic
import com.harroyuz.iidxchartviewer.domain.model.BjmScore
import com.harroyuz.bemanichartviewer.score.BjmScores
import com.harroyuz.ddrchartviewer.data.remote.bjm.ProtoReader
import java.nio.charset.StandardCharsets

internal object IidxScoreProto {
    data class Decoded(val scores: List<BjmScore>, val status: Int)

    fun decodeGrpcWeb(body: ByteArray): Decoded {
        val reader = ProtoReader(BjmScores.message(body))
        val scores = mutableListOf<BjmScore>()
        // The protobuf status is informational. Only the transport's grpc-status signals an RPC error.
        var status = 0
        reader.fields { field, wire ->
            when {
                field == 1 && wire == 2 -> scores += decodeScore(reader.bytes())
                field == 2 && wire == 0 -> status = reader.varint().toInt()
                else -> return@fields false
            }
            true
        }
        return Decoded(scores, status)
    }

    private fun decodeScore(bytes: ByteArray): BjmScore {
        val reader = ProtoReader(bytes)
        var musicId = 0
        var playStyle = 0
        var noteId = 0
        var clearFlag = 0
        var missCount = 0
        var time = 0L
        var exScore = 0
        var option1 = 0L
        var option2 = 0L
        reader.fields { field, wire ->
            if (wire != 0) return@fields false
            val value = reader.varint()
            when (field) {
                1 -> musicId = value.toInt()
                2 -> playStyle = value.toInt()
                3 -> noteId = value.toInt()
                4 -> clearFlag = value.toInt()
                5 -> missCount = value.toInt()
                6 -> time = value
                7 -> exScore = value.toInt()
                10 -> option1 = value
                11 -> option2 = value
            }
            true
        }
        require(musicId > 0) { "BJM 返回了缺少曲目编号的 IIDX 成绩，已保留本地数据" }
        return BjmScore(musicId, playStyle, noteId, clearFlag, missCount, time, exScore, option1, option2)
    }
}

internal object BjmMusicProto {
    fun decode(bytes: ByteArray): List<BjmMusic> {
        val reader = MusicProtoReader(bytes)
        val result = mutableListOf<BjmMusic>()
        var recordIndex = 0
        while (!reader.isAtEnd()) {
            val tag = reader.readVarint()
            val field = (tag shr 3).toInt()
            val wireType = (tag and 7).toInt()
            if (field == 1 && wireType == 2) {
                try {
                    result += decodeMusic(reader.readBytes())
                } catch (error: BjmException) {
                    throw BjmException("BJM 音乐数据库第 ${recordIndex + 1} 条记录解析失败：${error.message}", error)
                }
                recordIndex++
            } else {
                reader.skip(wireType)
            }
        }
        return result.filter { it.musicId > 0 && it.title.isNotBlank() }
    }

    private fun decodeMusic(bytes: ByteArray): BjmMusic {
        val reader = MusicProtoReader(bytes)
        var musicId = 0
        var title = ""
        var plainTitle = ""
        var genre = ""
        var artist = ""
        var version = 0
        val levels = MutableList(10) { "" }
        while (!reader.isAtEnd()) {
            val tag = reader.readVarint()
            val field = (tag shr 3).toInt()
            val wireType = (tag and 7).toInt()
            try {
                when {
                    field == 1 && wireType == 0 -> musicId = reader.readVarint().toInt()
                    field == 2 && wireType == 2 -> title = reader.readString()
                    field == 3 && wireType == 2 -> plainTitle = reader.readString()
                    field == 4 && wireType == 2 -> genre = reader.readString()
                    field == 5 && wireType == 2 -> artist = reader.readString()
                    field == 12 && wireType == 0 -> version = reader.readVarint().toInt()
                    field in 16..25 && wireType == 2 -> levels[field - 16] = reader.readString()
                    field in 26..35 && wireType == 2 -> reader.readString()
                    else -> reader.skip(wireType)
                }
            } catch (error: BjmException) {
                throw BjmException("音乐字段 field=$field wire=$wireType position=${reader.position()}", error)
            }
        }
        return BjmMusic(
            musicId, decodeHtmlEntities(title), decodeHtmlEntities(plainTitle),
            decodeHtmlEntities(genre), decodeHtmlEntities(artist), version, levels,
        )
    }

    private class MusicProtoReader(private val bytes: ByteArray) {
        private var offset = 0

        fun isAtEnd(): Boolean = offset >= bytes.size

        fun position(): Int = offset

        fun readVarint(): Long {
            var value = 0L
            var shift = 0
            while (offset < bytes.size) {
                val current = bytes[offset++].toInt() and 0xff
                value = value or ((current and 0x7f).toLong() shl shift)
                if (current and 0x80 == 0) return value
                shift += 7
                if (shift > 63) throw BjmException("BJM 音乐数据库字段过长")
            }
            throw BjmException("BJM 音乐数据库数据不完整（位置 $offset/${bytes.size}）")
        }

        fun readBytes(): ByteArray {
            val length = readVarint().toInt()
            if (length < 0 || offset + length > bytes.size) throw BjmException("BJM 音乐数据库消息不完整")
            return bytes.copyOfRange(offset, offset + length).also { offset += length }
        }

        fun readString(): String = readBytes().toString(StandardCharsets.UTF_8)

        fun skip(wireType: Int) {
            when (wireType) {
                0 -> readVarint()
                1 -> offset += 8
                2 -> {
                    val length = readVarint().toInt()
                    offset += length
                }
                5 -> offset += 4
                else -> throw BjmException("不支持的 BJM 音乐数据库字段类型：$wireType")
            }
            if (offset > bytes.size) throw BjmException("BJM 音乐数据库字段越界")
        }
    }
}
