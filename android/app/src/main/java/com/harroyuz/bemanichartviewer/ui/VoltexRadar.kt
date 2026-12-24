package com.harroyuz.bemanichartviewer.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.harroyuz.bemanichartviewer.LibraryModel
import com.harroyuz.bemanichartviewer.data.*
import com.harroyuz.bemanichartviewer.score.fixed
import com.harroyuz.bemanichartviewer.score.key
import com.harroyuz.ddrchartviewer.ui.AutoScrollingText
import com.harroyuz.ddrchartviewer.ui.Jacket
import com.harroyuz.iidxchartviewer.app.AppViewModel
import com.harroyuz.iidxchartviewer.ui.theme.*
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

private val axisNames = listOf("NOTES", "PEAK", "TSUMAMI", "TRICKY", "HAND TRIP", "ONE HAND")
private val axes = listOf(Alignment.TopCenter, Alignment.TopEnd, Alignment.BottomEnd,
    Alignment.BottomCenter, Alignment.BottomStart, Alignment.TopStart)
private val colors = listOf(Color(0xFFC33363), Color(0xFFAF5907), Color(0xFF26764F),
    Color(0xFF037F91), Color(0xFF514CB8), Color(0xFF8F429C))

@Composable
internal fun VoltexRadarPage(library: LibraryModel.Library, store: LibraryStore, iidx: AppViewModel) {
    val shelf = library.scores
    val personal = shelf.current?.radar.orEmpty()
    val tracks = library.source?.tracks
    val board = shelf.board
    val list = rememberLazyListState()
    var axis by rememberSaveable { mutableIntStateOf(0) }
    var showChart by rememberSaveable(shelf.current?.updated) { mutableStateOf(false) }
    var played by rememberSaveable { mutableStateOf(false) }
    var selection by rememberSaveable { mutableStateOf<String?>(null) }
    val available = remember(tracks) {
        tracks.orEmpty().flatMap { song ->
            song.sheets.filter { it.radar.size == 6 && it.radar.any { value -> value > 0 } }.map { song to it }
        }
    }
    val rows = remember(available, axis, played, board) {
        available.filter { (song, sheet) ->
            !played || board == null || board.linked.containsKey(sheet.key(song.id))
        }.sortedByDescending { it.second.radar[axis] }
    }
    val chart = remember(rows, selection) {
        rows.firstOrNull { (song, sheet) -> "${song.id}/${sheet.code}" == selection } ?: rows.firstOrNull()
    }
    val user = !showChart && personal.size == 6
    Column(Modifier.fillMaxSize().padding(horizontal = 14.dp)) {
        ScoreHeader("雷达") {
            if (personal.isNotEmpty()) {
                Row(Modifier.clip(MaterialTheme.shapes.small).background(Panel).padding(3.dp)) {
                    listOf("个人", "谱面").forEachIndexed { index, text ->
                        val active = user == (index == 0)
                        Surface(onClick = { showChart = index == 1; list.requestScrollToItem(0) },
                            color = if (active) CardSurface else Color.Transparent, shape = RoundedCornerShape(9.dp)) {
                            Text(text, Modifier.padding(horizontal = 14.dp, vertical = 7.dp), fontSize = 13.sp,
                                color = if (active) Game.SDVX.accent else Muted, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
        ScoreActions(library, iidx)
        LazyColumn(state = list, verticalArrangement = Arrangement.spacedBy(7.dp),
            contentPadding = PaddingValues(top = 8.dp, bottom = 16.dp)) {
            if (personal.isEmpty()) item("notice") {
                Text("尚无个人雷达，下方展示谱面数据。", fontSize = 12.sp, color = Muted)
            }
            if (user || chart != null) item("plot") {
                Surface(shape = RoundedCornerShape(18.dp), border = BorderStroke(1.dp, Outline), color = CardSurface) {
                    Column(Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 12.dp),
                        horizontalAlignment = Alignment.CenterHorizontally) {
                        if (user) {
                            Text("个人雷达    ${personal.sum().fixed(2)}", color = Ink,
                                fontSize = 15.sp, fontWeight = FontWeight.Bold)
                        } else if (chart != null) {
                            val (song, sheet) = chart
                            Text("${sheet.label} ${sheet.caption}  ·  ${song.title}", maxLines = 1, overflow = TextOverflow.Ellipsis,
                                fontWeight = FontWeight.SemiBold, fontSize = 14.sp, color = tint(sheet))
                        }
                        RadarPlot(if (user) personal else chart!!.second.radar, user, axis) { axis = it }
                    }
                }
            }
            item("axis") {
                Row(Modifier.fillMaxWidth().heightIn(min = 40.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(axisNames[axis] + "  ·  谱面排行", Modifier.weight(1f), color = colors[axis],
                        fontSize = 14.sp, fontWeight = FontWeight.Bold)
                    if (board != null) FilterChip(played, { played = !played }, { Text("只看已玩") })
                }
            }
            if (rows.isEmpty()) item {
                Text(library.status ?: library.error ?: "没有可展示的谱面雷达", color = Muted)
                if (library.error != null) TextButton({ library.refresh() }) { Text("重试") }
            }
            items(rows, key = { (song, sheet) -> "${song.id}/${sheet.code}" }) { (song, sheet) ->
                val score = board?.linked?.get(sheet.key(song.id))
                Surface(onClick = { library.open(song, sheet) }, shape = MaterialTheme.shapes.medium, color = CardSurface,
                    border = BorderStroke(1.dp, Outline)) {
                    Row(Modifier.fillMaxWidth().padding(start = 10.dp, end = 2.dp, top = 8.dp, bottom = 8.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        Jacket(song.jacket, song.title, store.jackets, Modifier.size(44.dp))
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) {
                            AutoScrollingText(song.title, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = Ink)
                            Row(Modifier.fitLabel(), verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                                Text("${sheet.label} ${sheet.caption}", color = tint(sheet), fontSize = 12.sp)
                                if (score != null) {
                                    RankBadge(score, 12.sp)
                                    LampBadge(score, compact = true, size = 10.sp)
                                }
                            }
                        }
                        Text(sheet.radar[axis].toString(), fontSize = 17.sp, fontWeight = FontWeight.Bold,
                            color = colors[axis], modifier = Modifier.padding(start = 7.dp))
                        TextButton({
                            selection = "${song.id}/${sheet.code}"
                            showChart = true
                            list.requestScrollToItem(0)
                        }) { Text("雷达") }
                    }
                }
            }
        }
    }
}

@Composable
internal fun SheetRadarDialog(song: Track, sheet: Sheet, close: () -> Unit) {
    AlertDialog(onDismissRequest = close, title = {
        Text("${sheet.label} ${sheet.caption}  ·  ${song.title}", fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
    }, text = { RadarPlot(sheet.radar, false) }, confirmButton = { TextButton(close) { Text("关闭") } })
}

@Composable
private fun RadarPlot(values: List<Int>, personal: Boolean, selected: Int? = null, select: ((Int) -> Unit)? = null) {
    val accent = Game.SDVX.accent
    val unit = if (personal) 100 else 1
    val max = maxOf(200, (values.max() + 50 * unit - 1) / (50 * unit) * 50)
    val scale = (max * unit).toFloat()
    BoxWithConstraints(Modifier.fillMaxWidth().height(235.dp)) {
        val diameter = minOf(138.dp, maxWidth - 139.dp).coerceAtLeast(80.dp)
        Canvas(Modifier.size(diameter).align(Alignment.Center)) {
            fun point(axis: Int, ratio: Float): Offset {
                val angle = PI * axis / 3 - PI / 2
                return center + Offset(cos(angle).toFloat(), sin(angle).toFloat()) * (size.minDimension * .48f * ratio)
            }
            fun polygon(points: List<Offset>) = Path().apply { addPolygon(points); close() }
            val outer = (0..5).map { point(it, 1f) }
            drawPath(polygon(outer), color = Panel.copy(.55f))
            repeat(4) { ring ->
                val path = polygon((0..5).map { point(it, (ring + 1) / 4f) })
                drawPath(path, Outline, style = Stroke(1.dp.toPx()))
            }
            outer.forEachIndexed { i, end ->
                drawLine(if (i == selected) colors[i].copy(.75f) else Outline, center, end, 1.dp.toPx())
            }
            val points = values.mapIndexed { i, v -> point(i, v / scale) }
            val outline = polygon(points)
            drawPath(outline, accent.copy(.19f))
            drawPath(outline, accent, style = Stroke(2.dp.toPx()))
            points.forEachIndexed { i, p ->
                drawCircle(CardSurface, 4.dp.toPx(), p)
                drawCircle(colors[i], 3.dp.toPx(), p)
            }
        }
        axes.forEachIndexed { i, alignment ->
            val text = if (personal) values[i].fixed(2) else values[i].toString()
            Surface(onClick = { select?.invoke(i) }, enabled = select != null, shape = MaterialTheme.shapes.small,
                color = if (i == selected) colors[i].copy(.1f) else Color.Transparent,
                modifier = Modifier.align(alignment).padding(vertical = if (i == 0 || i == 3) 0.dp else 54.dp)
                    .width(76.dp).heightIn(min = 46.dp)
                    .semantics { contentDescription = "${axisNames[i]} $text" }) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                    Text(axisNames[i], color = colors[i], fontSize = 10.sp, fontWeight = FontWeight.Bold, maxLines = 1,
                        lineHeight = 13.sp, letterSpacing = 0.sp)
                    Text(text, color = Ink, fontSize = 15.sp, fontWeight = FontWeight.Bold, lineHeight = 18.sp)
                }
            }
        }
    }
}
