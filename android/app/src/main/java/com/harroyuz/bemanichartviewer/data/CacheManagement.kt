package com.harroyuz.bemanichartviewer.data

import com.harroyuz.bemanichartviewer.player.RecentWave
import java.io.File
import java.util.Locale

internal enum class CacheGroup(val label: String, val summary: String) {
    BGM("普通 BGM", "超过容量时优先移除最久未播放的曲目"),
    FAVORITES("收藏 BGM", "不限量，取消收藏后转入普通缓存"),
    KEYS("Key 音", "不限量，三种乐器分轨可跨游戏复用"),
    CHARTS("谱面", "按游戏清理，保留曲库、收藏、成绩与播放设置"),
}

internal data class CacheItem(
    val group: CacheGroup, val id: String, val label: String, val detail: String, val bytes: Long,
)

internal fun formatBytes(bytes: Long): String = when {
    bytes == 0L -> "0 B"
    bytes < 1024 -> "$bytes B"
    bytes < MIB -> "${(bytes + 1023) / 1024} KB"
    bytes < 1_024 * MIB -> "%.1f MB".format(Locale.ROOT, bytes.toDouble() / MIB)
    bytes % (1_024 * MIB) == 0L -> "${bytes / (1_024 * MIB)} GB"
    else -> "%.2f GB".format(Locale.ROOT, bytes.toDouble() / MIB / 1024)
}

internal data class CacheStats(val entries: List<CacheItem>, val ram: Long, val limit: Long) {
    val total = entries.sumOf { it.bytes }
    fun items(group: CacheGroup) = entries.filter { it.group == group }
    fun used(group: CacheGroup) = items(group).sumOf { it.bytes }
}

internal fun chartFiles(root: File, game: Game): List<File> {
    val iidx = game == Game.IIDX
    val directory = File(root, if (iidx) "textage-chart-cache" else "sequences")
    return directory.listFiles().orEmpty().filter {
        it.isFile && if (iidx) it.extension == "json" else it.name.startsWith("$game-")
    }
}

/** All file work is called from the cache panel's IO coroutine. */
internal class CacheManagement(private val root: File) {
    fun inspect(): CacheStats {
        val items = buildList {
            for (song in AudioFiles.bgm.entries()) {
                val group = if (song.favorite) CacheGroup.FAVORITES else CacheGroup.BGM
                val title = song.owners.firstNotNullOfOrNull(AudioFiles::title)
                val games = song.owners.map { it.substringBefore('-') }.distinct().joinToString(" · ")
                add(CacheItem(group, song.id, title ?: song.owners.firstOrNull() ?: "在线音乐", games, song.bytes))
            }
            for (item in AudioFiles.keys?.entries().orEmpty()) {
                val title = AudioFiles.title("GTDR-${item.id}") ?: "GTDR #${item.id}"
                add(CacheItem(CacheGroup.KEYS, item.id, title, "#${item.id} · ${item.count} 条乐器分轨", item.bytes))
            }
            for (game in Game.entries) {
                val files = chartFiles(root, game)
                if (files.isNotEmpty()) add(CacheItem(CacheGroup.CHARTS, game.name, game.title,
                    "${files.size} 个谱面文件", files.sumOf { it.length() }))
            }
        }
        return CacheStats(items, AudioFiles.memoryBytes() + RecentWave.size(), AudioFiles.bgm.limit)
    }

    fun clearMemory() {
        RecentWave.clear()
        AudioFiles.clear()
    }

    fun clear(group: CacheGroup, id: String? = null) {
        when (group) {
            CacheGroup.CHARTS -> {
                for (game in Game.entries.filter { id == null || it.name == id }) {
                    chartFiles(root, game).forEach { it.delete() }
                }
            }
            CacheGroup.KEYS -> {
                RecentWave.forgetKeys(id)
                AudioFiles.keys?.clear(id)
            }
            CacheGroup.BGM, CacheGroup.FAVORITES -> {
                clearMemory()
                if (id == null) AudioFiles.bgm.clear(group == CacheGroup.FAVORITES)
                else AudioFiles.bgm.delete(id)
            }
        }
    }
}
