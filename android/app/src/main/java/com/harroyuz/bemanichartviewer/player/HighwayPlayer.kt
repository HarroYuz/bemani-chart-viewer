package com.harroyuz.bemanichartviewer.player

import android.content.SharedPreferences
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.sp
import com.harroyuz.bemanichartviewer.data.chartAudioScope
import com.harroyuz.bemanichartviewer.data.Game
import com.harroyuz.bemanichartviewer.data.Music
import com.harroyuz.bemanichartviewer.data.MusicIndex
import com.harroyuz.bemanichartviewer.data.Sequence
import com.harroyuz.bemanichartviewer.data.Sheet
import com.harroyuz.bemanichartviewer.data.Style
import com.harroyuz.ddrchartviewer.domain.RotaryAdjustment
import com.harroyuz.ddrchartviewer.ui.PlayerNumber
import com.harroyuz.ddrchartviewer.ui.PlayerNumberControl
import com.harroyuz.ddrchartviewer.ui.PlayerRotaryOverlay
import com.harroyuz.iidxchartviewer.ui.theme.*
import java.util.Locale
import kotlin.math.roundToInt

internal data class ViewOptions(
    val speed: Int = 550, val mirror: Boolean = false, val reverse: Boolean = false,
    val accent: Boolean = false, val secondary: Boolean = false, val delay: Int = 0,
    val fieldHeight: Int = 1000, val showBars: Boolean = true, val showMeasures: Boolean = true,
) {
    fun save(p: SharedPreferences) {
        p.edit().putInt("speed", speed).putBoolean("mirror", mirror).putBoolean("reverse", reverse)
            .putBoolean("accent", accent).putBoolean("secondary", secondary).putInt("delay", delay)
            .putInt("fieldHeight", fieldHeight).putBoolean("showBars", showBars).putBoolean("showMeasures", showMeasures).apply()
    }
    companion object {
        fun read(p: SharedPreferences) = ViewOptions(
            p.getInt("speed", 550).coerceIn(100, 1600), p.getBoolean("mirror", false), p.getBoolean("reverse", false),
            p.getBoolean("accent", false), p.getBoolean("secondary", false), p.getInt("delay", 0).coerceIn(-1000, 1000),
            p.getInt("fieldHeight", 1000).coerceIn(200, 1000), p.getBoolean("showBars", true), p.getBoolean("showMeasures", true),
        )
    }
}

