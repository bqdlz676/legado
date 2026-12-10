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
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.ui.card.CardTokens
import io.legado.app.ui.map.globe.GlobeTokens
import io.legado.app.ui.map.globe.astro.cosmo.CosmoParams
import io.legado.app.ui.map.globe.astro.cosmo.CosmoState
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
 * @param state 当前道相状态；null = 未入道相，卦条不渲染（零残留，冲突 13）。
 */
@Composable
fun GuaStrip(
    state: CosmoState?,
    modifier: Modifier = Modifier,
) {
    if (state == null) return

    val activeBranch = state.guaQi.monthBranch
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(CosmoParams.LIST_SPACING_DP.dp),
    ) {
        Guaqi.GUAQI_TABLE.forEach { gua ->
            GuaRow(
                gua = gua,
                active = gua.monthBranch == activeBranch,
            )
        }
    }
}

/** 单条消息卦：卦名 + 六爻自下而上；高亮 alpha 连续过渡，不跳变。 */
@Composable
private fun GuaRow(gua: Guaqi.GuaQi, active: Boolean) {
    val highlight by animateFloatAsState(
        targetValue = if (active) 1f else CosmoParams.ANCHOR_ALPHA_DORMANT,
        animationSpec = spring(
            dampingRatio = CardTokens.cardSpringDamping,
            stiffness = CardTokens.cardSpringStiffness,
        ),
        label = "guaRowHighlight",
    )
    val base = if (active) Color(GlobeTokens.brandGold) else Color(GlobeTokens.textTertiary)

    Row(
        modifier = Modifier
            .height(CosmoParams.HIT_ZONE_SIDE_DP.dp)
            .width(CosmoParams.HIT_ZONE_SIDE_DP.dp * 1.6f),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BasicText(
            text = gua.guaName,
            style = TextStyle(
                color = base.copy(alpha = highlight),
                fontSize = CosmoParams.GUA_LABEL_FONT_SP.sp,
                fontFamily = FontFamily.Serif,
            ),
        )
        Spacer(Modifier.width(CosmoParams.LABEL_GAP_DP.dp))
        YaoColumn(yaoStatus = gua.yaoStatus, color = base.copy(alpha = highlight))
    }
}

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
