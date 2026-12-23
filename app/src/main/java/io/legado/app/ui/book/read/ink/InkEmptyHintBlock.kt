package io.legado.app.ui.book.read.ink

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import io.legado.app.ui.components.ComponentTokens

/**
 * 两行空态提示块（标题 + 说明）：阅读页横排正文空态、文字面通用空态共用同一版式，
 * 避免两处各写一份字号 / 色值 / 间距漂移。
 *
 * 口径：标题 15sp 正文墨色，说明 12.5sp 次阶灰；两行间距 6dp；可选动作槽位（重试入口等）
 * 由调用方经 [content] 挂在说明行之下。色板随 [LocalD20Palette] 当前预设，不另立第二套色值。
 */
@Composable
internal fun InkEmptyHintBlock(
    title: String,
    detail: String,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit = {},
) {
    val palette = LocalD20Palette.current
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        BasicText(
            text = title,
            style = TextStyle(
                fontFamily = InkFonts.composeFamily,
                fontSize = ComponentTokens.fontSize15,
                color = palette.ink,
            ),
        )
        BasicText(
            text = detail,
            style = TextStyle(
                fontFamily = InkFonts.composeFamily,
                fontSize = ComponentTokens.fontSize12_5,
                color = palette.muted,
            ),
        )
        content()
    }
}
