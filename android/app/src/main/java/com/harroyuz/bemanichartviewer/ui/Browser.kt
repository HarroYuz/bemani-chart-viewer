package com.harroyuz.bemanichartviewer.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import android.content.ClipData
import android.content.ClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.harroyuz.bemanichartviewer.LibraryModel
import com.harroyuz.bemanichartviewer.data.*
import com.harroyuz.bemanichartviewer.score.*
import com.harroyuz.ddrchartviewer.ui.AutoScrollingText
import com.harroyuz.ddrchartviewer.ui.Jacket
import com.harroyuz.iidxchartviewer.ui.catalog.FilterSummaryRow
import com.harroyuz.iidxchartviewer.ui.catalog.FunnelIcon
import com.harroyuz.iidxchartviewer.ui.components.FavoriteButton
import com.harroyuz.iidxchartviewer.ui.motion.LocalBrowseMotion
import com.harroyuz.iidxchartviewer.ui.motion.browseCatalogChrome
import com.harroyuz.iidxchartviewer.ui.motion.browseCatalogItem
import com.harroyuz.iidxchartviewer.ui.motion.browseSharedBounds
import com.harroyuz.iidxchartviewer.ui.theme.*

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun Browser(library: LibraryModel.Library, store: LibraryStore, visualEffectsDisabled: Boolean = false) {
    val game = library.type
    val style = library.style
    val local = rememberLocalMusic(game, style)
    val source = library.source
    val board = library.scores.board
    val catalog = source?.tracks.orEmpty()
    val focus = LocalFocusManager.current
    var query by rememberSaveable { mutableStateOf("") }
    var filters by rememberSaveable { mutableStateOf(Filters()) }
    var filtering by rememberSaveable { mutableStateOf(false) }
    var order by rememberSaveable { mutableStateOf(Order.TITLE) }
    var descending by rememberSaveable { mutableStateOf(false) }
    var sorting by remember { mutableStateOf(false) }
    val scroll = rememberLazyListState()
    val results = remember(source, style, query, filters, library.stars, order, descending, local, board) {
        browse(catalog, style, query, filters, library.stars, order, descending, local, board)
    }
    fun resetScroll() { scroll.requestScrollToItem(0) }
    fun clear() {
        filters = Filters()
        query = ""
        focus.clearFocus()
        resetScroll()
    }
    fun resetFilters() {
        filters = Filters()
        resetScroll()
    }
    BackHandler(LocalBcvPageInteractive.current && (filtering || query.isNotEmpty())) {
        if (filtering) filtering = false
        else { query = ""; resetScroll() }
    }
    val movingSongKey = LocalBrowseMotion.current?.movingSongKey
    val movingIndex = remember(results, movingSongKey) { results.indexOfFirst { bcvSongMotionKey(game, it.song) == movingSongKey } }
    Column(Modifier.fillMaxSize().padding(horizontal = 14.dp)) {
        Column(Modifier.browseCatalogChrome()) {
        ScoreHeader("曲库") {
            if (game == Game.SDVX) Text("SOUND VOLTEX", Modifier.widthIn(max = 150.dp).fitLabel(),
                color = game.accent, style = MaterialTheme.typography.labelLarge)
            else StylePicker(game.modes, style) {
                library.switch(it)
                resetScroll()
            }
            IconButton(onClick = { library.refresh() }, enabled = library.status == null,
                modifier = Modifier.semantics { contentDescription = "刷新 ${game.source} 曲库" }) {
                Text("↻", color = if (library.status == null) game.accent else Muted, fontSize = 23.sp)
            }
        }
        Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(query, { query = it; resetScroll() }, singleLine = true,
                modifier = Modifier.weight(1f), shape = MaterialTheme.shapes.medium,
                placeholder = { Text("搜索曲名、曲师", color = Muted) },
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { focus.clearFocus() }),
                trailingIcon = {
                    if (query.isNotEmpty()) {
                        IconButton({ query = ""; resetScroll() }) { Text("×", color = Muted, fontSize = 20.sp) }
                    }
                })
            IconButton(onClick = { focus.clearFocus(); filtering = !filtering }, enabled = source != null,
                modifier = Modifier.semantics {
                    contentDescription = if (filtering) "收起曲库筛选" else "展开曲库筛选"
                }) {
                FunnelIcon(if (source != null && (filtering || filters != Filters())) game.accent else Muted)
            }
        }
        library.status?.let {
            Spacer(Modifier.height(6.dp))
            LinearProgressIndicator(Modifier.fillMaxWidth())
        }
        library.error?.let {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(it, Modifier.weight(1f), color = Orange, fontSize = 12.sp, maxLines = 3)
                TextButton({ library.refresh() }) { Text("重试") }
            }
        }
        if (source != null) {
        FilterSummaryRow(
            browserFilterSummary(filters), filtering, ::resetFilters, horizontalPadding = 0.dp,
        )
        AnimatedVisibility(
            visible = filtering,
            enter = if (visualEffectsDisabled) EnterTransition.None else
                expandVertically(tween(180), expandFrom = Alignment.Top) + fadeIn(tween(120)),
            exit = if (visualEffectsDisabled) ExitTransition.None else
                shrinkVertically(tween(180), shrinkTowards = Alignment.Top) + fadeOut(tween(100)),
        ) {
            BrowserFilters(game, catalog, filters, board != null) {
                filters = it
                resetScroll()
            }
        }
        Row(Modifier.heightIn(min = 44.dp), verticalAlignment = Alignment.CenterVertically) {
            AutoScrollingText(library.status ?: "${results.size} 首  ·  ${game.source}", modifier = Modifier.weight(1f),
                color = Muted, fontSize = 12.sp)
            Box {
                TextButton({ sorting = true }, contentPadding = PaddingValues(horizontal = 6.dp)) { Text("${order.label} ▾") }
                DropdownMenu(sorting, { sorting = false }) {
                    Order.entries.forEach { choice ->
                        DropdownMenuItem({ Text(choice.label) }, {
                            order = choice
                            sorting = false
                            resetScroll()
                        })
                    }
                }
            }
            TextButton({ descending = !descending; resetScroll() }, contentPadding = PaddingValues(4.dp)) {
                Text(if (descending) "降序 ↓" else "升序 ↑")
            }
        }
        }
        }
        if (source == null) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(library.status ?: "暂无本地曲库", color = Muted)
            }
            return@Column
        }
        if (results.isEmpty()) {
            Column(Modifier.fillMaxWidth().padding(top = 48.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text("没有找到匹配曲目", style = MaterialTheme.typography.titleMedium)
                TextButton(::clear) { Text("清除筛选和搜索") }
            }
        }
        LazyColumn(state = scroll, verticalArrangement = Arrangement.spacedBy(9.dp),
            contentPadding = PaddingValues(bottom = 18.dp)) {
            itemsIndexed(results, key = { _, match -> match.song.id }) { index, match ->
                val song = match.song
                val songKey = bcvSongMotionKey(game, song)
                val motion = LocalBrowseMotion.current
                Box(Modifier.browseCatalogItem(songKey, aboveSelected = index < movingIndex)) {
                    CompositionLocalProvider(LocalBrowseMotion provides motion?.takeIf {
                        it.movingSongKey == null || it.movingSongKey == songKey
                    }) {
                        SongCard(song, match.hits, game, store, local, board, song.id in library.stars, { library.favorite(song.id) }) {
                            focus.clearFocus()
                            library.open(song, it)
                        }
                    }
                }
            }
        }
    }

}

