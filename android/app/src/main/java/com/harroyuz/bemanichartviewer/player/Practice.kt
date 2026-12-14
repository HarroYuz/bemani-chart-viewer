package com.harroyuz.bemanichartviewer.player

import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Use chart seconds so a loop across a tempo change or a DDR stop keeps both endpoints. */
internal data class Region(val a: Double? = null, val b: Double? = null) {
    fun mark(seconds: Double): Region = when {
        b != null -> Region()
        a == null -> Region(seconds)
        seconds - a < .4 -> Region(seconds)
        else -> copy(b = seconds)
    }

    fun restartAt(next: Double): Double? = if (b != null && next >= b) a else null
}

internal class Practice {
    var region by mutableStateOf(Region())
        private set
    fun mark(seconds: Double, rewind: (Double) -> Unit) {
        region = region.mark(seconds)
        if (region.b != null) rewind(requireNotNull(region.a))
    }
    fun clear() { region = Region() }
}

@Composable
internal fun LoopButton(loop: Practice, current: () -> Double, rewind: (Double) -> Unit) {
    val region = loop.region
    val accent = MaterialTheme.colorScheme.primary
    val (label, description) = when {
        region.b != null -> "循环中" to "关闭 A–B 循环"
        region.a != null -> "设 B" to "设置循环终点"
        else -> "A–B" to "设置循环起点"
    }
    Box(Modifier.width(46.dp).height(40.dp).clip(RoundedCornerShape(12.dp))
        .background(if (region.a != null) accent.copy(alpha = .12f) else Color.Transparent)
        .semantics { contentDescription = description }
        .combinedClickable(onClick = { loop.mark(current(), rewind) },
            onLongClickLabel = "取消循环", onLongClick = loop::clear),
        contentAlignment = Alignment.Center) {
        Text(label, fontSize = 12.sp, color = accent, fontWeight = FontWeight.Bold, maxLines = 1)
    }
}
