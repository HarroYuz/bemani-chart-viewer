package com.harroyuz.bemanichartviewer.ui

import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.constrainHeight
import androidx.compose.ui.unit.constrainWidth
import kotlin.math.ceil

/** Keep a short label or badge group intact. Long song titles still use scrolling text. */
internal fun Modifier.fitLabel(): Modifier = layout { measurable, constraints ->
    val label = measurable.measure(Constraints())
    val width = constraints.constrainWidth(label.width)
    val scale = minOf(1f, width / label.width.coerceAtLeast(1).toFloat(),
        constraints.maxHeight / label.height.coerceAtLeast(1).toFloat())
    val height = constraints.constrainHeight(ceil(label.height * scale).toInt())
    layout(width, height) {
        if (scale == 1f) label.placeRelative(0, (height - label.height) / 2)
        else label.placeRelativeWithLayer(0, ((height - label.height * scale) / 2).toInt()) {
            transformOrigin = TransformOrigin(0f, 0f)
            scaleX = scale
            scaleY = scale
        }
    }
}
