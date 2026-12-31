package com.harroyuz.bemanichartviewer.data

import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

/** Watch links are identifiers for the visible iframe. They never enter the audio downloader. */
internal object VideoLinks {
    private val id = Regex("[a-zA-Z0-9_-]{11}")
    private val time = Regex("""(?:(\d{1,2})h)?(?:(\d{1,3})m)?(?:(\d{1,5})s?)?""")
    private val players = setOf("youtube.com", "www.youtube.com", "m.youtube.com", "music.youtube.com")
    private val noCookie = setOf("youtube-nocookie.com", "www.youtube-nocookie.com")
    private val networks = setOf("youtu.be", "youtube.com", "youtube-nocookie.com", "googlevideo.com", "youtube.googleapis.com",
        "bilibili.com", "b23.tv", "music.apple.com", "itunes.apple.com", "open.spotify.com",
        "ototoy.jp", "music.163.com", "bing.com", "karent.jp", "hololive.hololivepro.com",
        "bandcamp.com", "cdjapan.co.jp", "cool-create.cc")
    fun isPlatform(host: String): Boolean {
        val name = host.trimEnd('.')
        return networks.any { name == it || name.endsWith(".$it") }
    }
    fun validId(value: String) = id.matches(value)
    fun watch(video: Music.Video) = "https://www.youtube.com/watch?v=" + video.id +
        if (video.skipMs > 0) "&t=${video.skipMs / 1000}s" else ""

    fun parse(input: String): Music.Video? {
        if (input.length !in 9..2048) return null
        val url = input.trim().toHttpUrlOrNull() ?: return null
        if (!url.isHttps || url.port != 443 || url.username.isNotEmpty() || url.password.isNotEmpty()) return null
        val path = url.pathSegments
        val code = when {
            url.host == "youtu.be" -> path.singleOrNull()
            url.host in players && path == listOf("watch") -> url.queryParameterValues("v").singleOrNull()
            url.host in players && path.size == 2 && path[0] in setOf("embed", "shorts", "live") -> path[1]
            url.host in noCookie && path.size == 2 && path[0] == "embed" -> path[1]
            else -> null
        } ?: return null
        if (!validId(code)) return null
        val stamp = url.queryParameter("t") ?: url.queryParameter("start")
            ?: url.fragment?.takeIf { it.startsWith("t=") }?.drop(2)
        val fields = stamp?.let { time.matchEntire(it)?.groupValues?.drop(1) }
        val seconds = fields?.zip(listOf(3600, 60, 1))?.sumOf { (n, mul) -> (n.toIntOrNull() ?: 0) * mul } ?: 0
        return Music.Video(code, "自选", seconds.coerceIn(0, 86400) * 1000)
    }
}