@Composable
internal fun StylePicker(modes: List<Style>, selected: Style, onSelect: (Style) -> Unit) {
    Row(Modifier.clip(MaterialTheme.shapes.small).background(Panel).padding(3.dp)) {
        modes.forEach { mode ->
            val active = selected == mode
            Surface(onClick = { onSelect(mode) }, color = if (active) CardSurface else Color.Transparent,
                shape = RoundedCornerShape(9.dp), shadowElevation = if (active) 1.dp else 0.dp) {
                Box(Modifier.width(48.dp).height(36.dp).padding(horizontal = 5.dp), contentAlignment = Alignment.Center) {
                    Text(mode.label, Modifier.fitLabel(), fontWeight = FontWeight.Bold, fontSize = 13.sp,
                        color = if (active) MaterialTheme.colorScheme.primary else Muted)
                }
            }
        }
    }
}

@Composable
private fun SongCard(song: Track, hits: List<Sheet>, game: Game, store: LibraryStore, local: MusicAvailability, board: ScoreBoard?, favorite: Boolean,
                     toggle: () -> Unit, open: (Sheet) -> Unit) {
    val clipboard = LocalContext.current.getSystemService(ClipboardManager::class.java)
    val songKey = bcvSongMotionKey(game, song)
    Surface(modifier = Modifier.browseSharedBounds("song-surface:$songKey"),
        shape = MaterialTheme.shapes.medium, color = CardSurface, border = BorderStroke(1.dp, Outline)) {
        Column(Modifier.fillMaxWidth().combinedClickable(onClick = { open(hits.maxBy { it.level }) },
            onLongClickLabel = "复制曲名", onLongClick = { clipboard.setPrimaryClip(ClipData.newPlainText("曲名", song.title)) })
            .padding(horizontal = 12.dp, vertical = 10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Jacket(song.jacket, song.title, store.jackets, Modifier.size(58.dp).browseSharedBounds("jacket:$songKey"))
                Spacer(Modifier.width(11.dp))
                Column(Modifier.weight(1f)) {
                    val badge = when {
                        song.tag == "删除曲" -> "  ·  删除曲"
                        song.tag == "长曲" -> "  ·  长曲"
                        else -> ""
                    }
                    val tempo = if (song.bpm.isBlank()) "" else "  ·  ${song.bpm} BPM"
                    val source = MusicIndex.lookup(game, song.id)?.badge ?: when {
                        hits.any { it.allParts } -> "合奏"
                        hits.any { it.audio } -> "分轨"
                        else -> null
                    }
                    val audio = local.badge(song.id, source)?.let { "  ♫ $it" }.orEmpty()
                    AutoScrollingText(song.version + badge + tempo + audio, color = game.accent, fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold, lineHeight = 15.sp)
                    AutoScrollingText(song.title, Modifier.fillMaxWidth().browseSharedBounds("title:$songKey"),
                        style = MaterialTheme.typography.titleMedium, color = Ink)
                    AutoScrollingText(song.artist.ifBlank { "曲师未收录" }, Modifier.fillMaxWidth().browseSharedBounds("artist:$songKey"),
                        color = Muted, fontSize = 12.sp, lineHeight = 17.sp)
                }
                FavoriteButton(favorite, toggle, Modifier.browseSharedBounds("favorite:$songKey", stable = true))
            }
            Spacer(Modifier.height(9.dp))
            Grades(hits, null, scores = board?.let { scores ->
                hits.associateWith { scores.linked[it.key(song.id)] }.takeIf { map -> map.values.any { it != null } }
            }, motionKey = songKey, open = open)
        }
    }
}

