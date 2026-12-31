package com.harroyuz.bemanichartviewer.player

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import com.harroyuz.bemanichartviewer.data.AudioFiles
import com.harroyuz.bemanichartviewer.data.Music
import com.harroyuz.ddrchartviewer.ui.AutoScrollingText
import com.harroyuz.iidxchartviewer.ui.theme.Muted
import com.harroyuz.iidxchartviewer.ui.theme.Orange

internal val MusicControlRowHeight = 40.dp

/** A permanent row, even if no source is selected, while loading, or in silent preview. */
@Composable
internal fun MusicStatus(t: Transport, delay: Int = t.trim, onExitPreview: () -> Unit = {}) {
    val cue = t.music
    val color = MaterialTheme.colorScheme.primary
    val canVideoCalibrate = t.videoCalibrationAvailable
    fun act(block: () -> Unit) {
        if (t.previewing) {
            // Source/timing actions leave silent preview first, so the prior chart position
            // is restored and audio never starts under the settings panel.
            onExitPreview()
            t.preview(false)
        }
        block()
    }
    val source = when (cue) {
        null -> "选择音源"
        is Music.CommunityTrack -> "社区 #${cue.number}"
        else -> cue.label
    }
    val status = when {
        cue == null -> ""
        cue is Music.Video -> " · 视频校时"
        t.previewing -> " · 静音预览"
        t.failed && cue is Music.Link && cue.backing &&
            cue.backingKeys()?.let { AudioFiles.keys?.available(it) } != true -> " · 分轨未缓存"
        t.failed -> " · 音源不可用"
        !t.enabled -> " · 已关闭"
        !t.ready -> when (t.percent) {
            100 -> " · 校时中"
            in 1..99 -> " · ${t.percent}%"
            else -> " · 加载中"
        }
        cue is Music.Excerpt -> " · ${cue.lengthMs / 1000}秒"
        cue is Music.Ensemble || cue is Music.Instrument -> " · 无伴奏"
        cue is Music.Link && cue.bandAccompaniment && !cue.backing -> " · 分轨不可用"
        t.confident -> " · 已对齐"
        else -> " · 待微调"
    }
    Row(Modifier.fillMaxWidth().height(MusicControlRowHeight), verticalAlignment = Alignment.CenterVertically) {
        // The selected source is itself the chooser entry, with an affordance and one
        // scrolling text line; no duplicate '换源' control takes up space on the right.
        Row(Modifier.weight(1f).fillMaxHeight().clip(MaterialTheme.shapes.small)
            .clickable { act(t::sourceDialog) }
            .padding(end = 4.dp)
            .semantics { contentDescription = "选择音源：$source$status" },
            verticalAlignment = Alignment.CenterVertically) {
            AutoScrollingText("$source$status", Modifier.weight(1f),
                color = if (t.failed || t.ready && !t.confident) Orange else color, fontSize = 11.sp)
            Text("⌄", color = color, fontSize = 14.sp, fontWeight = FontWeight.Bold)
        }

        if (cue !is Music.Video) {
            val label = when {
                cue == null -> "♫ 未选"
                t.enabled && !t.ready -> "♫ 取消"
                t.enabled -> "♫ 关闭"
                t.failed -> "♫ 重试"
                else -> "♫ 开启"
            }
            Box(Modifier.width(54.dp).fillMaxHeight().clip(MaterialTheme.shapes.small)
                .background(color.copy(alpha = if (t.enabled) .12f else 0f))
                .clickable(enabled = cue != null) { act { t.toggleMusic(delay) } }
                .semantics { contentDescription = if (t.enabled) "关闭音乐" else "开启音乐" },
                contentAlignment = Alignment.Center) {
                Text(label, Modifier.fitLabel(), color = if (cue == null) Muted else color,
                    fontSize = 12.sp, maxLines = 1, softWrap = false, fontWeight = FontWeight.SemiBold)
            }
            TextButton(
                { act { t.pause(); t.showTiming = true } },
                modifier = Modifier.width(60.dp).semantics { contentDescription = "调整本曲偏移" },
                enabled = cue != null && t.ready, contentPadding = PaddingValues(0.dp),
            ) {
                Text("${t.trim} ms", Modifier.fitLabel(), fontSize = 12.sp, maxLines = 1, softWrap = false)
            }
        }
        if (canVideoCalibrate) TextButton(
            { act(t::openVideoCalibration) }, Modifier.width(68.dp),
            contentPadding = PaddingValues(0.dp),
        ) { Text("视频校时", Modifier.fitLabel(), fontSize = 12.sp, maxLines = 1, softWrap = false) }
    }
}

@Composable
internal fun MusicTiming(t: Transport, title: String, modeDelay: Int) {
    val cue = t.music ?: return
    var value by remember(cue) { mutableStateOf(t.trim.toString()) }
    val ms = value.toIntOrNull()?.takeIf { it in -10000..10000 }
    val adjustable = cue is Music.CommunityTrack || cue is Music.Recording && cue.measuredStartMs == null || cue is Music.Link && !cue.backing
    fun close() { t.showTiming = false }
    AlertDialog(onDismissRequest = ::close, title = { Text("本曲校时") }, text = {
        Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("${t.songKey.substringBefore('-')} · ${cue.label}", color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
            Text(title, maxLines = 2, fontWeight = FontWeight.SemiBold)
            Text("音源起点  ${t.originMs} ms" + if (modeDelay == 0) "" else "  ·  模式延迟  $modeDelay ms",
                color = Muted, fontSize = 13.sp)
            Milliseconds(value, { value = it }, "本曲微调")
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                listOf(-100, -25, -10, 10, 25, 100).forEach { step ->
                    TextButton({ value = ((ms ?: 0) + step).coerceIn(-10000, 10000).toString() },
                        modifier = Modifier.width(40.dp), contentPadding = PaddingValues(0.dp)) { Text(if (step > 0) "+$step" else step.toString()) }
                }
            }
            if (ms != null) Text("生效起点  ${t.originMs + modeDelay + ms} ms", fontWeight = FontWeight.Medium)
            Text(if (cue is Music.Link && cue.chartScope != null) "正值延后 · 仅本谱面"
                else "正值延后 · 本曲各难度共用",
                color = Muted, fontSize = 12.sp, lineHeight = 18.sp)
            Row {
                TextButton({ value = "0" }) { Text("恢复默认") }
                if (adjustable) TextButton({ close(); t.measureAgain() }) { Text("重新测算起点") }
            }
        }
    }, confirmButton = {
        TextButton({
            ms?.let(t::adjust)
            close()
        }, enabled = ms != null) { Text("保存") }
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
