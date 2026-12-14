package com.harroyuz.bemanichartviewer.data

import androidx.core.content.edit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.Call
import okhttp3.Callback
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okio.Buffer
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

internal fun musicUrl(input: String): String? {
    if (input.length !in 9..2048) return null
    val url = input.trim().toHttpUrlOrNull() ?: return null
    if (!url.isHttps || url.username.isNotEmpty() || url.password.isNotEmpty()) return null
    return url.newBuilder().fragment(null).build().toString()
}

/** Keep the latest song hot and let Android reclaim older tracks under memory pressure. */
internal class MemoryAudio {
    private val entries = mutableMapOf<String, java.lang.ref.SoftReference<ByteArray>>()
    private var latest: ByteArray? = null

    @Synchronized operator fun get(key: String) = entries[key]?.get()?.also { latest = it }
    @Synchronized fun put(key: String, bytes: ByteArray) {
        entries.entries.removeAll { it.value.get() == null }
        entries[key] = java.lang.ref.SoftReference(bytes)
        latest = bytes
    }
    @Synchronized fun peek(key: String) = entries[key]?.get()
    @Synchronized fun size() = entries.values.sumOf { it.get()?.size?.toLong() ?: 0L }
    @Synchronized fun remove(key: String) {
        if (entries.remove(key)?.get() === latest) latest = null
    }
    @Synchronized fun clear() { entries.clear(); latest = null }
}

/** No disk HTTP cache, no cookies and no redirects to cleartext destinations. */
internal object AudioFiles {
    private const val MAX = 16 * 1024 * 1024
    private val memory = MemoryAudio()
    @Volatile var keys: KeyCache? = null
        private set
    lateinit var bgm: BgmCache
        private set
    private lateinit var prefs: android.content.SharedPreferences
    private lateinit var links: android.content.SharedPreferences
    fun initialize(context: android.content.Context) {
        if (keys != null) return
        keys = KeyCache(java.io.File(context.filesDir, "key-sounds-v1"))
        prefs = context.getSharedPreferences("audio-cache", 0)
        links = context.getSharedPreferences("music-sources", 0)
        val key = AudioKey(prefs)
        bgm = BgmCache(java.io.File(context.filesDir, "bgm-cache-v1"),
            { key.value }, prefs.getLong("limit", DEFAULT_BGM_LIMIT))
    }

    fun updateFavorites(others: Set<String>, iidx: Set<String>?) {
        // A cold launch can show GTDR before the IIDX catalog has finished loading.
        if (iidx != null && prefs.getStringSet("iidx", null) != iidx) prefs.edit { putStringSet("iidx", iidx) }
        val owners = others + (iidx ?: prefs.getStringSet("iidx", null).orEmpty())
        val sources = mutableMapOf<String, String>()
        for (owner in owners) {
            val game = Game.entries.firstOrNull { it.name == owner.substringBefore('-') } ?: continue
            MusicIndex.options(game, owner.substringAfter('-')).mapNotNull(::url).forEach { sources[it] = owner }
            links.getString("url-$owner", null)?.let { sources[it] = owner }
        }
        bgm.updatePins(owners, sources.keys)
        // A user may star a song after playing it with the regular disk limit set to zero.
        for ((url, owner) in sources) {
            val bytes = memory.peek(url) ?: continue
            if (!bgm.has(url)) bgm.put(url, owner, bytes)
        }
    }

    fun limit(bytes: Long) {
        bgm.resize(bytes)
        prefs.edit { putLong("limit", bytes) }
    }
    fun rememberTitle(owner: String, title: String) {
        if (title.isNotBlank() && prefs.getString("title-$owner", null) != title) {
            prefs.edit { putString("title-$owner", title) }
        }
    }
    fun title(owner: String) = prefs.getString("title-$owner", null)
    private val locks = Array(32) { Mutex() }
    private fun lock(url: String) = locks[url.hashCode() and (locks.size - 1)]
    fun url(cue: Music): String? = when (cue) {
        is Music.Link -> cue.url
        is Music.Recording -> cue.url
        is Music.Excerpt -> excerptUrl(cue.file)
        else -> null
    }
    fun memoryBytes() = memory.size()
    private val client = OkHttpClient.Builder().cache(null).followSslRedirects(false)
        .connectTimeout(15, TimeUnit.SECONDS).readTimeout(35, TimeUnit.SECONDS)
        .callTimeout(900, TimeUnit.SECONDS).build()

