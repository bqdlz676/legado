package io.legado.app.ui.map.globe.astro.ui.cosmo

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.ui.map.globe.GlobeTokens
import io.legado.app.ui.map.globe.astro.cosmo.CosmoParams
import io.legado.app.ui.map.globe.astro.cosmo.CosmoState

/**
 * 底部历法牌（道相屏幕挂件；§4.2.5、§4.7.6/7）。
 *
 * 〔字号 / 间距硬线〕卡标题 16sp，正文 14sp（字号下限，不随缩放变小）；行间距 8dp（间距下限）；
 * 颜色只引 [GlobeTokens] token：正文 textSecondary，律名未加强调时 textTertiary（§4.3 第 5 条）。
 *
 * 〔空态（§4.4 第 6 条）〕年 / 月 / 日干支取不到（如公元前纪年回退）时该段不渲染，
 * 不留 "null" 串、不编错年；可空字段缺值整段隐藏。
 *
 * @param state 当前道相状态；null = 未入道相，历法牌不渲染（零残留，冲突 13）。
 */
@Composable
fun CalendarPlate(
    state: CosmoState?,
    modifier: Modifier = Modifier,
) {
    if (state == null) return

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
            .background(
                Color(GlobeTokens.bgSurface),
                RoundedCornerShape(CosmoParams.CARD_RADIUS_DP.dp),
            )
            .padding(CosmoParams.LABEL_GAP_DP.dp),
        verticalArrangement = Arrangement.spacedBy(CosmoParams.LIST_SPACING_DP.dp),
    ) {
        BasicText(
            text = title,
            style = TextStyle(
                color = Color(GlobeTokens.brandGold),
                fontSize = CosmoParams.PANEL_TITLE_FONT_SP.sp,
                fontFamily = FontFamily.Serif,
            ),
        )
        BasicText(
            text = segments.joinToString(" · "),
            style = TextStyle(
                color = Color(GlobeTokens.textSecondary),
                fontSize = CosmoParams.PANEL_BODY_FONT_SP.sp,
                fontFamily = FontFamily.Serif,
            ),
        )
    }
}
