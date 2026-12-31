package com.harroyuz.bemanichartviewer.player

import android.view.View
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.Dp
import com.harroyuz.bemanichartviewer.ui.LocalBcvVisualEffectsDisabled
import androidx.compose.ui.unit.sp
import com.harroyuz.bemanichartviewer.ui.fitLabel
import com.harroyuz.ddrchartviewer.ui.AutoScrollingText
import com.harroyuz.iidxchartviewer.ui.player.formatPlayerBpm
import com.harroyuz.iidxchartviewer.ui.theme.*

/** Retain another owner's existing view flag, and restore it when this player releases it. */
internal fun claimScreenAwake(view: View): () -> Unit {
    val previous = view.keepScreenOn
    view.keepScreenOn = true
    return { view.keepScreenOn = previous }
}

/** Scope the Android display keep-awake flag to this composed player, including silent previews. */
@Composable
internal fun ScreenAwakeWhilePlaying(playing: Boolean) {
    val view = LocalView.current
    DisposableEffect(view, playing) {
        if (playing) {
            val release = claimScreenAwake(view)
            onDispose { release() }
        } else {
            onDispose { }
        }
    }
}

/** Shared by IIDX, DDR, GTDR and SDVX. Counts never wrap or lose digits. */
@Composable
internal fun PlayerHeaderStats(passed: Int, total: Int, measure: Int, measures: Int,
                               laserSegments: Boolean = false, modifier: Modifier = Modifier) {
    BoxWithConstraints(modifier, contentAlignment = Alignment.CenterStart) {
        val title = if (maxWidth >= 300.dp) "谱面播放器  " else ""
        val noteLabel = if (laserSegments) "NOTE*" else "NOTE"
        Text(
            buildAnnotatedString {
                withStyle(SpanStyle(color = Ink, fontWeight = FontWeight.Bold)) { append(title) }
                withStyle(SpanStyle(color = Muted)) { append("$noteLabel ") }
                withStyle(SpanStyle(color = NormalBlue, fontWeight = FontWeight.SemiBold)) { append("$passed/$total") }
                withStyle(SpanStyle(color = Muted)) { append(" · MEASURE ") }
                withStyle(SpanStyle(color = NormalBlue, fontWeight = FontWeight.SemiBold)) { append("$measure/$measures") }
            },
            modifier = Modifier.fitLabel().semantics {
                contentDescription = "谱面播放器，音符 $passed/$total，小节 $measure/$measures" +
                    if (laserSegments) "，旋钮按谱面段计数，非机台连击数" else ""
            },
            fontSize = 12.sp,
            maxLines = 1,
            softWrap = false,
        )
    }
}

@Composable
internal fun SharedPlayerStats(index: PlayerNoteIndex, position: Double, measure: Int, measures: Int,
                               laserSegments: Boolean = false, modifier: Modifier = Modifier) {
    PlayerHeaderStats(index.passedAt(position), index.total, measure, measures, laserSegments, modifier)
}

private fun playerStamp(seconds: Double): String {
    val total = seconds.coerceAtLeast(0.0).toInt()
    return "${total / 60}:${(total % 60).toString().padStart(2, '0')}"
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SharedPlayerTimeline(position: Double, start: Double, duration: Double, bpm: Double, seek: (Double) -> Unit) {
    val length = (duration - start).coerceAtLeast(.001)
    val progress = ((position - start) / length).coerceIn(0.0, 1.0).toFloat()
    Column(Modifier.fillMaxWidth()) {
        Box(Modifier.fillMaxWidth().height(18.dp)) {
            Text(playerStamp(position - start), color = Muted, fontSize = 10.sp,
                modifier = Modifier.align(Alignment.CenterStart))
            Text("BPM ${formatPlayerBpm(bpm.toFloat())}", color = NormalBlue, fontSize = 10.sp,
                fontWeight = FontWeight.Bold, modifier = Modifier.align(Alignment.Center))
            Text(playerStamp(length), color = Muted, fontSize = 10.sp,
                modifier = Modifier.align(Alignment.CenterEnd))
        }
        Slider(value = progress, onValueChange = { seek(start + it * length) },
            thumb = { Box(Modifier.size(4.dp, 20.dp).background(Purple, RoundedCornerShape(2.dp))) },
            track = { sliderState ->
                Canvas(Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp))) {
                    drawRect(Purple.copy(alpha = .18f))
                    drawRect(Purple, size = Size(size.width * sliderState.value.coerceIn(0f, 1f), size.height))
                }
            }, modifier = Modifier.fillMaxWidth().height(24.dp).semantics { contentDescription = "谱面播放进度" })
    }
}

