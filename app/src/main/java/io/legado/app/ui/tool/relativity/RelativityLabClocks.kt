package io.legado.app.ui.tool.relativity

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.core.relativity.ClockPairDrift
import io.legado.app.ui.book.read.ink.InkFonts
import io.legado.app.ui.components.contract.ComponentSystemParams
import io.legado.app.ui.components.ComponentTokens
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Locale

/**
 * 双钟并排演示 + 晶振 / 相对论分栏陈列（R2 口径红线）。
 *
 * - 地面参考钟 = 用户手机系统钟（[System.currentTimeMillis]），相对论基准恒零；
 * - 卫星钟相对论一路只按当前高度净日差随时间累计，经 [ClockPairDrift] 内核出样本；
 * - 手机晶振一路（ppm）单独成列，**不与相对论项相加、不抵补**；两路数值在本卡片下分栏陈列。
 * - 量级提示回源 observer_runtime.json「肉眼与普通秒表不可辨」口径。
 */
@Composable
fun LabDualClockCard(data: RelativityLabSnapshot, altitudeKm: Double) {
    var nowMillis by remember { mutableStateOf(System.currentTimeMillis()) }
    val startMillis = remember { System.currentTimeMillis() }
    LaunchedEffect(Unit) {
        while (true) {
            nowMillis = System.currentTimeMillis()
            delay(100L)
        }
    }

    val netUsPerDay = data.curve.netAt(altitudeKm)
    val ppm = data.separationItems.firstNotNullOfOrNull { it.typicalPpm } ?: 20.0
    val drift = ClockPairDrift.drift(
        ClockPairDrift.ClockPairDriftRequest(
            startUtcMillis = startMillis,
            endUtcMillis = nowMillis,
            tickMillis = 1_000L,
            satelliteNetUsPerDay = netUsPerDay,
            phonePpm = ppm,
        ),
    )
    val relativityOffsetUs = drift.samples.lastOrNull()?.satelliteRelativityDriftUs ?: 0.0
    val clockFormat = remember { SimpleDateFormat("HH:mm:ss", Locale.getDefault()) }

    LabCardShell(title = "双钟并排演示", subtitle = data.referenceClockLabel) {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            ClockColumn(
                header = "地面参考钟",
                time = clockFormat.format(nowMillis),
                line1 = "基准偏移 0.0000 μs/日",
                line2 = data.referenceClockLabel,
                accent = ComponentTokens.textSecondary,
                modifier = Modifier.weight(1f),
            )
            ClockColumn(
                header = "卫星钟",
                time = clockFormat.format(nowMillis),
                line1 = "相对论累计 ${formatSigned(relativityOffsetUs)} μs",
                line2 = "净日差 ${formatSigned(netUsPerDay)} μs/日",
                accent = ComponentTokens.brandGold,
                modifier = Modifier.weight(1f),
            )
        }
        if (data.measurableNote.isNotBlank()) {
            BasicText(
                text = data.measurableNote,
                style = TextStyle(
                    color = ComponentTokens.textTertiary,
                    fontSize = 11.sp,
                    fontFamily = InkFonts.composeFamily,
                ),
            )
        }
    }
}

/** 单列钟面：标题 + 大字号系统时间 + 两行口径注。 */
@Composable
private fun ClockColumn(
    header: String,
    time: String,
    line1: String,
    line2: String,
    accent: Color,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .border(1.dp, ComponentTokens.colorDivider, RoundedCornerShape(ComponentSystemParams.RADIUS_CARD_DP.dp))
            .padding(12.dp),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            BasicText(
                text = header,
                style = TextStyle(color = ComponentTokens.textSecondary, fontSize = 12.sp, fontFamily = InkFonts.composeFamily),
            )
            BasicText(
                text = time,
                style = TextStyle(
                    color = ComponentTokens.textPrimary,
                    fontSize = 22.sp,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.SemiBold,
                ),
            )
            BasicText(
                text = line1,
                style = TextStyle(color = accent, fontSize = 12.sp, fontFamily = FontFamily.Monospace),
            )
            BasicText(
                text = line2,
                style = TextStyle(color = ComponentTokens.textTertiary, fontSize = 11.sp, fontFamily = InkFonts.composeFamily),
            )
        }
    }
}

