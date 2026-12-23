package com.harroyuz.bemanichartviewer.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import com.harroyuz.bemanichartviewer.LibraryModel
import com.harroyuz.bemanichartviewer.data.*
import com.harroyuz.bemanichartviewer.score.*
import com.harroyuz.ddrchartviewer.ui.AutoScrollingText
import com.harroyuz.ddrchartviewer.ui.Jacket
import com.harroyuz.iidxchartviewer.app.AppViewModel
import com.harroyuz.iidxchartviewer.ui.theme.*

private enum class ResultSort(val label: String) {
    RATING("贡献值"), TIME("时间"), LEVEL("难度"), SCORE("分数"), TITLE("曲名")
}

@Composable
internal fun ScorePage(library: LibraryModel.Library, store: LibraryStore, iidx: AppViewModel) {
    val game = library.type
    val style = library.style
    val shelf = library.scores
    val board = shelf.board
    val list = rememberLazyListState()
    var filter by rememberSaveable { mutableStateOf(PlayFilter.ALL) }
    var query by rememberSaveable { mutableStateOf("") }
    var sorting by rememberSaveable { mutableStateOf(if (game == Game.GTDR) ResultSort.RATING else ResultSort.TIME) }
    var menu by remember { mutableStateOf(false) }
    val focus = LocalFocusManager.current
    fun reset() { list.requestScrollToItem(0) }
    BackHandler(query.isNotEmpty()) { query = ""; reset() }
    Column(Modifier.fillMaxSize().padding(horizontal = 14.dp)) {
        ScoreHeader("成绩") {
            if (game.modes.size > 1) StylePicker(game.modes, style) { library.switch(it); reset() }
        }
        ScoreActions(library, iidx)
        if (board == null) {
            NoScores(game, shelf)
            return@Column
        }
        val all = remember(board, style) { board.entries.filter { it.row.style == style } }
        val availableTime = remember(all) { all.any { it.row.time > 0 } }
        val order = if (!availableTime && sorting == ResultSort.TIME) ResultSort.RATING else sorting
        val results = remember(all, query, filter, order) {
            val words = query.split(Regex("\\s+")).map(::normalize)
            val matches = all.filter { entry ->
                words.all { it in entry.search } && filter.matches(entry.row, board.targets)
            }
            when (order) {
                ResultSort.RATING -> matches
                ResultSort.LEVEL -> matches.sortedByDescending { it.row.chart.level }
                ResultSort.SCORE -> matches.sortedByDescending { it.row.points }
                ResultSort.TIME -> matches.sortedByDescending { it.row.time }
                ResultSort.TITLE -> matches.sortedBy { it.search }
            }
        }
        Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(query, { query = it; reset() }, singleLine = true, modifier = Modifier.weight(1f),
                shape = MaterialTheme.shapes.medium, placeholder = { Text("搜索曲名、曲师或编号", fontSize = 14.sp) },
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { focus.clearFocus() }),
                trailingIcon = if (query.isEmpty()) null else { {
                    IconButton({ query = ""; reset() }) { Text("×", fontSize = 22.sp) }
                } })
            Box {
                TextButton({ menu = true }) {
                    Text(when (order) {
                        ResultSort.RATING -> if (game == Game.SDVX) "VF" else "Skill"
                        ResultSort.SCORE -> if (game == Game.GTDR) "达成率" else order.label
                        else -> order.label
                    } + " ▾")
                }
                DropdownMenu(menu, { menu = false }) {
                    ResultSort.entries.filter { it != ResultSort.TIME || availableTime }.forEach { option ->
                        DropdownMenuItem({ Text(option.label) }, { sorting = option; menu = false; reset() })
                    }
                }
            }
        }
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            PlayFilter.entries.filter { it != PlayFilter.UNPLAYED && it != PlayFilter.PLAYED }.forEach { choice ->
                FilterChip(filter == choice, { filter = choice; reset() }, { Text(choice.label) },
                    colors = FilterChipDefaults.filterChipColors(selectedContainerColor = game.accent.copy(.1f),
                        selectedLabelColor = game.accent))
            }
        }
        val summary = remember(results) {
            val passed = results.count { it.row.passed }
            val combo = results.count { it.row.combo }
            "${results.size} 张谱面   ·   通关 $passed   ·   ${if (game == Game.SDVX) "UC" else "FC"} $combo"
        }
        Text(summary, color = Muted, fontSize = 12.sp, modifier = Modifier.padding(bottom = 8.dp))
        if (results.isEmpty()) {
            Text(if (all.isEmpty()) "暂无 ${style.label} 成绩" else "没有符合条件的成绩",
                modifier = Modifier.padding(top = 28.dp).align(Alignment.CenterHorizontally), color = Muted)
        }
        LazyColumn(state = list, verticalArrangement = Arrangement.spacedBy(7.dp),
            contentPadding = PaddingValues(bottom = 18.dp)) {
            items(results, key = { it.row.key.toString() }) { entry ->
                ResultCard(entry, library, store, inBest = entry.row.key in board.targets)
            }
        }
    }
}

