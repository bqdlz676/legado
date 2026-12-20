package io.legado.app.ui.book.read.ink

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.ui.components.ComponentTokens
import io.legado.app.ui2.typo.typeface.TypographyTokens

/**
 * D20 选项面板共用排版件（交付 1–6 壳层接线的公共槽）。
 *
 * 颜色只取 [ComponentTokens]；不内联 hex，不另造标题字号体系。
 * 间距沿用半屏面板既有节奏：区块内边距 16dp，区块标题字号 14sp 加粗。
 */
internal object D20PanelSpacing {
    /** 面板左右内边距；理由：与既有 InkHalfSheet 内容槽 16dp 对齐。 */
    const val PANEL_PADDING_DP: Int = 16

    /** 区块标题与正文间距；理由：分组呼吸感，对齐既有编辑面板小节节奏。 */
    const val SECTION_GAP_DP: Int = 12

    /** 同组按钮横向间距；理由：两列等宽按钮不粘连。 */
    const val ROW_GAP_DP: Int = 12

    /** 同组竖向条目间距；理由：列表条目不粘连。 */
    const val ITEM_GAP_DP: Int = 8
}

/** 区块小标题：次级墨色 14sp 衬线加粗。 */
@Composable
internal fun D20SectionTitle(
    text: String,
    modifier: Modifier = Modifier,
) {
    BasicText(
        text = text,
        style = TextStyle(
            color = ComponentTokens.textSecondary,
            fontSize = ComponentTokens.fontSize14,
            fontFamily = TypographyTokens.resolveFamily(TypographyTokens.TITLE),
            fontWeight = FontWeight.Medium,
        ),
        modifier = modifier,
    )
}

/** 面板根列：统一内边距与纵向节奏。 */
@Composable
internal fun D20PanelColumn(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(D20PanelSpacing.PANEL_PADDING_DP.dp),
        verticalArrangement = Arrangement.spacedBy(D20PanelSpacing.SECTION_GAP_DP.dp),
        content = content,
    )
}

/**
 * 横排列表型空态两行文案块（N-003）：标题 + 说明，供目录 / 书摘面板空态复用。
 *
 * 为什么抽成共用件：三处横排空态文案同字号 / 同色阶节奏，写死在各面板必然漂移；
 * 文案唯一出处仍是 [HorizontalEmptyStates.hintFor]，本件只负责排版，不另造文案。
 */
@Composable
internal fun HorizontalEmptyHintBlock(
    hint: HorizontalEmptyStates.HorizontalEmptyHint,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        BasicText(
            text = hint.title,
            style = TextStyle(
                color = ComponentTokens.textPrimary,
                fontSize = ComponentTokens.fontSize14,
                fontFamily = InkFonts.composeFamily,
                fontWeight = FontWeight.Medium,
            ),
        )
        BasicText(
            text = hint.detail,
            style = TextStyle(
                color = ComponentTokens.textTertiary,
                fontSize = ComponentTokens.fontSize12,
                fontFamily = InkFonts.composeFamily,
            ),
        )
    }
}
