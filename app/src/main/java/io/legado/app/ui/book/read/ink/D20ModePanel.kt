package io.legado.app.ui.book.read.ink

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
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
 * D20 排版方向面板（交付 1 壳层接线）。
 *
 * 古籍竖排 / 现代横排两档互斥切换；切换动作交宿主 [onToggle] 走控制器持久化通道，
 * 位置快照由 [D20ReaderModeState] 保留，不在本面板清空。缺省 / 偏好缺失回落竖排。
 */
@Composable
fun D20ModePanel(
    state: D20ReaderModeState,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier,
) {
    D20PanelColumn(modifier) {
        D20SectionTitle("排版方向")
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(D20PanelSpacing.ROW_GAP_DP.dp),
        ) {
            InkButton(
                text = "古籍竖排",
                onClick = { if (state.isHorizontal) onToggle() },
                modifier = Modifier.weight(1f),
                variant = if (state.isHorizontal) InkButtonVariant.SECONDARY else InkButtonVariant.PRIMARY,
            )
            InkButton(
                text = "现代横排",
                onClick = { if (!state.isHorizontal) onToggle() },
                modifier = Modifier.weight(1f),
                variant = if (state.isHorizontal) InkButtonVariant.PRIMARY else InkButtonVariant.SECONDARY,
            )
        }
        state.position?.let { pos ->
            BasicText(
                text = "当前位置：第 ${pos.chapterIndex + 1} 章 · 章内偏移 ${pos.chapterPos}",
                style = TextStyle(
                    color = ComponentTokens.textTertiary,
                    fontSize = 12.sp,
                    fontFamily = FontFamily.Serif,
                ),
            )
        }
    }
}
