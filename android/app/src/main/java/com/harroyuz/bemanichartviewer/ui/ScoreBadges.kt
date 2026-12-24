package com.harroyuz.bemanichartviewer.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.*
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import com.harroyuz.bemanichartviewer.R
import com.harroyuz.bemanichartviewer.data.Game
import com.harroyuz.bemanichartviewer.score.ResultRow
import com.harroyuz.iidxchartviewer.ui.theme.Ink
import com.harroyuz.iidxchartviewer.ui.theme.Muted

// In the DDR app BJM numbers the ranks from AAA (0) to E (15). Flare 0 has no medal.
private val danceRanks = intArrayOf(
    R.drawable.grade_aaa,
    R.drawable.grade_aa_plus, R.drawable.grade_aa, R.drawable.grade_aa_minus,
    R.drawable.grade_a_plus, R.drawable.grade_a, R.drawable.grade_a_minus,
    R.drawable.grade_b_plus, R.drawable.grade_b, R.drawable.grade_b_minus,
    R.drawable.grade_c_plus, R.drawable.grade_c, R.drawable.grade_c_minus,
    R.drawable.grade_d_plus, R.drawable.grade_d, R.drawable.grade_e,
)
private val flareMedals = intArrayOf(
    R.drawable.flare_1, R.drawable.flare_2, R.drawable.flare_3,
    R.drawable.flare_4, R.drawable.flare_5, R.drawable.flare_6,
    R.drawable.flare_7, R.drawable.flare_8, R.drawable.flare_9, R.drawable.flare_ex,
)

internal fun ResultRow.danceRankDrawable() = if (game == Game.DDR) danceRanks.getOrNull(grade) else null
internal fun ResultRow.flareDrawable() = if (game == Game.DDR) flareMedals.getOrNull(flare - 1) else null

private val outline = SolidColor(Color(0xFF27303B))
private val cyan = SolidColor(Color(0xFF62E6FF))
private val green = SolidColor(Color(0xFF83EF90))
private val gold = SolidColor(Color(0xFFFFD652))
private val rainbow = Brush.horizontalGradient(listOf(
    Color(0xFF7DEAFF), Color(0xFFACF6B7), Color(0xFFFFED91), Color(0xFFFFAAEC),
))
private val goldMetal = Brush.verticalGradient(listOf(
    Color(0xFFFFA320), Color(0xFFFFFBA5), Color(0xFFFFB11E), Color(0xFFFFE083),
))
private val silver = Brush.verticalGradient(listOf(Color.White, Color(0xFFA9DCFF), Color.White))

// The stroke and fill share a single text layout and accessibility node, as in DDR Chart Viewer.
@Composable
private fun Lettering(label: String, size: TextUnit, fill: Brush, italic: Boolean = false) {
    var layout by remember(label, size) { mutableStateOf<TextLayoutResult?>(null) }
    BasicText(label, modifier = Modifier.padding(horizontal = if (italic) 2.dp else 1.dp).drawWithContent {
        layout?.let {
            drawText(it, brush = outline, drawStyle = Stroke(size.toPx() * if (italic) .20f else .16f,
                join = StrokeJoin.Round))
        }
        drawContent()
    }, style = TextStyle(brush = fill, fontSize = size, lineHeight = size * 1.25f,
        fontWeight = if (italic) FontWeight.Black else FontWeight.Bold,
        fontStyle = if (italic) FontStyle.Italic else FontStyle.Normal,
        letterSpacing = if (italic) (-.04).em else 0.em),
        maxLines = 1, softWrap = false, onTextLayout = { layout = it })
}

@Composable
internal fun RankBadge(row: ResultRow, size: TextUnit = 14.sp) {
    val resource = row.danceRankDrawable()
    if (resource != null) {
        val painter = painterResource(resource)
        val height = with(LocalDensity.current) { (size * 1.35f).toDp() }
        Image(painter, row.rank, Modifier.height(height).aspectRatio(painter.intrinsicSize.width / painter.intrinsicSize.height))
    } else if (row.rank != "—") {
        val color = when (row.rank) {
            "SS", "AAA+" -> goldMetal
            "S" -> if (row.game == Game.SDVX) rainbow else silver
            "AAA" -> gold
            "AA+", "AA" -> cyan
            "A+", "A" -> SolidColor(Color(0xFFFF94AA))
            "B" -> green
            else -> silver
        }
        Lettering(row.rank, size * 1.18f, color, italic = true)
    }
}