@Composable
internal fun SharedPlayerKey(label: String, description: String, playingKey: Boolean = false,
                             onClick: () -> Unit) {
    TextButton(onClick, modifier = Modifier.size(if (playingKey) 42.dp else 34.dp)
        .semantics { contentDescription = description }, contentPadding = PaddingValues(0.dp)) {
        Text(label, color = Purple, fontSize = if (playingKey) 21.sp else 18.sp, fontWeight = FontWeight.Bold)
    }
}

/** Only the visible viewport animates. Scroll speed, note positions and seek remain immediate. */
@Composable
internal fun previewFieldFraction(expanded: Boolean): Float {
    val target = if (expanded) .46f else 1f
    if (LocalBcvVisualEffectsDisabled.current) return target
    val fraction by animateFloatAsState(target, tween(160), label = "preview-viewport")
    return fraction
}

@Composable
internal fun SharedPlayerConfig(summary: String, expanded: Boolean, onExpanded: (Boolean) -> Unit,
                                maximumPanelHeight: Dp, modifier: Modifier = Modifier,
                                content: @Composable ColumnScope.() -> Unit) {
    val disabled = LocalBcvVisualEffectsDisabled.current
    // Retain the expanded measurement for exit, as the IIDX panel does. If the maximum
    // height were reduced immediately, AnimatedVisibility would have nothing left to shrink.
    var expandedHeightLimit by remember { mutableStateOf(maximumPanelHeight) }
    LaunchedEffect(expanded, maximumPanelHeight) {
        if (expanded) expandedHeightLimit = maximumPanelHeight
    }
    val heightLimit = if (expanded || disabled) maximumPanelHeight else expandedHeightLimit
    val shape = RoundedCornerShape(10.dp)
    Column(modifier.fillMaxWidth().heightIn(max = heightLimit).clip(shape).background(Panel)
        .border(1.dp, Color(0xFFD8D6E1), shape)) {
        Row(Modifier.fillMaxWidth().clickable { onExpanded(!expanded) }
            .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically) {
            AutoScrollingText(if (expanded) "播放器配置" else summary, color = if (expanded) Ink else Muted,
                fontSize = 11.sp, modifier = Modifier.weight(1f))
            Text(if (expanded) "收起" else "设置", color = Muted, fontSize = 10.sp,
                modifier = Modifier.padding(start = 8.dp))
            Text(if (expanded) "▼" else "▲", color = Muted, fontWeight = FontWeight.Bold, fontSize = 12.sp,
                modifier = Modifier.padding(start = 4.dp))
        }
        AnimatedVisibility(
            visible = expanded,
            enter = if (disabled) EnterTransition.None else expandVertically(tween(160)) + fadeIn(tween(120)),
            exit = if (disabled) ExitTransition.None else shrinkVertically(tween(160)) + fadeOut(tween(100)),
        ) {
            Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState())
                .padding(horizontal = 10.dp, vertical = 4.dp), content = content)
        }
    }
}

@Composable
internal fun SharedPlayerChoice(label: String, selected: Boolean, onClick: () -> Unit) {
    val shape = RoundedCornerShape(5.dp)
    Box(Modifier.height(28.dp).clip(shape)
        .background(if (selected) Purple.copy(alpha = .13f) else Background)
        .border(1.dp, if (selected) Purple else Color(0xFFCAC7D6), shape)
        .semantics { this.selected = selected; role = Role.Button }
        .clickable(onClick = onClick).padding(horizontal = 8.dp),
        contentAlignment = Alignment.Center) {
        Text(label, color = if (selected) Purple else Muted, fontSize = 10.sp, fontWeight = FontWeight.Bold)
    }
}