@Composable
internal fun ResultCard(entry: Entry, library: LibraryModel.Library, store: LibraryStore,
                        position: Int? = null, inBest: Boolean = false) {
    val row = entry.row
    val game = library.type
    val track = entry.track
    val sheet = entry.sheet
    val rating = game.ratingText(row.rating)
    val playable = track != null && sheet != null
    val focus = LocalFocusManager.current
    val top = position != null && position <= 3
    var details by remember(row) { mutableStateOf(false) }
    fun open() {
        focus.clearFocus()
        if (track != null && sheet != null) library.open(track, sheet) else details = true
    }
    if (details) {
        AlertDialog(onDismissRequest = { details = false }, title = {
            Text(track?.title ?: row.chart.title, fontSize = 18.sp, fontWeight = FontWeight.Bold)
        }, text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(listOf(row.style.label, row.chart.label, row.levelText).joinToString("  ·  "),
                    color = game.accent, fontWeight = FontWeight.SemiBold)
                Text(listOf(row.scoreText, row.rank, row.lamp).joinToString("  ·  "), color = Ink)
                val lamp = if (game == Game.DDR && row.passed) "   ·   Flare ${row.flareText}" else ""
                val metric = if (game == Game.SDVX) "VF" else "Skill"
                Text("$metric $rating$lamp", color = game.accent)
                if (row.time > 0) {
                    val date = Date(if (row.time > 100_000_000_000L) row.time else row.time * 1000L)
                    Text(SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault()).format(date), color = Muted)
                }
                Text("曲目编号  ${row.key.id}", color = Muted, fontSize = 12.sp)
                if (!playable) Text("当前曲库没有可确认的对应谱面，已保留这条成绩。", color = Muted)
            }
        }, confirmButton = { TextButton({ details = false; if (playable) open() }) {
            Text(if (playable) "打开谱面" else "关闭")
        } }, dismissButton = { if (playable) TextButton({ details = false }) { Text("关闭") } })
    }
    Surface(
        shape = MaterialTheme.shapes.medium, color = CardSurface,
        border = BorderStroke(1.dp, if (top) game.accent.copy(.34f) else Outline),
    ) {
        Row(Modifier.fillMaxWidth().combinedClickable(
            onClickLabel = if (playable) "打开谱面" else "查看成绩详情",
            onLongClickLabel = "查看成绩详情", onLongClick = { details = true }, onClick = ::open,
        ).padding(horizontal = 10.dp, vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
            if (position != null) Text(position.toString(), Modifier.width(28.dp), fontSize = 14.sp,
                color = if (top) game.accent else Muted, fontWeight = FontWeight.Bold)
            Jacket(track?.jacket, track?.title ?: row.chart.title, store.jackets, Modifier.size(46.dp))
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                val part = if (game == Game.GTDR) "${row.style.label} " else ""
                val badge = when {
                    !playable -> "  ·  未关联谱面"
                    inBest -> "  ·  BEST"
                    game == Game.GTDR || game == Game.DDR -> "  ·  ${row.chart.pool.name}"
                    else -> ""
                }
                Text("$part${row.chart.label} ${row.levelText}$badge", fontSize = 11.sp,
                    color = sheet?.let { tint(it) } ?: Muted, fontWeight = FontWeight.Bold, maxLines = 1,
                    overflow = TextOverflow.Ellipsis, lineHeight = 15.sp)
                AutoScrollingText(track?.title ?: row.chart.title, color = Ink, fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold, lineHeight = 21.sp)
                val flare = if (game == Game.DDR && row.passed) "  ·  ${row.flareText}" else ""
                Text("${row.rank}  ·  ${row.lamp}$flare", color = if (row.combo) game.accent else Muted,
                    fontSize = 11.sp, maxLines = 1, lineHeight = 16.sp)
            }
            Spacer(Modifier.width(6.dp))
            Column(horizontalAlignment = Alignment.End) {
                val ranked = position != null
                Text(if (ranked) rating else row.scoreText, color = if (ranked) game.accent else Ink,
                    fontWeight = FontWeight.Bold, fontSize = 16.sp, maxLines = 1)
                Text(if (ranked) row.scoreText else (if (game == Game.SDVX) "VF " else "Skill ") + rating,
                    color = if (ranked) Muted else game.accent, fontSize = 12.sp, maxLines = 1)
            }
        }
    }
}
