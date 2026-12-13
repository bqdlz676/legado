package io.legado.app.ui.main.bookshelf

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import io.legado.app.ui.card.CardTokens

/**
 * 局部级失败提示块（裁定 2026-12-13 §二.5，R-V-1331）。
 *
 * 分级口径：
 *  - 整页级失败 = 页面主体无内容可显示（书架读不出来 / 空架且无缓存）→ 320dp 宽卡，落点 [StateFallback]；
 *  - 局部级失败 = 主体仍可用、仅某个附属区域缺数据（如每日一诗语料缺件）→ 本 96dp 高提示块，
 *    不弹占满屏的大卡打断阅读。判不准时按局部处理，少打断。
 *
 * 造型：纸白底、[CardTokens.cardRadius] 16dp 圆角、1px 朱砂描边（R-V-1331）；主文案 12sp 副文茶褐，
 * 可选次按钮用朱砂字提示可恢复。色值只取 [CardTokens] / [ShelfTokens]，不另造 hex。
 */
@Composable
fun ShelfLocalFailureHint(
    message: String,
    modifier: Modifier = Modifier,
    actionLabel: String? = null,
    onAction: () -> Unit = {},
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(ShelfTokens.FAILURE_LOCAL_HINT_HEIGHT_DP.dp)
            .clip(RoundedCornerShape(CardTokens.cardRadius))
            .background(CardTokens.cardPaper)
            .border(
                CardTokens.glassBorderWidth,
                CardTokens.cinnabar,
                RoundedCornerShape(CardTokens.cardRadius),
            )
            .padding(horizontal = 16.dp),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            BasicText(
                text = message,
                style = TextStyle(
                    color = ShelfTokens.textSecondary,
                    fontSize = CardTokens.text12,
                    fontFamily = ShelfTokens.serifBody,
                ),
            )
            if (!actionLabel.isNullOrBlank()) {
                BasicText(
                    text = actionLabel,
                    style = TextStyle(
                        color = ShelfTokens.textAccent,
                        fontSize = CardTokens.text12,
                        fontFamily = ShelfTokens.serifBody,
                    ),
                    modifier = Modifier.pointerInput(Unit) {
                        detectTapGestures(onTap = { onAction() })
                    },
                )
            }
        }
    }
}
