package com.harroyuz.ddrchartviewer.ui

import android.content.ClipData
import android.content.ClipboardManager
import androidx.activity.compose.BackHandler
import com.harroyuz.bemanichartviewer.player.MusicButton
import com.harroyuz.bemanichartviewer.player.MusicStatus
import com.harroyuz.bemanichartviewer.player.VideoCalibrationDialog
import com.harroyuz.bemanichartviewer.player.rememberTransport
import com.harroyuz.bemanichartviewer.player.ScreenAwakeWhilePlaying
import com.harroyuz.bemanichartviewer.player.previewFieldFraction
import com.harroyuz.bemanichartviewer.player.SharedPlayerStats
import com.harroyuz.bemanichartviewer.player.SharedPlayerTimeline
import com.harroyuz.bemanichartviewer.player.SharedPlayerKey
import com.harroyuz.bemanichartviewer.player.playerNoteIndex
import com.harroyuz.bemanichartviewer.player.danceMeasureAt
import com.harroyuz.bemanichartviewer.player.danceMeasureCount
import com.harroyuz.bemanichartviewer.data.Game
import com.harroyuz.bemanichartviewer.data.MusicIndex
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.harroyuz.bemanichartviewer.ui.fitLabel
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.sp
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.Dp
import com.harroyuz.ddrchartviewer.data.local.PlayerSettingsCodec
import com.harroyuz.ddrchartviewer.domain.*
import java.util.Locale
import kotlin.math.*