@Composable
internal fun FlareBadge(row: ResultRow, size: TextUnit = 20.sp) {
    val resource = row.flareDrawable() ?: return
    val height = with(LocalDensity.current) { size.toDp() }
    Image(painterResource(resource), "Flare ${row.flareText}", Modifier.height(height).aspectRatio(77f / 87f))
}

internal fun ResultRow.lampName(compact: Boolean): String = when {
    auto -> "AUTO"
    game == Game.DDR -> if (compact) lamp else when (clear) {
        7 -> "Good FC"
        8 -> "Great FC"
        else -> lamp
    }
    game == Game.GTDR -> if (compact) lamp else when (clear) {
        3 -> "FULL COMBO"
        4 -> "EXCELLENT"
        else -> lamp
    }
    compact -> when (clear) {
        1 -> "PLAY"
        2 -> "COMP"
        4 -> "MAXX"
        else -> lamp
    }
    else -> when (clear) {
        3 -> "HARD COMPLETE"
        4 -> "MAXXIVE COMPLETE"
        else -> lamp
    }
}

@Composable
internal fun LampBadge(row: ResultRow, compact: Boolean = false, size: TextUnit = 11.sp) {
    val text = row.lampName(compact)
    when {
        row.game == Game.DDR && row.combo -> Lettering(text, size, when (row.clear) {
            7 -> cyan
            8 -> green
            9 -> gold
            else -> rainbow
        })
        row.game == Game.GTDR && row.combo -> Lettering(text, size, if (row.clear == 4) rainbow else goldMetal, true)
        row.game == Game.SDVX && row.clear > 0 -> {
            val color = when (row.clear) {
                2 -> cyan
                3 -> SolidColor(Color(0xFFFF8D93))
                4 -> SolidColor(Color(0xFFFF9BDF))
                5 -> goldMetal
                6 -> rainbow
                else -> silver
            }
            val shape = CutCornerShape(topStart = 4.dp, bottomEnd = 4.dp)
            Text(text, Modifier.fitLabel().background(Ink, shape).padding(1.dp).background(color, shape)
                .padding(horizontal = if (compact) 3.dp else 5.dp), fontSize = size, lineHeight = size * 1.27f,
                letterSpacing = 0.sp, fontWeight = FontWeight.Black, color = Ink, maxLines = 1, softWrap = false)
        }
        else -> Text(text, fontSize = size, lineHeight = size * 1.3f, color = Muted,
            fontWeight = FontWeight.Medium, letterSpacing = 0.sp, maxLines = 1, softWrap = false)
    }
}

/** Chart selector. Preserve the DDR medal / combo / rank order and the GF/DM achievement. */
@Composable
internal fun ChartBadges(row: ResultRow?, band: Boolean) {
    val description = row?.let {
        listOfNotNull(it.scoreText, it.rank, it.lamp, if (it.flare > 0) "Flare ${it.flareText}" else null)
            .joinToString("，")
    } ?: "暂无成绩"
    Column(Modifier.fillMaxWidth().padding(horizontal = 2.dp).clearAndSetSemantics { contentDescription = description },
        horizontalAlignment = Alignment.CenterHorizontally) {
        val density = LocalDensity.current
        Box(Modifier.height(with(density) { 19.sp.toDp() }), contentAlignment = Alignment.Center) {
            if (row != null) Row(Modifier.fitLabel(), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                if (row.game == Game.DDR) {
                    FlareBadge(row, 17.sp)
                    if (row.combo) LampBadge(row, compact = true, size = 9.sp)
                    RankBadge(row, 9.sp)
                } else {
                    RankBadge(row, 10.sp)
                    LampBadge(row, compact = true, size = 9.sp)
                }
            }
        }
        if (band) {
            Text(row?.scoreText.orEmpty(), Modifier.fitLabel(), color = Ink, fontSize = 10.sp,
                fontWeight = FontWeight.Bold, lineHeight = 13.sp)
        }
    }
}
