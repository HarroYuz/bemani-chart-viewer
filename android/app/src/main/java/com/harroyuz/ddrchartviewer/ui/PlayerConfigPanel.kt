package com.harroyuz.ddrchartviewer.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.sp
import com.harroyuz.ddrchartviewer.domain.*
import java.util.Locale
import com.harroyuz.bemanichartviewer.player.SharedPlayerConfig
import com.harroyuz.bemanichartviewer.player.SharedPlayerChoice

internal fun PlayerSettings.speedLabel(): String = if (speedMode == SpeedMode.REAL_SPEED) "Real Speed $realSpeed" else "Speed Rate ${String.format(Locale.ROOT, "%.2f", speed)}×"
internal fun PlayerSettings.summary(mode: PlayMode): String = buildList {
    add(speedLabel()); add("高度 $fieldHeight")
    if (constant) add("Constant ${constantMs}ms")
    if (mirror) add("MIRROR")
    if (reverse) add("REVERSE")
    if (flip && mode == PlayMode.DP) add("FLIP")
}.joinToString(" · ")

@Composable
internal fun PlayerConfigPanel(
    settings: PlayerSettings, mode: PlayMode, expanded: Boolean, onExpanded: (Boolean) -> Unit,
    onChange: (PlayerSettings) -> Unit, onRotaryStart: (PlayerNumber, Offset) -> Unit,
    onRotaryMove: (Offset) -> Unit, onRotaryEnd: () -> Unit, maximumPanelHeight: Dp, modifier: Modifier = Modifier,
    referenceBpm: Double, thirdPartyMainBpm: Boolean,
) {
    val useRealSpeed = settings.speedMode == SpeedMode.REAL_SPEED
    SharedPlayerConfig(settings.summary(mode), expanded, onExpanded, maximumPanelHeight, modifier) {
        Text("静音预览 · 长按数值旋转调节", color = Muted, fontSize = 10.sp,
            modifier = Modifier.padding(bottom = 4.dp))
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Choice("Real Speed", useRealSpeed) { onChange(settings.copy(speedMode = SpeedMode.REAL_SPEED)) }
                    Spacer(Modifier.width(4.dp))
                    Choice("Speed Rate", !useRealSpeed) { onChange(settings.copy(speedMode = SpeedMode.HI_SPEED)) }
                    Spacer(Modifier.weight(1f))
                    PlayerNumberControl(
                        label = if (useRealSpeed) "Real Speed（10～2000，步长 1）" else "Speed Rate（0.25～8.00，步长 0.01×）",
                        value = if (useRealSpeed) settings.realSpeed.toString() else String.format(Locale.ROOT, "%.2f", settings.speed),
                        decimal = !useRealSpeed,
                        onValue = { text -> if (useRealSpeed) text.toIntOrNull()?.takeIf { it in 10..2000 }?.let { onChange(settings.copy(realSpeed = it)); true } ?: false
                            else text.toFloatOrNull()?.takeIf { it in .25f..8f }?.let { onChange(settings.copy(speed = it)); true } ?: false },
                        onDecrease = { onChange(if (useRealSpeed) settings.copy(realSpeed = settings.realSpeed - 1) else settings.copy(speed = settings.speed - .01f)) },
                        onIncrease = { onChange(if (useRealSpeed) settings.copy(realSpeed = settings.realSpeed + 1) else settings.copy(speed = settings.speed + .01f)) },
                        onRotaryStart = { onRotaryStart(PlayerNumber.SPEED, it) }, onRotaryMove = onRotaryMove, onRotaryEnd = onRotaryEnd,
                    )
                }
                if (useRealSpeed && thirdPartyMainBpm) {
                    Text("参考主 BPM：${referenceBpm.toString().removeSuffix(".0")}（3icecream）",
                        color = Muted, fontSize = 10.sp)
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    AutoScrollingText("谱面区域高度", color = Muted, fontSize = 12.sp, modifier = Modifier.weight(1f))
                    PlayerNumberControl("谱面区域高度（200～1000，步长 1）", settings.fieldHeight.toString(), false,
                        onValue = { text -> text.toIntOrNull()?.takeIf { it in 200..1000 }?.let { onChange(settings.copy(fieldHeight = it)); true } ?: false },
                        onDecrease = { onChange(settings.copy(fieldHeight = settings.fieldHeight - 1)) },
                        onIncrease = { onChange(settings.copy(fieldHeight = settings.fieldHeight + 1)) },
                        onRotaryStart = { onRotaryStart(PlayerNumber.HEIGHT, it) }, onRotaryMove = onRotaryMove, onRotaryEnd = onRotaryEnd)
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Choice("Constant", settings.constant) { onChange(settings.copy(constant = !settings.constant)) }
                    Spacer(Modifier.weight(1f))
                    PlayerNumberControl("Constant 提前淡入（100～3000 ms，步长 10 ms）", settings.constantMs.toString(), false,
                        onValue = { text -> text.toIntOrNull()?.takeIf { it in 100..3000 && it % 10 == 0 }?.let { onChange(settings.copy(constantMs = it)); true } ?: false },
                        onDecrease = { onChange(settings.copy(constantMs = settings.constantMs - 10)) },
                        onIncrease = { onChange(settings.copy(constantMs = settings.constantMs + 10)) },
                        onRotaryStart = { onRotaryStart(PlayerNumber.CONSTANT, it) }, onRotaryMove = onRotaryMove, onRotaryEnd = onRotaryEnd)
                }
                Row(Modifier.padding(vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Choice("MIRROR", settings.mirror) { onChange(settings.copy(mirror = !settings.mirror)) }
                    Choice("REVERSE", settings.reverse) { onChange(settings.copy(reverse = !settings.reverse)) }
                    if (mode == PlayMode.DP) Choice("FLIP", settings.flip) { onChange(settings.copy(flip = !settings.flip)) }
                }
    }
}

@Composable
private fun Choice(label: String, selected: Boolean, action: () -> Unit) =
    SharedPlayerChoice(label, selected, action)
