package io.legado.app.contrast.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.legado.app.contrast.craft.CraftKernel
import io.legado.app.contrast.craft.CraftSpecs
import io.legado.app.contrast.craft.CraftStage
import io.legado.app.contrast.design.Tokens
import io.legado.app.contrast.design.drawSealStamp
import kotlin.math.round

private fun fmt(v: Float): String = (round(v * 1000f) / 1000f).toString()

/** 物料 → 色样（色值来自 Tokens，不写裸 hex）。 */
private fun pigmentOf(material: String): Color = when (material) {
    "inkalizarin" -> Tokens.PigmentAlizarin
    "inkantimony" -> Tokens.PigmentAntimony
    "inkapricot" -> Tokens.PigmentApricot
    "inkashen" -> Tokens.PigmentAshen
    "inkasphalt" -> Tokens.PigmentAsphalt
    "inkazurite" -> Tokens.PigmentAzurite
    else -> Tokens.TextSecondary
}

private fun stageGlyph(stage: CraftStage): String = when (stage) {
    CraftStage.Empty -> "空"
    CraftStage.Ready -> "备"
    CraftStage.Degraded -> "降"
    CraftStage.Failed -> "败"
}

private fun stageColor(stage: CraftStage): Color = when (stage) {
    CraftStage.Empty -> Tokens.TextTertiary
    CraftStage.Ready -> Tokens.BrandCopper
    CraftStage.Degraded -> Tokens.BrandGold
    CraftStage.Failed -> Tokens.TextAccent
}

/**
 * 「工艺折叠实验」：把 6 行 CraftSpec 直接跑在 CraftKernel 上（对应报告 §4 刀一）。
 * 同一六判据状态机，仅参数不同；投事件看 stage / mark / 指标 / 计数。
 * 视觉：大色样球（颜料色取自 Tokens.Pigment*）+ 朱砂 stage 印 + 六色物料 chip。
 */
