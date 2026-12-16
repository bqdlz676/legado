package io.legado.app.ui.book.read.ink

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.sp
import io.legado.app.ui.components.ComponentTokens
import io.legado.app.ui2.typo.typeface.TypographyTokens
import io.legado.app.ui.components.InkButton
import io.legado.app.ui.components.InkButtonVariant

/**
 * 对照阅读入口面板（COMPARE-OVERLAY 批次接线）。
 *
 * 挂载位：既有 D20 阅读设置半屏（[D20ReaderOptionsSheet] 内容列），不新建半屏 / Activity。
 * 入口随 [InkCompareEntryState.available] 开合；点击后在面板列内装配 [CompareOverlayHost]
 * 双列并排面板，回调非空，真正打开对照通道。
 */
@Composable
fun D20CompareEntryPanel(
    state: InkCompareEntryState = InkCompareEntryState,
    modifier: Modifier = Modifier,
) {
    var expanded by remember { mutableStateOf(false) }

    D20PanelColumn(modifier) {
        D20SectionTitle(state.entryLabel)
        InkButton(
            text = state.entryLabel,
            onClick = { expanded = true },
            enabled = state.available,
            modifier = Modifier.fillMaxWidth(),
            variant = InkButtonVariant.GHOST,
        )
        BasicText(
            text = state.disabledCopy,
            style = TextStyle(
                color = ComponentTokens.textSecondary,
                fontSize = 12.sp,
                fontFamily = TypographyTokens.resolveFamily(TypographyTokens.BODY),
            ),
        )
        if (expanded) {
            CompareOverlayHost()
        }
    }
}
