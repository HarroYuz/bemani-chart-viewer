package com.harroyuz.bemanichartviewer.data

import android.content.Context
import com.harroyuz.ddrchartviewer.data.JacketRepository
import com.harroyuz.ddrchartviewer.data.remote.bjm.DdrMusicProto
import com.harroyuz.ddrchartviewer.data.remote.icecream.IceCreamParser
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import okhttp3.*
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

internal const val BAND_HOST = "https://gddata-mdb.selundine.top"
internal const val VOLT_HOST = "https://sdvx.dev/api"
private const val DAY = 86_400_000L

internal class Source(val tracks: List<Track>, val updated: Long) {
    init { require(tracks.isNotEmpty() && tracks.distinctBy { it.id }.size == tracks.size) { "曲库为空或编号重复" } }
    val fresh get() = System.currentTimeMillis() - updated in 0L until DAY
}

internal class LibraryStore(context: Context) {
    companion object {
        private fun chartDirectory(context: Context) = File(context.filesDir, "sequences")
        fun clearCharts(context: Context) {
            chartDirectory(context).listFiles()?.forEach { it.delete() }
        }
    }

    private val files = File(context.filesDir, "libraries").apply { mkdirs() }
    private val cache = chartDirectory(context).apply { mkdirs() }
    private val credits = File(files, "credits")
    private val client = OkHttpClient.Builder().connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(40, TimeUnit.SECONDS).callTimeout(70, TimeUnit.SECONDS).build()
    val jackets = JacketRepository(context)

    private fun file(game: Game) = File(files, game.name)
    private fun parse(game: Game, source: String) = when (game) {
        Game.IIDX -> error("Textage 使用独立索引")
        Game.DDR -> Catalogs.dance(source, runCatching { DdrMusicProto.decode(credits.readBytes()) }.getOrDefault(emptyList()))
        Game.GTDR -> Catalogs.band(source)
        Game.SDVX -> source.lineSequence().filter { it.isNotBlank() }.flatMap {
            Catalogs.voltPage(JSONObject(it).getJSONArray("items"))
        }.toList()
    }

    suspend fun local(game: Game) = withContext(Dispatchers.IO) {
        val file = file(game)
        if (file.isFile) runCatching { Source(parse(game, file.readText()), file.lastModified()) }.getOrNull() else null
    }

    suspend fun refresh(game: Game, progress: (String) -> Unit) = withContext(Dispatchers.IO) {
        val source = when (game) {
            Game.IIDX -> error("Textage 使用独立索引")
            Game.DDR -> {
                // Only public artist credits. No WebView, account or cookies.
                val raw = text("https://3icecream.com/js/songdata.js")
                try {
                    val data = fetch("https://assets.bjmania.com/mdb/MDX_mdb_3.bin")
                    if (DdrMusicProto.decode(data).isNotEmpty()) credits.replace(data)
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    // 3icecream includes ratings and tiers, so artist enrichment can fail independently.
                }
                raw
            }
            Game.GTDR -> text("$BAND_HOST/mdb.json")
            Game.SDVX -> buildString {
                var offset = 0
                var total: Int? = null
                do {
                    val raw = text("$VOLT_HOST/frontend/browser/music?query=&size=200&offset=$offset")
                    val page = JSONObject(raw)
                    val count = page.getJSONArray("items").length()
                    if (total == null) total = page.getInt("total")
                    require(total in 1..20000 && page.getInt("total") == total && page.getInt("offset") == offset && count > 0) {
                        "SDVX 曲库分页有变动，请重新同步"
                    }
                    appendLine(raw.replace("\n", " "))
                    offset += count
                    progress("已读取 $offset / $total 首")
                } while (offset < total)
                require(offset == total)
            }
        }
        val next = Source(parse(game, source), System.currentTimeMillis())
        file(game).replace(source.toByteArray())
        next
    }

    suspend fun load(game: Game, song: Track, sheet: Sheet): ScoreData = withContext(Dispatchers.IO) {
        val id = song.id
        val url = when (game) {
            Game.DDR -> "https://3icecream.com/api/chart_info/$id"
            Game.GTDR -> "$BAND_HOST/$id/${sheet.style.code}_${sheet.code}.dtx"
            Game.SDVX -> "$VOLT_HOST/chart/data/$id/${sheet.code}"
            else -> error("Textage 使用独立索引")
        }
        fun decode(data: String): ScoreData = when (game) {
            Game.DDR -> Dance(IceCreamParser.chart(data, sheet.code.toInt()))
            Game.GTDR -> Dtx.parse(data, sheet.style)
            else -> Voltex.parse(data)
        }
        val name = if (game == Game.DDR) "DDR-$id" else "$game-$id-${sheet.style}-${sheet.code}"
        val file = File(cache, name)
        val old = if (file.isFile) runCatching { decode(file.readText()) }.getOrNull() else null
        if (old != null && System.currentTimeMillis() - file.lastModified() in 0L until DAY) return@withContext old
        try {
            val data = text(url)
            val parsed = decode(data)
            currentCoroutineContext().ensureActive()
            // Low storage should still allow viewing a successfully downloaded chart.
            try {
                file.replace(data.toByteArray())
            } catch (_: IOException) {
                return@withContext parsed
            }
            var size = 0L
            cache.listFiles().orEmpty().sortedByDescending { it.lastModified() }.forEach {
                size += it.length()
                if (size > 120L * 1024 * 1024 && it != file && !it.name.endsWith(".tmp")) it.delete()
            }
            parsed
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            old ?: throw e
        }
    }

    private fun File.replace(bytes: ByteArray) {
        parentFile?.mkdirs()
        val tmp = File.createTempFile("new-", ".tmp", parentFile)
        try {
            tmp.writeBytes(bytes)
            Files.move(tmp.toPath(), toPath(), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
        } finally {
            tmp.delete()
        }
    }

    private suspend fun text(url: String) = fetch(url).toString(Charsets.UTF_8)
    suspend fun audio(id: String, style: Style): ByteArray {
        require(id.matches(Regex("[0-9]{4,6}")) && style in Game.GTDR.modes)
        return fetch("$BAND_HOST/$id/${style.track}.opus").also {
            require(it.size >= 4 && it.decodeToString(0, 4) == "OggS") { "音频格式不支持" }
        }
    }

    private suspend fun fetch(url: String): ByteArray = suspendCancellableCoroutine { continuation ->
        val call = client.newCall(Request.Builder().url(url).header("User-Agent", "BemaniCharts/0.1 (Android)").build())
        continuation.invokeOnCancellation { call.cancel() }
        call.enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) = continuation.resumeWithException(e)
            override fun onResponse(call: Call, response: Response) {
                val data = try {
                    response.use {
                        if (it.code == 404) error("数据源暂未收录该内容")
                        check(it.isSuccessful) { "数据源请求失败（HTTP ${it.code}）" }
                        val body = it.body ?: error("数据源返回空内容")
                        val limit = 16L * 1024 * 1024
                        require(body.contentLength() <= limit && !body.source().request(limit + 1)) { "文件超过读取上限" }
                        body.bytes()
                    }
                } catch (e: Exception) {
                    continuation.resumeWithException(e)
                    return
                }
                continuation.resume(data)
            }
        })
    }
}