@Composable
internal fun HighwayPlayer(score: Sequence, sheet: Sheet, id: String, title: String,
                           onSettingsExpandedChange: (Boolean) -> Unit = {}) {
    val context = LocalContext.current
    val mode = sheet.style
    val prefs = remember(mode) { context.getSharedPreferences("field-$mode", 0) }
    var options by remember(mode) { mutableStateOf(ViewOptions.read(prefs)) }
    var expanded by remember { mutableStateOf(false) }
    var collapsedHeight by remember { mutableStateOf<Dp?>(null) }
    var rotaryKind by remember { mutableStateOf<PlayerNumber?>(null) }
    var rotary by remember { mutableStateOf<RotaryAdjustment?>(null) }
    var rotaryCenter by remember { mutableStateOf(Offset.Zero) }
    var rotaryPointer by remember { mutableStateOf(Offset.Zero) }
    var rootPosition by remember { mutableStateOf(Offset.Zero) }
    val density = LocalDensity.current
    val game = if (mode == Style.VOLTEX) Game.SDVX else Game.GTDR
    val cues = remember(score, sheet, id) {
        buildList {
            val indexed = MusicIndex.options(game, id, if (game == Game.SDVX) sheet.label else mode.name)
            addAll(indexed.filterNot { it is Music.Video })
            if (game == Game.GTDR && sheet.audio && score.musicStart != null) {
                val start = (score.musicStart * 1000).roundToInt()
                if (sheet.allParts) add(Music.Ensemble(id, start, focus = mode))
                add(Music.Instrument(id, mode, start))
            }
            addAll(indexed.filterIsInstance<Music.Video>())
        }
    }
    val transport = rememberTransport(score, score.duration, cues, "$game-$id", delayMs = options.delay,
        title = title, chartScope = chartAudioScope("$game-$id", mode, sheet.code)) {
        score.hits.map { (score.clock.timeAt(it.beat) * 1000).roundToInt() }.toIntArray()
    }
    ScreenAwakeWhilePlaying(transport.playing)

    val music = transport.music != null || transport.chartScope != null
    val maxBpm = remember(score) { score.clock.bpms.maxOf { it.value } }
    val noteIndex = remember(score) { score.playerNoteIndex() }
    val speed = options.speed / maxBpm
    val upward = (mode == Style.GUITAR || mode == Style.BASS) xor options.reverse
    if (transport.showVideoCalibration) {
        VideoCalibrationDialog(transport) { position, seek, modifier ->
            BoxWithConstraints(modifier) {
                val px = with(density) { maxHeight.toPx().coerceAtLeast(1f) }
                val current by rememberUpdatedState(position)
                val onSeek by rememberUpdatedState(seek)
                Highway(score, mode, { position }, options, speed, upward,
                    Modifier.fillMaxSize().pointerInput(upward, speed, px) {
                        detectVerticalDragGestures { change, drag ->
                            change.consume()
                            val delta = (if (upward) -drag else drag) / (px * .85) * 6 / speed
                            onSeek(score.clock.timeAt((score.clock.beatAt(current) + delta).coerceIn(0.0, score.end)))
                        }
                    }, calibrationHeightPx = px)
            }
        }
    }
    fun update(next: ViewOptions) {
        if (!expanded && options.delay != next.delay) transport.pause()
        options = next
        next.save(prefs)
    }
    fun finishRotary() { rotaryKind = null; rotary = null }
    fun setExpanded(next: Boolean) {
        if (!next) finishRotary()
        // Same silent preview as IIDX: start at the chart beginning, restore the old playhead
        // (paused) when closing. Audio isn't played or replaced by this preview.
        transport.preview(next)
        expanded = next
        onSettingsExpandedChange(next)
    }
    BackHandler(expanded || rotaryKind != null) {
        if (rotaryKind != null) finishRotary() else setExpanded(false)
    }
    LaunchedEffect(transport, expanded) { transport.preview(expanded); onSettingsExpandedChange(expanded) }
    Box(Modifier.fillMaxSize().clipToBounds().onGloballyPositioned { rootPosition = it.positionInRoot() }) {
        Column(Modifier.fillMaxSize().padding(horizontal = 18.dp)) {
            Controls(transport, score, noteIndex, options.delay + transport.trim, mode == Style.VOLTEX, expanded)
            if (!expanded) MusicStatus(transport, delay = options.delay + transport.trim)
            SharedPlayerTimeline(transport.position, transport.start, score.duration,
                score.clock.bpmAt(transport.position), transport::seek)
            Spacer(Modifier.height(8.dp))
            BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
                // Keep the judgment rail visible above the setting panel, regardless of scroll direction.
                // Preview uses the real configured field's scroll calibration, never a new speed.
                val measuredHeight = maxHeight
                SideEffect { if (!expanded) collapsedHeight = measuredHeight }
                val calibrationBudget = if (expanded) minOf(collapsedHeight ?: measuredHeight, measuredHeight) else measuredHeight
                val available = (calibrationBudget - 46.dp).coerceAtLeast(2.dp)
                val calibrated = available * (options.fieldHeight / 1000f)
                val field = minOf(calibrated, maxHeight * previewFieldFraction(expanded)).coerceAtLeast(1.dp)
                val calibrationPx = with(density) { calibrated.toPx().coerceAtLeast(1f) }
                Highway(score, mode, { transport.position }, options, speed, upward,
                    Modifier.align(Alignment.TopCenter).fillMaxWidth().height(field).clip(MaterialTheme.shapes.small)
                        .pointerInput(upward, speed, calibrationPx) {
                            detectVerticalDragGestures { change, drag ->
                                change.consume()
                                val delta = (if (upward) -drag else drag) / (calibrationPx * .85) * 6 / speed
                                val target = score.clock.beatAt(transport.position) + delta
                                transport.seek(score.clock.timeAt(target.coerceIn(0.0, score.end)))
                            }
                        }, calibrationHeightPx = calibrationPx)
                val summary = buildList {
                    add(if (mode == Style.VOLTEX) "M-Mod ${options.speed}" else "Hi-Speed %.2f×".format(Locale.ROOT, speed))
                    add("高度 ${options.fieldHeight}")
                    if (options.mirror) add(if (mode == Style.GUITAR || mode == Style.BASS) "左手" else "镜像")
                    if (options.reverse) add("反向")
                    if (options.accent) add(accentName(mode))
                    if (options.secondary) add(secondaryName(mode))
                }.joinToString(" · ")
                SharedPlayerConfig(summary, expanded, ::setExpanded,
                    maximumPanelHeight = (maxHeight - minOf(calibrated, maxHeight * (if (expanded) .46f else 1f)) - 4.dp).coerceAtLeast(1.dp),
                    modifier = Modifier.align(Alignment.BottomCenter)
                        .alpha(if (rotaryKind == null) 1f else 0f)) {
                    Options(mode, music, options, speed,
                        sources = { setExpanded(false); transport.sourceDialog() }, change = ::update,
                        onRotaryStart = { kind, point ->
                            rotaryKind = kind; rotaryCenter = point; rotaryPointer = point
                            rotary = if (kind == PlayerNumber.HEIGHT) RotaryAdjustment(options.fieldHeight.toFloat(), 200f, 1000f)
                                else RotaryAdjustment(options.speed.toFloat(), 100f, 1600f)
                        },
                        onRotaryMove = { point ->
                            rotaryPointer = point
                            val delta = point - rotaryCenter
                            rotary?.move(delta.x, delta.y, with(density) { 12.dp.toPx() }, 200f)?.let {
                                update(if (rotaryKind == PlayerNumber.HEIGHT) options.copy(fieldHeight = it.roundToInt())
                                    else options.copy(speed = it.roundToInt()))
                            }
                        }, onRotaryEnd = ::finishRotary)
                }
            }
        }
        if (rotaryKind != null) {
            val label = when (rotaryKind) {
                PlayerNumber.HEIGHT -> "谱面区域高度 ${options.fieldHeight}"
                else -> if (mode == Style.VOLTEX) "M-Mod ${options.speed}" else "Hi-Speed %.2f×".format(Locale.ROOT, speed)
            }
            PlayerRotaryOverlay(rotaryCenter - rootPosition, rotaryPointer - rootPosition, label)
        }
    }
}

