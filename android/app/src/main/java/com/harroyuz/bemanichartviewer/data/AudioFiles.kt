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
import okhttp3.ResponseBody
import okio.Buffer
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

internal fun musicUrl(input: String): String? {
    if (input.length !in 9..2048) return null
    val url = input.trim().toHttpUrlOrNull() ?: return null
    if (!url.isHttps || VideoLinks.isPlatform(url.host) || url.username.isNotEmpty() || url.password.isNotEmpty()) return null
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
    const val MAX = 16 * 1024 * 1024
    lateinit var resolver: android.content.ContentResolver
        private set
    lateinit var tempDir: java.io.File
        private set
    private val memory = MemoryAudio()
    @Volatile var keys: KeyCache? = null
        private set
    lateinit var bgm: BgmCache
        private set
    private lateinit var prefs: android.content.SharedPreferences
    private lateinit var links: android.content.SharedPreferences
    fun initialize(context: android.content.Context) {
        if (keys != null) return
        resolver = context.applicationContext.contentResolver
        tempDir = context.cacheDir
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
            links.all.forEach { (key, value) ->
                if (key.startsWith("chart-url-$owner-") && value is String) sources[value] = owner
            }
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
        is Music.CommunityTrack -> cue.url
        is Music.Recording -> cue.url
        is Music.Excerpt -> excerptUrl(cue.file)
        else -> null
    }
    fun memoryBytes() = memory.size()
    val client = OkHttpClient.Builder().cache(null).followSslRedirects(false)
        .addNetworkInterceptor { chain ->
            val url = chain.request().url
            if (!url.isHttps || VideoLinks.isPlatform(url.host)) throw IOException("无效的音频地址")
            chain.proceed(chain.request())
        }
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
        is Music.CommunityTrack -> memory[cue.url] != null
        else -> false
    }

    suspend fun instrument(id: String, style: Style, localOnly: Boolean = false): ByteArray = withContext(Dispatchers.IO) {
        require(id.matches(Regex("[0-9]{4,6}")) && style in Game.GTDR.modes)
        val uri = partUrl(id, style)
        lock(uri).withLock {
            keys?.get(id, style)?.let { return@withLock it }
            check(!localOnly) { "分轨缓存不可用" }
            val bytes = download(uri, MAX, {})
            require(KeyCache.isOpus(bytes))
            keys?.put(id, style, bytes)
            bytes
        }
    }

    suspend fun excerpt(clip: Music.Excerpt, owner: String, localOnly: Boolean = false): ByteArray {
        require(clip.file.matches(Regex("[a-z0-9_]+")))
        return read(excerptUrl(clip.file), owner = owner, maxBytes = 2_000_000, localOnly = localOnly) { it.decodeToString(0, 3) == "ID3" || it[0] == (-1).toByte() }
    }

    suspend fun read(
        url: String, owner: String, maxBytes: Int = MAX,
        progress: (Int) -> Unit = {}, load: (suspend () -> ByteArray)? = null,
        localOnly: Boolean = false, beforeStore: (ByteArray) -> Unit = {}, valid: (ByteArray) -> Boolean,
    ): ByteArray = withContext(Dispatchers.IO) {
        require((musicUrl(url) != null || (load != null && url.startsWith("content://"))) && maxBytes in 1024..MAX)
        lock(url).withLock {
            memory[url]?.let { if (it.size <= maxBytes && valid(it)) return@withLock it }
            bgm.get(url)?.let {
                if (it.size <= maxBytes && valid(it)) {
                    memory.put(url, it)
                    return@withLock it
                }
                bgm.forget(url)
            }
            check(!localOnly) { "本地音频不可用" }
            val bytes = load?.invoke() ?: download(url, maxBytes, progress)
            require(bytes.size in 1024..maxBytes && valid(bytes))
            beforeStore(bytes)
            bgm.put(url, owner, bytes)
            memory.put(url, bytes)
            bytes
        }
    }

    /** Use the public item URL for the cache key, so a warm start never requests the HTML. */
    suspend fun community(
        cue: Music.CommunityTrack, owner: String, progress: (Int) -> Unit, localOnly: Boolean = false, checkTrack: (ByteArray) -> Unit,
    ) =
        read(cue.url, owner, progress = progress, localOnly = localOnly, load = {
            val page = download(cue.url, 600_000, {}, page = true)
            val track = Community.offer(cue.number, page.decodeToString())
            if (track.zip && track.name.endsWith(".mp3", true)) {
                // The site distributes MP3 via the regular single-song package. No custom/video packs.
                request(Community.archive(cue.number)) { body ->
                    require(body.contentType()?.subtype in setOf("zip", "x-zip-compressed", "octet-stream"))
                    readAudioEntry(body.byteStream(), track.name, track.bytes, progress)
                }
            } else download(track.uri, MAX, progress)
        }, beforeStore = checkTrack, valid = ::isSoundFile)

    private suspend fun download(
        url: String, maxBytes: Int, progress: (Int) -> Unit, page: Boolean = false,
    ): ByteArray = request(url) { body ->
        val length = body.contentLength()
        val type = body.contentType()
        require(length <= maxBytes)
        if (page) require(type?.subtype == "html")
        else require(type?.type != "text" && type?.type != "video")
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

    private suspend fun request(url: String, read: (ResponseBody) -> ByteArray): ByteArray {
        val request = Request.Builder().url(url).header("User-Agent", "BemaniCharts/0.3 (Android)")
            .header("Cache-Control", "no-store").build()
        return suspendCancellableCoroutine { cont ->
            val call = client.newCall(request)
            cont.invokeOnCancellation { call.cancel() }
            call.enqueue(object : Callback {
                override fun onFailure(call: Call, e: IOException) = cont.resumeWithException(e)
                override fun onResponse(call: Call, response: Response) {
                    val data = try {
                        response.use {
                            check(it.isSuccessful && it.request.url.isHttps)
                            read(requireNotNull(it.body))
                        }
                    } catch (e: Exception) {
                        cont.resumeWithException(e)
                        return
                    }
                    cont.resume(data)
                }
            })
        }
    }
}

/** Restrict community entries to Ogg Vorbis, Opus or MPEG audio. Reject disguised video before caching. */
internal fun isSoundFile(bytes: ByteArray): Boolean {
    if (bytes.size < 1024) return false
    if (bytes.decodeToString(0, 4) == "OggS") {
        val header = bytes.decodeToString(0, 96)
        return header.contains("OpusHead") || header.contains("\u0001vorbis")
    }
    var offset = 0
    if (bytes.decodeToString(0, 3) == "ID3") {
        for (i in 6..9) {
            if (bytes[i] < 0) return false
            offset = offset * 128 + bytes[i]
        }
        offset += 10
    }
    if (offset !in 0..bytes.size - 4) return false
    val flags = bytes[offset + 1].toInt() and 255
    val rate = bytes[offset + 2].toInt() and 255
    return bytes[offset] == (-1).toByte() && flags and 0xe0 == 0xe0 && flags and 6 != 0 &&
        rate and 0xf0 != 0xf0 && rate and 12 != 12
}
