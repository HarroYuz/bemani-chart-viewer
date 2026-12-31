package com.harroyuz.bemanichartviewer.player

import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.harroyuz.bemanichartviewer.data.AudioFiles
import com.harroyuz.bemanichartviewer.data.Music
import com.harroyuz.bemanichartviewer.data.VideoLinks
import com.harroyuz.bemanichartviewer.data.musicUrl
import com.harroyuz.iidxchartviewer.ui.theme.Muted
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
private fun SourceNote(text: String) {
    Text(text, color = Muted, fontSize = 12.sp, lineHeight = 18.sp)
}

@Composable
private fun SourceRow(t: Transport, source: Music) {
    val context = LocalContext.current
    val description = when (source) {
        is Music.CommunityTrack -> "ZIv #${source.number}"
        is Music.Video -> "在线校时"
        is Music.Recording -> "Smash Custom Music · ${source.seconds} 秒"
        is Music.Ensemble -> "鼓、吉他、贝斯 · 无伴奏"
        is Music.Instrument -> "单乐器 · 无伴奏"
        is Music.Excerpt -> "官网试听"
        is Music.Link -> when {
            source.chartScope != null -> "本谱面绑定 · 仅缓存音频"
            source.backing -> "独立 BGM + 当前乐器（整曲分轨）"
            source.url.startsWith("content:") -> "本地文件 · 仅缓存音频"
            else -> "HTTPS 音频"
        }
    }
    val activeLink = t.music as? Music.Link
    val selected = t.music == source || (source is Music.Link && activeLink != null && t.localOnly &&
        source.url == activeLink.url && source.chartScope == activeLink.chartScope)
    val colors = MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth().clip(MaterialTheme.shapes.medium)
        .background(if (selected) colors.primary.copy(alpha = .08f) else colors.surface)
        .clickable { t.select(source) }.padding(horizontal = 10.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically) {
        RadioButton(selected, null)
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                val title = when (source) {
                    is Music.Video -> "录制 · ${source.chart}"
                    is Music.Ensemble -> "整曲三轨"
                    else -> source.label
                }
                Text(title, Modifier.weight(1f, fill = false), fontWeight = FontWeight.SemiBold, fontSize = 14.sp,
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
                val status by produceState<String?>(null, source, t.ready, selected) {
                    value = if (source is Music.Video) null else withContext(Dispatchers.IO) {
                        val local = availableLocally(source) ||
                            (selected && t.localOnly && t.music?.let(::availableLocally) == true)
                        if (source is Music.Link && source.url.startsWith("content://") && !source.backing) {
                            when {
                                AudioFiles.bgm.has(source.url) -> "音频已缓存"
                                AudioFiles.buffered(source) -> "仅内存"
                                else -> "待导入"
                            }
                        } else if (local) "可离线" else null
                    }
                }
                if (status != null) Text("  ·  $status", color = colors.primary, fontSize = 11.sp)
            }
            Text(description, color = Muted, fontSize = 11.sp, lineHeight = 16.sp)
        }
        if (source is Music.Video) TextButton({ openPage(context, VideoLinks.watch(source)) },
            Modifier.width(42.dp).height(36.dp), contentPadding = PaddingValues(0.dp)) { Text("打开", fontSize = 12.sp) }
    }
}

