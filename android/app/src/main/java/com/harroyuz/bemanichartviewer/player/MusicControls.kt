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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.harroyuz.bemanichartviewer.data.AudioFiles
import com.harroyuz.bemanichartviewer.data.Music
import com.harroyuz.bemanichartviewer.data.musicUrl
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
        Text("♫ $text", color = if (cue == null) Muted else color, fontSize = 12.sp, maxLines = 1,
            fontWeight = FontWeight.SemiBold)
    }
}

@Composable
internal fun MusicStatus(t: Transport, delay: Int = t.trim) {
    val cue = t.music ?: return
    if (!t.enabled && !t.failed) return
    Row(Modifier.fillMaxWidth().height(36.dp), verticalAlignment = Alignment.CenterVertically) {
        val detail = when {
            t.failed -> "暂不可用，可静音读谱"
            !t.ready -> when (t.percent) {
                100 -> "解码与校时中…"
                in 1..99 -> "${cue.label}  ${t.percent}% · " + if (t.playing) "就绪后同步" else "可先读谱"
                else -> "正在准备${cue.label} · " + if (t.playing) "就绪后同步" else "可先读谱"
            }
            cue is Music.Excerpt -> {
                val from = (cue.startMs + delay).coerceAtLeast(0) / 1000
                "试听  ${from / 60}:${(from % 60).toString().padStart(2, '0')} 起 · ${cue.lengthMs / 1000} 秒"
            }
            cue is Music.Ensemble -> "三轨合奏 · 无 BGM"
            cue is Music.Instrument -> "${cue.label} · 无 BGM"
            cue is Music.Link && cue.backing -> "独立 BGM + Key 音"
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
    val adjustable = cue is Music.Recording && cue.measuredStartMs == null || cue is Music.Link && !cue.backing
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
                listOf(-100, -10, 10, 100).forEach { step ->
                    TextButton({ value = ((ms ?: 0) + step).coerceIn(-10000, 10000).toString() },
                        contentPadding = PaddingValues(0.dp)) { Text(if (step > 0) "+$step" else step.toString()) }
                }
            }
            if (ms != null) Text("生效起点  ${t.originMs + modeDelay + ms} ms", fontWeight = FontWeight.Medium)
            Text("正值让音乐晚响。仅应用于本游戏的这首曲子和当前音源，各难度共用。",
                color = Muted, fontSize = 12.sp, lineHeight = 18.sp)
            Row {
                TextButton({ value = "0" }) { Text("恢复默认") }
                if (adjustable) TextButton({ close(); t.measureAgain() }) { Text("重新测算起点") }
            }
        }
    }, confirmButton = {
        TextButton({ ms?.let(t::adjust); close() }, enabled = ms != null) { Text("保存") }
    }, dismissButton = { TextButton(::close) { Text("取消") } })
}

@Composable
private fun Milliseconds(value: String, change: (String) -> Unit, label: String) {
    OutlinedTextField(value, { change(it.trim().take(6)) }, Modifier.fillMaxWidth(), singleLine = true,
        label = { Text("$label（±10000 ms）") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        trailingIcon = {
            TextButton({ change(if (value.startsWith("-")) value.drop(1) else "-$value") },
                modifier = Modifier.semantics { contentDescription = "切换正负号" }) { Text("±", fontSize = 18.sp) }
        }, isError = value.toIntOrNull()?.let { it !in -10000..10000 } ?: true)
}

@Composable
internal fun MusicSources(t: Transport) {
    val link = t.link
    var url by remember { mutableStateOf(link?.url.orEmpty()) }
    val hasKeys = t.choices.any { it is Music.Instrument }
    var backing by remember { mutableStateOf(link?.backing ?: false) }
    var offset by remember { mutableStateOf((link?.adjustmentMs ?: 0).toString()) }
    val valid = musicUrl(url) != null && offset.toIntOrNull()?.let { it in -10000..10000 } == true
    AlertDialog(onDismissRequest = { t.showSources = false }, title = { Text("音乐来源") }, text = {
        Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            (t.choices + listOfNotNull(link)).forEach { source ->
                val subtitle = when (source) {
                    is Music.Recording -> "Smash Custom Music · ${source.seconds} 秒 · 自动校时"
                    is Music.Ensemble -> "GD Data · 鼓、吉他、贝斯，不含伴奏"
                    is Music.Instrument -> "GD Data · 仅当前乐器 Key 音"
                    is Music.Excerpt -> "BEMANI Fan Site · 自动定位到试听片段"
                    is Music.Link -> "已保存的 HTTPS 链接"
                }
                Row(Modifier.fillMaxWidth().clip(MaterialTheme.shapes.small).clickable { t.select(source) }
                    .padding(vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                    RadioButton(t.music == source, null)
                    Spacer(Modifier.width(12.dp))
                    Column {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(source.label, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                            val local by produceState(false, source) {
                                value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                                    AudioFiles.keys?.available(source) == true || AudioFiles.url(source)?.let { AudioFiles.bgm.has(it) } == true
                                }
                            }
                            val status = when {
                                local -> "已缓存"
                                RecentWave.has(source) || AudioFiles.buffered(source) -> "内存已缓存"
                                else -> null
                            }
                            if (status != null) Text("  ·  $status", color = MaterialTheme.colorScheme.primary, fontSize = 11.sp)
                        }
                        Text(subtitle, color = Muted, fontSize = 11.sp, lineHeight = 15.sp)
                    }
                }
            }
            if (t.choices.isNotEmpty()) HorizontalDivider()
            Text("为本曲添加音源", fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
            Text("请使用有权播放的 HTTPS 音频直链。音乐按需缓存，收藏曲目的 BGM 单独保留。可在设置中清理。", color = Muted, fontSize = 12.sp, lineHeight = 18.sp)
            OutlinedTextField(url, { url = it.trim() }, Modifier.fillMaxWidth(), singleLine = true,
                label = { Text("音频网址") }, placeholder = { Text("https://…/song.mp3") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                isError = url.isNotEmpty() && musicUrl(url) == null)
            if (hasKeys) {
                Row(Modifier.fillMaxWidth().clickable { backing = !backing }, verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(backing, null)
                    Spacer(Modifier.width(8.dp))
                    Text("独立 BGM，与 Key 音合奏", fontSize = 13.sp)
                }
            }
            Text(if (backing) "以 DTX 的伴奏起点为准，已混好乐器的歌曲请关闭此项。" else "按谱面音符与歌曲节奏自动对齐。正值让音乐晚响。",
                color = Muted, fontSize = 12.sp, lineHeight = 17.sp)
            Milliseconds(offset, { offset = it }, if (backing) "伴奏相对偏移" else "额外偏移")
            if (link != null) TextButton(t::removeLink) { Text("移除已保存的链接") }
        }
    }, confirmButton = {
        TextButton({ t.saveLink(url, backing, offset.toInt()) }, enabled = valid) { Text("保存并选用") }
    }, dismissButton = { TextButton({ t.showSources = false }) { Text("关闭") } })
}
