package com.harroyuz.bemanichartviewer.data

import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.security.MessageDigest

/** Only the fixed GD Data instrument endpoints can populate this store. No URL or BGM input. */
internal class KeyCache(private val directory: File) {
    data class Entry(val id: String, val bytes: Long, val count: Int)

    private fun file(id: String, part: Style): File {
        require(id.matches(Regex("[0-9]{4,6}")) && part in Game.GTDR.modes)
        return File(directory, "$id-${part.code}.key")
    }

    private fun digest(data: ByteArray) = MessageDigest.getInstance("SHA-256").digest(data)

    @Synchronized fun get(id: String, part: Style): ByteArray? {
        val target = file(id, part)
        if (!target.isFile) return null
        return runCatching {
            require(target.length() in 1056L..(16 * 1024 * 1024L + 32))
            val data = ByteArray(target.length().toInt() - 32)
            val checksum = ByteArray(32)
            target.inputStream().use {
                val input = java.io.DataInputStream(it)
                input.readFully(checksum)
                input.readFully(data)
            }
            require(digest(data).contentEquals(checksum) && isOpus(data))
            data
        }.getOrElse { target.delete(); null }
    }

    @Synchronized fun put(id: String, part: Style, data: ByteArray): Boolean {
        val target = file(id, part)
        require(isOpus(data))
        return runCatching {
            directory.mkdirs()
            val temp = File(directory, target.name + ".part")
            try {
                temp.outputStream().use { out -> out.write(digest(data)); out.write(data) }
                Files.move(temp.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING,
                    StandardCopyOption.ATOMIC_MOVE)
            } finally {
                temp.delete()
            }
            true
        }.getOrDefault(false)
    }

    private val pattern = Regex("[0-9]{4,6}-[dgb]\\.key")
    private fun files() = directory.listFiles().orEmpty().filter { it.name.matches(pattern) }

    @Synchronized fun parts() = files().groupBy { it.name.substringBefore('-') }
        .mapValues { (_, values) -> values.mapTo(mutableSetOf()) { it.nameWithoutExtension.substringAfter('-') } }

    @Synchronized fun entries() = files().groupBy { it.name.substringBefore('-') }
        .map { (id, parts) -> Entry(id, parts.sumOf { it.length() }, parts.size) }
        .sortedByDescending { it.bytes }

    @Synchronized fun clear(id: String? = null) {
        files().filter { id == null || it.name.substringBefore('-') == id }.forEach { it.delete() }
    }

    fun available(cue: Music) = when (cue) {
        is Music.Instrument -> file(cue.id, cue.style).isFile
        is Music.Ensemble -> Game.GTDR.modes.all { file(cue.id, it).isFile }
        else -> false
    }

    companion object {
        fun isOpus(data: ByteArray) = data.size >= 1024 && data.decodeToString(0, 4) == "OggS" &&
            data.decodeToString(0, 96).contains("OpusHead")
    }
}
