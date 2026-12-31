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
        is Music.CommunityTrack -> "ZIv #${source.number} · 按需获取音频"
        is Music.Video -> "${source.id} · 在线播放"
        is Music.Recording -> "Smash Custom Music · ${source.seconds} 秒"
        is Music.Ensemble -> "GD Data · 整曲三轨，无伴奏；非难度专属"
        is Music.Instrument -> "GD Data · 当前乐器整曲分轨；非难度专属"
        is Music.Excerpt -> "BEMANI Fan Site · 自动定位试听片段"
        is Music.Link -> when {
            source.chartScope != null -> "仅在本乐器/难度使用 · 对应关系由用户确认"
            source.url.startsWith("content:") -> "已选的整曲本地文件"
            else -> "已保存的 HTTPS 直链"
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
                val title = if (source is Music.Video) "录制 · ${source.chart}" else source.label
                Text(title, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, maxLines = 1)
                val local by produceState(false, source) {
                    if (source !is Music.Video) value = withContext(Dispatchers.IO) {
                        availableLocally(source) || (selected && t.localOnly && t.music?.let(::availableLocally) == true)
                    }
                }
                val status = when {
                    local -> "已缓存"
                    RecentWave.has(source) || AudioFiles.buffered(source) -> "内存已缓存"
                    else -> null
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
    val hasKeys = audio.any { it is Music.Instrument }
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
    val validAudio = (selected != null || musicUrl(url) != null) &&
        offset.toIntOrNull()?.let { it in -10000..10000 } == true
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
                            SourceNote("GTDR 整曲分轨不区分谱面难度，低难度可能听见额外鼓点或吉他声。默认不自动播放整曲；手动换源仅保存为本谱面的选择。")
                            SourceNote("如有对应难度的本地音频或录屏，请确认它与当前谱面匹配再绑定。应用不会自动删减整曲中的音符。")
                            OutlinedButton({ chartChooser.launch(arrayOf("audio/*", "video/*")) },
                                Modifier.fillMaxWidth()) {
                                Text(if (t.chartLink == null) "绑定本谱面音频（本地）" else "更换本谱面音频（本地）",
                                    fontSize = 13.sp)
                            }
                            if (t.chartLink != null) TextButton(t::removeChartLink) { Text("移除本谱面绑定") }
                        }
                        if (audio.isEmpty()) SourceNote("暂未收录独立音频，可搜索玩家录制，或在自选中添加文件和链接。")
                        audio.forEach { SourceRow(t, it) }
                        if (audio.any { it is Music.CommunityTrack }) {
                            SourceNote("社区音源按曲名与曲师匹配，可能有不同剪辑。加载失败会尝试其他候选，播放后可点偏移校时。")
                        }
                    }
                    1 -> {
                        SourceNote("通过 YouTube 播放器联动读谱，不离线缓存。可用带时间的分享链接跳过片头。")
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
                        SourceNote("使用有权播放的音频或录屏。支持 MP3、Ogg、含 AAC 音轨的 MP4 等，只缓存音频。")
                        if (t.chartScope != null) SourceNote("此处保存的自选音源用于整曲；如需独立绑定本难度，请在“音频”页选本地文件。")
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
                            SourceNote("此链接将通过 YouTube 播放器打开，不缓存。")
                        } else {
                            if (hasKeys) {
                                Row(Modifier.fillMaxWidth().clickable { backing = !backing }, verticalAlignment = Alignment.CenterVertically) {
                                    Checkbox(backing, null)
                                    Spacer(Modifier.width(8.dp))
                                    Text("独立 BGM，与 Key 音合奏", fontSize = 13.sp)
                                }
                            }
                            SourceNote(if (backing) "按 DTX 伴奏起点播放。若已有乐器声请关闭合奏。"
                                else "按谱面与音频节奏自动对齐。正值让音乐晚响。")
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
        }, enabled = parsedClip != null || tab == 2 && validAudio) { Text("保存并选用") }
        else TextButton(::close) { Text("关闭") }
    }, dismissButton = {
        if (tab != 0) TextButton(::close) { Text("关闭") }
    })
}
