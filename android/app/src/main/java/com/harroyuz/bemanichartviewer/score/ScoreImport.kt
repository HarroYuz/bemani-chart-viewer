package com.harroyuz.bemanichartviewer.score

import com.harroyuz.bemanichartviewer.data.Game
import com.harroyuz.bemanichartviewer.data.Style
import com.harroyuz.bemanichartviewer.data.Track
import com.harroyuz.bemanichartviewer.data.normalize
import org.json.JSONArray
import org.json.JSONObject

/** UTF-8 single-line CSV, JSON rows with the same fields, or a BJM score response converted to JSON.
 * Reject the entire import on an invalid row. File replacement is a separate, explicit operation. */
internal object ScoreImport {
    data class Input(val game: Game, val root: JSONObject?, val data: JSONArray, val bjm: Boolean)

    fun read(text: String, game: Game): Input {
        val input = text.removePrefix("\uFEFF").trim()
        require(input.isNotEmpty()) { "文件为空" }
        val root = if (input.startsWith('{')) JSONObject(input) else null
        val declared = root?.optString("game").orEmpty()
        require(declared.isBlank() || declared.equals(game.name, true)) { "文件的游戏与当前分类不一致" }
        val data = when {
            root != null -> root.optJSONArray("scores") ?: root.optJSONArray("ddr_scores") ?: root.optJSONArray("best_scores")
                ?: error("JSON 缺少 scores 数组")
            input.startsWith('[') -> JSONArray(input)
            else -> csv(input)
        }
        require(data.length() in 1..100_000) { "成绩记录数量无效" }
        val first = data.getJSONObject(0)
        val bjm = when (game) {
            Game.DDR -> first.has("m_code")
            Game.GTDR -> first.has("fumen")
            Game.SDVX -> first.has("music_type") || (first.has("music_id") && first.has("clear_type"))
            else -> false
        }
        return Input(game, root, data, bjm)
    }

    fun parse(
        text: String, game: Game, catalog: List<Track>, now: Long,
        database: () -> BjmDatabase = { error("需要 BJM 曲目表") },
    ) = resolve(read(text, game), catalog, now, database)

    fun resolve(input: Input, catalog: List<Track>, now: Long, database: () -> BjmDatabase): ScoreSnapshot {
        val (game, root, data, bjm) = input
        val db = if (bjm) database().also { require(it.game == game) } else null
        val lookup = if (bjm) null else Lookup(game, catalog)
        val rows = (0 until data.length()).mapNotNull { index ->
            try {
                val raw = data.getJSONObject(index)
                val tag = raw.optString("game")
                require(tag.isBlank() || tag.equals(game.name, true)) { "游戏与当前分类不一致" }
                if (db != null) native(raw, db) else checkNotNull(lookup).row(raw)
            } catch (e: Exception) {
                throw IllegalArgumentException("第 ${index + 1} 条成绩无效 · ${e.message.orEmpty().take(72)}", e)
            }
        }
        val radar = if (game == Game.SDVX) root?.optJSONArray("player_radar")?.let {
            require(it.length() == 6) { "个人雷达需要六项数据" }
            List(6) { i -> it.getInt(i) }
        }.orEmpty() else emptyList()
        return ScoreSnapshot(game, rows, now, radar)
    }

    private fun native(raw: JSONObject, db: BjmDatabase): ResultRow? {
        val fields = LongArray(16)
        fun set(index: Int, field: String, required: Boolean = false) {
            if (!required && !raw.has(field)) return
            fields[index] = when (val value = raw.get(field)) {
                true -> 1
                false -> 0
                else -> value.toString().toLongOrNull() ?: error("$field 应为整数")
            }
        }
        when (db.game) {
            Game.DDR -> {
                set(1, "m_code", true); set(2, "note_type"); set(3, "rank"); set(4, "clear_kind")
                set(5, "score", true); set(6, "time"); set(7, "flare")
            }
            Game.GTDR -> {
                set(1, "music_id"); set(2, "fumen", true); set(10, "perc", true); set(11, "rank")
                set(12, "auto_clear"); set(13, "clear"); set(14, "full_combo"); set(15, "excellent")
            }
            Game.SDVX -> {
                set(1, "music_id", true); set(2, "music_type"); set(3, "score", true)
                set(4, "clear_type"); set(5, "score_grade"); set(6, "time")
            }
            else -> error("IIDX 使用独立成绩库")
        }
        return BjmScores.fromFields(fields, db)
    }

