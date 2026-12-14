package com.harroyuz.bemanichartviewer.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.harroyuz.bemanichartviewer.data.*
import com.harroyuz.iidxchartviewer.ui.settings.SettingsActionRow
import com.harroyuz.iidxchartviewer.ui.theme.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun CacheSettings(enabled: Boolean, clearAllCharts: () -> Unit) {
    val root = LocalContext.current.filesDir
    val cache = remember(root) { CacheManagement(root) }
    var open by rememberSaveable { mutableStateOf(false) }
    var section by rememberSaveable { mutableStateOf<CacheGroup?>(null) }
    var stats by remember { mutableStateOf<CacheStats?>(null) }
    var working by remember { mutableStateOf(false) }
    var problem by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    fun reload(action: () -> Unit = {}) {
        if (working) return
        working = true
        problem = false
        scope.launch {
            try {
                stats = withContext(Dispatchers.IO) {
                    action()
                    cache.inspect()
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                problem = true
            } finally {
                working = false
            }
        }
    }
    LaunchedEffect(cache) { reload() }
    SettingsActionRow("缓存管理",
        subtitle = stats?.let { "谱面与音频共 ${formatBytes(it.total)} · 普通 BGM 上限 ${formatBytes(it.limit)}" }
            ?: "谱面、普通 BGM、收藏 BGM 和 Key 音",
        actionLabel = "管理", enabled = enabled, onClick = { open = true; section = null; reload() })
    if (!open) return
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(onDismissRequest = { open = false }, sheetState = sheetState, containerColor = Background) {
        val group = section
        var confirm by remember(group) { mutableStateOf<Pair<CacheGroup, CacheItem?>?>(null) }
        var quota by remember { mutableStateOf(false) }
        BackHandler(group != null) { section = null }
        val now = stats
        Column(Modifier.fillMaxWidth().fillMaxHeight(.88f).padding(horizontal = 18.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                if (group != null) TextButton(onClick = { section = null }, contentPadding = PaddingValues(0.dp)) { Text("‹ 返回") }
                Text(group?.label ?: "缓存管理", modifier = Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
                TextButton({ open = false }) { Text("完成") }
            }
            if (working) LinearProgressIndicator(Modifier.fillMaxWidth())
            if (problem) TextButton({ reload() }) { Text("操作未完成，点此重试", color = Orange) }
            if (now != null) {
                if (group == null) {
                    LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp),
                        contentPadding = PaddingValues(top = 8.dp, bottom = 26.dp)) {
                        item {
                            Surface(shape = MaterialTheme.shapes.large, color = CardSurface) {
                                Column(Modifier.fillMaxWidth().padding(18.dp)) {
                                    Text("本地缓存", color = Muted, fontSize = 12.sp)
                                    Text(formatBytes(now.total), fontSize = 29.sp, color = Ink, fontWeight = FontWeight.Bold)
                                    Spacer(Modifier.height(12.dp))
                                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                        val used = now.used(CacheGroup.BGM)
                                        Text("普通 BGM   ${formatBytes(used)} / ${formatBytes(now.limit)}",
                                            Modifier.weight(1f), fontSize = 13.sp, color = Ink)
                                        TextButton({ quota = true }, enabled = !working, contentPadding = PaddingValues(0.dp)) { Text("改上限") }
                                    }
                                    LinearProgressIndicator(progress = {
                                        (now.used(CacheGroup.BGM).toFloat() / now.limit.coerceAtLeast(1)).coerceIn(0f, 1f)
                                    }, modifier = Modifier.fillMaxWidth(), color = Purple, trackColor = Panel)
                                }
                            }
                        }
                        items(CacheGroup.entries, key = { it.name }) { type ->
                            val count = now.items(type).size
                            Surface(shape = MaterialTheme.shapes.medium, color = CardSurface) {
                                Row(Modifier.fillMaxWidth().clickable { section = type }.padding(15.dp),
                                    verticalAlignment = Alignment.CenterVertically) {
                                    Column(Modifier.weight(1f)) {
                                        Text(type.label, color = Ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                                        Text(type.summary, color = Muted, fontSize = 12.sp, lineHeight = 17.sp)
                                    }
                                    Spacer(Modifier.width(12.dp))
                                    Text(if (count > 0) "${formatBytes(now.used(type))}  ›" else "空  ›",
                                        fontSize = 13.sp, fontWeight = FontWeight.Medium, color = Purple)
                                }
                            }
                        }
                        item {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text("播放缓冲 · ${formatBytes(now.ram)}", Modifier.weight(1f), color = Muted, fontSize = 12.sp)
                                TextButton({ reload(cache::clearMemory) }, enabled = !working && now.ram > 0) { Text("释放内存") }
                            }
                            Text("一份音频可供多款游戏使用。只要有一首关联曲目已收藏，这份音频就会保留在收藏 BGM 中。",
                                color = Muted, fontSize = 12.sp, lineHeight = 18.sp)
                        }
                    }
                } else {
                    val entries = now.items(group)
                    var search by remember(group) { mutableStateOf("") }
                    Text(group.summary, color = Muted, fontSize = 13.sp, lineHeight = 19.sp)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("${entries.size} 项 · ${formatBytes(now.used(group))}", Modifier.weight(1f),
                            fontSize = 13.sp, color = Ink)
                        TextButton({ confirm = group to null }, enabled = !working && entries.isNotEmpty()) {
                            Text("清空此类", color = if (entries.isEmpty()) Muted else MaterialTheme.colorScheme.error)
                        }
                    }
                    if (entries.size > 6) OutlinedTextField(search, { search = it },
                        Modifier.fillMaxWidth().padding(bottom = 10.dp), singleLine = true,
                        placeholder = { Text("查找曲名或编号") })
                    val filtered = entries.filter { it.label.contains(search, true) || it.detail.contains(search, true) }
                    if (filtered.isEmpty()) {
                        Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                            Text(if (search.isBlank()) "还没有缓存" else "没有匹配的曲目", color = Muted)
                        }
                    }
                    LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp),
                        contentPadding = PaddingValues(bottom = 16.dp)) {
                        items(filtered, key = { it.id }) { entry ->
                            Surface(shape = MaterialTheme.shapes.medium, color = CardSurface) {
                                Row(Modifier.fillMaxWidth().padding(start = 14.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically) {
                                    Column(Modifier.weight(1f)) {
                                        Text(entry.label, fontSize = 15.sp, color = Ink,
                                            fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                        Text("${entry.detail} · ${formatBytes(entry.bytes)}", color = Muted, fontSize = 12.sp)
                                    }
                                    TextButton({ confirm = group to entry }, enabled = !working) { Text("清理") }
                                }
                            }
                        }
                    }
                }
            }
        }
        if (quota && now != null) CacheLimit(now, { quota = false }) { value ->
            quota = false
            reload { AudioFiles.limit(value) }
        }
        confirm?.let { (type, item) ->
            val target = if (item == null) "清空${type.label}？" else "清理${type.label}缓存？"
            AlertDialog(onDismissRequest = { confirm = null }, title = { Text(target) },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        if (item != null) Text(item.label, fontWeight = FontWeight.Medium, maxLines = 3)
                        Text("下次打开时需要重新下载。收藏、成绩、音源链接和偏移设置都会保留。")
                    }
                },
                confirmButton = {
                    TextButton({
                        confirm = null
                        if (type == CacheGroup.CHARTS && item == null) {
                            clearAllCharts()
                            open = false
                            stats = null
                        } else reload { cache.clear(type, item?.id) }
                    }) { Text("清理", color = MaterialTheme.colorScheme.error) }
                }, dismissButton = { TextButton({ confirm = null }) { Text("取消") } })
        }
    }
}

