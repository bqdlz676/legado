package io.legado.app.ui.book.read.ink

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.ui.components.InkButton
import io.legado.app.ui2.typo.typeface.TypographyTokens
import io.legado.app.ui.components.InkButtonVariant
import io.legado.app.ui.components.ComponentTokens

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
    // X95：脚注面板次阶 / 墨色随当前预设色板；不另立第二套色值。
    val palette = LocalD20Palette.current
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        BasicText(
            text = InkFootnoteCore.panelTitle(opened.entry),
            style = TextStyle(
                color = palette.muted,
                fontSize = ComponentTokens.fontSize13,
                fontFamily = TypographyTokens.resolveFamily(TypographyTokens.BODY),
            ),
        )
        // 注文缺失：只显标号，不渲染空注文框。
        if (opened.entry.text.isNotBlank()) {
            BasicText(
                text = opened.entry.text,
                style = TextStyle(
                    color = palette.ink,
                    fontSize = ComponentTokens.fontSize14,
                    fontFamily = TypographyTokens.resolveFamily(TypographyTokens.BODY),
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