/**
 * 晶振 / 相对论分栏卡片：两路独立记账，分列展示，禁止合并成一个残差。
 * 条目回源 observer_runtime.json clock_separation.items[] 与 rule。
 */
@Composable
fun LabSeparationCard(data: RelativityLabSnapshot) {
    if (data.separationItems.isEmpty()) return
    val crystal = data.separationItems.firstOrNull { it.typicalPpm != null }
    val relativity = data.separationItems.firstOrNull { it.components != null }

    LabCardShell(title = "晶振漂移与相对论效应 · 分列陈列", subtitle = "两项独立记账，不混进同一个数") {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            SeparationBox(
                title = crystal?.item ?: "手机晶振日漂",
                unit = crystal?.unit ?: "ppm；秒/日",
                body = buildString {
                    if (crystal?.typicalPpm != null) {
                        append("±${crystal.typicalPpm.toInt()} ppm")
                        if (crystal.typicalDriftSecondsPerDay != null) {
                            append(" ≈ ${String.format("%.3f", crystal.typicalDriftSecondsPerDay)} 秒/日")
                        }
                        append('\n')
                    }
                    append(crystal?.nature ?: "本地硬件器件误差，与轨道速度和引力势无关")
                },
                accent = ComponentTokens.textSecondary,
                modifier = Modifier.weight(1f),
            )
            SeparationBox(
                title = relativity?.item ?: "相对论效应",
                unit = relativity?.unit ?: "μs/日",
                body = buildString {
                    append(relativity?.nature ?: "狭义变慢 + 广义变快 + 偏心项合成")
                    relativity?.components?.let { components ->
                        append("\n分量：").append(components.joinToString("、"))
                    }
                },
                accent = ComponentTokens.brandGold,
                modifier = Modifier.weight(1f),
            )
        }
        if (data.separationRule.isNotBlank()) {
            BasicText(
                text = data.separationRule,
                style = TextStyle(
                    color = ComponentTokens.textSecondary,
                    fontSize = 11.sp,
                    fontFamily = InkFonts.composeFamily,
                ),
            )
        }
        if (data.phoneDriftNote.isNotBlank()) {
            BasicText(
                text = data.phoneDriftNote,
                style = TextStyle(
                    color = ComponentTokens.textAccent,
                    fontSize = 11.sp,
                    fontFamily = InkFonts.composeFamily,
                ),
            )
        }
    }
}

/** 分栏单盒：标题 + 单位 + 正文。 */
@Composable
private fun SeparationBox(
    title: String,
    unit: String,
    body: String,
    accent: Color,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .border(1.dp, ComponentTokens.colorDivider, RoundedCornerShape(ComponentSystemParams.RADIUS_CARD_DP.dp))
            .padding(12.dp),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            BasicText(
                text = title,
                style = TextStyle(color = ComponentTokens.textPrimary, fontSize = 13.sp, fontFamily = InkFonts.composeTitleFamily, fontWeight = FontWeight.SemiBold),
            )
            BasicText(
                text = unit,
                style = TextStyle(color = accent, fontSize = 11.sp, fontFamily = FontFamily.Monospace),
            )
            BasicText(
                text = body,
                style = TextStyle(color = ComponentTokens.textSecondary, fontSize = 11.sp, fontFamily = InkFonts.composeFamily),
            )
        }
    }
}

/** 卡片外壳：绢帛面 + 1dp 描边 + 标题行 + 内容列。 */
@Composable
private fun LabCardShell(
    title: String,
    subtitle: String,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(ComponentTokens.bgSurface, RoundedCornerShape(ComponentSystemParams.RADIUS_CARD_DP.dp))
            .border(1.dp, ComponentTokens.colorDivider, RoundedCornerShape(ComponentSystemParams.RADIUS_CARD_DP.dp))
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            BasicText(
                text = title,
                style = TextStyle(
                    color = ComponentTokens.textPrimary,
                    fontSize = 15.sp,
                    fontFamily = InkFonts.composeTitleFamily,
                    fontWeight = FontWeight.SemiBold,
                ),
            )
            if (subtitle.isNotBlank()) {
                BasicText(
                    text = subtitle,
                    style = TextStyle(color = ComponentTokens.textTertiary, fontSize = 11.sp, fontFamily = InkFonts.composeFamily),
                )
            }
        }
        content()
    }
}
