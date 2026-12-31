package com.harroyuz.bemanichartviewer.ui

import android.content.ClipData
import android.content.ClipboardManager
import androidx.compose.animation.*
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.harroyuz.bemanichartviewer.LibraryModel
import com.harroyuz.bemanichartviewer.data.*
import com.harroyuz.bemanichartviewer.data.Sequence
import com.harroyuz.bemanichartviewer.score.key
import com.harroyuz.bemanichartviewer.player.HighwayPlayer
import com.harroyuz.ddrchartviewer.ui.AutoScrollingText
import com.harroyuz.ddrchartviewer.ui.DancePlayer
import com.harroyuz.ddrchartviewer.ui.Jacket
import com.harroyuz.iidxchartviewer.ui.components.AppTopBar
import com.harroyuz.iidxchartviewer.ui.components.FavoriteButton
import com.harroyuz.iidxchartviewer.ui.motion.browseReveal
import com.harroyuz.iidxchartviewer.ui.motion.browseSharedBounds
import com.harroyuz.iidxchartviewer.ui.motion.browseSongSurface
import com.harroyuz.iidxchartviewer.ui.theme.*
import kotlinx.coroutines.CancellationException

@Composable
internal fun PlayerPage(library: LibraryModel.Library, store: LibraryStore, song: Track, sheet: Sheet,
                        visualEffectsDisabled: Boolean = false, active: Boolean = true) {
    val game = library.type
    val songKey = bcvSongMotionKey(game, song)
    val board = library.scores.board
    val result = board?.linked?.get(sheet.key(song.id))
    val artist = song.artist.ifBlank { song.version }
    var radar by remember(song, sheet) { mutableStateOf(false) }
    var settingsExpanded by remember(song.id, sheet) { mutableStateOf(false) }
    if (active && radar) SheetRadarDialog(song, sheet) { radar = false }
    Box(Modifier.fillMaxSize()) {
        Box(Modifier.matchParentSize().browseSongSurface("song-surface:$songKey").background(Background))
    Column(Modifier.fillMaxSize()) {
        // Same as standalone IIDX: settings preview gets the song-header space, keeping
        // the live chart and the configuration controls visible together.
        AnimatedVisibility(visible = !settingsExpanded || !active,
            enter = if (visualEffectsDisabled) EnterTransition.None else expandVertically(tween(160), expandFrom = Alignment.Top) + fadeIn(tween(120)),
            exit = if (visualEffectsDisabled) ExitTransition.None else shrinkVertically(tween(160), shrinkTowards = Alignment.Top) + fadeOut(tween(100))) {
            Column {
        AppTopBar("谱面浏览", library::close) {
            FavoriteButton(song.id in library.stars, { library.favorite(song.id) }, Modifier.browseSharedBounds("favorite:$songKey", stable = true))
            if (sheet.radar.size == 6) TextButton({ radar = true }) { Text("谱面雷达") }
            val modes = game.modes.filter { style -> song.sheets.any { it.style == style } }
            if (modes.size > 1) StylePicker(modes, sheet.style) { style ->
                val options = song.sheets.filter { it.style == style }
                library.open(song, options.find { it.label == sheet.label } ?: options.maxBy { it.level })
            }
        }
        Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
            Row(verticalAlignment = if (board == null) Alignment.CenterVertically else Alignment.Top) {
                Jacket(song.jacket, song.title, store.jackets, Modifier.size(48.dp).browseSharedBounds("jacket:$songKey"))
                Spacer(Modifier.width(9.dp))
                Column(Modifier.weight(1f)) {
                    AutoScrollingText(song.title, Modifier.fillMaxWidth().browseSharedBounds("title:$songKey").copyOnLongPress(song.title, "曲名"),
                        color = Ink, fontWeight = FontWeight.Bold, fontSize = 17.sp)
                    if (board == null) {
                        AutoScrollingText(artist, Modifier.fillMaxWidth().browseSharedBounds("artist:$songKey").copyOnLongPress(artist, "曲师"),
                            color = Muted, fontSize = 12.sp)
                    } else {
                        ChartScoreSummary(result, result != null && result.key in board.targets) {
                            AutoScrollingText(artist, Modifier.weight(1f).padding(end = 6.dp).browseSharedBounds("artist:$songKey").copyOnLongPress(artist, "曲师"),
                                color = Muted, fontSize = 12.sp, lineHeight = 16.sp)
                        }
                    }
                }
            }
            Grades(song.sheets.filter { it.style == sheet.style }, sheet, motionKey = songKey) { library.open(song, it) }
            if (sheet.info.isNotBlank() && game == Game.SDVX) {
                AutoScrollingText(sheet.info, color = tint(sheet), fontSize = 11.sp)
            }
        }
            }
        }
        Box(Modifier.weight(1f).fillMaxWidth().browseReveal(fromBottom = true).background(Background)) {
            // On exit the shared song chrome remains for 240 ms, but the player itself is
            // disposed now, so sound and wake flags cannot survive an exit animation.
            if (active) key(song.id, sheet) {
            var retry by remember { mutableIntStateOf(0) }
            var data by remember { mutableStateOf<ScoreData?>(null) }
            var problem by remember { mutableStateOf<String?>(null) }
            LaunchedEffect(retry) {
                problem = null
                try {
                    data = store.load(game, song, sheet)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    problem = when (e) {
                        is java.net.UnknownHostException, is java.net.ConnectException ->
                            "本机没有可用的谱面缓存，请联网后重试。"
                        is java.net.SocketTimeoutException -> "谱面下载超时，请稍后重试。"
                        else -> e.message ?: "谱面解析失败"
                    }
                }
            }
            when (val chart = data) {
                is Dance -> DancePlayer(chart.chart, song.id, sheet.label) { settingsExpanded = it }
                is Sequence -> HighwayPlayer(chart, sheet, song.id, song.title, song.artist) { settingsExpanded = it }
                null -> Column(Modifier.fillMaxSize().padding(20.dp), verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally) {
                    if (problem == null) CircularProgressIndicator()
                    else {
                        Text("这张谱面暂时无法播放", style = MaterialTheme.typography.titleMedium)
                        Text(problem.orEmpty(), Modifier.padding(vertical = 12.dp), color = Muted, maxLines = 4)
                        OutlinedButton({ retry++ }) { Text("重试") }
                    }
                }
            }
        }
        }
    }
    }
}

@Composable
private fun Modifier.copyOnLongPress(text: String, label: String): Modifier {
    if (text.isBlank()) return this
    val clipboard = LocalContext.current.getSystemService(ClipboardManager::class.java)
    val copy = { clipboard.setPrimaryClip(ClipData.newPlainText(label, text)) }
    return semantics { onLongClick("复制$label") { copy(); true } }
        .pointerInput(text, label) { detectTapGestures(onLongPress = { copy() }) }
}