    fun clear() = memory.clear()
    fun forget(url: String) { memory.remove(url) }

    private fun partUrl(id: String, style: Style) = "$BAND_HOST/$id/${style.track}.opus"
    private fun excerptUrl(file: String) =
        "https://eacache.s.konaminet.jp/game/bemani/fansite/p/music/2022a/sounds/$file.mp3"

    fun buffered(cue: Music) = when (cue) {
        is Music.Recording -> memory[cue.url] != null
        is Music.Excerpt -> memory[excerptUrl(cue.file)] != null
        is Music.Link -> memory[cue.url] != null
        else -> false
    }

    suspend fun instrument(id: String, style: Style): ByteArray = withContext(Dispatchers.IO) {
        require(id.matches(Regex("[0-9]{4,6}")) && style in Game.GTDR.modes)
        val uri = partUrl(id, style)
        lock(uri).withLock {
            keys?.get(id, style)?.let { return@withLock it }
            val bytes = download(uri, MAX) {}
            require(KeyCache.isOpus(bytes))
            keys?.put(id, style, bytes)
            bytes
        }
    }

    suspend fun excerpt(clip: Music.Excerpt, owner: String): ByteArray {
        require(clip.file.matches(Regex("[a-z0-9_]+")))
        return read(excerptUrl(clip.file), owner = owner, maxBytes = 2_000_000) { it.decodeToString(0, 3) == "ID3" || it[0] == (-1).toByte() }
    }

    suspend fun read(
        url: String, owner: String, maxBytes: Int = MAX,
        progress: (Int) -> Unit = {}, valid: (ByteArray) -> Boolean = { true },
    ): ByteArray = withContext(Dispatchers.IO) {
        require(musicUrl(url) != null && maxBytes in 1024..MAX)
        lock(url).withLock {
            memory[url]?.let { if (it.size <= maxBytes && valid(it)) return@withLock it }
            bgm.get(url)?.let {
                if (it.size <= maxBytes && valid(it)) {
                    memory.put(url, it)
                    return@withLock it
                }
                bgm.forget(url)
            }
            val bytes = download(url, maxBytes, progress)
            require(valid(bytes))
            bgm.put(url, owner, bytes)
            memory.put(url, bytes)
            bytes
        }
    }

    private suspend fun download(url: String, maxBytes: Int, progress: (Int) -> Unit): ByteArray {
        val request = Request.Builder().url(url).header("User-Agent", "BemaniCharts/0.2 (Android)")
            .header("Cache-Control", "no-store").build()
        val bytes = suspendCancellableCoroutine<ByteArray> { cont ->
            val call = client.newCall(request)
            cont.invokeOnCancellation { call.cancel() }
            call.enqueue(object : Callback {
                override fun onFailure(call: Call, e: IOException) = cont.resumeWithException(e)
                override fun onResponse(call: Call, response: Response) {
                    val data = try {
                        response.use {
                            check(it.isSuccessful)
                            val body = requireNotNull(it.body)
                            val length = body.contentLength()
                            require(length <= maxBytes && body.contentType()?.type != "text")
                            val buffer = Buffer()
                            var percent = -1
                            val source = body.source()
                            while (source.read(buffer, 32_768) >= 0) {
                                require(buffer.size <= maxBytes)
                                val next = if (length > 0) (buffer.size * 100 / length).toInt() else 0
                                if (next != percent) { percent = next; progress(next) }
                            }
                            require(buffer.size >= 1024 && (length < 0 || buffer.size == length))
                            buffer.readByteArray()
                        }
                    } catch (e: Exception) {
                        cont.resumeWithException(e)
                        return
                    }
                    cont.resume(data)
                }
            })
        }
        return bytes
    }
}
