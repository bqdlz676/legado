package io.legado.app.ui.book.read.ink

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.ui.components.ComponentTokens
import io.legado.app.ui.components.InkButton
import io.legado.app.ui.components.InkButtonVariant

/**
 * 脚注原文面板（对账 D03b）。
 *
 * 仅在 [state] 为 [FootnoteState.Opened] 时渲染：标号 + 脚注原文 + 关闭入口。
 * 锚点 / 链接抽取依赖引擎排版层（D03 外部 URL 跳转见阻塞清单2），本件不解析链接。
 */
@Composable
fun InkFootnotePanel(
    state: FootnoteState,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val opened = state as? FootnoteState.Opened ?: return
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        BasicText(
            text = InkFootnoteCore.panelTitle(opened.entry),
            style = TextStyle(
                color = ComponentTokens.textSecondary,
                fontSize = 13.sp,
                fontFamily = FontFamily.Serif,
            ),
        )
        // 注文缺失：只显标号，不渲染空注文框。
        if (opened.entry.text.isNotBlank()) {
            BasicText(
                text = opened.entry.text,
                style = TextStyle(
                    color = ComponentTokens.textPrimary,
                    fontSize = 14.sp,
                    fontFamily = FontFamily.Serif,
                ),
            )
        }
        InkButton(
            text = "关闭",
            onClick = onClose,
            variant = InkButtonVariant.GHOST,
        )
    }
}
