package com.harroyuz.bemanichartviewer.player

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.harroyuz.bemanichartviewer.ui.fitLabel
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.harroyuz.bemanichartviewer.data.Music
import com.harroyuz.bemanichartviewer.data.badge
import com.harroyuz.ddrchartviewer.ui.AutoScrollingText
import com.harroyuz.iidxchartviewer.ui.theme.Muted
import com.harroyuz.iidxchartviewer.ui.theme.Orange

@Composable
internal fun MusicButton(t: Transport, delay: Int = t.trim) {
    val cue = t.music
    val color = MaterialTheme.colorScheme.primary
    val text = when {
        t.enabled && !t.ready -> "取消"
        t.enabled -> "已开"
        t.failed -> "重试"
        cue == null -> "添加"
        else -> cue.badge
    }
    Box(Modifier.width(52.dp).height(40.dp).clip(MaterialTheme.shapes.medium)
        .background(color.copy(alpha = if (t.enabled) .12f else 0f))
        .semantics {
            contentDescription = if (cue == null) "添加音乐链接" else
                (if (t.enabled) "关闭音乐" else "开启音乐") + " · " + cue.label
        }
        .combinedClickable(onLongClickLabel = "选择音源", onLongClick = t::sourceDialog,
            onClick = { if (cue == null) t.sourceDialog() else t.toggleMusic(delay) }),
        contentAlignment = Alignment.Center) {
        Text("♫ $text", Modifier.fitLabel(), color = if (cue == null) Muted else color, fontSize = 12.sp, maxLines = 1,
            fontWeight = FontWeight.SemiBold)
    }
}

@Composable
internal fun MusicStatus(t: Transport, delay: Int = t.trim) {
    val cue = t.music ?: return
    if (!t.enabled && !t.failed) return
    if (t.enabled && cue is Music.Video) RecordingPanel(t, cue)
    Row(Modifier.fillMaxWidth().height(36.dp), verticalAlignment = Alignment.CenterVertically) {
        val source = if (cue is Music.CommunityTrack) "社区 #${cue.number}" else cue.label
        val detail = when {
            t.failed && cue is Music.Video -> "YouTube 暂无法播放，点换源"
            t.failed && cue is Music.Link -> "读取失败，请检查链接或文件格式"
            t.failed -> "暂不可用，可静音读谱"
            !t.ready -> when (t.percent) {
                100 -> "解码与校时中…"
                in 1..99 -> "$source  ${t.percent}% · " + if (t.playing) "就绪后同步" else "可先读谱"
                else -> if (t.alternate) "正在尝试其他版本 · $source" else "正在准备$source · " + if (t.playing) "就绪后同步" else "可先读谱"
            }
            cue is Music.Video -> "YouTube · " + if (t.confident) "起点 ${-t.originMs} ms" else "点偏移校时"
            cue is Music.Excerpt -> {
                val from = (cue.startMs + delay).coerceAtLeast(0) / 1000
                "试听  ${from / 60}:${(from % 60).toString().padStart(2, '0')} 起 · ${cue.lengthMs / 1000} 秒"
            }
            cue is Music.Ensemble -> "整曲三轨 · 非难度专属 · 无 BGM"
            cue is Music.Instrument -> "${cue.label} · 非难度专属 · 无 BGM"
            cue is Music.Link && cue.chartScope != null -> "本谱面自选 · 用户确认音频对应关系"
            cue is Music.Link && cue.backing -> "独立 BGM + 整曲 Key 音"
            t.chartScope != null -> "${cue.badge} · 未验证难度匹配"
            else -> "${cue.badge} · ${if (t.confident) "已对齐" else "建议微调"}  ${t.originMs} ms"
        }
        AutoScrollingText(detail, Modifier.weight(1f), color = if (t.failed || t.ready && !t.confident) Orange else Muted, fontSize = 11.sp)
        if (t.ready) {
            TextButton({ t.adjust(t.trim - 25) }, Modifier.width(34.dp).semantics { contentDescription = "音乐提前 25 毫秒" },
                contentPadding = PaddingValues(0.dp)) { Text("−", fontSize = 18.sp) }
            TextButton({ t.pause(); t.showTiming = true }, Modifier.semantics { contentDescription = "调整本曲偏移" },
                contentPadding = PaddingValues(0.dp)) {
                Text("${t.trim} ms", fontSize = 12.sp, color = MaterialTheme.colorScheme.primary)
            }
            TextButton({ t.adjust(t.trim + 25) }, Modifier.width(34.dp).semantics { contentDescription = "音乐延后 25 毫秒" },
                contentPadding = PaddingValues(0.dp)) { Text("+", fontSize = 18.sp) }
        }
        TextButton(t::sourceDialog, Modifier.width(48.dp), contentPadding = PaddingValues(0.dp)) {
            Text("换源", fontSize = 12.sp)
        }
    }
}

