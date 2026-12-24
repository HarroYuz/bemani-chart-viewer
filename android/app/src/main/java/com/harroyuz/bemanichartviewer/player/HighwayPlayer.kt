package com.harroyuz.bemanichartviewer.player

import android.content.SharedPreferences
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.harroyuz.bemanichartviewer.ui.fitLabel
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.harroyuz.bemanichartviewer.data.Game
import com.harroyuz.bemanichartviewer.data.Music
import com.harroyuz.bemanichartviewer.data.MusicIndex
import com.harroyuz.bemanichartviewer.data.Sequence
import com.harroyuz.bemanichartviewer.data.Sheet
import com.harroyuz.bemanichartviewer.data.Style
import com.harroyuz.ddrchartviewer.ui.AutoScrollingText
import com.harroyuz.iidxchartviewer.ui.theme.*
import java.util.Locale
import kotlin.math.roundToInt

internal data class ViewOptions(
    val speed: Int = 550, val mirror: Boolean = false, val reverse: Boolean = false,
    val accent: Boolean = false, val secondary: Boolean = false, val delay: Int = 0,
) {
    fun save(p: SharedPreferences) {
        p.edit().putInt("speed", speed).putBoolean("mirror", mirror).putBoolean("reverse", reverse)
            .putBoolean("accent", accent).putBoolean("secondary", secondary).putInt("delay", delay).apply()
    }
    companion object {
        fun read(p: SharedPreferences) = ViewOptions(
            p.getInt("speed", 550).coerceIn(100, 1600), p.getBoolean("mirror", false),
            p.getBoolean("reverse", false), p.getBoolean("accent", false), p.getBoolean("secondary", false),
            p.getInt("delay", 0).coerceIn(-1000, 1000))
    }
}

@Composable
internal fun HighwayPlayer(score: Sequence, sheet: Sheet, id: String, title: String) {
    val context = LocalContext.current
    val mode = sheet.style
    val prefs = remember(mode) { context.getSharedPreferences("field-$mode", 0) }
    var options by remember { mutableStateOf(ViewOptions.read(prefs)) }
    var expanded by remember { mutableStateOf(false) }
    BackHandler(expanded) { expanded = false }
    val game = if (mode == Style.VOLTEX) Game.SDVX else Game.GTDR
    val cues = remember(score, sheet, id) {
        buildList {
            val indexed = MusicIndex.options(game, id, if (game == Game.SDVX) sheet.label else mode.name)
            addAll(indexed.filterNot { it is Music.Video })
            if (game == Game.GTDR && sheet.audio && score.musicStart != null) {
                val start = (score.musicStart * 1000).roundToInt()
                if (sheet.allParts) add(Music.Ensemble(id, start))
                add(Music.Instrument(id, mode, start))
            }
            addAll(indexed.filterIsInstance<Music.Video>())
        }
    }
    val transport = rememberTransport(score, score.duration, cues, "$game-$id", delayMs = options.delay, title = title) {
        score.hits.map { (score.clock.timeAt(it.beat) * 1000).roundToInt() }.toIntArray()
    }
    val music = transport.music != null
    val maxBpm = remember(score) { score.clock.bpms.maxOf { it.value } }
    val speed = options.speed / maxBpm
    val upward = (mode == Style.GUITAR || mode == Style.BASS) xor options.reverse
    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        Controls(transport, score, options.delay + transport.trim)
        MusicStatus(transport, delay = options.delay + transport.trim)
        BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
            val height = maxHeight
            Highway(score, mode, transport, options, speed, upward,
                Modifier.fillMaxSize().clip(MaterialTheme.shapes.small)
                    .pointerInput(upward, speed) {
                        detectVerticalDragGestures { change, drag ->
                            change.consume()
                            val delta = (if (upward) -drag else drag) / (size.height * .85) * 6 / speed
                            val target = score.clock.beatAt(transport.position) + delta
                            transport.seek(score.clock.timeAt(target.coerceIn(0.0, score.end)))
                        }
                    })
            if (expanded) {
                Surface(Modifier.align(if (upward) Alignment.BottomCenter else Alignment.TopCenter)
                    .fillMaxWidth().heightIn(max = height * .76f), color = CardSurface.copy(alpha = .97f),
                    shape = MaterialTheme.shapes.small) {
                    Options(mode, music, options, transport::sourceDialog) {
                        if (options.delay != it.delay) transport.pause()
                        options = it
                        it.save(prefs)
                    }
                }
            }
        }
        Row(Modifier.fillMaxWidth().height(54.dp).clickable { expanded = !expanded },
            verticalAlignment = Alignment.CenterVertically) {
            val summary = buildList {
                add(if (mode == Style.VOLTEX) "M-Mod ${options.speed}" else "Hi-Speed %.2f×".format(Locale.ROOT, speed))
                if (options.mirror) add(if (mode == Style.GUITAR || mode == Style.BASS) "左手" else "镜像")
                if (options.reverse) add("反向")
                if (options.accent) add(accentName(mode))
                if (options.secondary) add(secondaryName(mode))
            }
            AutoScrollingText(summary.joinToString(" · "), Modifier.weight(1f), color = Muted, fontSize = 12.sp)
            Text(if (expanded) "收起 ▼" else "播放设置 ▲", Modifier.padding(start = 8.dp),
                fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.primary, fontSize = 13.sp)
        }
    }
}

