package com.harroyuz.bemanichartviewer.data

import com.harroyuz.ddrchartviewer.data.remote.icecream.IceCreamParser
import com.harroyuz.ddrchartviewer.domain.BjmMusic
import com.harroyuz.ddrchartviewer.ui.difficultySuffix
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale
import kotlin.math.roundToInt

internal inline fun <T> JSONArray.mapRows(convert: (JSONObject) -> T) =
    List(length()) { convert(getJSONObject(it)) }

internal object Catalogs {
    private val danceVersions = listOf("未知", "DDR", "2ndMIX", "3rdMIX", "4thMIX", "5thMIX", "DDRMAX",
        "DDRMAX2", "EXTREME", "SuperNOVA", "SuperNOVA2", "X", "X2", "X3", "DDR 2013", "DDR 2014",
        "A", "A20", "A20 PLUS", "A3", "WORLD")
    private val danceLabels = listOf("BEG", "BAS", "DIF", "EXP", "CHA")

    fun dance(source: String, credits: List<BjmMusic>): List<Track> {
        val artists = credits.groupBy { danceTitle(it.title) }
        return IceCreamParser.catalog(source, 0).songs.map { song ->
            val candidates = artists[danceTitle(song.title)].orEmpty()
            val levels = song.charts.associate { it.slot to it.level }
            val artist = candidates.singleOrNull() ?: candidates.singleOrNull { music ->
                (0..8).all { music.level(it) == (levels[it] ?: 0) }
            }
            val music = MusicIndex.lookup(Game.DDR, song.id)
            val sheets = song.charts.map { ref ->
                val suffix = difficultySuffix(ref.level, ref.constant).orEmpty()
                Sheet(if (ref.slot < 5) Style.SP else Style.DP, ref.slot.toString(),
                    danceLabels[ref.difficulty.ordinal], ((ref.constant ?: ref.level.toDouble()) * 100).roundToInt(),
                    ref.level.toString() + suffix, audio = music != null, mixed = music.isMix,
                    info = ref.difficulty.shortName, mainBpm = ref.mainBpm)
            }
            Track(song.id, song.title, artist?.artist.orEmpty(),
                danceVersions.getOrElse(song.version) { "DDR ${song.version}" }, song.version,
                sheets, tag = if (song.deleted) "删除曲" else "稼动中", jacket = "D${song.id}", aliases = song.aliases, bjmId = artist?.id, bjmSeries = artist?.series)
        }
    }

    private val bandVersions = listOf("XG", "XG2", "XG3", "GITADORA", "OverDrive", "Tri-Boost",
        "Re:EVOLVE", "Matixx", "EXCHAIN", "NEX＋AGE", "HIGH-VOLTAGE", "FUZZ-UP", "GALAXY WAVE", "GW DELTA")
    private val bandGrades = listOf("nov", "bsc", "adv", "ext", "mst")

    fun band(source: String): List<Track> {
        val root = JSONObject(source)
        val songs = root.getJSONObject("songs")
        require(root.getInt("count") == songs.length()) { "GDData 曲库不完整" }
        return songs.keys().asSequence().mapNotNull { id ->
            require(id.matches(Regex("[0-9]{4,6}")))
            val s = songs.getJSONObject(id)
            val available = s.getJSONObject("charts")
            if (available.length() == 0) return@mapNotNull null
            val audio = s.getJSONArray("audio")
            val levels = s.getJSONArray("xg_diff_list")
            val mixed = MusicIndex.lookup(Game.GTDR, id).isMix
            val parts = (0 until audio.length()).map { audio.getString(it) }.toSet()
            val allParts = !s.optBoolean("b_long") && Game.GTDR.modes.all { it.code in parts }
            val sheets = Game.GTDR.modes.flatMap { style ->
                val list = available.optJSONArray(style.code) ?: JSONArray()
                val hasAudio = style.code in parts
                // The database puts GF before DM even though the chart list starts with drums.
                val base = when (style) { Style.GUITAR -> 0; Style.DRUM -> 5; else -> 10 }
                bandGrades.mapIndexedNotNull { i, code ->
                    if ((0 until list.length()).none { list.getString(it) == code }) return@mapIndexedNotNull null
                    val level = levels.getInt(base + i).takeIf { it > 0 } ?: -1
                    Sheet(style, code, if (code == "mst") "MAS" else code.uppercase(),
                        level, if (level > 0) "%.2f".format(Locale.ROOT, level / 100.0) else "–", audio = hasAudio,
                        allParts = allParts, mixed = mixed)
                }
            }
            if (sheets.isEmpty()) return@mapNotNull null
            val ver = s.getJSONArray("first_ver")
            val v = ver.getInt(0)
            val version = bandVersions.getOrNull(v - 17) ?: when (v) {
                in 11..16 -> "V${v - 10}"
                else -> "GF$v / DM${ver.getInt(1)}"
            }
            val bpm = listOf(s.optInt("bpm"), s.optInt("bpm2")).filter { it > 0 }.distinct().sorted()
            Track(id, s.getString("title_name").ifBlank { s.optString("title_ascii").ifBlank { "#$id" } },
                s.optString("remy_artist").ifBlank { s.optString("artist_title_ascii") }, version, v, sheets,
                bpm.joinToString("–"), if (s.optBoolean("b_long")) "长曲" else "通常曲",
                "G$id".takeIf { s.optBoolean("cover") }, "$id ${s.optString("title_ascii")} ${s.optString("artist_title_ascii")}")
        }.toList()
    }

