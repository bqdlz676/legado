package io.legado.app.ui.book.read.ink

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.sp
import io.legado.app.ui.components.ComponentTokens
import io.legado.app.ui2.typo.typeface.TypographyTokens
import io.legado.app.ui.components.InkButton
import io.legado.app.ui.components.InkButtonVariant

/**
 * 对照阅读入口面板（patch218 最小落点）。
 *
 * 挂载位：既有 D20 阅读设置半屏（[D20ReaderOptionsSheet] 内容列），不新建半屏 / Activity。
 * overlay 未建期间入口置灰：按钮 `enabled = false`，回调为空，不跳转、不开第二书、不写库；
 * 说明文案列明待补依赖，不伪造可达性。
 */
@Composable
fun D20CompareEntryPanel(
    state: InkCompareEntryState = InkCompareEntryState,
    modifier: Modifier = Modifier,
) {
    D20PanelColumn(modifier) {
        D20SectionTitle(state.entryLabel)
        InkButton(
            text = state.entryLabel,
            onClick = { },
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
    }
}