private fun stamp(t: Double): String {
    val sec = t.toInt()
    return "${sec / 60}:${(sec % 60).toString().padStart(2, '0')}"
}

@Composable
private fun Controls(t: Transport, score: Sequence, delay: Int) {
    val position = t.position
    val beat = score.clock.beatAt(position)
    val bar = score.barAt(beat)
    Column {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                AutoScrollingText("${score.clock.bpmAt(position).roundToInt()} BPM  ·  ${bar + 1}/${score.bars.size} 小节",
                    color = Ink, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, lineHeight = 17.sp)
                Text("${stamp(position)} / ${stamp(score.duration)}", Modifier.fitLabel(), color = Muted, fontSize = 11.sp, lineHeight = 16.sp)
            }
            MusicButton(t, delay)
            NavKey("|‹", "上一小节") {
                val index = if (beat <= score.bars[bar] + .001) (bar - 1).coerceAtLeast(0) else bar
                t.seek(score.clock.timeAt(score.bars[index]))
            }
            FilledIconButton(t::toggle,
                modifier = Modifier.semantics { contentDescription = if (t.playing) "暂停" else "播放" }) {
                Text(if (t.playing) "Ⅱ" else "▶", fontSize = 18.sp)
            }
            NavKey("›|", "下一小节") { t.seek(score.bars.getOrNull(bar + 1)?.let(score.clock::timeAt) ?: score.duration) }
        }
        Slider(position.toFloat(), { t.seek(it.toDouble()) }, valueRange = 0f..score.duration.toFloat(),
            modifier = Modifier.height(32.dp))
    }
}

@Composable
private fun NavKey(label: String, description: String, onClick: () -> Unit) {
    IconButton(onClick, Modifier.width(42.dp).semantics { contentDescription = description }) {
        Text(label, fontSize = 20.sp, color = MaterialTheme.colorScheme.primary)
    }
}

private fun accentName(style: Style) = when (style) {
    Style.VOLTEX -> "交换旋钮色"
    Style.DRUM -> "突出踏板"
    else -> "突出空弦"
}
private fun secondaryName(style: Style) = when (style) {
    Style.VOLTEX -> "仅看旋钮"
    Style.DRUM -> "仅看踏板"
    else -> "隐藏 WAIL"
}

@Composable
private fun Options(style: Style, music: Boolean, o: ViewOptions, sources: () -> Unit, change: (ViewOptions) -> Unit) {
    Column(Modifier.verticalScroll(rememberScrollState()).padding(12.dp)) {
        Text(if (style == Style.VOLTEX) "M-Mod  ·  ${o.speed}" else "滚动速度  ·  ${o.speed} BPM",
            style = MaterialTheme.typography.titleMedium)
        Slider(o.speed.toFloat(), { change(o.copy(speed = (it / 10).roundToInt() * 10)) },
            valueRange = 100f..1600f, modifier = Modifier.height(34.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            FilterChip(o.mirror, { change(o.copy(mirror = !o.mirror)) },
                { Text(if (style == Style.GUITAR || style == Style.BASS) "左手" else "镜像") })
            FilterChip(o.reverse, { change(o.copy(reverse = !o.reverse)) }, { Text("反向") })
            FilterChip(o.accent, { change(o.copy(accent = !o.accent)) }, { Text(accentName(style)) })
            FilterChip(o.secondary, { change(o.copy(secondary = !o.secondary)) }, { Text(secondaryName(style)) })
        }
        TextButton(onClick = sources) { Text("切换音源 / 设置在线音乐") }
        if (music) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("本模式全局延迟  ${o.delay} ms", Modifier.weight(1f), fontSize = 13.sp)
                NavKey("−", "音乐提前 25 毫秒") { change(o.copy(delay = (o.delay - 25).coerceAtLeast(-1000))) }
                NavKey("+", "音乐延后 25 毫秒") { change(o.copy(delay = (o.delay + 25).coerceAtMost(1000))) }
            }
        }
        TextButton({ change(ViewOptions()) }) { Text("恢复默认配置") }
    }
}
