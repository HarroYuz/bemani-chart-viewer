package com.harroyuz.bemanichartviewer.ui

import androidx.compose.foundation.layout.*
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
import com.harroyuz.bemanichartviewer.player.HighwayPlayer
import com.harroyuz.ddrchartviewer.ui.AutoScrollingText
import com.harroyuz.ddrchartviewer.ui.DancePlayer
import com.harroyuz.ddrchartviewer.ui.Jacket
import com.harroyuz.iidxchartviewer.ui.components.AppTopBar
import com.harroyuz.iidxchartviewer.ui.components.FavoriteButton
import com.harroyuz.iidxchartviewer.ui.theme.*
import kotlinx.coroutines.CancellationException

@Composable
internal fun PlayerPage(library: LibraryModel.Library, store: LibraryStore, song: Track, sheet: Sheet) {
    val game = library.type
    Column(Modifier.fillMaxSize()) {
        AppTopBar("谱面预览", library::close) {
            val modes = game.modes.filter { style -> song.sheets.any { it.style == style } }
            if (modes.size > 1) StylePicker(modes, sheet.style) { style ->
                val options = song.sheets.filter { it.style == style }
                library.open(song, options.find { it.label == sheet.label } ?: options.maxBy { it.level })
            }
        }
        Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Jacket(song.jacket, song.title, store.jackets, Modifier.size(50.dp))
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    AutoScrollingText(song.title, color = Ink, fontWeight = FontWeight.Bold, fontSize = 17.sp)
                    AutoScrollingText(song.artist.ifBlank { song.version }, color = Muted, fontSize = 12.sp)
                }
                FavoriteButton(song.id in library.stars, { library.favorite(song.id) })
            }
            Grades(song.sheets.filter { it.style == sheet.style }, sheet) { library.open(song, it) }
            if (sheet.info.isNotBlank() && game == Game.SDVX) {
                AutoScrollingText(sheet.info, color = tint(sheet), fontSize = 11.sp)
            }
        }
        key(song.id, sheet) {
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
                    problem = e.message ?: "谱面解析失败"
                }
            }
            when (val chart = data) {
                is Dance -> DancePlayer(chart.chart, song.id, sheet.label)
                is Sequence -> HighwayPlayer(chart, sheet, song.id, song.title)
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