@Composable
internal fun MusicTiming(t: Transport, title: String, modeDelay: Int) {
    val cue = t.music ?: return
    var value by remember(cue) { mutableStateOf(t.trim.toString()) }
    val ms = value.toIntOrNull()?.takeIf { it in -10000..10000 }
    var videoOrigin by remember(cue) { mutableStateOf((-t.originMs).coerceAtLeast(0).toString()) }
    val validOrigin = videoOrigin.toIntOrNull()?.takeIf { it in 0..86_400_000 }
    val adjustable = cue is Music.CommunityTrack || cue is Music.Recording && cue.measuredStartMs == null || cue is Music.Link && !cue.backing
    fun close() { t.showTiming = false }
    AlertDialog(onDismissRequest = ::close, title = { Text("本曲校时") }, text = {
        Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("${t.songKey.substringBefore('-')} · ${cue.label}", color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
            Text(title, maxLines = 2, fontWeight = FontWeight.SemiBold)
            Text("音源起点  ${t.originMs} ms" + if (modeDelay == 0) "" else "  ·  模式延迟  $modeDelay ms",
                color = Muted, fontSize = 13.sp)
            if (cue is Music.Video) {
                OutlinedTextField(videoOrigin, { videoOrigin = it.trim().take(8) }, Modifier.fillMaxWidth(), singleLine = true,
                    label = { Text("录制中谱面 0 秒的位置（ms）") }, isError = validOrigin == null,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
                TextButton({ videoOrigin = t.videoMs().toString() }) { Text("将当前画面设为谱面起点") }
            }
            Milliseconds(value, { value = it }, "本曲微调")
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                listOf(-100, -10, 10, 100).forEach { step ->
                    TextButton({ value = ((ms ?: 0) + step).coerceIn(-10000, 10000).toString() },
                        contentPadding = PaddingValues(0.dp)) { Text(if (step > 0) "+$step" else step.toString()) }
                }
            }
            if (ms != null && cue !is Music.Video) Text("生效起点  ${t.originMs + modeDelay + ms} ms", fontWeight = FontWeight.Medium)
            Text("正值让音乐晚响。仅应用于本游戏的这首曲子和当前音源，各难度共用。",
                color = Muted, fontSize = 12.sp, lineHeight = 18.sp)
            Row {
                TextButton({ value = "0"; if (cue is Music.Video) videoOrigin = cue.skipMs.toString() }) { Text("恢复默认") }
                if (adjustable) TextButton({ close(); t.measureAgain() }) { Text("重新测算起点") }
            }
        }
    }, confirmButton = {
        TextButton({
            ms?.let(t::adjust)
            if (cue is Music.Video) validOrigin?.let(t::setVideoOrigin)
            close()
        }, enabled = ms != null && (cue !is Music.Video || validOrigin != null)) { Text("保存") }
    }, dismissButton = { TextButton(::close) { Text("取消") } })
}

@Composable
internal fun Milliseconds(value: String, change: (String) -> Unit, label: String) {
    OutlinedTextField(value, { change(it.trim().take(6)) }, Modifier.fillMaxWidth(), singleLine = true,
        label = { Text("$label（±10000 ms）") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        trailingIcon = {
            TextButton({ change(if (value.startsWith("-")) value.drop(1) else "-$value") },
                modifier = Modifier.semantics { contentDescription = "切换正负号" }) { Text("±", fontSize = 18.sp) }
        }, isError = value.toIntOrNull()?.let { it !in -10000..10000 } ?: true)
}
