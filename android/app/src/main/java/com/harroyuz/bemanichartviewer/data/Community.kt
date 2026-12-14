package com.harroyuz.bemanichartviewer.data

import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import org.jsoup.Jsoup
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.util.zip.ZipInputStream

/** Only references are packaged. Game keys are those of the local chart providers. */
internal object Community {
    const val SITE = "https://zenius-i-vanisher.com"
    private val tag = Regex("[A-Z0-9-]{1,10}")

    data class Row(val tracks: List<Music.CommunityTrack>, val videos: List<Music.Video>)

    private val index = Game.entries.associateWith { game ->
        lazy(LazyThreadSafetyMode.SYNCHRONIZED) {
            val path = "/music/${game.name.lowercase()}.tsv"
            requireNotNull(javaClass.getResourceAsStream(path)).bufferedReader().useLines { lines ->
                buildMap {
                    for (line in lines) {
                        val (key, tracks, videos) = line.split('\t')
                        val sources = if (tracks == "-") emptyList() else tracks.split(',').map {
                            Music.CommunityTrack(it.toInt().also { num -> require(num in 1..999999) })
                        }
                        val clips = if (videos == "-") emptyList() else videos.split(',').map {
                            val (name, id) = it.split('=')
                            require(VideoLinks.validId(id) && tag.matches(name))
                            Music.Video(id, name)
                        }
                        require(key.isNotEmpty() && put(key, Row(sources, clips)) == null)
                    }
                }
            }
        }
    }

    fun entries(game: Game) = index.getValue(game).value
    fun get(game: Game, key: String) = entries(game)[key]

    fun page(number: Int) = "$SITE/v5.2/viewsimfile.php?simfileid=$number"

    /** A pasted ZIv item may be used even if this song is not in the bundled reference index. */
    fun itemNumber(value: String): Int? {
        val url = musicUrl(value) ?: return null
        val number = url.substringAfterLast('=').toIntOrNull() ?: return null
        return number.takeIf { it in 1..999999 && page(it) == url }
    }

    fun archive(number: Int) = "$SITE/v5.2/download.php?type=ddrsimfile&simfileid=$number"

    data class Offer(val uri: String, val name: String, val zip: Boolean, val bytes: Long)

    /** Only links in the requested item's download table qualify. Never follow ads, other hosts or custom video packs. */
    fun offer(number: Int, html: String): Offer {
        val page = page(number)
        val document = Jsoup.parse(html, page)
        val canonical = document.selectFirst("meta[property=og:url]")?.attr("content")
        require(canonical == page)
        val table = requireNotNull(document.select("table").firstOrNull {
            it.select("th").any { th -> th.text().equals("Simfile File Download", true) }
        })
        val zip = table.select("a[href]").any { it.absUrl("href") == archive(number) }
        val candidates = table.select("a[href]").mapNotNull { link ->
            val url = link.absUrl("href").toHttpUrlOrNull() ?: return@mapNotNull null
            if (!url.isHttps || url.host != "zenius-i-vanisher.com" || url.port != 443 ||
                url.username.isNotEmpty() || url.password.isNotEmpty() ||
                url.pathSegments.firstOrNull() != "simfiles" || url.query != null || url.fragment != null
            ) return@mapNotNull null
            val filename = url.pathSegments.last()
            if ('/' in filename || '\\' in filename ||
                filename.substringAfterLast('.').lowercase() !in setOf("ogg", "mp3", "opus")
            ) return@mapNotNull null
            val size = Regex("""\(([0-9.]+) (MiB|KiB)\)""").find(link.parent()?.text().orEmpty())
            val bytes = size?.groupValues?.let {
                ((it[1].toDoubleOrNull() ?: 0.0) * if (it[2] == "MiB") MIB else 1024L).toLong()
            } ?: 0L
            if (bytes > 16 * MIB) return@mapNotNull null
            Offer(url.toString(), filename, zip, bytes)
        }
        return candidates.singleOrNull() ?: throw IOException("没有单独的音轨")
    }
}

/** Read just the named audio member. No files are extracted on disk, and we stop before a movie or a large sidecar. */
internal fun readAudioEntry(input: InputStream, name: String, expectedBytes: Long, progress: (Int) -> Unit): ByteArray {
    val audioLimit = 16 * MIB
    val metadataLimit = 3 * MIB
    var otherBytes = 0L
    val chunk = ByteArray(16 * 1024)
    ZipInputStream(input.buffered()).use { zip ->
        repeat(40) {
            val entry = zip.nextEntry ?: throw IOException("缺少单曲音频")
            val target = entry.name.substringAfterLast('/') == name && !entry.isDirectory
            val cap = if (target) audioLimit else metadataLimit - otherBytes
            if (!target && !entry.isDirectory) {
                require(entry.name.substringAfterLast('.').lowercase() in setOf(
                    "png", "jpg", "jpeg", "gif", "sm", "ssc", "dwi", "txt", "ini", "bmp", "lrc", "webp"
                )) { "不读取视频或其他媒体" }
            }
            require(entry.size <= cap && entry.compressedSize <= cap + 65536)
            val audio = if (target) ByteArrayOutputStream() else null
            var count = 0L
            val length = entry.size.takeIf { it > 0 } ?: expectedBytes
            while (true) {
                val n = zip.read(chunk)
                if (n < 0) break
                count += n
                require(count <= cap)
                if (audio != null) {
                    audio.write(chunk, 0, n)
                    if (length > 0) progress((count * 100 / length).coerceAtMost(99).toInt())
                }
            }
            if (audio != null) {
                require(count >= 1024)
                progress(100)
                return audio.toByteArray()
            }
            otherBytes += count
        }
    }
    throw IOException("单曲目录过长")
}