    private val voltVersions = listOf("未知", "BOOTH", "II · infinite infection", "III · GRAVITY WARS",
        "IV · HEAVENLY HAVEN", "V · VIVID WAVE", "VI · EXCEED GEAR", "VII")
    private val voltGrades = mapOf("novice" to "NOV", "advanced" to "ADV", "exhaust" to "EXH",
        "maximum" to "MXM", "ultimate" to "ULT", "infinite" to "INF")
    private val special = mapOf(2 to "INF", 3 to "GRV", 4 to "HVN", 5 to "VVD", 6 to "XCD", 7 to "NBL")
    fun voltLabel(code: String, infVersion: Int) = if (code == "infinite") special[infVersion] ?: "INF" else voltGrades[code]
    val radar = listOf("notes", "peak", "tsumami", "tricky", "hand_trip", "one_hand")

    fun voltPage(rows: JSONArray): List<Track> = rows.mapRows { s ->
        val id = s.getInt("id").also { require(it > 0) }.toString()
        val sheets = s.getJSONArray("difficulty").mapRows sheet@{ d ->
            val code = d.getString("difstr")
            val label = voltLabel(code, s.optInt("inf_ver")) ?: return@sheet null
            val level = (d.getDouble("difnum") * 100).roundToInt()
            if (level <= 0) return@sheet null
            val dimensions = d.optJSONObject("radar")
            val peak = radar.maxByOrNull { dimensions?.optInt(it) ?: 0 }?.takeIf {
                (dimensions?.optInt(it) ?: 0) > 0
            }.orEmpty().uppercase()
            val info = listOfNotNull(d.optInt("max_chain").takeIf { it > 0 }?.let { "$it CHAIN" },
                peak.ifEmpty { null }, d.optString("effected_by").ifBlank { null }).joinToString("  ·  ")
            val music = MusicIndex.lookup(Game.SDVX, id)
            Sheet(Style.VOLTEX, code, label, level, d.getString("difnum").removeSuffix(".0"),
                audio = music != null, mixed = music.isMix, peak = peak, info = info,
                radar = dimensions?.let { obj -> radar.map { obj.optInt(it).coerceAtLeast(0) } }.orEmpty())
        }.filterNotNull()
        val v = s.optInt("version")
        val bpm = listOf(s.optInt("bpm_min"), s.optInt("bpm_max")).distinct().filter { it > 0 }
            .joinToString("–") { (it / 100.0).toString().removeSuffix(".0") }
        val aliases = listOf("title_yomigana", "title_romaji", "artist_romaji", "ascii").joinToString(" ") { s.optString(it) }
        Track(id, s.getString("title_name"), s.optString("artist_name"), voltVersions.getOrElse(v) { "Vol. $v" },
            v, sheets, bpm, jacket = sheets.lastOrNull()?.let { "S${id}X${it.code}" }, aliases = "$id $aliases")
    }.filter { it.sheets.isNotEmpty() }
}
