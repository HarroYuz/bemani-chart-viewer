package com.harroyuz.ddrchartviewer.data.remote.bjm

import com.harroyuz.ddrchartviewer.domain.BjmMusic
import org.jsoup.parser.Parser

/** Bounds-checked protobuf reader. Unknown fields are skipped for forward compatibility. */
internal class ProtoReader(private val bytes: ByteArray) {
    private var offset = 0
    val ended get() = offset == bytes.size
    fun varint(): Long {
        var result = 0L
        for (shift in 0..63 step 7) {
            require(offset < bytes.size) { "protobuf 数据截断" }
            val value = bytes[offset++].toInt() and 255
            require(shift != 63 || value <= 1) { "protobuf varint 溢出" }
            result = result or ((value and 127).toLong() shl shift)
            if (value and 128 == 0) return result
        }
        error("protobuf varint 过长")
    }
    private fun advance(size: Long): Int {
        require(size >= 0 && size <= bytes.size - offset) { "protobuf 字段越界" }
        val start = offset
        offset += size.toInt()
        return start
    }
    fun bytes(): ByteArray { val size = varint(); val start = advance(size); return bytes.copyOfRange(start, offset) }
    fun double(): Double = java.nio.ByteBuffer.wrap(bytes, advance(8), 8)
        .order(java.nio.ByteOrder.LITTLE_ENDIAN).double
    fun string() = Parser.unescapeEntities(bytes().toString(Charsets.UTF_8), false)
    fun skip(wire: Int) { when (wire) { 0 -> varint(); 1 -> advance(8); 2 -> advance(varint()); 5 -> advance(4); else -> error("不支持 protobuf wire=$wire") } }
    fun fields(block: (Int, Int) -> Boolean) {
        while (!ended) {
            val tag = varint(); val field = (tag ushr 3).toInt(); val wire = (tag and 7).toInt()
            require(field > 0) { "protobuf 字段号为零" }
            if (!block(field, wire)) skip(wire)
        }
    }
}

internal object DdrMusicProto {
    fun decode(bytes: ByteArray): List<BjmMusic> {
        val reader = ProtoReader(bytes); val result = mutableListOf<BjmMusic>()
        reader.fields { field, wire ->
            if (field != 1 || wire != 2) false else {
                val record = ProtoReader(reader.bytes()); var id = 0; var title = ""; var artist = ""; var series = 0; var levels = ""
                record.fields { f, w ->
                    when {
                        f == 1 && w == 0 -> { id = record.varint().toInt(); true }
                        f == 3 && w == 2 -> { title = record.string(); true }
                        f == 5 && w == 2 -> { artist = record.string(); true }
                        f == 6 && w == 0 -> { series = record.varint().toInt(); true }
                        f == 7 && w == 2 -> { levels = record.string(); true }
                        else -> false
                    }
                }
                require(id > 0 && title.isNotBlank()) { "BJM 曲库记录无效" }
                result += BjmMusic(id, title, artist, series, levels.trim().split(Regex("\\s+")).map { it.toIntOrNull() ?: 0 })
                true
            }
        }
        return result
    }
}
