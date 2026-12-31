package com.harroyuz.bemanichartviewer.player

import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import com.harroyuz.bemanichartviewer.data.Hit
import com.harroyuz.bemanichartviewer.data.Laser
import com.harroyuz.bemanichartviewer.data.Sequence
import com.harroyuz.bemanichartviewer.data.Style
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

private val drumColors = DrumLane.entries.map { Color(it.argb) }
private val drumNames = DrumLane.entries.map { it.name }
private val fretColors = listOf(Color(0xFFFF5059), Color(0xFF54E590), Color(0xFF418FFF), Color(0xFFFFD557), Color(0xFFFC70BD))
private val fretNames = listOf("R", "G", "B", "Y", "P")
private val buttons = listOf("A", "B", "C", "D")
private val fx = Color(0xFFFF942F)
private val blue = Color(0xFF22CDFF)
private val red = Color(0xFFFF4189)

/** Segment continuity is evaluated separately for each knob, not interleaved screen order. */
internal data class LaserEnds(val starts: Boolean, val ends: Boolean)
internal fun laserEnds(lasers: List<Laser>): List<LaserEnds> {
    val starts = BooleanArray(lasers.size) { true }
    val ends = BooleanArray(lasers.size) { true }
    val previous = arrayOfNulls<Int>(2)
    lasers.forEachIndexed { index, laser ->
        val side = if (laser.left) 0 else 1
        previous[side]?.let { last ->
            val before = lasers[last]
            if (before.phraseEnd != true && laser.phraseStart != true &&
                abs(before.end - laser.start) < 1e-7 && abs(before.to - laser.from) < 1e-5f) {
                starts[index] = false
                ends[last] = false
            }
        }
        previous[side] = index
    }
    return lasers.indices.map { i -> LaserEnds(lasers[i].phraseStart ?: starts[i], lasers[i].phraseEnd ?: ends[i]) }
}

/** The physical movement is independent of scroll direction; mirror flips its sign. */
internal fun laserSlamDirection(laser: Laser, mirrored: Boolean): Int {
    if (abs(laser.end - laser.start) >= 1e-7) return 0
    val delta = laser.to - laser.from
    if (abs(delta) < 1e-5f) return 0
    return (if (delta > 0) 1 else -1) * (if (mirrored) -1 else 1)
}

private fun DrawScope.laserStart(at: Offset, radius: Float, color: Color) {
    // Hollow launch marker; black interior and white ring remain readable on both colors.
    drawCircle(Color(0xFF121525), radius + 1.dp.toPx(), at)
    drawCircle(color, radius, at, style = Stroke(2.dp.toPx()))
    drawCircle(Color.White.copy(.93f), radius * .48f, at, style = Stroke(1.dp.toPx()))
}

private fun DrawScope.laserEnd(at: Offset, radius: Float, color: Color) {
    // A diamond is unmistakable from the circular start marker, even without color.
    val diamond = Path().apply {
        moveTo(at.x, at.y - radius)
        lineTo(at.x + radius, at.y)
        lineTo(at.x, at.y + radius)
        lineTo(at.x - radius, at.y)
        close()
    }
    drawPath(diamond, Color(0xFF121525))
    drawPath(diamond, color, style = Stroke(2.dp.toPx()))
    drawCircle(Color.White, radius * .3f, at)
}

private fun DrawScope.slamArrow(start: Offset, end: Offset, direction: Int, size: Float, color: Color, vertical: Int, markerRadius: Float) {
    if (direction == 0) return
    // Arrowheads point towards the destination; for short slams the arrow extends
    // only visually, never changes its beat or the true start/end coordinates.
    val markerY = if (abs(start.x - end.x) < 2 * markerRadius + size)
        start.y + vertical * (markerRadius + size * .6f) else start.y
    val tip = Offset((start.x + end.x) * .5f + direction * size * .5f, markerY)
    val tail = tip.x - direction * size
    val arrow = Path().apply {
        moveTo(tip.x, tip.y)
        lineTo(tail, tip.y - size * .56f)
        lineTo(tail, tip.y + size * .56f)
        close()
    }
    drawPath(arrow, Color(0xFF101323), style = Stroke(3.dp.toPx()))
    drawPath(arrow, color)
    drawPath(arrow, Color.White, style = Stroke(1.dp.toPx()))
}

/** SDVX maps distance to beats (M-Mod). GTDR maps distance to chart seconds
 * regardless of BPM. At the old maximum BPM the two projections have identical
 * pixel speed: H * .85 * (S / BPM) / 6 * BPM / 60 = H * .85 * S / 360.
 * This preserves the local speed preference, not an asserted arcade multiplier. */