@Composable
internal fun MusicSources(t: Transport) {
    val context = LocalContext.current
    val link = t.link
    val videos = (listOfNotNull(t.recording) + t.choices.filterIsInstance<Music.Video>()).distinctBy { it.id }
    val audio = listOfNotNull(t.chartLink) + t.choices.filterNot { it is Music.Video } + listOfNotNull(link)
    val currentInstrument = t.choices.filterIsInstance<Music.Instrument>().firstOrNull()
    val hasKeys = currentInstrument != null
    val stemCached by produceState(false, currentInstrument, t.ready) {
        value = withContext(Dispatchers.IO) {
            currentInstrument?.let { AudioFiles.keys?.available(it) } == true
        }
    }
    var tab by remember(t) { mutableIntStateOf(when {
        t.music is Music.Video -> 1
        t.music is Music.Link && t.failed && (t.music as Music.Link).chartScope == null ||
            audio.isEmpty() && t.chartScope == null -> 2
        else -> 0
    }) }
    var video by remember(t) { mutableStateOf(t.recording?.let(VideoLinks::watch).orEmpty()) }
    var document by remember(t) { mutableStateOf(link?.url?.takeIf { it.startsWith("content:") }?.let(Uri::parse)) }
    var url by remember(t) { mutableStateOf(link?.url?.takeIf { document == null }.orEmpty()) }
    var backing by remember(t) { mutableStateOf(link?.backing ?: false) }
    var offset by remember(t) { mutableStateOf((link?.adjustmentMs ?: 0).toString()) }
    val chooser = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri?.scheme == "content") {
            document = uri
            url = ""
        }
    }
    val chartChooser = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri?.scheme == "content") t.saveChartLink(uri)
    }
    val selected = document
    val filename by produceState<String?>(null, selected) {
        value = selected?.let { uri ->
            withContext(Dispatchers.IO) {
                runCatching {
                    context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use {
                        if (it.moveToFirst()) it.getString(0) else null
                    }
                }.getOrNull()
            }
        }
    }
    val parsedClip = VideoLinks.parse(if (tab == 1) video else url)
    val bgmCached by produceState(false, selected, url) {
        value = selected != null || withContext(Dispatchers.IO) {
            musicUrl(url)?.let { key ->
                AudioFiles.bgm.has(key) || AudioFiles.buffered(Music.Link(key, false))
            } == true
        }
    }
    val canCombine = stemCached && bgmCached
    val validAudio = (selected != null || musicUrl(url) != null) &&
        offset.toIntOrNull()?.let { it in -10000..10000 } == true &&
        (!backing || !hasKeys || canCombine)
    val color = MaterialTheme.colorScheme.primary
    fun close() { t.showSources = false }
    AlertDialog(onDismissRequest = ::close, title = {
        Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Text("音乐来源", fontSize = 20.sp, fontWeight = FontWeight.Bold)
            Text(t.title, fontSize = 13.sp, lineHeight = 18.sp, color = Muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Row(Modifier.fillMaxWidth().padding(top = 6.dp).clip(MaterialTheme.shapes.medium)
                .background(color.copy(alpha = .07f)).padding(3.dp)) {
                listOf("音频", "YouTube", "自选").forEachIndexed { i, name ->
                    Box(Modifier.weight(1f).height(38.dp).clip(MaterialTheme.shapes.small)
                        .background(if (tab == i) MaterialTheme.colorScheme.surface else androidx.compose.ui.graphics.Color.Transparent)
                        .clickable { tab = i }, contentAlignment = Alignment.Center) {
                        Text(name, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = if (tab == i) color else Muted)
                    }
                }
            }
        }
    }, text = {
        key(tab) {
            Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(9.dp)) {
                when (tab) {
                    0 -> {
                        if (t.chartScope != null) {
                            SourceNote("整曲不区分难度；可绑定匹配谱面的本地音频或录屏。")
                            OutlinedButton({ chartChooser.launch(arrayOf("audio/*", "video/*")) },
                                Modifier.fillMaxWidth()) {
                                Text(if (t.chartLink == null) "绑定本谱面音频/录屏" else "更换本谱面音频/录屏",
                                    fontSize = 13.sp)
                            }
                            if (t.chartLink != null) TextButton(t::removeChartLink) { Text("移除本谱面绑定") }
                        }
                        if (audio.isEmpty()) SourceNote("暂无音源，可导入本地文件。")
                        audio.forEach { SourceRow(t, it) }
                        if (audio.any { it is Music.CommunityTrack }) {
                            SourceNote("社区音源可能有不同剪辑。")
                        }
                    }
                    1 -> {
                        SourceNote("YouTube 仅用于在线校时，不缓存。")
                        videos.forEach { SourceRow(t, it) }
                        OutlinedButton({
                            val game = when (val name = t.songKey.substringBefore('-')) {
                                "GTDR" -> "GITADORA"
                                "IIDX" -> "beatmania IIDX"
                                "SDVX" -> "SOUND VOLTEX"
                                else -> name
                            }
                            openPage(context, "https://www.youtube.com/results?search_query=" + Uri.encode("$game ${t.title} 譜面"))
                        }, Modifier.fillMaxWidth()) { Text("在 YouTube 搜索本曲", fontSize = 13.sp) }
                        OutlinedTextField(video, { video = it.trim() }, Modifier.fillMaxWidth(), singleLine = true,
                            label = { Text("YouTube 分享链接") }, placeholder = { Text("https://youtu.be/…?t=12") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                            isError = video.isNotBlank() && parsedClip == null)
                        if (t.recording != null) TextButton(t::removeVideo) { Text("移除自选录制") }
                    }
                    else -> {
                        SourceNote("导入有权使用的音频或录屏，仅加密缓存音频。")
                        if (t.chartScope != null) SourceNote("此处用于整曲，本难度绑定请到音频页。")
                        OutlinedButton({ chooser.launch(arrayOf("audio/*", "video/*")) }, Modifier.fillMaxWidth()) {
                            Text(if (selected == null) "选择音频或录屏" else "更换文件", fontSize = 14.sp)
                        }
                        if (selected != null) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(filename ?: "已选择文件", Modifier.weight(1f), maxLines = 2, overflow = TextOverflow.Ellipsis)
                                TextButton({ document = null }) { Text("改用链接") }
                            }
                        } else {
                            OutlinedTextField(url, { url = it.trim() }, Modifier.fillMaxWidth(), singleLine = true,
                                label = { Text("HTTPS 直链或 ZIv 单曲页") }, placeholder = { Text("https://…/song.mp3") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                                isError = url.isNotBlank() && musicUrl(url) == null && parsedClip == null)
                        }
                        if (parsedClip != null) {
                            SourceNote("YouTube 仅在线校时。")
                        } else {
                            if (hasKeys) {
                                Row(Modifier.fillMaxWidth().clickable { backing = false }, verticalAlignment = Alignment.CenterVertically) {
                                    RadioButton(!backing, onClick = null)
                                    Spacer(Modifier.width(8.dp))
                                    Text("仅 BGM / 已混音音频（不叠加）", fontSize = 13.sp)
                                }
                                Row(Modifier.fillMaxWidth().clickable(enabled = canCombine) { backing = true },
                                    verticalAlignment = Alignment.CenterVertically) {
                                    RadioButton(backing, onClick = null, enabled = canCombine)
                                    Spacer(Modifier.width(8.dp))
                                    Text("BGM + ${currentInstrument?.style?.label ?: "当前乐器"}（仅该乐器）", fontSize = 13.sp)
                                }
                                if (!stemCached) SourceNote("当前乐器分轨未缓存，仅 BGM 可用。")
                                else if (!bgmCached) SourceNote("叠加仅支持本地文件或已缓存 BGM。")
                            }
                            SourceNote(if (backing) "请使用不含当前乐器声的独立 BGM。"
                                else "自动对齐；正值延后。")
                            Milliseconds(offset, { offset = it }, if (backing) "伴奏相对偏移" else "额外偏移")
                        }
                        if (link != null) TextButton(t::removeLink) { Text("移除已保存的自选音源") }
                    }
                }
            }
        }
    }, confirmButton = {
        if (tab != 0) TextButton({
            if (parsedClip != null) t.saveVideo(if (tab == 1) video else url)
            else t.saveLink(url, backing, offset.toInt(), selected)
        }, enabled = parsedClip != null || tab == 2 && validAudio) { Text(if (parsedClip != null) "打开校时" else "保存并选用") }
        else TextButton(::close) { Text("关闭") }
    }, dismissButton = {
        if (tab != 0) TextButton(::close) { Text("关闭") }
    })
}
