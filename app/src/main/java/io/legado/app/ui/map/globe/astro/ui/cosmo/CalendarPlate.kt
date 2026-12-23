package io.legado.app.ui.map.globe.astro.ui.cosmo

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.ui.book.read.ink.InkFonts
import io.legado.app.ui.map.globe.GlobeTokens
import io.legado.app.ui.map.globe.astro.cosmo.CosmoParams
import io.legado.app.ui.map.globe.astro.cosmo.CosmoState
import io.legado.app.ui.map.globe.astro.cosmo.CosmoWidgetPhase

/**
 * 底部历法牌（道相屏幕挂件；§4.2.5、§4.7.6/7）。
 *
 * 〔字号 / 间距硬线〕卡标题 16sp，正文 14sp（字号下限，不随缩放变小）；行间距 8dp（间距下限）；
 * 颜色只引 [GlobeTokens] token：正文 textSecondary，律名未加强调时 textTertiary（§4.3 第 5 条）。
 *
 * 〔空态（§4.4 第 6 条）〕年 / 月 / 日干支取不到（如公元前纪年回退）时该段不渲染，
 * 不留 "null" 串、不编错年；可空字段缺值整段隐藏。
 *
 * 〔三态〕悬停：加 1px 暖金细边（token 派生 alpha，不新增色号）；按下：整体 alpha 乘 0.86；
 * 禁用：乘 0.38 且不挂点击（手势穿透，不留假点击）。
 *
 * @param state 当前道相状态；null = 未入道相，历法牌不渲染（零残留，冲突 13）。
 * @param enabled 是否可交互；禁用态不响应点击与悬停。
 * @param onOpen 轻点开月令卡；null = 纯展示件（不挂点击修饰）。
 */
@Composable
fun CalendarPlate(
    state: CosmoState?,
    enabled: Boolean = true,
    onOpen: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    if (state == null) return
    val interaction = rememberCosmoInteraction()
    val phase = rememberCosmoPhase(enabled = enabled, source = interaction)
    val shape = RoundedCornerShape(CosmoParams.CARD_RADIUS_DP.dp)
    // 悬停细边：只在悬停态亮，其余态为全透明同宽描边，避免尺寸跳动。
    val edgeAlpha = if (phase == CosmoWidgetPhase.HOVER) 0.35f else 0f

    // 正文段：逐项判空，空段不进牌面；时干支一期不显（§4.6.2.6 可空项）。
    val segments = buildList {
        state.yearGanzhi.takeIf { it.isNotEmpty() }?.let { add("${it}年") }
        state.monthGanzhi.takeIf { it.isNotEmpty() }?.let { add("${it}月") }
        state.dayGanzhi.takeIf { it.isNotEmpty() }?.let { add("${it}日") }
        add("${state.guaQi.guaName}卦")
        add("${state.reigningElement.element}旺")
        add("音比${state.lü.lüName}")
        state.documentaryXiu?.takeIf { it.isNotEmpty() }?.let { add("文献·$it") }
    }

    val title = buildString {
        append(state.jieqi.name)
        state.yueLing?.monthName?.takeIf { it.isNotEmpty() }?.let { append(" · $it") }
    }

    Column(
        modifier = modifier
            .cosmoInteractive(interaction, enabled, onOpen)
            .alpha(phase.alpha())
            .background(Color(GlobeTokens.bgSurface), shape)
            .border(1.dp, Color(GlobeTokens.brandGold).copy(alpha = edgeAlpha), shape)
            .semantics {
                contentDescription = "历法牌·$title·${phase.label()}"
                if (!enabled) disabled()
            }
            .padding(CosmoParams.LABEL_GAP_DP.dp),
        verticalArrangement = Arrangement.spacedBy(CosmoParams.LIST_SPACING_DP.dp),
    ) {
        BasicText(
            text = title,
            style = TextStyle(
                color = Color(GlobeTokens.brandGold),
                fontSize = CosmoParams.PANEL_TITLE_FONT_SP.sp,
                fontFamily = InkFonts.composeTitleFamily,
            ),
        )
        BasicText(
            text = segments.joinToString(" · "),
            style = TextStyle(
                color = Color(GlobeTokens.textSecondary),
                fontSize = CosmoParams.PANEL_BODY_FONT_SP.sp,
                fontFamily = InkFonts.composeFamily,
            ),
        )
    }
}
