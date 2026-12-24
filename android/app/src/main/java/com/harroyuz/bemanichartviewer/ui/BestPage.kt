package com.harroyuz.bemanichartviewer.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.harroyuz.bemanichartviewer.LibraryModel
import com.harroyuz.bemanichartviewer.data.Game
import com.harroyuz.bemanichartviewer.data.LibraryStore
import com.harroyuz.bemanichartviewer.score.*
import com.harroyuz.iidxchartviewer.app.AppViewModel
import com.harroyuz.iidxchartviewer.ui.theme.*
import java.util.Locale

@Composable
internal fun BestPage(library: LibraryModel.Library, store: LibraryStore, iidx: AppViewModel) {
    val game = library.type
    val shelf = library.scores
    val board = shelf.board
    val division = Division.forStyle(library.style)
    val list = rememberLazyListState()
    var pool by rememberSaveable(division) { mutableStateOf<Pool?>(null) }
    var info by remember { mutableStateOf(false) }
    val title = when (game) {
        Game.DDR -> "Flare Skill"
        Game.GTDR -> "Skill"
        else -> "VOLFORCE"
    }
    Column(Modifier.fillMaxSize().padding(horizontal = 14.dp)) {
        ScoreHeader(title) {
            if (game.modes.size > 1) {
                val choices = game.modes.map { Division.forStyle(it) }.distinct()
                Row(Modifier.clip(MaterialTheme.shapes.small).background(Panel).padding(3.dp)) {
                    choices.forEach { choice ->
                        val active = choice == division
                        Surface(onClick = {
                            if (!active) { library.switch(choice.styles.first()); list.requestScrollToItem(0) }
                        }, color = if (active) CardSurface else Color.Transparent, shape = RoundedCornerShape(9.dp),
                            shadowElevation = if (active) 1.dp else 0.dp) {
                            Text(choice.name, Modifier.widthIn(max = 54.dp).padding(horizontal = 10.dp, vertical = 7.dp).fitLabel(),
                                fontWeight = FontWeight.Bold, fontSize = 13.sp, color = if (active) game.accent else Muted)
                        }
                    }
                }
            }
            TextButton({ info = true }, contentPadding = PaddingValues(horizontal = 6.dp)) { Text("规则") }
        }
        ScoreActions(library, iidx)
        if (board == null) {
            NoScores(game, shelf)
        } else {
            val ranking = board.rankings.getValue(division)
            val rows = remember(ranking, pool) {
                pool?.let { ranking.targets[it] } ?: ranking.best.sortedByDescending { it.row.rating }
            }
            LazyColumn(state = list, verticalArrangement = Arrangement.spacedBy(7.dp),
                contentPadding = PaddingValues(top = 9.dp, bottom = 18.dp)) {
                item("summary") {
                    BestSummary(game, ranking, board.snapshot.accountVf, pool) {
                        pool = if (it == pool) null else it
                        list.requestScrollToItem(0)
                    }
                }
                item("heading") {
                    Row(Modifier.fillMaxWidth().padding(vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(pool?.name ?: "Best ${ranking.capacity}", fontSize = 15.sp, color = Ink,
                            modifier = Modifier.weight(1f), fontWeight = FontWeight.Bold)
                        if (pool != null) TextButton({ pool = null }, contentPadding = PaddingValues(0.dp)) { Text("查看全部") }
                        else Text("${rows.size} 张入选", color = Muted, fontSize = 12.sp)
                    }
                }
                if (rows.isEmpty()) item {
                    Text("这一组还没有入选谱面", color = Muted, modifier = Modifier.padding(vertical = 20.dp))
                }
                itemsIndexed(rows, key = { _, entry -> entry.row.key.toString() }) { index, entry ->
                    ResultCard(entry, library, store, position = index + 1)
                }
            }
        }
    }
    if (info) {
        val (name, rules) = game.scoreRules()
        AlertDialog(onDismissRequest = { info = false }, title = { Text(name) },
            text = { Text(rules + when (game) {
                Game.GTDR -> "\n\n单曲 Skill = 难度 × 达成率 × 20，保留两位小数。DM 为鼓，GF 包含吉他和贝斯。"
                Game.DDR -> "\n\nCLASSIC 收录至 X3，WHITE 为 2013 至 A，GOLD 从 A20 开始。"
                else -> "\n\n使用 BJM 的 ∇ 计算表，每张谱面向下取整至 0.001。曲库版本与机台不同可能影响结果。"
            }) }, confirmButton = { TextButton({ info = false }) { Text("知道了") } })
    }
}

@Composable
private fun BestSummary(game: Game, ranking: Ranking, accountVf: Double?, selected: Pool?, onSelect: (Pool) -> Unit) {
    val division = ranking.division
    val full = ranking.best.size == ranking.capacity
    val note = when (game) {
        Game.DDR -> Flare.name(ranking.total)
        Game.GTDR -> division.title
        else -> if (accountVf == null) "∇  ·  本地计算" else "账号 VF  %.3f".format(Locale.ROOT, accountVf)
    }
    Surface(shape = RoundedCornerShape(20.dp), color = CardSurface, border = BorderStroke(1.dp, Outline)) {
        Column(Modifier.fillMaxWidth().padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(game.ratingText(ranking.total), color = game.accent, fontWeight = FontWeight.Bold, fontSize = 32.sp,
                    lineHeight = 38.sp, letterSpacing = (-.7).sp, modifier = Modifier.weight(1f))
                Column(horizontalAlignment = Alignment.End) {
                    Text(note, fontWeight = FontWeight.SemiBold, color = Ink, fontSize = 13.sp)
                    Text("${ranking.best.size} / ${ranking.capacity} 张", color = Muted, fontSize = 12.sp)
                }
            }
            Spacer(Modifier.height(10.dp))
            if (division == Division.VF) {
                LinearProgressIndicator(progress = { ranking.best.size / ranking.capacity.toFloat() },
                    modifier = Modifier.fillMaxWidth(), color = game.accent, trackColor = Panel)
                Text(if (full) "入选线  ${game.ratingText(ranking.best.last().row.rating)} VF"
                    else "还差 ${ranking.capacity - ranking.best.size} 张填满 Best 50", color = Muted,
                    fontSize = 12.sp, modifier = Modifier.padding(top = 8.dp))
            } else Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                division.pools.forEach { group ->
                    val list = ranking.targets.getValue(group)
                    val active = selected == group
                    Surface(onClick = { onSelect(group) }, shape = MaterialTheme.shapes.medium,
                        color = if (active) game.accent else game.accent.copy(.065f), modifier = Modifier.weight(1f)) {
                        Column(Modifier.padding(horizontal = 9.dp, vertical = 9.dp)) {
                            val label = if (active) Color.White else game.accent
                            Text(group.name, color = label, fontWeight = FontWeight.Bold, fontSize = 11.sp)
                            Text(game.ratingText(list.sumOf { it.row.rating }),
                                color = if (active) Color.White else Ink, fontWeight = FontWeight.Bold, fontSize = 18.sp)
                            val footer = if (list.size == division.limit)
                                "线  ${game.ratingText(list.last().row.rating)}" else "${list.size} / ${division.limit} 张"
                            Text(footer, color = if (active) Color.White else Muted, fontSize = 11.sp)
                        }
                    }
                }
            }
        }
    }
}
