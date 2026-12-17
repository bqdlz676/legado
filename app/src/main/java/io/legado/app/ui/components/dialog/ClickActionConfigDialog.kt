package io.legado.app.ui.components.dialog

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.ui.book.read.ink.InkFonts
import io.legado.app.ui.components.ComponentTokens
import io.legado.app.ui2.skin.compose.LocalSkin

/**
 * 点击区域动作配置弹窗（对应旧 `dialog_click_action_config.xml`）。
 *
 * 旧链路口径（ClickActionConfigDialog.kt）：
 * - 标题“点击区域设置”，右上角关闭；
 * - 3×3 九宫格：左上 / 上中 / 右上 / 左中 / 正中 / 右中 / 左下 / 下中 / 右下；
 * - 每格展示当前动作文案；点击拉起动作选择器（15 项），选定后回写该区域动作偏好。
 *
 * 本组件只收纯展示状态与回调；动作偏好读写 / 选择器归宿主，组件不接 SP / Context。
 */
data class ActionCellUi(
    val regionKey: String,
    val label: String,
)

data class ClickActionState(
    val title: String,
    val cells: List<ActionCellUi>,
)

@Composable
fun ClickActionConfigDialog(
    state: ClickActionState,
    onCellClick: (regionKey: String) -> Unit,
    onClose: () -> Unit,
) {
    DialogPanel {
        DialogHeader(title = state.title, onClose = onClose)

        state.cells.chunked(3).forEach { rowCells ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                rowCells.forEach { cell ->
                    ActionCell(
                        cell = cell,
                        onClick = { onCellClick(cell.regionKey) },
                        modifier = Modifier.weight(1f),
                    )
                }
                // 行尾补齐占位，保证末行三格等宽。
                repeat(3 - rowCells.size) { Box(Modifier.weight(1f)) }
            }
        }
    }
}

@Composable
private fun ActionCell(
    cell: ActionCellUi,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    // 为什么在这里读 LocalSkin：格子发丝描边要随当前皮肤色板切换；LocalSkin.current 只允许在 @Composable 组合期求值，本函数即组合期作用域，不进普通 getter / 方法。
    val spec = LocalSkin.current
    Box(
        modifier = modifier
            .heightIn(min = 64.dp)
            .clip(RoundedCornerShape(ComponentTokens.cardRadius))
            .background(ComponentTokens.bgSurface)
            // 为什么换 strokeHairline：旧 EasternTokens.goldStroke 是旧体系金 45% 描边，落文契约格子发丝线走当前皮肤 strokeHairline 槽；1dp 线宽与卡片圆角原样保留，点击仍走无涟漪 clickableNoRipple。
            .border(1.dp, Color(spec.palette.strokeHairline), RoundedCornerShape(ComponentTokens.cardRadius))
            .clickableNoRipple(onClick)
            .padding(10.dp),
        contentAlignment = Alignment.Center,
    ) {
        BasicText(
            cell.label,
            style = TextStyle(
                color = ComponentTokens.textPrimary,
                fontSize = 13.sp,
                fontFamily = InkFonts.composeFamily,
            ),
        )
    }
}