@Composable
private fun Controls(t: Transport, score: Sequence, index: PlayerNoteIndex, delay: Int,
                     lasers: Boolean, preview: Boolean) {
    val position = t.position
    val beat = score.clock.beatAt(position)
    val bar = score.barAt(beat)
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        SharedPlayerStats(index, position, bar + 1, score.bars.size, lasers, Modifier.weight(1f))
        if (!preview) MusicButton(t, delay)
        SharedPlayerKey("|‹", "上一小节") {
            val indexBar = if (beat <= score.bars[bar] + .001) (bar - 1).coerceAtLeast(0) else bar
            t.seek(score.clock.timeAt(score.bars[indexBar]))
        }
        SharedPlayerKey(if (t.playing) "Ⅱ" else "▶", if (t.playing) "暂停" else "播放", true, t::toggle)
        SharedPlayerKey("›|", "下一小节") { t.seek(score.bars.getOrNull(bar + 1)?.let(score.clock::timeAt) ?: score.duration) }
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
private fun Options(style: Style, music: Boolean, o: ViewOptions, speed: Double, sources: () -> Unit,
                    change: (ViewOptions) -> Unit, onRotaryStart: (PlayerNumber, Offset) -> Unit,
                    onRotaryMove: (Offset) -> Unit, onRotaryEnd: () -> Unit) {
    Text("试听静音预览 · 长按流速或高度数值，旋转调节", color = Muted, fontSize = 10.sp, lineHeight = 14.sp,
        modifier = Modifier.padding(bottom = 3.dp))
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(if (style == Style.VOLTEX) "M-Mod" else "滚动速度", fontSize = 11.sp, color = Muted)
            if (style != Style.VOLTEX) Text("Hi-Speed %.2f×".format(Locale.ROOT, speed), color = NormalBlue, fontSize = 10.sp)
        }
        PlayerNumberControl("滚动速度（100～1600 BPM）", o.speed.toString(), false,
            onValue = { it.toIntOrNull()?.takeIf { v -> v in 100..1600 }?.let { v -> change(o.copy(speed = v)); true } ?: false },
            onDecrease = { change(o.copy(speed = (o.speed - 1).coerceAtLeast(100))) },
            onIncrease = { change(o.copy(speed = (o.speed + 1).coerceAtMost(1600))) },
            onRotaryStart = { onRotaryStart(PlayerNumber.SPEED, it) }, onRotaryMove = onRotaryMove, onRotaryEnd = onRotaryEnd)
    }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text("谱面区域高度", color = Muted, fontSize = 11.sp, modifier = Modifier.weight(1f))
        PlayerNumberControl("谱面区域高度（200～1000）", o.fieldHeight.toString(), false,
            onValue = { it.toIntOrNull()?.takeIf { v -> v in 200..1000 }?.let { v -> change(o.copy(fieldHeight = v)); true } ?: false },
            onDecrease = { change(o.copy(fieldHeight = (o.fieldHeight - 1).coerceAtLeast(200))) },
            onIncrease = { change(o.copy(fieldHeight = (o.fieldHeight + 1).coerceAtMost(1000))) },
            onRotaryStart = { onRotaryStart(PlayerNumber.HEIGHT, it) }, onRotaryMove = onRotaryMove, onRotaryEnd = onRotaryEnd)
    }
    FlowRow(Modifier.fillMaxWidth().padding(vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp), maxItemsInEachRow = 4) {
        SharedPlayerChoice(if (style == Style.GUITAR || style == Style.BASS) "左手" else "镜像", o.mirror) { change(o.copy(mirror = !o.mirror)) }
        SharedPlayerChoice("反向", o.reverse) { change(o.copy(reverse = !o.reverse)) }
        SharedPlayerChoice(accentName(style), o.accent) { change(o.copy(accent = !o.accent)) }
        SharedPlayerChoice(secondaryName(style), o.secondary) { change(o.copy(secondary = !o.secondary)) }
    }
    FlowRow(Modifier.fillMaxWidth().padding(vertical = 2.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        SharedPlayerChoice("小节线", o.showBars) { change(o.copy(showBars = !o.showBars)) }
        SharedPlayerChoice("小节序号", o.showMeasures) { change(o.copy(showMeasures = !o.showMeasures)) }
    }
    if (style == Style.VOLTEX) Text("NOTE* 为解析的按键头和旋钮段数量，并非机台连击数。", color = Muted, fontSize = 10.sp)
    if (music) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("本模式全局延迟 ${o.delay} ms", Modifier.weight(1f), fontSize = 11.sp, color = Muted)
            SharedPlayerKey("−", "音乐提前 25 毫秒") { change(o.copy(delay = (o.delay - 25).coerceAtLeast(-1000))) }
            SharedPlayerKey("+", "音乐延后 25 毫秒") { change(o.copy(delay = (o.delay + 25).coerceAtMost(1000))) }
        }
    }
    FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        TextButton(onClick = sources, contentPadding = PaddingValues(horizontal = 4.dp)) { Text("切换音源 / 在线音乐", fontSize = 11.sp) }
        TextButton({ change(ViewOptions()) }, contentPadding = PaddingValues(horizontal = 4.dp)) { Text("恢复默认配置", fontSize = 11.sp) }
    }
}
