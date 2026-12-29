package com.harroyuz.bemanichartviewer.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.harroyuz.bemanichartviewer.LibraryModel
import com.harroyuz.bemanichartviewer.data.Game
import com.harroyuz.bemanichartviewer.score.*
import com.harroyuz.iidxchartviewer.app.AppViewModel
import com.harroyuz.iidxchartviewer.data.remote.bjm.BjmSessionManager
import com.harroyuz.iidxchartviewer.data.remote.bjm.BjmSessionStatus
import com.harroyuz.iidxchartviewer.ui.theme.*
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
internal fun ScoreHeader(title: String, buttons: @Composable RowScope.() -> Unit = {}) {
    Row(Modifier.fillMaxWidth().heightIn(min = 52.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(title, Modifier.weight(1f).fitLabel(), style = MaterialTheme.typography.titleLarge, maxLines = 1)
        buttons()
    }
}

@Composable
internal fun ScoreActions(library: LibraryModel.Library, iidx: AppViewModel) {
    val game = library.type
    val shelf = library.scores
    val user = iidx.appState.bjmUser
    val session by BjmSessionManager.getInstance(androidx.compose.ui.platform.LocalContext.current).sessionStatus.collectAsState()
    val needsVerification = session == BjmSessionStatus.NEEDS_VERIFICATION
    var menu by remember { mutableStateOf(false) }
    var importing by rememberSaveable { mutableStateOf(false) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) shelf.inspect(uri)
    }
    val busy = shelf.status != null
    val date = shelf.current?.updated
    val updated = remember(date) {
        date?.let { SimpleDateFormat("MM-dd HH:mm", Locale.ROOT).format(Date(it)) }
    }
    val source = if (shelf.origin == ScoreOrigin.FILE) "本地文件" else
        user?.let { "BJM · ${it.name.ifBlank { it.id }}${if (needsVerification) "（需验证）" else ""}" } ?: "BJM 未登录"
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.weight(1f)) {
            Surface(onClick = { menu = true }, enabled = !busy && shelf.hasFile,
                shape = MaterialTheme.shapes.small, color = androidx.compose.ui.graphics.Color.Transparent) {
                Column(Modifier.padding(vertical = 5.dp, horizontal = 2.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        val fixedLabel = shelf.origin == ScoreOrigin.FILE || user == null
                        Text(source, Modifier.weight(1f, fill = false).then(if (fixedLabel) Modifier.fitLabel() else Modifier),
                            fontWeight = FontWeight.SemiBold, color = Ink, fontSize = 13.sp, maxLines = 1,
                            overflow = TextOverflow.Ellipsis)
                        if (shelf.hasFile) Text(" ▾", fontSize = 13.sp, color = Ink)
                    }
                    Text(shelf.status ?: updated ?: "暂无成绩", Modifier.fitLabel(), fontSize = 11.sp, color = Muted, maxLines = 1)
                }
            }
            DropdownMenu(menu, { menu = false }) {
                ScoreOrigin.entries.forEach { choice ->
                    DropdownMenuItem({ Text(choice.label) }, { menu = false; shelf.select(choice) })
                }
            }
        }
        TextButton({ importing = true }, modifier = Modifier.widthIn(max = 84.dp), enabled = !busy) {
            Text("导入文件", Modifier.fitLabel())
        }
        FilledTonalButton(onClick = {
            if (user == null || needsVerification) iidx.openBjmLogin() else shelf.sync()
        }, enabled = !busy && !iidx.localDataLoading && (user == null || user.id == shelf.owner),
            modifier = Modifier.widthIn(max = 92.dp), contentPadding = PaddingValues(horizontal = 12.dp),
            colors = ButtonDefaults.filledTonalButtonColors(containerColor = game.accent.copy(.1f), contentColor = game.accent)) {
            Text(if (user == null) "登录 BJM" else if (needsVerification) "验证登录" else "同步 BJM", Modifier.fitLabel())
        }
    }
    if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
    shelf.error?.let { message ->
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(message, Modifier.weight(1f), color = MaterialTheme.colorScheme.error, fontSize = 12.sp,
                maxLines = 3, overflow = TextOverflow.Ellipsis)
            TextButton(shelf::dismissError) { Text("关闭") }
        }
    }
    if (importing) AlertDialog(onDismissRequest = { importing = false }, title = { Text("导入 ${game.title} 成绩") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("选择 UTF-8 CSV 或 JSON。可用唯一曲名 title 代替 song_id。")
                Text(when (game) {
                    Game.DDR -> "song_id,style,difficulty,score,grade,clear,flare\n38572,SP,EXP,990000,AAA,PFC,EX"
                    Game.GTDR -> "song_id,style,difficulty,achievement,grade,clear,group\n0305,DRUM,MAS,95.25,SS,FC,OTHER"
                    else -> "song_id,difficulty,score,grade,clear\n1910,MXM,9900000,S,UC"
                }, fontFamily = FontFamily.Monospace, color = game.accent, fontSize = 12.sp)
                Text("也支持 BJM 原始成绩 JSON。解析时会联网读取公开曲目表，文件内容仅在本机处理。", color = Muted)
                Text("确认后会替换这款游戏的本地文件成绩。BJM 成绩单独保存。", color = Ink)
            }
        }, confirmButton = { Button({
            importing = false
            picker.launch(arrayOf("*/*"))
        }) { Text("选择文件") } }, dismissButton = { TextButton({ importing = false }) { Text("取消") } })
    shelf.preview?.let { snapshot ->
        val count = remember(snapshot) { snapshot.rows.distinctBy { it.key }.size }
        AlertDialog(onDismissRequest = shelf::dismissPreview, title = { Text("导入 $count 张谱面的成绩？") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    snapshot.rows.take(3).forEach { row ->
                        val part = if (game == Game.SDVX) "" else "${row.style.label} "
                        Text("$part${row.chart.label}  ·  ${row.chart.title}", color = Ink,
                            fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Row(Modifier.fitLabel(), verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            ScoreAndRank(row, 15.sp)
                            LampBadge(row, compact = true)
                            if (game == Game.DDR) FlareBadge(row)
                        }
                    }
                    Text(if (shelf.hasFile) "将替换原有 ${game.title} 文件成绩，BJM 成绩不受影响。"
                        else "导入后可在成绩页切换文件和 BJM。", color = Muted)
                }
            },
            confirmButton = { Button(shelf::confirm, enabled = !busy) { Text("确认导入") } },
            dismissButton = { TextButton(shelf::dismissPreview) { Text("取消") } })
    }
}

