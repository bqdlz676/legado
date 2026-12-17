package io.legado.app.ui.map.globe.relativity

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.ui.components.ComponentTokens

/**
 * 段3 广义段 · 引力频移示意光谱（高势处谱线蓝移）。
 *
 * 〔口径回源〕数值只取 derivation.json stages[2]（广义段 t_GR）：valueUsPerDay / unit /
 * explain / source 直读装配快照，展示层不另算频差、不换算波长；段口径缺件时回落当前段行视图。
 *
 * 〔波长定位〕横轴为可见光波长 380–780 nm，位置按波长线性比例映射：
 * 左 = 780 nm 红端（长波 · 低频），右 = 380 nm 蓝端（短波 · 高频）；
 * x(λ) = 左沿 + (λMax − λ)/(λMax − λMin) · 带宽。参考谱线取 Balmer / 钠 D 标准波长，
 * 仅作示意定位锚点，不代表实测拍摄光谱。
 *
 * 〔蓝移方向〕高势处卫星钟变快、频率偏高，观测谱线向短波端（画面右侧）偏移；偏移幅度按
 * stages[2].valueUsPerDay 相对示意标尺归一，只驱动视觉位移，面板数字仍直读 derivation。
 *
 * 〔配色 / 动效〕只走暖金 [ComponentTokens.brandGold] 与朱砂 [ComponentTokens.textAccent]，
 * 底与文字走既有 token；频段底纯色分桶 + 透明度分层，不使用线性渐变。
 */
@Composable
fun RelativityRedshiftSpectrum(controller: RelativityDemoController) {
    val stage = controller.dataset.stage(3)
    val fallback = controller.currentRow()
    val value = stage?.valueUsPerDay ?: fallback.value
    val unit = stage?.unit ?: fallback.unit
    val explain = stage?.explain ?: fallback.explain
    val source = stage?.source ?: fallback.source
    // 示意归一标尺：广义分量为正时蓝移位移随其量增大；50 μs/日 为视觉上限，非物理换算系数。
    val shiftFraction = (value / BLUE_SHIFT_SCALE_US_PER_DAY).coerceIn(0.0, 1.0).toFloat()

    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            BasicText(
                text = "引力频移示意 · 高势处谱线蓝移（频率偏高）",
                style = TextStyle(
                    color = ComponentTokens.textSecondary,
                    fontSize = 14.sp,
                    fontFamily = FontFamily.Serif,
                ),
            )
            BasicText(
                text = "示意 · 非实测",
                style = TextStyle(
                    color = ComponentTokens.textTertiary,
                    fontSize = 12.sp,
                    fontFamily = FontFamily.Serif,
                ),
            )
        }

        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 40.dp),
        ) {
            // 频段底：可见光按等波长间隔分桶，纯色 + 透明度分层（无线性渐变）。
            val bandW = size.width / VISIBLE_BANDS
            for (i in 0 until VISIBLE_BANDS) {
                val t = i.toFloat() / (VISIBLE_BANDS - 1)
                drawRect(
                    color = ComponentTokens.bgSurface.copy(alpha = 0.45f + 0.35f * t),
                    topLeft = Offset(i * bandW, 0f),
                    size = Size(bandW, size.height),
                )
            }
            drawRect(
                color = ComponentTokens.colorDivider,
                topLeft = Offset.Zero,
                size = size,
                style = Stroke(width = 1f),
            )

            // 参考谱线：暖金 = 地面参考谱线；朱砂 = 高势处观测谱线，整体向短波端（右）偏移。
            val shiftPx = size.width * BLUE_SHIFT_MAX_FRACTION * shiftFraction
            SpectrumReferenceLines.forEach { (_, lambdaNm) ->
                val x0 = xForLambda(lambdaNm, left = 0f, width = size.width)
                drawLine(
                    color = ComponentTokens.brandGold,
                    start = Offset(x0, 5f),
                    end = Offset(x0, size.height - 5f),
                    strokeWidth = 2f,
                )
                drawLine(
                    color = ComponentTokens.textAccent,
                    start = Offset(x0 + shiftPx, 5f),
                    end = Offset(x0 + shiftPx, size.height - 5f),
                    strokeWidth = 2f,
                )
            }
        }

        // 波长轴标注：左红端长波，右蓝端短波；589 nm 钠线居中参照。
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            AxisLabel("780 nm 红端（长波 · 低频）")
            AxisLabel("589 nm")
            AxisLabel("380 nm 蓝端（短波 · 高频）")
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            LegendSwatch(ComponentTokens.brandGold, "参考谱线（地面钟）")
            LegendSwatch(ComponentTokens.textAccent, "高势处观测谱线（蓝移）")
        }

        BasicText(
            text = "广义分量 $value $unit（$explain）",
            style = TextStyle(
                color = ComponentTokens.textTertiary,
                fontSize = 12.sp,
                fontFamily = FontFamily.Serif,
            ),
        )
        if (source.isNotBlank()) {
            BasicText(
                text = "出处：$source",
                style = TextStyle(
                    color = ComponentTokens.textTertiary,
                    fontSize = 11.sp,
                    fontFamily = FontFamily.Serif,
                ),
            )
        }
    }
}

// ─────────────────────────── 口径常量与映射 ───────────────────────────

/** 可见光波长区间 nm：380 紫 / 蓝端（短波高频）— 780 红端（长波低频）。 */
private const val VISIBLE_NM_MIN = 380.0
private const val VISIBLE_NM_MAX = 780.0

/** 频段底分桶数：等波长间隔，避免七等分纯色块的非比例观感。 */
private const val VISIBLE_BANDS = 10

/**
 * 示意蓝移位移的归一标尺（μs/日）：只把 stages[2].valueUsPerDay 折算成 0..1 的视觉位移权重，
 * 不是频差 / 波长的物理换算系数；面板数字仍直读 derivation，不另算第二套数。
 */
private const val BLUE_SHIFT_SCALE_US_PER_DAY = 50.0

/** 蓝移示意位移上限：带宽的 6%，纯视觉留量，保证谱线不压到对侧边界。 */
private const val BLUE_SHIFT_MAX_FRACTION = 0.06f

/**
 * 参考谱线锚点（标准波长 nm，Balmer 线 + 钠 D 线）：仅用于在波长轴上落位示意，
 * 不对应某颗卫星的实测谱线；名称保留在注释里便于回源核对。
 */
private val SpectrumReferenceLines = listOf(
    "Hα" to 656.28,
    "Na D" to 589.00,
    "Hβ" to 486.13,
    "Hγ" to 434.05,
)

/** 波长 → 横轴位置：λ 越大越靠左（红端），λ 越小越靠右（蓝端）。 */
private fun xForLambda(lambdaNm: Double, left: Float, width: Float): Float {
    val t = (VISIBLE_NM_MAX - lambdaNm) / (VISIBLE_NM_MAX - VISIBLE_NM_MIN)
    return left + t.toFloat().coerceIn(0f, 1f) * width
}

@Composable
private fun AxisLabel(text: String) {
    BasicText(
        text = text,
        style = TextStyle(
            color = ComponentTokens.textTertiary,
            fontSize = 11.sp,
            fontFamily = FontFamily.Serif,
        ),
    )
}

@Composable
private fun LegendSwatch(color: Color, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier
                .width(18.dp)
                .height(2.dp)
                .background(color),
        )
        BasicText(
            text = label,
            style = TextStyle(
                color = ComponentTokens.textSecondary,
                fontSize = 12.sp,
                fontFamily = FontFamily.Serif,
            ),
            modifier = Modifier.padding(start = 6.dp),
        )
    }
}