    private class Lookup(val game: Game, tracks: List<Track>) {
        val byId = tracks.associateBy { it.id }
        val byTitle = tracks.groupBy { it.sortTitle }
        val byMusic = tracks.filter { it.bjmId != null }.groupBy { it.bjmId }

        init { require(tracks.isNotEmpty()) { "请先载入 ${game.title} 曲库" } }

        fun row(raw: JSONObject): ResultRow {
            fun value(name: String) = raw.optString(name).trim()
            val id = value("song_id")
            val title = value("title")
            val song = when {
                id.isEmpty() -> byTitle[normalize(title)]?.singleOrNull()
                game == Game.GTDR -> byId[id.padStart(4, '0')]
                game == Game.DDR -> byId[id] ?: byMusic[id.toIntOrNull()]?.singleOrNull()
                else -> byId[id]
            } ?: error("未找到唯一曲目，请核对 song_id 或 title")
            val mode = value("style").uppercase()
            val style = if (game == Game.SDVX && mode in listOf("", "SDVX", "VOLTEX")) Style.VOLTEX
                else game.modes.singleOrNull { mode == it.name || mode == it.label || mode == it.code.uppercase() }
                    ?: error("style 与游戏不符")
            val diff = value("difficulty")
            val sheet = song.sheets.singleOrNull {
                it.style == style && (diff.equals(it.code, true) || diff.equals(it.label, true))
            } ?: error("无法匹配 ${song.title} 的 ${style.label} 难度")
            val pool = when (game) {
                // MDX separates two DDR 2014 series. A20 is 18 in MDX and 17 in 3icecream.
                Game.DDR -> dancePool(song.bjmSeries ?: if (song.versionOrder >= 16) song.versionOrder + 1 else song.versionOrder)
                Game.GTDR -> when (value("group").uppercase()) {
                    "HOT" -> Pool.HOT
                    "OTHER" -> Pool.OTHER
                    "CLASSIC" -> Pool.CLASSIC
                    "REMOVED" -> Pool.REMOVED
                    else -> error("group 需要 HOT、OTHER、CLASSIC 或 REMOVED")
                }
                else -> Pool.BEST
            }
            val level = if (game == Game.DDR) sheet.level / 100 * 100 else sheet.level.coerceAtLeast(0)
            val chart = ScoreChart(sheet.key(song.id), song.title, song.artist, sheet.label, level, pool)
            val points = if (game == Game.GTDR) {
                val percent = value("achievement").removeSuffix("%")
                require(percent.matches(Regex("""\d{1,3}(\.\d{1,2})?"""))) { "achievement 需要百分数，最多两位小数" }
                percent.toBigDecimal().movePointRight(2).intValueExact()
            } else value("score").toIntOrNull() ?: error("score 需要整数")
            fun index(name: String, choices: List<String>): Int {
                val item = value(name).uppercase().replace('-', '−')
                return item.toIntOrNull()?.takeIf { it in choices.indices }
                    ?: choices.indexOf(item).takeIf { it >= 0 } ?: error("无法识别 $name")
            }
            val grade = index("grade", grades.getValue(game))
            val clear = index("clear", lamps.getValue(game))
            val flare = if (game == Game.DDR && value("flare").isNotBlank()) index("flare", flareNames) else 0
            val time = value("time").ifBlank { "0" }.toLongOrNull() ?: error("time 需要 Unix 秒数")
            return ResultRow(chart, points, grade, clear, time, flare)
        }
    }

    private fun csv(input: String): JSONArray {
        fun fields(line: String): List<String> {
            val output = mutableListOf<String>()
            val field = StringBuilder()
            var quoted = false
            var i = 0
            while (i < line.length) {
                val c = line[i++]
                when {
                    c == '"' && quoted && line.getOrNull(i) == '"' -> { field.append('"'); i++ }
                    c == '"' -> quoted = !quoted
                    c == ',' && !quoted -> { output += field.toString().trim(); field.clear() }
                    else -> field.append(c)
                }
            }
            require(!quoted) { "CSV 引号不完整" }
            output += field.toString().trim()
            return output
        }
        val lines = input.lineSequence().filter { it.isNotBlank() }.iterator()
        val keys = fields(lines.next()).map { it.lowercase() }
        require(keys.size in 2..32 && keys.none { it.isBlank() } && keys.distinct().size == keys.size) { "CSV 表头无效" }
        val data = JSONArray()
        for (line in lines) {
            val cells = fields(line)
            require(cells.size == keys.size) { "第 ${data.length() + 1} 条记录的列数与表头不符" }
            require(data.length() < 100_000) { "成绩文件过大" }
            data.put(JSONObject(keys.zip(cells).toMap()))
        }
        return data
    }
}