@Composable internal fun DancePlayer(chart: ChartData, songId: String, difficulty: String,
                                     onSettingsExpandedChange: (Boolean) -> Unit = {}) {
    val context = LocalContext.current
    val preferences = remember { context.getSharedPreferences("dance", 0) }
    val timeline = chart.timeline
    val choices = remember(songId, chart.mode, difficulty) { MusicIndex.options(Game.DDR, songId, "${chart.mode.name}-$difficulty") }
    val t = rememberTransport(chart, timeline.duration, choices, "DDR-$songId", timeline.start, title = chart.title) {
        chart.notes.map { (timeline.timeAt(it.beat) * 1000).roundToInt() }.toIntArray()
    }
    ScreenAwakeWhilePlaying(t.playing)
    val position = t.position
    val noteIndex = remember(chart) { chart.playerNoteIndex() }
    val totalMeasures = remember(chart) { danceMeasureCount(chart.endBeat) }
    var settings by remember { mutableStateOf(PlayerSettingsCodec.decode(preferences.getString(chart.mode.name, null), null)) }
    var expanded by rememberSaveable { mutableStateOf(false) }
    var collapsedHeight by remember { mutableStateOf<Dp?>(null) }
    var rotaryKind by remember { mutableStateOf<PlayerNumber?>(null) }
    var rotary by remember { mutableStateOf<RotaryAdjustment?>(null) }
    var rotaryCenter by remember { mutableStateOf(Offset.Zero) }
    var rotaryPointer by remember { mutableStateOf(Offset.Zero) }
    var rootPosition by remember { mutableStateOf(Offset.Zero) }
    val density = LocalDensity.current
    if (t.showVideoCalibration) VideoCalibrationDialog(t) { target, seek, modifier ->
        ChartCanvas(chart, target, settings, modifier) { beatDelta ->
            seek(timeline.timeAt((timeline.beatAt(target) + beatDelta).coerceIn(0.0, chart.endBeat)))
        }
    }
    fun update(next: PlayerSettings) {
        settings = next.normalized()
        preferences.edit().putString(chart.mode.name, PlayerSettingsCodec.encode(settings)).apply()
    }
    fun finishRotary() { rotaryKind = null; rotary = null }
    fun setExpanded(next: Boolean) {
        if (!next) finishRotary()
        t.preview(next)
        expanded = next
        onSettingsExpandedChange(next)
    }
    BackHandler(expanded || rotaryKind != null) {
        if (rotaryKind != null) finishRotary() else setExpanded(false)
    }
    LaunchedEffect(t, expanded) { t.preview(expanded); onSettingsExpandedChange(expanded) }
    Box(Modifier.fillMaxSize().clipToBounds().onGloballyPositioned { rootPosition = it.positionInRoot() }) {
        Column(Modifier.fillMaxSize().padding(horizontal = 18.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                SharedPlayerStats(noteIndex, position, danceMeasureAt(timeline.beatAt(position), totalMeasures),
                    totalMeasures, modifier = Modifier.weight(1f))
                if (!expanded) MusicButton(t)
                SharedPlayerKey("|‹", "上一小节") {
                    val beat = timeline.beatAt(position)
                    val start = floor(beat / 4) * 4
                    t.seek(timeline.timeAt((if (beat <= start + .001) start - 4 else start).coerceAtLeast(0.0)))
                }
                SharedPlayerKey(if (t.playing) "Ⅱ" else "▶", if (t.playing) "暂停" else "播放", true, t::toggle)
                SharedPlayerKey("›|", "下一小节") {
                    t.seek(timeline.timeAt(((floor(timeline.beatAt(position) / 4) + 1) * 4).coerceIn(0.0, chart.endBeat)))
                }
            }
            if (!expanded) MusicStatus(t)
            SharedPlayerTimeline(position, timeline.start, timeline.duration, timeline.bpmAt(position), t::seek)
            Spacer(Modifier.height(8.dp))
            BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
                // Calibrate to the normal configured height; a shortened preview keeps the
                // receptor and approaching notes visible while the settings occupy the rest.
                val measuredHeight = maxHeight
                SideEffect { if (!expanded) collapsedHeight = measuredHeight }
                val calibrationBudget = if (expanded) minOf(collapsedHeight ?: measuredHeight, measuredHeight) else measuredHeight
                val available = (calibrationBudget - 46.dp).coerceAtLeast(2.dp)
                val tail = minOf(44.dp, available / 3)
                val calibrated = tail + playerFieldHeight((available - tail).value, settings.fieldHeight).dp
                val field = minOf(calibrated, maxHeight * previewFieldFraction(expanded)).coerceAtLeast(1.dp)
                val calibrationPx = with(density) { calibrated.toPx() }
                ChartCanvas(chart, position, settings, Modifier.align(Alignment.TopCenter).height(field).fillMaxWidth(),
                    calibrationHeightPx = calibrationPx) { beatDelta ->
                    t.seek(timeline.timeAt((timeline.beatAt(t.position) + beatDelta).coerceIn(0.0, chart.endBeat)))
                }
                PlayerConfigPanel(settings, chart.mode, expanded, ::setExpanded, ::update,
                    onRotaryStart = { kind, point ->
                        rotaryKind = kind; rotaryCenter = point; rotaryPointer = point
                        val useRealSpeed = settings.speedMode == SpeedMode.REAL_SPEED
                        rotary = when (kind) {
                            PlayerNumber.HEIGHT -> RotaryAdjustment(settings.fieldHeight.toFloat(), 200f, 1000f)
                            PlayerNumber.CONSTANT -> RotaryAdjustment(settings.constantMs.toFloat(), 100f, 3000f)
                            PlayerNumber.SPEED -> if (useRealSpeed) RotaryAdjustment(settings.realSpeed.toFloat(), 10f, 2000f) else RotaryAdjustment(settings.speed, .25f, 8f)
                        }
                    },
                    onRotaryMove = { point ->
                        rotaryPointer = point
                        val delta = point - rotaryCenter
                        val useRealSpeed = settings.speedMode == SpeedMode.REAL_SPEED
                        val units = when (rotaryKind) { PlayerNumber.CONSTANT -> 2000f; PlayerNumber.HEIGHT -> 200f; else -> if (useRealSpeed) 200f else 1f }
                        rotary?.move(delta.x, delta.y, with(density) { 12.dp.toPx() }, units)?.let { value ->
                            update(when (rotaryKind) {
                                PlayerNumber.HEIGHT -> settings.copy(fieldHeight = value.roundToInt())
                                PlayerNumber.CONSTANT -> settings.copy(constantMs = (value / 10).roundToInt() * 10)
                                else -> if (useRealSpeed) settings.copy(realSpeed = value.roundToInt()) else settings.copy(speed = value)
                            })
                        }
                    }, onRotaryEnd = ::finishRotary,
                    referenceBpm = chart.speedReferenceBpm, thirdPartyMainBpm = chart.mainBpmForSpeed != null,
                    maximumPanelHeight = (maxHeight - minOf(calibrated, maxHeight * (if (expanded) .46f else 1f)) - 4.dp).coerceAtLeast(1.dp),
                    modifier = Modifier.align(Alignment.BottomCenter).alpha(if (rotaryKind == null) 1f else 0f))
            }
        }
        if (rotaryKind != null) {
            val label = when (rotaryKind) {
                PlayerNumber.HEIGHT -> "谱面区域高度 ${settings.fieldHeight}"
                PlayerNumber.CONSTANT -> "Constant ${settings.constantMs} ms"
                else -> settings.speedLabel()
            }
            PlayerRotaryOverlay(rotaryCenter - rootPosition, rotaryPointer - rootPosition, label)
        }
    }
}