internal class HighwayProjection(
    private val score: Sequence,
    style: Style,
    private val position: Double,
    calibrationHeightPx: Float,
    speedSetting: Int,
    maxBpm: Double,
) {
    private val beatBased = style == Style.VOLTEX
    val currentBeat = score.clock.beatAt(position)
    val pixelsPerUnit = (calibrationHeightPx * .85 *
        if (beatBased) speedSetting / maxBpm / 6 else speedSetting / 360.0).coerceAtLeast(.001)

    fun distancePx(atBeat: Double): Double = if (beatBased) (atBeat - currentBeat) * pixelsPerUnit
        else (score.clock.timeAt(atBeat) - position) * pixelsPerUnit

    fun maxVisibleBeat(viewportHeightPx: Float): Double = if (beatBased) currentBeat + viewportHeightPx / pixelsPerUnit
        else score.clock.beatAt(position + viewportHeightPx / pixelsPerUnit)

    /** Positive drag on down-scrolling field advances the chart; reverse in up-scroll. */
    fun positionAfterDrag(dragPx: Float, upward: Boolean): Double {
        val units = (if (upward) -dragPx else dragPx) / pixelsPerUnit
        return if (beatBased) score.clock.timeAt((currentBeat + units).coerceIn(0.0, score.end))
        else (position + units).coerceIn(0.0, score.duration)
    }
}

internal fun gtdrPreviewVisibleMs(speedSetting: Int): Int =
    (1000 * .88 * 360 / (.85 * speedSetting.coerceAtLeast(1))).toInt()

