package io.legado.app.ui.book.read.ink

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import io.legado.app.ui.components.InkButton
import io.legado.app.ui.components.InkButtonVariant
import io.legado.app.ui.components.ComponentTokens

/**
 * D20 高亮类型选择面板（交付 5 壳层接线）。
 *
 * 菜单只在既有 [io.legado.app.help.HighlightStyle] 族内选档；样式实例由
 * [D20HighlightBinder] 映射，本面板不另造几何 / 第二套高亮结构。落实体写入由既有
 * 高亮提交通道承接（域外链路，见报告边界）。
 */
@Composable
fun D20HighlightPanel(
    state: D20HighlightMenuState,
    modifier: Modifier = Modifier,
) {
    D20PanelColumn(modifier) {
        D20SectionTitle("高亮类型")
        Column(verticalArrangement = Arrangement.spacedBy(ComponentTokens.spaceMd)) {
            D20HighlightBinder.all.forEach { kind ->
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

/** 高亮档位中文名；与既有 HighlightStyle 预设一一对应。 */
private fun HighlightKind.label(): String = when (this) {
    HighlightKind.Mark -> "矩形底色"
    HighlightKind.Marker -> "荧光圆角"
    HighlightKind.Wavy -> "波浪线"
    HighlightKind.Underline -> "下划线"
    HighlightKind.NoteBubble -> "批注气泡"
}
