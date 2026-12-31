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
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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
    BackHandler(LocalBcvPageInteractive.current && query.isNotEmpty()) { query = ""; reset() }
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
                shape = MaterialTheme.shapes.medium, placeholder = { Text("搜索曲名、曲师或编号", fontSize = 14.sp, maxLines = 1,
                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis) },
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
        Text(summary, color = Muted, fontSize = 12.sp, modifier = Modifier.padding(bottom = 8.dp).fitLabel())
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
    val date = scoreDate(row.time)
    val ranked = position != null
    val target = inBest || ranked
    val title = track?.title ?: row.chart.title
    val artist = track?.artist.orEmpty().ifBlank { row.chart.artist }
    val pool = row.chart.pool.takeUnless { it == Pool.UNRATED || it == Pool.BEST }?.name
    val difficulty = sheet?.takeIf { it.isDance() }?.info?.takeIf { it.isNotBlank() } ?: row.chart.label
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
            Text(title, fontSize = 18.sp, fontWeight = FontWeight.Bold)
        }, text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (artist.isNotBlank()) Text(artist, fontSize = 13.sp, color = Muted)
                Text(listOfNotNull(row.style.label, difficulty, sheet?.caption ?: row.levelText, pool).joinToString("  ·  "),
                    color = sheet?.let { tint(it) } ?: game.accent, fontWeight = FontWeight.SemiBold)
                ScoreAndRank(row, 20.sp)
                ScoreModifiers(row)
                if (target) Text(row.targetName(), color = Purple, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                if (date.isNotEmpty()) Text(date, color = Muted, fontSize = 13.sp)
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
        Column(Modifier.fillMaxWidth().combinedClickable(
            onClickLabel = if (playable) "打开谱面" else "查看成绩详情",
            onLongClickLabel = "查看成绩详情", onLongClick = { details = true }, onClick = ::open,
        ).padding(horizontal = 12.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                if (position != null) {
                    Text(position.toString(), Modifier.widthIn(min = 18.dp), fontSize = 14.sp,
                        color = if (top) game.accent else Muted, fontWeight = FontWeight.Bold)
                }
                Jacket(track?.jacket, title, store.jackets, Modifier.size(46.dp))
                Column(Modifier.weight(1f)) {
                    val version = listOfNotNull(track?.version?.takeIf { it.isNotBlank() }, pool)
                        .joinToString(" · ").ifBlank { game.title }
                    AutoScrollingText(version, color = Muted, fontSize = 10.sp, lineHeight = 14.sp)
                    AutoScrollingText(title, color = Ink, fontSize = 16.sp, lineHeight = 20.sp,
                        fontWeight = FontWeight.SemiBold)
                    AutoScrollingText(artist.ifBlank { "曲师未收录" }, color = Muted, fontSize = 12.sp, lineHeight = 16.sp)
                }
                val ink = sheet?.let { tint(it) } ?: game.accent
                Column(Modifier.widthIn(min = 60.dp, max = 86.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    if (sheet != null) SheetLevel(sheet, ink, 24.sp)
                    else Text(row.levelText, color = ink, fontSize = 24.sp, fontWeight = FontWeight.Bold)
                    val part = if (game == Game.GTDR) "${row.style.label} " else ""
                    Text(part + difficulty, Modifier.fitLabel(), color = ink,
                        fontSize = 10.sp, lineHeight = 13.sp, fontWeight = FontWeight.Bold)
                }
            }
            Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    ScoreAndRank(row)
                    ScoreModifiers(row, showRating = !ranked)
                }
                Column(Modifier.widthIn(max = 122.dp), horizontalAlignment = Alignment.End) {
                    if (ranked) RatingText(row, prominent = true)
                    if (target && (!ranked || game == Game.DDR)) {
                        Text(row.targetName(), Modifier.fitLabel(), color = Purple, fontWeight = FontWeight.Bold,
                            fontSize = 11.sp, lineHeight = 15.sp)
                    }
                    if (date.isNotEmpty()) Text(date, Modifier.fitLabel(), color = Muted, fontSize = 10.sp,
                        lineHeight = 14.sp, letterSpacing = 0.sp)
                }
            }
            if (!playable) Text("尚未关联 ${game.source} 谱面", color = Muted, fontSize = 11.sp, lineHeight = 14.sp)
        }
    }
}