internal fun tint(sheet: Sheet): Color = when (sheet.label) {
    "BEG" -> Color(0xFF198D9B)
    "BAS" -> Color(0xFF9A6700)
    "DIF" -> Color(0xFFD04C77)
    "EXP" -> Color(0xFF1B8657)
    "CHA" -> Color(0xFF5635B8)
    "NOV" -> Color(0xFF0D7793)
    "BSC" -> Color(0xFF2474BF)
    "EXT" -> Color(0xFFC83D4D)
    "ADV" -> Color(0xFFA15B00)
    "MXM", "ULT" -> Color(0xFF234066)
    "EXH" -> Color(0xFFAB3058)
    else -> Color(0xFF7041C4)
}

@Composable
internal fun Grades(sheets: List<Sheet>, selected: Sheet?, scores: Map<Sheet, ResultRow?>? = null,
                    motionKey: String? = null, open: (Sheet) -> Unit) {
    val dance = sheets.firstOrNull()?.isDance() == true
    val showLabel = !dance || selected != null
    val band = sheets.firstOrNull()?.style in Game.GTDR.modes
    val density = LocalDensity.current
    val levelHeight = with(density) { (if (dance) 25.sp else 21.sp).toDp().coerceAtMost(36.dp) }
    val labelHeight = with(density) { 13.sp.toDp().coerceAtMost(21.dp) }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        sheets.forEach { sheet ->
            val active = selected == sheet
            val accent = tint(sheet)
            val label = if (dance && sheet.info.isNotBlank()) sheet.info else sheet.label
            val ink = if (active && !dance) Color.White else accent
            Surface(onClick = { if (!active) open(sheet) }, shape = RoundedCornerShape(10.dp),
                color = when {
                    dance -> accent.copy(alpha = if (active) .18f else .09f)
                    active -> accent
                    else -> accent.copy(.08f)
                },
                border = if (dance) BorderStroke(if (active) 2.dp else 1.dp,
                    if (active) accent else accent.copy(.45f)) else null,
                modifier = Modifier.weight(1f)
                    .browseSharedBounds(motionKey?.let { bcvDifficultyMotionKey(it, sheet) }, overlayZ = 1f)
                    .semantics { contentDescription = "${sheet.style.label} $label ${sheet.caption}" }) {
                Column(Modifier.heightIn(min = 46.dp).padding(vertical = 2.dp),
                    verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(Modifier.height(levelHeight).padding(horizontal = 2.dp), contentAlignment = Alignment.Center) {
                        SheetLevel(sheet, ink, if (dance) 20.sp else 17.sp)
                    }
                    if (showLabel) Box(Modifier.height(labelHeight).padding(horizontal = 2.dp),
                        contentAlignment = Alignment.Center) {
                        Text(label, Modifier.fitLabel(), color = ink, fontWeight = FontWeight.SemiBold,
                            fontSize = if (dance) 9.sp else 10.sp, lineHeight = 13.sp)
                    }
                    if (scores != null) ChartBadges(scores[sheet], band)
                }
            }
        }
    }
}