@Composable private fun ChartCanvas(
    chart: ChartData, position: Double, settings: PlayerSettings,
    modifier: Modifier, calibrationHeightPx: Float? = null, seek: (Double) -> Unit,
) {
    val currentSeek by rememberUpdatedState(seek)
    val timeline = chart.timeline
    val times = remember(chart) { chart.notes.associateWith { timeline.timeAt(it.beat) to timeline.timeAt(it.endBeat) } }
    val reverse = settings.reverse
    val referenceBpm = remember(chart) { chart.speedReferenceBpm }
    // Use the leading edge of the arrow as the instant it becomes visible.
    fun pixelsPerBeat(width: Float, height: Float, density: Float): Float {
        val arrowRadius = playerLaneLayout(width, density, chart.mode).laneWidth * .375f
        val calibrated = calibrationHeightPx ?: height
        val margin = minOf(44f * density, calibrated / 3f)
        return playerPixelsPerBeat(settings, referenceBpm, calibrated - margin + arrowRadius)
    }
    Canvas(modifier.pointerInput(settings, calibrationHeightPx) { detectVerticalDragGestures { change, drag ->
        val pixels = pixelsPerBeat(size.width.toFloat(), size.height.toFloat(), density)
        change.consume(); currentSeek((-drag / pixels * if (reverse) -1 else 1).toDouble())
    } }) {
        val lanes = chart.mode.lanes
        val layout = playerLaneLayout(size.width, density, chart.mode)
        val fieldWidth = layout.width
        val laneWidth = layout.laneWidth
        val left = layout.left
        val margin = minOf(44.dp.toPx(), size.height / 3f)
        val receptor = if (reverse) size.height - margin else margin
        val sign = if (reverse) -1f else 1f
        val pixels = pixelsPerBeat(size.width, size.height, density)
        val currentBeat = timeline.beatAt(position)
        fun y(beat: Double): Float = receptor + sign * (beat - currentBeat).toFloat() * pixels
        fun alpha(time: Double) = if (settings.constant) constantAlpha(time - position, settings.constantMs) else 1f
        fun bodyBrush(color: Color): Brush {
            if (!settings.constant) return SolidColor(color)
            val end = y(timeline.beatAt(position + settings.constantMs / 1000.0))
            val start = y(timeline.beatAt(position + settings.constantMs / 1000.0 - .1))
            return Brush.verticalGradient(if (reverse) listOf(color.copy(alpha = 0f), color) else listOf(color, color.copy(alpha = 0f)),
                startY = min(start, end), endY = max(start, end).coerceAtLeast(min(start, end) + 1f))
        }
        fun mapped(lane: Int): Int {
            var value = if (settings.mirror) (lane / 4) * 4 + (3 - lane % 4) else lane
            if (settings.flip && lanes == 8) value = (value + 4) % 8
            return value
        }
        fun x(lane: Int): Float = layout.center(mapped(lane))
        drawRect(Color(0xFF080F19))
        if (laneWidth < 1f) return@Canvas
        for (lane in 0 until lanes) {
            val center = x(lane)
            drawRect(if (lane % 2 == 0) Color(0xFF111D2C) else Color(0xFF0E1825), Offset(center - laneWidth / 2, 0f), Size(laneWidth - 1, size.height))
        }
        clipRect {
            val visibleBeats = size.height / pixels + 4
            val first = (currentBeat - visibleBeats).toInt().coerceAtLeast(0)
            val last = min(chart.endBeat.toInt(), (currentBeat + visibleBeats).toInt() + 1)
            for (beat in first..last) {
                val lineY = y(beat.toDouble())
                if (lineY in 0f..size.height) drawLine(if (beat % 4 == 0) Color(0xFF425166) else Color(0xFF233144), Offset(left, lineY), Offset(left + fieldWidth, lineY), if (beat % 4 == 0) 2f else 1f)
            }
            for (note in chart.notes) {
                if (note.endBeat <= note.beat) continue
                val time = times.getValue(note)
                val head = y(note.beat); val tail = y(note.endBeat)
                if (max(head, tail) < -laneWidth || min(head, tail) > size.height + laneWidth || notePhase(position, time.first, time.second) == NotePhase.PASSED) continue
                val activeHead = if (position >= time.first) receptor else head
                val center = x(note.lane)
                val direction = mapped(note.lane) % 4
                val width = laneWidth * .75f
                val color = if (note.kind == NoteKind.ROLL) rollColor else freezeColor
                val top = min(activeHead, tail).coerceAtLeast(0f)
                val bottom = max(activeHead, tail).coerceAtMost(size.height)
                if (top < bottom) {
                    val leftEdge = center - width / 2
                    val border = width * .05f
                    drawRect(bodyBrush(freezeOutline), Offset(leftEdge, top), Size(width, bottom - top))
                    drawRect(bodyBrush(color), Offset(leftEdge + border, top), Size(width - 2 * border, bottom - top))
                    val highlight = bodyBrush(Color.White.copy(alpha = .68f))
                    val step = width * .36f
                    clipRect(top = top, bottom = bottom) {
                        // Anchor the stripes to the tail so they scroll with the note in either direction.
                        var stripe = top + (tail - top) % step - step
                        while (stripe < bottom + step) {
                            drawLine(highlight, Offset(center - width * .23f, stripe + sign * step * .45f),
                                Offset(center + width * .23f, stripe - sign * step * .45f), width * .08f)
                            stripe += step
                        }
                    }
                }
                if (tail in -width..(size.height + width)) {
                    sustainArrow(Offset(center, tail), width, direction, color, alpha(time.second))
                }
            }
            for (note in chart.notes) {
                val time = times.getValue(note)
                val phase = notePhase(position, time.first, time.second)
                // Remove the head at judgment time; sustained notes stay pinned until their tail ends.
                if (phase == NotePhase.PASSED) continue
                val noteY = if (phase == NotePhase.HOLDING) receptor else y(note.beat)
                if (noteY !in -laneWidth..(size.height + laneWidth)) continue
                val baseColor = when (note.kind) {
                    NoteKind.SHOCK -> Color(0xFFFF79C1)
                    NoteKind.HOLD -> freezeColor
                    NoteKind.ROLL -> rollColor
                    NoteKind.FAKE -> Color(0xFF9AAAC0).copy(alpha = .4f)
                    else -> beatColor(note.beat)
                }
                val color = baseColor.copy(alpha = baseColor.alpha * alpha(time.first))
                if (note.kind == NoteKind.SHOCK) {
                    val center = Offset(x(note.lane), noteY)
                    drawCircle(color, laneWidth * .23f, center, style = Stroke(3.dp.toPx()))
                    drawLine(color, center - Offset(laneWidth * .18f, laneWidth * .18f), center + Offset(laneWidth * .18f, laneWidth * .18f), 3.dp.toPx())
                } else if (note.kind == NoteKind.HOLD || note.kind == NoteKind.ROLL) {
                    sustainArrow(Offset(x(note.lane), noteY), laneWidth * .75f, mapped(note.lane) % 4, baseColor, color.alpha)
                } else arrow(Offset(x(note.lane), noteY), laneWidth * .75f, mapped(note.lane) % 4, color, false)
            }
            // Brief receptor feedback makes the disappearance read as a hit, including in reverse mode.
            for (note in chart.notes) {
                if (note.kind == NoteKind.FAKE) continue
                val elapsed = position - times.getValue(note).first
                if (elapsed >= 0 && elapsed < .12) {
                    val fade = (1 - elapsed / .12).toFloat()
                    arrow(Offset(x(note.lane), receptor), laneWidth * (.8f + .15f * (1 - fade)), mapped(note.lane) % 4,
                        Color.White.copy(alpha = fade * .8f), false)
                }
            }
            for (lane in 0 until lanes) arrow(Offset(x(lane), receptor), laneWidth * .8f, mapped(lane) % 4, Color.White.copy(alpha = .75f), true)
        }
    }
}

