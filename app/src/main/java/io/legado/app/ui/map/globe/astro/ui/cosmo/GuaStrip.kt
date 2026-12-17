package io.legado.app.ui.map.globe.astro.ui.cosmo

import androidx.compose.animation.core.spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.ui.book.read.ink.InkFonts
import io.legado.app.ui.card.CardTokens
import io.legado.app.ui.map.globe.GlobeTokens
import io.legado.app.ui.map.globe.astro.cosmo.CosmoParams
import io.legado.app.ui.map.globe.astro.cosmo.CosmoState
import io.legado.app.ui.map.globe.astro.cosmo.CosmoWidgetPhase
import io.legado.app.ui.map.globe.astro.cosmo.Guaqi

/**
 * 左缘十二消息卦卦条（道相刻度件；冲突 14 第 1 条）。
 *
 * 〔连续 vs 吸附〕卦条随直射点纬度连续推进，不吸附、不跳卦；当令卦高亮随相位连续过渡。
 * 吸附规则只属节气盘操作件，本件不混用（冲突 14 第 2 条）。
 *
 * 〔规格锚点〕卦名字号 14sp（§4.2.4，字号下限）；每条热区高 48dp、宽 ≥48dp（§4.2.4 / §4.7.5）；
 * 行间距 8dp（§4.7.7）；当令条 brandGold，非当令 textTertiary（§4.3 第 3 条）；颜色零裸 hex。
 *
 * 〔降级消费（冲突 20 第三档）〕[stripStatic] = true 时停连续推进动画、只留静态高亮：
 * 这是降级阶梯 L3 在挂件侧唯一可观测的行为差，所以必须由宿主把档位传进来，不能在本件内部读控制器。
 *
 * 〔三态〕悬停：当行提亮到 HOVER_LIFT；按下：alpha 乘 0.86；禁用：乘 0.38 且不挂手势（手势穿透给下层）。
 *
 * @param state 当前道相状态；null = 未入道相，卦条不渲染（零残留，冲突 13）。
 * @param enabled 是否可交互；禁用态不响应点击与悬停。
 * @param stripStatic 降级 L3：停推进动画，只留静态高亮。
 * @param onGuaTap 点选某一卦；null = 纯刻度展示（不挂点击修饰，手势穿透）。
 */
@Composable
fun GuaStrip(
    state: CosmoState?,
    enabled: Boolean = true,
    stripStatic: Boolean = false,
    onGuaTap: ((Guaqi.GuaQi) -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    if (state == null) return

    val activeBranch = state.guaQi.monthBranch
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(CosmoParams.LIST_SPACING_DP.dp),
    ) {
        Guaqi.GUAQI_TABLE.forEach { gua ->
            // 单条点击动作在此绑定卦值；null 时整条不挂点击修饰，手势穿透给底图。
            val tapAction: (() -> Unit)? = if (onGuaTap == null) null else ({ onGuaTap(gua) })
            GuaRow(
                gua = gua,
                active = gua.monthBranch == activeBranch,
                enabled = enabled,
                stripStatic = stripStatic,
                onTap = tapAction,
            )
        }
    }
}

/**
 * 单条消息卦：卦名 + 六爻自下而上；高亮 alpha 连续过渡，不跳变。
 *
 * 为什么 stripStatic 走「直接给目标值」而不是把动画时长调 0：动画时长 0 仍会每帧起动画，
 * 掉帧时反而更贵；静态档就是要彻底不跑动画，只落一个定值。
 */
@Composable
private fun GuaRow(
    gua: Guaqi.GuaQi,
    active: Boolean,
    enabled: Boolean,
    stripStatic: Boolean,
    onTap: (() -> Unit)?,
) {
    val interaction = rememberCosmoInteraction()
    val phase = rememberCosmoPhase(enabled = enabled, source = interaction)
    val target = if (active) 1f else CosmoParams.ANCHOR_ALPHA_DORMANT
    val animated by animateFloatAsState(
        targetValue = target,
        animationSpec = spring(
            dampingRatio = CardTokens.cardSpringDamping,
            stiffness = CardTokens.cardSpringStiffness,
        ),
        label = "guaRowHighlight",
    )
    val highlight = if (stripStatic) target else animated
    // 悬停提亮：非当令条抬到 HOVER_LIFT，当令条本就满值不压暗；按下/禁用的乘子统一由 phase 表给。
    val hoverLift = if (phase == CosmoWidgetPhase.HOVER) maxOf(highlight, HOVER_LIFT) else highlight
    val paintAlpha = hoverLift * phase.alpha()
    val base = if (active) Color(GlobeTokens.brandGold) else Color(GlobeTokens.textTertiary)
    val description = "${gua.guaName}卦·${phase.label()}"

    Row(
        modifier = Modifier
            .height(CosmoParams.HIT_ZONE_SIDE_DP.dp)
            .width(CosmoParams.HIT_ZONE_SIDE_DP.dp * 1.6f)
            .cosmoInteractive(interaction, enabled, onTap)
            .semantics {
                contentDescription = description
                if (!enabled) disabled()
                selected = active
            },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BasicText(
            text = gua.guaName,
            style = TextStyle(
                color = base.copy(alpha = paintAlpha.coerceIn(0f, 1f)),
                fontSize = CosmoParams.GUA_LABEL_FONT_SP.sp,
                fontFamily = InkFonts.composeFamily,
            ),
        )
        Spacer(Modifier.width(CosmoParams.LABEL_GAP_DP.dp))
        YaoColumn(yaoStatus = gua.yaoStatus, color = base.copy(alpha = paintAlpha.coerceIn(0f, 1f)))
    }
}

/** 悬停提亮的目标 alpha：非当令条 0.42 → 0.85，够看出提亮，又不至于和当令条抢。 */
private const val HOVER_LIFT: Float = 0.85f

/** 六爻自下而上：阳爻实金杠，阴爻断开两截；爻位顺序与 [Guaqi.GuaQi.yaoStatus] 一致（T3 第 2 条）。 */
@Composable
private fun YaoColumn(yaoStatus: List<Boolean>, color: Color) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        yaoStatus.asReversed().forEach { yang ->
            Box(Modifier.width(24.dp).height(2.dp)) {
                if (yang) {
                    Box(Modifier.width(24.dp).height(2.dp).background(color))
                } else {
                    Row {
                        Box(Modifier.width(10.dp).height(2.dp).background(color))
                        Spacer(Modifier.width(4.dp))
                        Box(Modifier.width(10.dp).height(2.dp).background(color))
                    }
                }
            }
        }
    }
}