@Composable
private fun CacheLimit(stats: CacheStats, close: () -> Unit, save: (Long) -> Unit) {
    var amount by remember { mutableStateOf((stats.limit / MIB).toString()) }
    val bytes = amount.toLongOrNull()?.takeIf { it in 0L..(Long.MAX_VALUE / MIB) }?.times(MIB)
    AlertDialog(onDismissRequest = close, title = { Text("普通 BGM 容量") }, text = {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("默认 1 GB。调小上限会立即按最近播放时间清理，填 0 可关闭普通 BGM 的磁盘缓存。", color = Muted, fontSize = 13.sp, lineHeight = 19.sp)
            OutlinedTextField(amount, { amount = it.filter(Char::isDigit).take(9) },
                Modifier.fillMaxWidth(), label = { Text("容量上限（MB）") }, singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                listOf(256, 512, 1024, 2048).forEach { value ->
                    TextButton({ amount = value.toString() }, contentPadding = PaddingValues(0.dp)) {
                        Text(formatBytes(value * MIB).replace(".0 MB", " MB"), fontSize = 12.sp)
                    }
                }
            }
            if (bytes != null && bytes < stats.used(CacheGroup.BGM)) Text(
                "将从最久未播放的曲目开始清理。收藏 BGM、Key 音和谱面不受影响。",
                color = Orange, fontSize = 13.sp, lineHeight = 18.sp)
        }
    }, confirmButton = {
        TextButton({ bytes?.let(save) }, enabled = bytes != null) { Text("应用") }
    }, dismissButton = { TextButton(close) { Text("取消") } })
}
