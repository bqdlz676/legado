package io.legado.app.ui.book.read.ink

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import io.legado.app.ui.components.ComponentTokens
import io.legado.app.ui.components.InkButton
import io.legado.app.ui.components.InkButtonVariant

/**
 * D20 高亮类型选择面板（交付 5 壳层接线）。
 *
 * 菜单只在基线 [HighlightKind] 五档内选档；样式实例由 [HighlightKind.defaultStyle]
 * 装配，复用既有 [io.legado.app.help.HighlightStyle] 族。落实体写入由既有高亮提交通道
 * 承接（域外链路，见报告边界）。
 */
@Composable
fun D20HighlightPanel(
    state: D20HighlightMenuState,
    modifier: Modifier = Modifier,
) {
    D20PanelColumn(modifier) {
        D20SectionTitle("高亮类型")
        Column(verticalArrangement = Arrangement.spacedBy(ComponentTokens.bubbleGap)) {
            HighlightKind.entries.forEach { kind ->
                InkButton(
                    text = kind.label(),
                    onClick = { state.select(kind) },
                    modifier = Modifier.fillMaxWidth(),
                    variant = if (state.kind == kind) InkButtonVariant.PRIMARY else InkButtonVariant.SECONDARY,
                )
            }
        }
    }
}

/** 高亮档位中文名；与基线 HighlightKind 五档一一对应。 */
private fun HighlightKind.label(): String = when (this) {
    HighlightKind.PLAIN_FILL -> "矩形底色"
    HighlightKind.MARKER -> "荧光圆角"
    HighlightKind.WAVY_LINE -> "波浪线"
    HighlightKind.SOLID_UNDERLINE -> "下划线"
    HighlightKind.NOTE_BUBBLE -> "批注气泡"
}
