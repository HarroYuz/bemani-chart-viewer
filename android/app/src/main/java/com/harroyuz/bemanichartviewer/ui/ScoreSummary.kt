package com.harroyuz.bemanichartviewer.ui

import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.harroyuz.bemanichartviewer.data.Game
import com.harroyuz.bemanichartviewer.data.Sheet
import com.harroyuz.bemanichartviewer.data.Style
import com.harroyuz.bemanichartviewer.score.ResultRow
import com.harroyuz.bemanichartviewer.score.ratingText
import com.harroyuz.ddrchartviewer.ui.DifficultyNumber
import com.harroyuz.iidxchartviewer.ui.theme.*
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

internal fun Sheet.isDance() = style == Style.SP || style == Style.DP

@Composable
internal fun SheetLevel(sheet: Sheet, ink: Color, size: TextUnit = 21.sp) {
    if (sheet.isDance()) {
        DifficultyNumber(sheet.caption.substringBefore('.').toIntOrNull(),
            sheet.caption.takeIf { '.' in it }?.toDoubleOrNull(), modifier = Modifier.fitLabel(), color = ink,
            mainSize = size, fractionSize = size * .52f)
    } else {
        Text(sheet.caption, Modifier.fitLabel(), color = ink, fontWeight = FontWeight.Bold,
            fontSize = size, lineHeight = size * 1.18f)
    }
}

@Composable
internal fun ScoreAndRank(row: ResultRow, size: TextUnit = 18.sp) {
    Row(Modifier.fitLabel(), horizontalArrangement = Arrangement.spacedBy(5.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Text(row.scoreText, color = Ink, fontSize = size, lineHeight = size * 1.22f, fontWeight = FontWeight.Bold,
            letterSpacing = 0.sp)
        RankBadge(row)
    }
}

@Composable
internal fun ScoreModifiers(row: ResultRow, showRating: Boolean = true) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), itemVerticalAlignment = Alignment.CenterVertically,
        verticalArrangement = Arrangement.spacedBy(2.dp)) {
        LampBadge(row)
        if (row.game == Game.DDR) {
            Row(horizontalArrangement = Arrangement.spacedBy(2.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(if (row.flare > 0) "FLARE" else "FLARE NORMAL", fontSize = 11.sp, lineHeight = 16.sp, color = Muted)
                FlareBadge(row)
            }
        }
        if (showRating) RatingText(row)
    }
}

@Composable
internal fun RatingText(row: ResultRow, prominent: Boolean = false) {
    val name = if (row.game == Game.SDVX) "VF" else "Skill"
    val value = if (row.chart.level > 0 && !row.auto) row.game.ratingText(row.rating) else "—"
    Text("$name $value", Modifier.fitLabel(), color = if (prominent) row.game.accent else Muted,
        fontWeight = if (prominent) FontWeight.Bold else FontWeight.Medium,
        fontSize = if (prominent) 15.sp else 11.sp, lineHeight = if (prominent) 20.sp else 16.sp)
}

internal fun ResultRow.targetName() = if (game == Game.DDR) "IN TARGET" else "BEST 50"

@Composable
internal fun scoreDate(time: Long): String = remember(time, Locale.getDefault()) {
    if (time <= 0L) "" else {
        val date = Date(if (time > 100_000_000_000L) time else time * 1000L)
        SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault()).format(date)
    }
}

/** Keep the preview steady while changing difficulty, even if the next chart has no score. */
@Composable
internal fun ChartScoreSummary(row: ResultRow?, inTarget: Boolean, artist: @Composable RowScope.() -> Unit) {
    val height = with(LocalDensity.current) { 22.sp.toDp() }
    Row(Modifier.fillMaxWidth().height(height), verticalAlignment = Alignment.CenterVertically) {
        artist()
        if (row == null) Text("暂无成绩", fontSize = 12.sp, lineHeight = 16.sp, color = Muted)
        else ScoreAndRank(row, 16.sp)
    }
    Box(Modifier.fillMaxWidth().height(height), contentAlignment = Alignment.CenterEnd) {
        if (row != null) Box(Modifier.fitLabel()) { ScoreModifiers(row) }
    }
    Box(Modifier.fillMaxWidth().height(with(LocalDensity.current) { 16.sp.toDp() }),
        contentAlignment = Alignment.CenterEnd) {
        if (row != null) {
            val timestamp = scoreDate(row.time)
            val text = listOfNotNull(row.targetName().takeIf { inTarget }, timestamp.takeIf { it.isNotBlank() })
                .joinToString(" · ")
            Text(text, Modifier.fitLabel(), color = if (inTarget) Purple else Muted,
                fontSize = 11.sp, lineHeight = 16.sp, fontWeight = FontWeight.Medium)
        }
    }
}
