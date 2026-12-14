package com.harroyuz.bemanichartviewer.data

import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

internal const val MIB = 1024L * 1024
internal const val DEFAULT_BGM_LIMIT = 1024 * MIB

internal fun audioId(url: String): String = java.math.BigInteger(1,
    MessageDigest.getInstance("SHA-256").digest(url.toByteArray())).toString(16).padStart(64, '0')

/**
 * One encrypted payload per URL, even when multiple games use the same track.
 * A song's owners are stable catalog identifiers. No source URL is placed in a filename.
 * Moves between the two pools are atomic and do not require a second download.
 */
internal class BgmCache(
    private val dir: File,
    private val secret: () -> SecretKey,
    initialLimit: Long = DEFAULT_BGM_LIMIT,
    private val now: () -> Long = System::currentTimeMillis,
) {
    data class Entry(val id: String, val owners: List<String>, val bytes: Long, val favorite: Boolean)
    private val normal = File(dir, "regular")
    private val starred = File(dir, "favorites")
    private val index = File(dir, "index")
    private val random = SecureRandom()
    private var pins = emptySet<String>()
    private var pinnedIds = emptySet<String>()
    private var pinsLoaded = false
    @Volatile var limit = initialLimit
        private set

    private fun data(folder: File) = folder.listFiles().orEmpty().filter { it.extension == "bin" }
    private fun location(id: String) = File(starred, "$id.bin").takeIf { it.isFile } ?: File(normal, "$id.bin")
    private fun refs(id: String) = File(index, "$id.ids")
    private fun owners(id: String) = runCatching { refs(id).readLines() }.getOrDefault(emptyList())
    private fun protected(id: String, ids: List<String>) = id in pinnedIds || ids.any { it in pins }

    private fun atomicWrite(target: File, write: (File) -> Unit) {
        target.parentFile?.mkdirs()
        val temp = File(target.parentFile, target.name + ".part")
        try {
            write(temp)
            move(temp, target)
        } finally {
            temp.delete()
        }
    }

    private fun move(from: File, to: File) {
        to.parentFile?.mkdirs()
        Files.move(from.toPath(), to.toPath(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE)
    }

    private fun link(id: String, owner: String): List<String> {
        require(owner.isNotBlank() && '\n' !in owner && '\r' !in owner)
        val previous = owners(id)
        if (owner in previous) return previous
        val next = previous + owner
        atomicWrite(refs(id)) { it.writeText(next.joinToString("\n")) }
        return next
    }

    private fun remove(f: File) {
        if (f.delete() || !f.exists()) refs(f.nameWithoutExtension).delete()
    }

    @Synchronized fun updatePins(next: Set<String>, urls: Set<String> = emptySet()) {
        pins = next.toSet()
        pinnedIds = urls.mapTo(mutableSetOf(), ::audioId)
        pinsLoaded = true
        for (f in data(normal) + data(starred)) {
            val id = f.nameWithoutExtension
            val to = if (protected(id, owners(id))) starred else normal
            if (f.parentFile != to) runCatching { move(f, File(to, f.name)) }
        }
        trim()
    }

    @Synchronized fun resize(bytes: Long) {
        require(bytes >= 0)
        limit = bytes
        trim()
    }

    private fun trim() {
        val files = data(normal).sortedBy { it.lastModified() }
        var used = files.sumOf { it.length() }
        for (f in files) {
            if (used <= limit) break
            val bytes = f.length()
            remove(f)
            if (!f.exists()) used -= bytes
        }
    }

    @Synchronized fun ids() = (data(normal) + data(starred)).mapTo(mutableSetOf()) { it.nameWithoutExtension }

    @Synchronized fun entries(): List<Entry> = (data(normal) + data(starred))
        .sortedByDescending { it.lastModified() }
        .map { Entry(it.nameWithoutExtension, owners(it.nameWithoutExtension), it.length(), it.parentFile == starred) }

    @Synchronized fun clear(favorite: Boolean) = data(if (favorite) starred else normal).forEach { remove(it) }

    @Synchronized fun delete(id: String) {
        require(id.matches(Regex("[a-f0-9]{64}")))
        remove(location(id))
    }

    fun forget(url: String) = delete(audioId(url))
    @Synchronized fun has(url: String) = location(audioId(url)).isFile

    /** Touch on opening a new player too, even when decoded PCM can be reused. */
    @Synchronized fun touch(url: String, owner: String) {
        val id = audioId(url)
        val f = location(id)
        if (!f.isFile) return
        f.setLastModified(now())
        runCatching {
            val ids = link(id, owner)
            if (f.parentFile == normal && protected(id, ids)) move(f, File(starred, f.name))
        }
    }

    @Synchronized fun put(url: String, owner: String, bytes: ByteArray): Boolean {
        val id = audioId(url)
        val current = location(id)
        return runCatching {
            val ids = link(id, owner)
            val favorite = protected(id, ids) || !pinsLoaded && current.parentFile == starred
            if (!favorite && bytes.size + 28L > limit) {
                if (!current.exists()) refs(id).delete()
                return false
            }
            val target = File(if (favorite) starred else normal, "$id.bin")
            val iv = ByteArray(12).also(random::nextBytes)
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.ENCRYPT_MODE, secret(), GCMParameterSpec(128, iv))
            cipher.updateAAD(id.toByteArray())
            atomicWrite(target) { temp ->
                temp.outputStream().use { out -> out.write(iv); out.write(cipher.doFinal(bytes)) }
            }
            if (target != current) current.delete()
            target.setLastModified(now())
            if (!favorite) trim()
            target.isFile
        }.getOrDefault(false)
    }

    @Synchronized fun get(url: String): ByteArray? {
        val id = audioId(url)
        val f = location(id)
        if (!f.isFile) return null
        // Keystore may be temporarily unavailable. Preserve existing files in that case.
        val key = runCatching { secret() }.getOrNull() ?: return null
        return runCatching {
            require(f.length() in 29..16_777_244L)
            val bytes = f.readBytes()
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, bytes, 0, 12))
            cipher.updateAAD(id.toByteArray())
            cipher.doFinal(bytes, 12, bytes.size - 12).also { f.setLastModified(now()) }
        }.getOrElse { remove(f); null }
    }
}
