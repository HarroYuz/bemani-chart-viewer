package com.harroyuz.bemanichartviewer.data

import okhttp3.HttpUrl.Companion.toHttpUrl

/** Release pages and performances are references only. They never become a Music or a cache entry. */
internal object SongPages {
    enum class Site(val label: String, val release: Boolean = true) {
        KARENT("KARENT"), HOLOLIVE("hololive"), OTOTOY("OTOTOY"),
        COOL_CREATE("COOL&CREATE"), CDJAPAN("CDJapan · 专辑曲目"),
        BILI_ARTIST("B 站 · 作者投稿"), BILI_PLAY("B 站 · 玩家演示", false),
        SPOTIFY("Spotify"), BANDCAMP("Bandcamp"),
        APPLE("Apple Music 日本区"), APPLE_CN("Apple Music 中国区")
    }

    data class Page(val site: Site, val url: String, val label: String = site.label)

    private val pair = Regex("[1-9][0-9]{0,13}:[1-9][0-9]{0,13}")
    private val bv = Regex("BV[0-9a-zA-Z]{10}")
    private val performance = Regex("BV[0-9a-zA-Z]{10}(?::[1-9][0-9]{0,2})?")
    private val spotify = Regex("(track|album):[0-9A-Za-z]{22}")
    private val bandcamp = Regex("tobyfox:[a-z0-9-]+")
    private val product = Regex("([A-Z]{2,9}-[1-9][0-9]{0,6}):([1-9][0-9]?):([1-9][0-9]?)")
    private val slug = Regex("(?:[a-zA-Z0-9_-]|%[A-Fa-f0-9]{2})+")

    // Use identifiers, not arbitrary URLs. A page can only open at its provider's canonical host.
    internal fun page(site: Site, id: String): Page {
        val url = when (site) {
            Site.OTOTOY -> {
                require(pair.matches(id))
                "https://ototoy.jp/_/default/p/${id.substringBefore(':')}#title-${id.substringAfter(':')}"
            }
            Site.APPLE, Site.APPLE_CN -> {
                require(pair.matches(id))
                val region = if (site == Site.APPLE_CN) "cn" else "jp"
                "https://music.apple.com/$region/album/${id.substringBefore(':')}?i=${id.substringAfter(':')}"
            }
            Site.SPOTIFY -> {
                require(spotify.matches(id))
                "https://open.spotify.com/${id.replace(':', '/')}"
            }
            Site.BANDCAMP -> {
                require(bandcamp.matches(id))
                "https://${id.substringBefore(':')}.bandcamp.com/track/${id.substringAfter(':')}"
            }
            Site.COOL_CREATE -> {
                require(id == "cccd60")
                "https://cool-create.cc/cd/$id/"
            }
            Site.CDJAPAN -> {
                val (code, disc, track) = requireNotNull(product.matchEntire(id)).destructured
                return Page(site, "https://www.cdjapan.co.jp/product/$code", "CDJapan · 第 ${disc} 碟第 ${track} 轨")
            }
            Site.KARENT -> {
                require(id.toIntOrNull()?.let { it > 0 && it.toString() == id } == true)
                "https://karent.jp/album/$id"
            }
            Site.HOLOLIVE -> {
                require(slug.matches(id))
                "https://hololive.hololivepro.com/music/$id/"
            }
            Site.BILI_ARTIST, Site.BILI_PLAY -> {
                require(if (site == Site.BILI_PLAY) performance.matches(id) else bv.matches(id))
                val part = if (':' in id) "?p=${id.substringAfter(':')}" else ""
                "https://www.bilibili.com/video/${id.substringBefore(':')}/$part"
            }
        }
        return Page(site, url)
    }

    private val bySong by lazy {
        val index = Game.entries.associateWith { mutableMapOf<String, MutableList<Page>>() }
        requireNotNull(javaClass.getResourceAsStream("/music/song-pages.tsv")).bufferedReader().useLines { lines ->
            for (line in lines) {
                val (game, key, provider, id) = line.split('\t')
                val refs = index.getValue(Game.valueOf(game)).getOrPut(key) { mutableListOf() }
                val ref = page(Site.valueOf(provider), id)
                require(key.isNotBlank() && refs.none { it.site == ref.site })
                refs.add(ref)
            }
        }
        index
    }
    private val releaseKeys by lazy {
        bySong.mapValues { (_, rows) -> rows.filterValues { pages -> pages.any { it.site.release } }.keys }
    }
    fun keys(game: Game) = releaseKeys.getValue(game)
    private val biliKeys by lazy {
        bySong.mapValues { (_, rows) ->
            rows.filterValues { pages -> pages.any { it.site == Site.BILI_ARTIST || it.site == Site.BILI_PLAY } }.keys
        }
    }
    fun bilibili(game: Game) = biliKeys.getValue(game)

    fun get(songKey: String): List<Page> = bySong.entries
        .firstOrNull { it.key.name == songKey.substringBefore('-') }
        ?.value?.get(songKey.substringAfter('-')).orEmpty()

    /** Only send catalog text after a tap. Never include cookies, file names or user media URLs. */
    class Search(songKey: String, private val title: String, artist: String) {
        private val series = when (val game = songKey.substringBefore('-')) {
            "GTDR" -> "GITADORA"
            "IIDX" -> "beatmania IIDX"
            "SDVX" -> "SOUND VOLTEX"
            else -> game
        }
        val words = listOf(title, artist).filter { it.isNotBlank() }.joinToString(" ")
        private fun query(base: String, key: String, text: String) =
            base.toHttpUrl().newBuilder().addQueryParameter(key, text).build().toString()

        fun youtube() = query("https://www.youtube.com/results", "search_query", "$series $title 譜面")
        fun bilibili() = query("https://search.bilibili.com/all", "keyword", "$series $title")
        fun netease() = "https://music.163.com/#/search/m/?" +
            query("https://music.163.com/", "s", words).substringAfter('?') + "&type=1"
        fun web() = query("https://www.bing.com/search", "q", "$words $series soundtrack")
    }
}
