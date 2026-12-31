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
import com.harroyuz.bemanichartviewer.data.SongPages
import com.harroyuz.bemanichartviewer.data.isMix
import com.harroyuz.bemanichartviewer.ui.fitLabel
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
            source.backing -> "独立伴奏 · ${if (source.ensembleBacking) "整曲三轨" else "当前乐器"}"
            source.url.startsWith("content:") -> "本地文件 · 仅缓存音频"
            else -> "HTTPS 音频"
        }
    }
    val activeLink = t.music as? Music.Link
    val selected = t.music == source || (source is Music.Link && activeLink != null && t.localOnly &&
        source.url == activeLink.url && source.chartScope == activeLink.chartScope &&
        source.bandAccompaniment == activeLink.bandAccompaniment)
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
private fun BandSources(t: Transport) {
    val current = t.choices.filterIsInstance<Music.Instrument>().firstOrNull() ?: return
    val ensemble = t.choices.filterIsInstance<Music.Ensemble>().firstOrNull()
    var useEnsemble by remember(t) { mutableStateOf(t.bandEnsemble && ensemble != null) }
    var addBacking by remember(t) { mutableStateOf(t.bandAccompaniment) }
    var backingUrl by remember(t) { mutableStateOf(t.bandUrl.orEmpty()) }
    var document by remember(t) {
        mutableStateOf(t.bandUrl?.takeIf { it.startsWith("content://") }?.let(Uri::parse))
    }
    var checked by remember(t) { mutableStateOf(t.bandAccompaniment && t.bandUrl != null) }
    var offset by remember(t) { mutableStateOf(t.bandOffset.toString()) }
    val context = LocalContext.current
    val options = remember(t, t.link, t.bandUrl, t.bandHistory) {
        (t.choices.filterIsInstance<Music.CommunityTrack>().map { it.url to "社区音源 #${it.number}" } +
            listOfNotNull(t.link?.url?.let { it to "已保存的自选音频" },
                t.bandUrl?.takeUnless { it.startsWith("content://") }?.let { it to "已保存的伴奏" }) +
            t.bandHistory.sorted().map { it to "已导入伴奏" })
            .distinctBy { it.first }
    }
    val titles by produceState(emptyMap<String, String>(), options) {
        value = withContext(Dispatchers.IO) {
            options.filter { it.first.startsWith("content://") }.mapNotNull { (url, _) ->
                runCatching { context.contentResolver.query(Uri.parse(url), arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                    ?.use { if (it.moveToFirst()) it.getString(0) else null } }.getOrNull()?.let { url to it }
            }.toMap()
        }
    }
    val available by produceState(emptySet<String>(), options, t.ready) {
        value = withContext(Dispatchers.IO) {
            options.mapNotNull { (url, _) ->
                url.takeIf { it.startsWith("content://") || AudioFiles.bgm.has(it) ||
                    AudioFiles.buffered(Music.Link(it, false)) }
            }.toSet()
        }
    }
    val stem = if (useEnsemble) ensemble else current
    val keysAvailable by produceState(false, stem, t.ready) {
        value = withContext(Dispatchers.IO) { stem?.let { AudioFiles.keys?.available(it) } == true }
    }
    val chooser = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri?.scheme == "content") {
            document = uri
            backingUrl = uri.toString()
            checked = false
        }
    }
    Text("乐器分轨", fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
    Row(Modifier.fillMaxWidth().clickable { if (useEnsemble) checked = false; useEnsemble = false }, verticalAlignment = Alignment.CenterVertically) {
        RadioButton(!useEnsemble, onClick = null)
        Spacer(Modifier.width(8.dp))
        Text("仅${current.style.label}", fontSize = 13.sp)
    }
    Row(Modifier.fillMaxWidth().clickable(enabled = ensemble != null) { if (!useEnsemble) checked = false; useEnsemble = true },
        verticalAlignment = Alignment.CenterVertically) {
        RadioButton(useEnsemble, onClick = null, enabled = ensemble != null)
        Spacer(Modifier.width(8.dp))
        Text("鼓、吉他、贝斯三轨", fontSize = 13.sp)
    }
    if (!keysAvailable) SourceNote("选定分轨未缓存，暂不可叠加。")
    HorizontalDivider()
    Row(Modifier.fillMaxWidth().clickable { addBacking = !addBacking }, verticalAlignment = Alignment.CenterVertically) {
        Checkbox(addBacking, onCheckedChange = null)
        Spacer(Modifier.width(8.dp))
        Text("添加伴奏", fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
    }
    if (addBacking) {
        for ((url, name) in options) {
            Row(Modifier.fillMaxWidth().clickable(enabled = url in available) {
                if (backingUrl != url) checked = false
                backingUrl = url
                document = url.takeIf { it.startsWith("content://") }?.let(Uri::parse)
            }, verticalAlignment = Alignment.CenterVertically) {
                RadioButton(backingUrl == url, onClick = null, enabled = url in available)
                Spacer(Modifier.width(8.dp))
                Text((titles[url] ?: name) + if (url in available) "" else " · 未缓存", fontSize = 13.sp)
            }
        }
        OutlinedButton({ chooser.launch(arrayOf("audio/*", "video/*")) }, Modifier.fillMaxWidth()) {
            Text(if (document == null) "选择本地伴奏" else "更换本地伴奏", fontSize = 13.sp)
        }
        if (document != null) SourceNote("已选择本地文件")
        Row(Modifier.fillMaxWidth().clickable { checked = !checked }, verticalAlignment = Alignment.CenterVertically) {
            Checkbox(checked, onCheckedChange = null)
            Spacer(Modifier.width(8.dp))
            Text("确认是独立伴奏，不含鼓、吉他、贝斯分轨", fontSize = 12.sp)
        }
        Milliseconds(offset, { offset = it }, "伴奏相对偏移")
    }
    val validBacking = backingUrl.isNotBlank() && (document != null || backingUrl in available) && checked
    Button(onClick = { t.saveBandMix(useEnsemble, addBacking, backingUrl.takeIf { it.isNotBlank() },
        offset.toIntOrNull() ?: 0, document) }, enabled = keysAvailable &&
        (!addBacking || validBacking && offset.toIntOrNull()?.let { it in -10000..10000 } == true),
        modifier = Modifier.fillMaxWidth()) { Text("应用分轨设置") }
    HorizontalDivider()
    Text("独立音源（不叠加）", fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
}

private enum class SourceTab(val label: String) {
    AUDIO("音频"), VIDEO("YouTube"), FIND("找歌"), CUSTOM("自选")
}

@Composable
private fun FindSong(t: Transport, search: SongPages.Search, chooseFile: () -> Unit) {
    val context = LocalContext.current
    val pages = remember(t) { SongPages.get(t.songKey) }
    val color = MaterialTheme.colorScheme.primary
    if (t.artist.isNotBlank()) SourceNote(t.artist)
    if (pages.isNotEmpty()) {
        Text("相关页面", fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
        Column(Modifier.fillMaxWidth().clip(MaterialTheme.shapes.medium).background(color.copy(alpha = .06f))) {
            pages.forEach { page ->
                Row(Modifier.fillMaxWidth().clickable { openPage(context, page.url) }.padding(horizontal = 12.dp)
                    .heightIn(min = 44.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(page.label, Modifier.weight(1f).fitLabel(), color = color,
                        fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                    Text("↗", color = color)
                }
            }
        }
        SourceNote("需到原站查看，版本与地区可能不同。外部页面不联动谱面。")
    } else SourceNote("还没找到对应的发行页。可按本曲信息搜索，或直接选择自己的音频。")
    Text("搜索本曲", fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        listOf("B 站" to search.bilibili(), "网易云" to search.netease(), "网页" to search.web()).forEach { (name, url) ->
            OutlinedButton({ openPage(context, url) }, Modifier.weight(1f), contentPadding = PaddingValues(horizontal = 4.dp)) {
                Text(name, Modifier.fitLabel(), fontSize = 13.sp)
            }
        }
    }
    FilledTonalButton(chooseFile, Modifier.fillMaxWidth()) { Text("导入自己的音频或录屏", Modifier.fitLabel()) }
}

@Composable
internal fun MusicSources(t: Transport) {
    val context = LocalContext.current
    val link = t.link
    val videos = (listOfNotNull(t.recording) + t.choices.filterIsInstance<Music.Video>()).distinctBy { it.id }
    val audio = listOfNotNull(t.chartLink) + t.choices.filterNot { it is Music.Video } + listOfNotNull(link)
    val hasKeys = t.choices.any { it is Music.Instrument }
    val search = remember(t) { SongPages.Search(t.songKey, t.title, t.artist) }
    val hasMix = audio.any { it.isMix || it is Music.Link && !it.backing }
    var tab by remember(t) { mutableStateOf(when {
        t.openSongSearch -> SourceTab.FIND
        t.music is Music.Video -> SourceTab.VIDEO
        t.failed && t.music == link && link != null -> SourceTab.CUSTOM
        t.failed && t.music !is Music.Link -> SourceTab.FIND
        audio.isEmpty() && t.chartScope == null -> SourceTab.FIND
        else -> SourceTab.AUDIO
    }) }
    var video by remember(t) { mutableStateOf(t.recording?.let(VideoLinks::watch).orEmpty()) }
    var document by remember(t) { mutableStateOf(link?.url?.takeIf { it.startsWith("content:") }?.let(Uri::parse)) }
    var url by remember(t) { mutableStateOf(link?.url?.takeIf { document == null }.orEmpty()) }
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
    val parsedClip = VideoLinks.parse(if (tab == SourceTab.VIDEO) video else url)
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
                SourceTab.entries.forEach { i ->
                    Box(Modifier.weight(if (i == SourceTab.VIDEO) 1.45f else 1f).height(40.dp).clip(MaterialTheme.shapes.small)
                        .background(if (tab == i) MaterialTheme.colorScheme.surface else androidx.compose.ui.graphics.Color.Transparent)
                        .clickable { tab = i }, contentAlignment = Alignment.Center) {
                        Text(i.label, Modifier.padding(horizontal = 3.dp).fitLabel(), fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = if (tab == i) color else Muted)
                    }
                }
            }
        }
    }, text = {
        key(tab) {
            Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(9.dp)) {
                when (tab) {
                    SourceTab.AUDIO -> {
                        if (!hasMix) {
                            SourceNote(if (hasKeys) "分轨不含伴奏。可添加独立伴奏，或查找并导入整曲。"
                                else "暂无整曲混音，可查找原曲或导入自己的文件。")
                            OutlinedButton({ tab = SourceTab.FIND }, Modifier.fillMaxWidth()) { Text("查找本曲") }
                        }
                        if (t.chartScope != null) {
                            SourceNote("整曲不区分难度；可绑定匹配谱面的本地音频或录屏。")
                            OutlinedButton({ chartChooser.launch(arrayOf("audio/*", "video/*")) },
                                Modifier.fillMaxWidth()) {
                                Text(if (t.chartLink == null) "绑定本谱面音频/录屏" else "更换本谱面音频/录屏",
                                    fontSize = 13.sp)
                            }
                            if (t.chartLink != null) TextButton(t::removeChartLink) { Text("移除本谱面绑定") }
                        }
                        if (hasKeys) BandSources(t)
                        audio.filterNot { hasKeys && (it is Music.Instrument || it is Music.Ensemble) }
                            .forEach { SourceRow(t, it) }
                        if (audio.any { it is Music.CommunityTrack }) {
                            SourceNote("社区音源可能有不同剪辑。")
                        }
                    }
                    SourceTab.VIDEO -> {
                        SourceNote("YouTube 仅用于在线校时，不缓存。")
                        videos.forEach { SourceRow(t, it) }
                        OutlinedButton({ openPage(context, search.youtube()) }, Modifier.fillMaxWidth()) {
                            Text("在 YouTube 搜索本曲", Modifier.fitLabel(), fontSize = 13.sp)
                        }
                        OutlinedTextField(video, { video = it.trim() }, Modifier.fillMaxWidth(), singleLine = true,
                            label = { Text("YouTube 分享链接") }, placeholder = { Text("https://youtu.be/…?t=12") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                            isError = video.isNotBlank() && parsedClip == null)
                        if (t.recording != null) TextButton(t::removeVideo) { Text("移除自选录制") }
                    }
                    SourceTab.FIND -> FindSong(t, search) {
                        tab = SourceTab.CUSTOM
                        chooser.launch(arrayOf("audio/*", "video/*"))
                    }
                    SourceTab.CUSTOM -> {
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
                            SourceNote("作为独立音源播放，不叠加分轨。自动对齐；正值延后。")
                            Milliseconds(offset, { offset = it }, "额外偏移")
                        }
                        if (link != null) TextButton(t::removeLink) { Text("移除已保存的自选音源") }
                    }
                }
            }
        }
    }, confirmButton = {
        if (tab == SourceTab.VIDEO || tab == SourceTab.CUSTOM) TextButton({
            if (parsedClip != null) t.saveVideo(if (tab == SourceTab.VIDEO) video else url)
            else t.saveLink(url, false, offset.toInt(), selected)
        }, enabled = parsedClip != null || tab == SourceTab.CUSTOM && validAudio) { Text(if (parsedClip != null) "打开校时" else "保存并选用") }
        else TextButton(::close) { Text("关闭") }
    }, dismissButton = {
        if (tab == SourceTab.VIDEO || tab == SourceTab.CUSTOM) TextButton(::close) { Text("关闭") }
    })
}