private val arrowRotations = floatArrayOf(-90f, 180f, 0f, 90f)
private val freezeColor = Color(0xFFB9EB30)
private val rollColor = Color(0xFFFFA754)
private val freezeOutline = Color(0xFF295249)

private fun DrawScope.sustainArrow(center: Offset, width: Float, lane: Int, color: Color, opacity: Float) {
    arrow(center, width, lane, freezeOutline.copy(alpha = opacity), false)
    arrow(center, width * .86f, lane, color.copy(alpha = opacity), false)
    arrow(center, width * .52f, lane, Color.White.copy(alpha = .86f * opacity), false)
}

private fun DrawScope.arrow(center: Offset, width: Float, lane: Int, color: Color, outline: Boolean) {
    val r = width / 2
    val path = Path().apply {
        moveTo(center.x, center.y - r)
        lineTo(center.x + r, center.y)
        lineTo(center.x + r * .38f, center.y)
        lineTo(center.x + r * .38f, center.y + r)
        lineTo(center.x - r * .38f, center.y + r)
        lineTo(center.x - r * .38f, center.y)
        lineTo(center.x - r, center.y); close()
    }
    rotate(arrowRotations[lane], center) {
        if (outline) drawPath(path, color, style = Stroke(2.dp.toPx())) else drawPath(path, color)
    }
}
internal fun beatColor(beat: Double): Color = when {
    abs(beat - round(beat)) < .001 -> Color(0xFFFA4449)
    abs(beat * 2 - round(beat * 2)) < .001 -> Color(0xFF4888FF)
    abs(beat * 4 - round(beat * 4)) < .001 -> Color(0xFFFFDF36)
    else -> Color(0xFF68DE48)
}
private fun clock(seconds: Double): String { val n = seconds.toInt().coerceAtLeast(0); return "%d:%02d".format(Locale.ROOT, n / 60, n % 60) }
