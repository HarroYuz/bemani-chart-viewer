package com.harroyuz.bemanichartviewer.score

import com.harroyuz.bemanichartviewer.data.Game
import com.harroyuz.bemanichartviewer.data.Style
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.io.InputStream
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.security.MessageDigest

/** Local file imports and each BJM user have separate, atomic snapshots. No cookie or name is stored. */
internal class ScoreFiles(private val directory: File) {
    private fun file(game: Game, owner: String?): File {
        val namespace = if (owner == null) "file" else {
            require(owner.isNotBlank())
            val digest = MessageDigest.getInstance("SHA-256").digest(owner.encodeToByteArray())
            "bjm-" + digest.joinToString("") { (it.toInt() and 255).toString(16).padStart(2, '0') }
        }
        return File(directory, "$game-$namespace.dat")
    }

    fun save(snapshot: ScoreSnapshot, owner: String?) {
        val destination = file(snapshot.game, owner)
        directory.mkdirs()
        val temp = File.createTempFile("scores-", ".tmp", directory)
        try {
            DataOutputStream(temp.outputStream().buffered()).use { out ->
                out.writeInt(1)
                out.writeUTF(snapshot.game.name)
                out.writeLong(snapshot.updated)
                out.writeInt(snapshot.radar.size)
                snapshot.radar.forEach(out::writeInt)
                out.writeDouble(snapshot.accountVf ?: 0.0)
                out.writeInt(snapshot.rows.size)
                snapshot.rows.forEach { row ->
                    out.writeUTF(row.key.id)
                    out.writeUTF(row.style.name)
                    out.writeUTF(row.key.code)
                    out.writeUTF(row.chart.title)
                    out.writeUTF(row.chart.artist)
                    out.writeUTF(row.chart.label)
                    out.writeInt(row.chart.level)
                    out.writeUTF(row.chart.pool.name)
                    out.writeInt(row.points)
                    out.writeInt(row.grade)
                    out.writeInt(row.clear)
                    out.writeLong(row.time)
                    out.writeInt(row.flare)
                    out.writeBoolean(row.auto)
                }
            }
            Files.move(temp.toPath(), destination.toPath(), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
        } finally {
            temp.delete()
        }
    }

    fun read(game: Game, owner: String?): ScoreSnapshot? {
        val source = file(game, owner)
        if (!source.isFile) return null
        return DataInputStream(source.inputStream().buffered()).use { input ->
            require(input.readInt() == 1 && input.readUTF() == game.name)
            val updated = input.readLong()
            val radar = List(input.readInt().also { require(it == 0 || it == 6) }) { input.readInt() }
            val vf = input.readDouble().takeIf { it > 0 && it.isFinite() }
            val rows = List(input.readInt().also { require(it in 1..100_000) }) {
                val key = ChartKey(input.readUTF(), Style.valueOf(input.readUTF()), input.readUTF())
                val chart = ScoreChart(key, input.readUTF(), input.readUTF(), input.readUTF(), input.readInt(),
                    Pool.valueOf(input.readUTF()))
                ResultRow(chart, input.readInt(), input.readInt(), input.readInt(), input.readLong(),
                    input.readInt(), input.readBoolean())
            }
            require(input.read() == -1)
            ScoreSnapshot(game, rows, updated, radar, vf)
        }
    }
}

internal fun InputStream.readScoreText(): String {
    val out = java.io.ByteArrayOutputStream()
    val buffer = ByteArray(8192)
    while (true) {
        val size = read(buffer)
        if (size < 0) break
        require(out.size() + size <= 12 * 1024 * 1024) { "成绩文件超过 12 MB" }
        out.write(buffer, 0, size)
    }
    return out.toByteArray().decodeToString(throwOnInvalidSequence = true).removePrefix("\uFEFF").trim()
}