@Composable
fun CraftLabScreen(onBack: () -> Unit) {
    val specs = CraftSpecs.all
    var idx by remember { mutableIntStateOf(0) }
    val spec = specs[idx]
    var kernel by remember(idx) { mutableStateOf(CraftKernel(spec)) }
    var snap by remember(idx) { mutableStateOf(kernel.snapshot()) }
    var stage by remember(idx) { mutableStateOf(kernel.stage) }
    var mark by remember(idx) { mutableStateOf(kernel.lastMark) }
    var rev by remember(idx) { mutableIntStateOf(0) }

    fun fire(action: CraftKernel.() -> Unit) {
        kernel.action()
        snap = kernel.snapshot()
        stage = kernel.stage
        mark = kernel.lastMark
        rev++
    }

    val pigment = pigmentOf(spec.material)

    Column(Modifier.fillMaxSize()) {
        ScreenTopBar(title = "工艺折叠实验", onBack = onBack)
        Column(
            Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = Tokens.SPACE_PAGE.dp),
        ) {
            Spacer(Modifier.height(10.dp))
            InkText(
                "旧仓 1,502 个 ink*Host 是同一个六判据状态机。对照版只留 1 个 CraftKernel + 6 行 CraftSpec；选一行投事件看回执。",
                color = Tokens.TextTertiary,
                sizeSp = 12f,
                lineHeightSp = 18f,
            )
            Spacer(Modifier.height(12.dp))

            // 六色物料 chip（横滚）
            Row(
                Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                specs.forEachIndexed { i, s ->
                    val on = i == idx
                    Row(
                        Modifier
                            .clip(RoundedCornerShape(Tokens.RADIUS_CHIP.dp))
                            .background(if (on) Tokens.TextPrimary else Tokens.BgSurface.copy(alpha = 0.82f))
                            .border(
                                1.dp,
                                if (on) Tokens.BrandGold.copy(alpha = 0.6f) else Tokens.ColorDivider,
                                RoundedCornerShape(Tokens.RADIUS_CHIP.dp),
                            )
                            .inkButton({ idx = i }, RoundedCornerShape(Tokens.RADIUS_CHIP.dp))
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            Modifier
                                .width(10.dp)
                                .height(10.dp)
                                .clip(RoundedCornerShape(5.dp))
                                .background(pigmentOf(s.material)),
                        )
                        Spacer(Modifier.width(6.dp))
                        InkText(
                            s.material.removePrefix("ink"),
                            color = if (on) Tokens.BgPage else Tokens.TextSecondary,
                            sizeSp = 12f,
                        )
                    }
                }
            }
            Spacer(Modifier.height(12.dp))

            // 色样主卡
            InkPanel(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(Tokens.SPACE_CARD.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Canvas(
                            Modifier
                                .width(84.dp)
                                .height(84.dp),
                        ) {
                            val c = Offset(size.width / 2f, size.height / 2f)
                            val r = size.width * 0.42f
                            // 色样球：高光从左上打来，边缘稍暗，外圈一根金线。
                            drawCircle(
                                brush = Brush.radialGradient(
                                    listOf(
                                        Tokens.BgPage.copy(alpha = 0.85f),
                                        pigment.copy(alpha = 0.94f),
                                        lerp(pigment, Tokens.TextPrimary, 0.38f),
                                    ),
                                    center = Offset(c.x - r * 0.32f, c.y - r * 0.36f),
                                    radius = r * 1.6f,
                                ),
                                radius = r,
                                center = c,
                            )
                            drawCircle(Tokens.BrandGold.copy(alpha = 0.55f), r, c, style = Stroke(1.2f))
                            drawSealStamp(
                                text = stageGlyph(stage),
                                center = Offset(size.width - 15.dp.toPx(), size.height - 15.dp.toPx()),
                                size = 26.dp.toPx(),
                                fill = if (stage == CraftStage.Failed) Tokens.TextPrimary else Tokens.TextAccent,
                            )
                        }
                        Spacer(Modifier.width(14.dp))
                        Column(Modifier.weight(1f)) {
                            InkText(spec.material, sizeSp = 16f, weight = FontWeight.Bold)
                            InkText(
                                "第一参数 [${fmt(spec.primary.min)}, ${fmt(spec.primary.max)}]",
                                color = Tokens.TextTertiary, sizeSp = 11f, lineHeightSp = 16f,
                            )
                            InkText(
                                "第二参数 [${fmt(spec.secondary.min)}, ${fmt(spec.secondary.max)}]",
                                color = Tokens.TextTertiary, sizeSp = 11f, lineHeightSp = 16f,
                            )
                            InkText(
                                "闸门源 ${spec.gateSource}",
                                color = Tokens.BrandCopper, sizeSp = 11f, lineHeightSp = 16f,
                            )
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    InkDivider()
                    Spacer(Modifier.height(10.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        InkText("stage", color = Tokens.TextTertiary, sizeSp = 11f)
                        Spacer(Modifier.width(8.dp))
                        InkText(stage.name, sizeSp = 16f, weight = FontWeight.Bold, color = stageColor(stage))
                        Spacer(Modifier.weight(1f))
                        InkText("mark", color = Tokens.TextTertiary, sizeSp = 11f)
                        Spacer(Modifier.width(8.dp))
                        InkText(mark.name, sizeSp = 14f, weight = FontWeight.SemiBold, color = Tokens.TextAccent)
                    }
                    Spacer(Modifier.height(6.dp))
                    InkText(
                        "a = ${fmt(snap.a)}　b = ${fmt(snap.b)}　指标 = ${fmt(snap.metric)}　闸门 = ${snap.flagActive}",
                        color = Tokens.TextSecondary,
                        sizeSp = 12f,
                        lineHeightSp = 17f,
                    )
                    Spacer(Modifier.height(6.dp))
                    val c = kernel.counts
                    InkText(
                        "事件 ${c.events} · 钳制 ${c.clamped} · 阈 ${c.flag} · 幂等 ${c.idempotent} · 拒收 ${c.rejected} · 失效 ${c.failed} · 成功 ${c.success}",
                        color = Tokens.TextTertiary,
                        sizeSp = 11f,
                        lineHeightSp = 16f,
                    )
                }
            }
            Spacer(Modifier.height(12.dp))

            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                LabButton("投第一参数·中值", Modifier.weight(1f), primary = true) {
                    fire { primary((spec.primary.min + spec.primary.max) / 2f) }
                }
                LabButton("投第二参数·近上界", Modifier.weight(1f)) {
                    fire { secondary(spec.secondary.max - (spec.secondary.max - spec.secondary.min) * 0.05f) }
                }
            }
            Spacer(Modifier.height(8.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                LabButton("投 NaN", Modifier.weight(1f)) { fire { primary(Float.NaN) } }
                LabButton("Reset", Modifier.weight(1f)) { fire { reset() } }
            }
            Spacer(Modifier.height(10.dp))
            InkText("rev = $rev", color = Tokens.TextTertiary, sizeSp = 11f)
            Spacer(Modifier.height(16.dp))
        }
    }
}

@Composable
private fun LabButton(label: String, modifier: Modifier = Modifier, primary: Boolean = false, onClick: () -> Unit) {
    val shape = RoundedCornerShape(Tokens.RADIUS_CHIP.dp)
    Box(
        modifier = modifier
            .clip(shape)
            .background(if (primary) Tokens.TextAccent else Tokens.BgSurface.copy(alpha = 0.85f))
            .border(1.dp, if (primary) Tokens.TextAccent else Tokens.ColorDivider, shape)
            .inkButton(onClick, shape)
            .padding(vertical = 11.dp),
        contentAlignment = Alignment.Center,
    ) {
        InkText(
            label,
            color = if (primary) Tokens.BgPage else Tokens.TextSecondary,
            sizeSp = 13f,
            weight = if (primary) FontWeight.SemiBold else FontWeight.Normal,
        )
    }
}