@Composable
internal fun Highway(score: Sequence, style: Style, positionProvider: () -> Double, options: ViewOptions,
                     maxBpm: Double, upward: Boolean, modifier: Modifier, calibrationHeightPx: Float? = null) {
    val volt = style == Style.VOLTEX
    val drum = style == Style.DRUM
    val strings = !volt && !drum
    val names = when { drum -> drumNames; volt -> buttons; else -> fretNames }
    val paint = remember { Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        textAlign = Paint.Align.CENTER
    } }
    // Kept in separate layers so the translucent FX lanes never obscure BT chips at the same time.
    val layers = remember(score) {
        if (volt) listOf(score.hits.filter { it.lanes >= 16 }, score.hits.filter { it.lanes < 16 })
        else listOf(score.hits)
    }
    val laserEnds = remember(score) { laserEnds(score.lasers) }
    val background = remember { Brush.verticalGradient(listOf(Color(0xFF0B0E1B), Color(0xFF1E2339))) }
    Canvas(modifier) {
        val position = positionProvider()
        val projection = HighwayProjection(score, style, position,
            calibrationHeightPx ?: size.height, options.speed, maxBpm)
        val beat = projection.currentBeat
        val rail = if (upward) size.height * .12f else size.height * .88f
        val direction = if (upward) 1 else -1
        val maxBeat = projection.maxVisibleBeat(size.height)
        val width = min(size.width * (if (volt) .56f else if (strings) .78f else .92f), 520.dp.toPx())
        val laneWidth = width / names.size
        val left = (size.width - width) * .5f
        fun y(at: Double) = rail + direction * projection.distancePx(at).toFloat()
        fun lane(i: Int) = if (options.mirror) names.lastIndex - i else i
        fun x(i: Int) = left + (lane(i) + .5f) * laneWidth
        fun color(i: Int): Color = when {
            drum -> if (options.accent && !DrumLane.entries[i].pedal) drumColors[i].copy(.34f) else drumColors[i]
            volt -> Color.White
            else -> fretColors[i]
        }

        drawRect(background)
        for (i in names.indices) {
            drawRect(color(i).copy(alpha = if (i % 2 == 0) .095f else .04f),
                Offset(x(i) - laneWidth / 2, 0f), Size(laneWidth, size.height))
        }
        for (i in 0..names.size) {
            val edge = left + laneWidth * i
            drawLine(Color.White.copy(alpha = if (i == 0 || i == names.size) .48f else .14f),
                Offset(edge, 0f), Offset(edge, size.height), 1.dp.toPx())
        }
        paint.textSize = min(10.dp.toPx(), left * .65f).coerceAtLeast(1f)
        paint.color = 0xFFA8B1CB.toInt()
        for (i in score.barAt(beat)..score.bars.lastIndex) {
            val bar = score.bars[i]
            if (bar > maxBeat) break
            val by = y(bar)
            if (options.showBars) drawLine(Color(0xFF737B97), Offset(left, by), Offset(left + width, by), 1.dp.toPx())
            if (options.showMeasures) drawContext.canvas.nativeCanvas.drawText((i + 1).toString(), left / 2, by - 3.dp.toPx(), paint)
            val end = score.bars.getOrNull(i + 1) ?: score.end
            var b = bar + 1
            while (options.showBars && b < end - .0001 && b < maxBeat) {
                val grid = y(b)
                drawLine(Color.White.copy(.11f), Offset(left, grid), Offset(left + width, grid), 1f)
                b++
            }
        }
        val stroke = 7.dp.toPx()
        if (volt) {
            for ((index, laser) in score.lasers.withIndex()) {
                if (laser.start > maxBeat) break
                if (laser.end < beat) continue
                val c = if (laser.left xor options.accent xor options.mirror) blue else red
                fun laserX(t: Float): Float {
                    val normalized = if (options.mirror) 1f - t else t
                    return left + laneWidth * .35f + normalized * (width - laneWidth * .7f)
                }
                val from = if (laser.start < beat && laser.end > laser.start)
                    laser.from + (laser.to - laser.from) * ((beat - laser.start) / (laser.end - laser.start)).toFloat()
                    else laser.from
                val a = Offset(laserX(from), y(max(beat, laser.start)))
                val b = Offset(laserX(laser.to), y(laser.end))
                val slam = laserSlamDirection(laser, options.mirror)
                val thickness = (laneWidth * if (slam != 0) .39f else .32f).coerceAtLeast(5.dp.toPx())
                // Dark edge separates crossing blue/red streams; neon body is deliberately
                // translucent and rendered before BT/FX, so timing chips remain visible.
                drawLine(Color(0xFF080B17).copy(.85f), a, b, thickness + 2.dp.toPx(), StrokeCap.Round)
                drawLine(c.copy(.61f), a, b, thickness, StrokeCap.Round)
                drawLine(c, a, b, 2.dp.toPx(), StrokeCap.Round)
                val caps = laserEnds[index]
                val radius = (laneWidth * .18f).coerceIn(4.dp.toPx(), 8.dp.toPx())
                if (caps.starts && laser.start >= beat) laserStart(a, radius, c)
                if (caps.ends) laserEnd(b, radius, c)
                if (slam != 0) slamArrow(a, b, slam, (laneWidth * .24f).coerceIn(6.dp.toPx(), 12.dp.toPx()), c, direction, radius)
                if (laser.start < beat && laser.end >= beat) {
                    drawCircle(Color(0xFF121525), radius + 1.dp.toPx(), a)
                    drawCircle(c, radius, a)
                    drawCircle(Color.White, radius * .43f, a)
                }
            }
        }
        drawLine(Color(0xFFF86B94), Offset(left, rail), Offset(left + width, rail), 2.dp.toPx())
        val labelY = rail - direction * min(size.height * .065f, 25.dp.toPx())
        paint.textSize = min(12.dp.toPx(), laneWidth * .48f)
        for (i in names.indices) {
            paint.color = color(i).toArgb()
            drawContext.canvas.nativeCanvas.drawText(names[i], x(i), labelY + paint.textSize * .34f, paint)
        }
        if (volt && options.secondary) return@Canvas
        fun chip(hit: Hit, center: Float, w: Float, shade: Color) {
            val head = y(max(beat, hit.beat))
            val tail = y(hit.end)
            if (hit.end > hit.beat) {
                drawRect(shade.copy(alpha = shade.alpha * .58f), Offset(center - w * .42f, min(head, tail)),
                    Size(w * .84f, abs(tail - head)))
                drawLine(shade, Offset(center, tail), Offset(center, head), 2.dp.toPx())
            }
            drawRoundRect(shade, Offset(center - w / 2, head - stroke / 2), Size(w, stroke), CornerRadius(3f))
            drawLine(Color.White.copy(.65f * shade.alpha), Offset(center - w * .44f, head - stroke * .26f),
                Offset(center + w * .44f, head - stroke * .26f), 1.dp.toPx())
        }
        for (layer in layers) for (hit in layer) {
            if (hit.beat > maxBeat) break
            if (hit.end < beat) continue
            when {
                hit.wail -> if (!options.secondary) {
                    paint.color = 0xFFFFBD5F.toInt()
                    drawContext.canvas.nativeCanvas.drawText("W", left + width + left / 2, y(hit.beat), paint)
                }
                hit.lanes == 0 -> chip(hit, size.width / 2, width * .98f, if (options.accent) Color.Yellow else Color.White)
                volt && hit.lanes >= 16 -> {
                    val right = (hit.lanes == 32) xor options.mirror
                    chip(hit, left + width * (if (right) .75f else .25f), laneWidth * 1.94f, fx)
                }
                else -> for (i in names.indices) {
                    if (hit.lanes and (1 shl i) == 0 || drum && options.secondary && !DrumLane.entries[i].pedal) continue
                    chip(hit, x(i), laneWidth * .92f, color(i))
                }
            }
        }
    }
}