@Composable
internal fun NoScores(game: Game, shelf: ScoreShelf) {
    if (shelf.status != null || shelf.current != null) {
        Box(Modifier.fillMaxWidth().padding(top = 50.dp), contentAlignment = Alignment.Center) {
            CircularProgressIndicator(Modifier.size(28.dp))
        }
        return
    }
    Surface(Modifier.fillMaxWidth().padding(top = 18.dp), color = CardSurface, border = BorderStroke(1.dp, Outline),
        shape = MaterialTheme.shapes.large) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            val (title, rules) = game.scoreRules()
            Text(title, color = game.accent, fontWeight = FontWeight.Bold, fontSize = 20.sp)
            Text(rules, style = MaterialTheme.typography.bodyMedium, color = Ink)
            Text("在上方同步 BJM 或导入本地文件后，即可查看个人成绩。", style = MaterialTheme.typography.bodyMedium, color = Muted)
        }
    }
}

internal fun Game.scoreRules() = when (this) {
    Game.DDR -> "Flare Skill · Best 90" to "SP、DP 分别统计。CLASSIC、WHITE、GOLD 各取已通关的 30 张谱面，按官方等级和 Flare 灯计算。"
    Game.GTDR -> "GITADORA · Best 50" to "鼓和吉他系独立计算。HOT 和 OTHER 各取 25 首，吉他与贝斯同曲只计最高值。AUTO、删除曲与 CLASSIC 不计入。"
    else -> "VOLFORCE · Best 50" to "按各谱面的难度、分数、通关标记与评级计算单曲 VF，取最高的 50 张谱面相加。账号雷达和谱面雷达可在「雷达」页查看。"
}
