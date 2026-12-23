package com.harroyuz.bemanichartviewer.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import com.harroyuz.bemanichartviewer.LibraryModel
import com.harroyuz.bemanichartviewer.data.Game
import com.harroyuz.iidxchartviewer.app.AppDestination
import com.harroyuz.iidxchartviewer.app.AppDestination.*
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

internal val LocalLibraries = staticCompositionLocalOf<LibraryModel?> { null }

internal fun Game.tabs() = buildList {
    add(CATALOG)
    add(HISTORY)
    if (this@tabs != Game.IIDX) add(BEST)
    if (this@tabs == Game.IIDX || this@tabs == Game.SDVX) add(RADAR)
    add(SETTINGS)
}

internal fun Game.destinationFor(current: AppDestination) = when {
    current in tabs() -> current
    current == BEST -> RADAR
    else -> BEST
}

internal fun Game.navLabel(tab: AppDestination) = when {
    tab != BEST -> tab.label
    this == Game.DDR -> "Flare"
    else -> "Best 50"
}

internal fun Path.addPolygon(points: List<Offset>) {
    points.forEachIndexed { index, point ->
        if (index == 0) moveTo(point.x, point.y) else lineTo(point.x, point.y)
    }
}

@Composable
internal fun NavIcon(tab: AppDestination) {
    val ink = LocalContentColor.current
    Canvas(Modifier.size(24.dp)) {
        val u = size.width / 24f
        fun point(x: Int, y: Int) = Offset(x * u, y * u)
        fun line(x: Int, y: Int, a: Int, b: Int) =
            drawLine(ink, point(x, y), point(a, b), 1.8f * u, StrokeCap.Round)
        val stroke = Stroke(1.8f * u, cap = StrokeCap.Round, join = StrokeJoin.Round)
        fun radial(i: Int, n: Int, r: Float): Offset {
            val angle = 2 * PI * i / n - PI / 2
            return center + Offset(cos(angle).toFloat(), sin(angle).toFloat()) * (r * u)
        }
        when (tab) {
            CATALOG -> {
                line(3, 5, 13, 5); line(3, 10, 12, 10); line(3, 15, 8, 15)
                line(17, 5, 17, 17); line(17, 5, 21, 7)
                drawOval(ink, point(10, 15), Size(8 * u, 6 * u))
            }
            HISTORY -> {
                drawRoundRect(ink, point(3, 3), Size(18 * u, 18 * u), CornerRadius(4 * u), stroke)
                line(7, 15, 7, 17); line(12, 11, 12, 17); line(17, 7, 17, 17)
            }
            BEST -> {
                drawPath(Path().apply {
                    moveTo(6f * u, 4f * u); lineTo(18f * u, 4f * u); lineTo(18f * u, 9f * u)
                    cubicTo(18f * u, 18f * u, 6f * u, 18f * u, 6f * u, 9f * u); close()
                }, ink, style = stroke)
                line(6, 6, 2, 6); line(2, 6, 3, 10); line(3, 10, 6, 12)
                line(18, 6, 22, 6); line(22, 6, 21, 10); line(21, 10, 18, 12)
                line(12, 16, 12, 20); line(8, 21, 16, 21)
            }
            RADAR -> {
                val axes = List(6) { radial(it, 6, 10f) }
                drawPath(Path().apply { addPolygon(axes); close() }, ink, style = stroke)
                drawPath(Path().apply {
                    addPolygon(listOf(6f, 4f, 7f, 5f, 4f, 7f).mapIndexed { i, r -> radial(i, 6, r) })
                    close()
                }, ink)
            }
            SETTINGS -> {
                drawCircle(ink, 7.2f * u, style = stroke)
                drawCircle(ink, 2.8f * u, style = stroke)
                repeat(8) { i -> drawLine(ink, radial(i, 8, 7f), radial(i, 8, 9.5f), 2.6f * u, StrokeCap.Round) }
            }
        }
    }
}
