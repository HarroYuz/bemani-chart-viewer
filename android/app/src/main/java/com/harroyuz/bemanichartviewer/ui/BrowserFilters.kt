package com.harroyuz.bemanichartviewer.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.harroyuz.bemanichartviewer.data.Catalogs
import com.harroyuz.bemanichartviewer.data.Filters
import com.harroyuz.bemanichartviewer.data.Game
import com.harroyuz.bemanichartviewer.data.MusicFilter
import com.harroyuz.bemanichartviewer.data.PlayFilter
import com.harroyuz.bemanichartviewer.data.Track
import com.harroyuz.bemanichartviewer.data.fraction
import com.harroyuz.iidxchartviewer.ui.catalog.CompactFilterChoice
import com.harroyuz.iidxchartviewer.ui.catalog.FilterExpansionButton
import com.harroyuz.iidxchartviewer.ui.catalog.FilterGrid
import com.harroyuz.iidxchartviewer.ui.catalog.FilterResetButton
import com.harroyuz.iidxchartviewer.ui.theme.Muted

internal enum class BrowserFilterSection(val title: String, val multiple: Boolean = false) {
    PLAY("成绩"),
    MUSIC("音乐"),
    DIFFICULTY("难度", true),
    LEVEL("等级", true),
    VERSION("版本", true),
    FRACTION("小数定数", true),
    PEAK("雷达最高项");

    fun summary(f: Filters, game: Game): String = when (this) {
        PLAY -> f.play.label
        MUSIC -> f.music.label
        DIFFICULTY -> f.difficulties.joinToString("/").ifBlank { "全部" }
        LEVEL -> f.levels.sorted().joinToString("/") { level ->
            if (game == Game.GTDR) "$level.xx" else level.toString()
        }.ifBlank { "全部" }
        VERSION -> if (f.versions.isEmpty()) "全部" else "${f.versions.size} 项"
        FRACTION -> f.fractions.joinToString("/").ifBlank { "全部" }
        PEAK -> f.peak.ifBlank { "全部" }
    }

    fun reset(f: Filters): Filters = when (this) {
        PLAY -> f.copy(play = PlayFilter.ALL)
        MUSIC -> f.copy(music = MusicFilter.ALL)
        DIFFICULTY -> f.copy(difficulties = emptyList())
        LEVEL -> f.copy(levels = emptyList())
        VERSION -> f.copy(versions = emptyList())
        FRACTION -> f.copy(fractions = emptyList())
        PEAK -> f.copy(peak = "")
    }
}

/** Game-specific choices remain available; selected score criteria can always be cleared. */
internal fun browserFilterSections(game: Game, filters: Filters, hasScores: Boolean): List<BrowserFilterSection> = buildList {
    if (hasScores || filters.play != PlayFilter.ALL) add(BrowserFilterSection.PLAY)
    add(BrowserFilterSection.MUSIC)
    add(BrowserFilterSection.DIFFICULTY)
    add(BrowserFilterSection.LEVEL)
    add(BrowserFilterSection.VERSION)
    if (game == Game.DDR) add(BrowserFilterSection.FRACTION)
    if (game == Game.SDVX) add(BrowserFilterSection.PEAK)
}

/** Keep the collapsed panel informative; each non-default criterion has a summary. */
internal fun browserFilterSummary(f: Filters): String = buildList {
    if (f.favorites) add("已收藏")
    if (f.tag.isNotEmpty()) add("曲目类型：${f.tag}")
    if (f.play != PlayFilter.ALL) add("成绩：${f.play.label}")
    if (f.music != MusicFilter.ALL) add("音乐：${f.music.label}")
    if (f.difficulties.isNotEmpty()) add("难度 ${f.difficulties.joinToString("/")}")
    if (f.levels.isNotEmpty()) add("等级 ${f.levels.sorted().joinToString("/")}")
    if (f.fractions.isNotEmpty()) add("小数定数 ${f.fractions.joinToString("/")}")
    if (f.peak.isNotEmpty()) add("雷达：${f.peak}")
    if (f.versions.isNotEmpty()) add("版本 ${f.versions.size} 项")
}.joinToString("，")

private fun <T> List<T>.toggleOption(item: T) = if (item in this) this - item else this + item

