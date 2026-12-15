package io.legado.app.contrast.ui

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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.legado.app.contrast.craft.CraftKernel
import io.legado.app.contrast.craft.CraftSpecs
import io.legado.app.contrast.design.Tokens
import kotlin.math.round

private fun fmt(v: Float): String = (round(v * 1000f) / 1000f).toString()

/**
 * 「工艺折叠实验」：把 6 行 CraftSpec 直接跑在 CraftKernel 上（对应报告 §4 刀一）。
 * 同一六判据状态机，仅参数不同；投事件看 stage / mark / 指标 / 计数。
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

    Column(
        Modifier
            .fillMaxSize()
            .background(Tokens.BgPage)
            .padding(horizontal = Tokens.SPACE_PAGE.dp),
    ) {
        Spacer(Modifier.height(14.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            InkText(
                "‹ 书架",
                Modifier
                    .tapable(onBack)
                    .padding(vertical = 6.dp),
                color = Tokens.TextSecondary,
                sizeSp = 15f,
            )
            Spacer(Modifier.weight(1f))
            InkText("工艺折叠实验", sizeSp = 17f, weight = FontWeight.SemiBold)
            Spacer(Modifier.weight(1f))
            Spacer(Modifier.width(44.dp))
        }
        Spacer(Modifier.height(8.dp))
        InkText(
            "旧仓 1,502 个 ink*Host 是同一个六判据状态机。对照版只留 1 个 CraftKernel + 6 行 CraftSpec；选一行投事件看回执。",
            color = Tokens.TextTertiary,
            sizeSp = 12f,
            lineHeightSp = 18f,
        )
        Spacer(Modifier.height(10.dp))
        Row(
            Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            specs.forEachIndexed { i, s ->
                val on = i == idx
                Box(
                    Modifier
                        .clip(RoundedCornerShape(Tokens.RADIUS_CHIP.dp))
                        .background(if (on) Tokens.TextAccent else Tokens.BgSurface)
                        .border(1.dp, Tokens.ColorDivider, RoundedCornerShape(Tokens.RADIUS_CHIP.dp))
                        .tapable { idx = i }
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                ) {
                    InkText(
                        s.material.removePrefix("ink"),
                        color = if (on) Tokens.BgPage else Tokens.TextSecondary,
                        sizeSp = 12f,
                    )
                }
            }
        }
        Spacer(Modifier.height(12.dp))
        InkPanel(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(Tokens.SPACE_CARD.dp)) {
                InkText(spec.material, sizeSp = 16f, weight = FontWeight.Bold)
                InkText(
                    "第一参数 [${spec.primary.min}, ${spec.primary.max}] · 第二参数 [${spec.secondary.min}, ${spec.secondary.max}] · 闸门源 ${spec.gateSource}",
                    color = Tokens.TextTertiary,
                    sizeSp = 11f,
                    lineHeightSp = 16f,
                )
                Spacer(Modifier.height(8.dp))
                InkText("状态 stage = $stage", sizeSp = 15f, weight = FontWeight.SemiBold)
                InkText("回执 mark = $mark", color = Tokens.TextAccent, sizeSp = 14f)
                InkText(
                    "a = ${fmt(snap.a)}　b = ${fmt(snap.b)}　指标 = ${fmt(snap.metric)}　闸门 = ${snap.flagActive}",
                    color = Tokens.TextSecondary,
                    sizeSp = 13f,
                )
                val c = kernel.counts
                InkText(
                    "事件 ${c.events} · 钳制 ${c.clamped} · 阈 ${c.flag} · 幂等 ${c.idempotent} · 拒收 ${c.rejected} · 失效 ${c.failed} · 成功 ${c.success}",
                    color = Tokens.TextTertiary,
                    sizeSp = 11f,
                    lineHeightSp = 16f,
                )
            }
        }
        Spacer(Modifier.height(10.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            LabButton("投第一参数·中值", Modifier.weight(1f)) {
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
    }
}

@Composable
private fun LabButton(label: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(Tokens.RADIUS_CHIP.dp))
            .background(Tokens.BgSurface)
            .border(1.dp, Tokens.ColorDivider, RoundedCornerShape(Tokens.RADIUS_CHIP.dp))
            .tapable(onClick)
            .padding(vertical = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        InkText(label, color = Tokens.TextSecondary, sizeSp = 13f)
    }
}