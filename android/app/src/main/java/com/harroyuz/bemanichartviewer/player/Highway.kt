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
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.dp
import com.harroyuz.bemanichartviewer.data.Hit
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

@Composable
internal fun Highway(score: Sequence, style: Style, transport: Transport, options: ViewOptions,
                     speed: Double, upward: Boolean, modifier: Modifier, calibrationHeightPx: Float? = null) {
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
    val background = remember { Brush.verticalGradient(listOf(Color(0xFF0B0E1B), Color(0xFF1E2339))) }
    Canvas(modifier) {
        val position = transport.position
        val beat = score.clock.beatAt(position)
        val rail = if (upward) size.height * .12f else size.height * .88f
        val scale = ((calibrationHeightPx ?: size.height) * .85f * speed / 6).toFloat().coerceAtLeast(.001f)
        val direction = if (upward) 1 else -1
        val maxBeat = beat + size.height / scale
        val width = min(size.width * (if (volt) .56f else if (strings) .78f else .92f), 520.dp.toPx())
        val laneWidth = width / names.size
        val left = (size.width - width) * .5f
        fun y(at: Double) = rail + direction * (at - beat).toFloat() * scale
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
            for (laser in score.lasers) {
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
                val thickness = if (laser.start == laser.end) laneWidth * .43f else laneWidth * .32f
                drawLine(c.copy(.75f), a, b, thickness, StrokeCap.Round)
                drawLine(c, a, b, 3.dp.toPx(), StrokeCap.Round)
                if (laser.start <= beat) drawCircle(c, stroke, a)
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