@Composable
internal fun BrowserFilters(
    game: Game,
    catalog: List<Track>,
    f: Filters,
    hasScores: Boolean,
    change: (Filters) -> Unit,
) {
    // The same compact 32dp chips, outlined selection colors, expansion buttons and
    // reset actions used in the IIDX catalog. Results update immediately, no modal/apply step.
    var selected by rememberSaveable(game) { mutableStateOf<BrowserFilterSection?>(null) }
    val sections = browserFilterSections(game, f, hasScores)
    val section = selected?.takeIf { it in sections }
    val accent = game.accent
    val sheets = remember(catalog) { catalog.flatMap { it.sheets } }
    val levels = remember(sheets) { sheets.filter { it.level > 0 }.map { it.level / 100 }.distinct().sorted() }
    val versions = remember(catalog) { catalog.sortedByDescending { it.versionOrder }.map { it.version }.distinct() }
    val difficulties = remember(sheets, game) {
        val order = when (game) {
            Game.DDR -> listOf("BEG", "BAS", "DIF", "EXP", "CHA")
            Game.GTDR -> listOf("NOV", "BSC", "ADV", "EXT", "MAS")
            else -> listOf("NOV", "ADV", "EXH", "MXM", "INF", "GRV", "HVN", "VVD", "XCD", "NBL", "ULT")
        }
        sheets.map { it.label }.distinct().sortedBy { order.indexOf(it).let { index -> if (index < 0) Int.MAX_VALUE else index } }
    }
    val fractions = remember(sheets) { sheets.map { it.fraction }.distinct().sorted() }
    // One bounded scroll container (rather than a scrollable grid nested in a scrollable panel).
    // The curve list still has room on narrow/short screens, even with many versions.
    val maxHeight = minOf(330.dp, (LocalConfiguration.current.screenHeightDp * .38f).dp)
    Column(
        Modifier.fillMaxWidth().heightIn(max = maxHeight)
            .verticalScroll(rememberScrollState()).padding(bottom = 6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("收藏状态：", color = Muted, fontSize = 11.sp, modifier = Modifier.width(82.dp))
            CompactFilterChoice("全部", !f.favorites, { change(f.copy(favorites = false)) }, Modifier.weight(1f), accent)
            CompactFilterChoice("已收藏", f.favorites, { change(f.copy(favorites = true)) }, Modifier.weight(1f), accent)
        }
        if (game != Game.SDVX) {
            val types = if (game == Game.DDR) listOf("稼动中", "删除曲") else listOf("通常曲", "长曲")
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("曲目类型：", color = Muted, fontSize = 11.sp, modifier = Modifier.width(82.dp))
                CompactFilterChoice("全部", f.tag.isEmpty(), { change(f.copy(tag = "")) }, Modifier.weight(1f), accent)
                types.forEach { tag ->
                    CompactFilterChoice(tag, f.tag == tag, { change(f.copy(tag = if (f.tag == tag) "" else tag)) },
                        Modifier.weight(1f), accent)
                }
            }
        }
        sections.chunked(3).forEach { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                row.forEach { option ->
                    FilterExpansionButton(option.title, option.summary(f, game), section == option,
                        { selected = if (section == option) null else option }, Modifier.weight(1f), accent)
                }
            }
        }
        section?.let { chosen ->
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(if (chosen.multiple) "可多选，未选时不限" else "单选，未选时不限",
                    color = Muted, fontSize = 10.sp, modifier = Modifier.weight(1f))
                FilterResetButton("重置") { change(chosen.reset(f)) }
            }
            when (chosen) {
                BrowserFilterSection.PLAY -> FilterGrid(PlayFilter.entries, 3, { it == f.play },
                    { change(f.copy(play = it)) }, accent = accent, scroll = false) { it.label }
                BrowserFilterSection.MUSIC -> FilterGrid(MusicFilter.entries, 3, { it == f.music },
                    { change(f.copy(music = it)) }, accent = accent, scroll = false) { it.label }
                BrowserFilterSection.DIFFICULTY -> FilterGrid(difficulties, 4, f.difficulties::contains,
                    { change(f.copy(difficulties = f.difficulties.toggleOption(it))) }, accent = accent, scroll = false) { it }
                BrowserFilterSection.LEVEL -> FilterGrid(levels, 4, f.levels::contains,
                    { change(f.copy(levels = f.levels.toggleOption(it))) }, accent = accent, scroll = false) {
                    if (game == Game.GTDR) "$it.xx" else it.toString()
                }
                BrowserFilterSection.VERSION -> FilterGrid(versions, 2, f.versions::contains,
                    { change(f.copy(versions = f.versions.toggleOption(it))) }, accent = accent, scroll = false) { it }
                BrowserFilterSection.FRACTION -> FilterGrid(fractions, 4, f.fractions::contains,
                    { change(f.copy(fractions = f.fractions.toggleOption(it))) }, accent = accent, scroll = false) { it }
                BrowserFilterSection.PEAK -> FilterGrid(Catalogs.radar.map { it.uppercase() }, 3, { it == f.peak },
                    { change(f.copy(peak = if (f.peak == it) "" else it)) }, accent = accent, scroll = false) { it }
            }
        }
    }
}
