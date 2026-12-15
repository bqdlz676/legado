package io.legado.app.ui.book.read.ink

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import io.legado.app.ui.components.InkEmptyState

/**
 * D20 目录面板（交付 3 壳层接线）。
 *
 * 与外部全量目录（`ui/book/toc/TocActivity`）共存：本面板为阅读壳内的章节行入口；
 * 方向与阅读预设同源，切换不丢选中项与滚动锚定（状态层 [D20TocState]）。
 *
 * 兜底：章节列表为空时走既有 [InkEmptyState]，不出空白列表；页码缺项记 `-1`，不显示页码位。
 * 全量章节数据源由宿主从 BookChapterDao 灌入（见报告边界）。
 */
@Composable
fun D20TocPanel(
    state: D20TocState,
    onPick: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    D20PanelColumn(modifier) {
        D20SectionTitle(if (state.orientation == ReaderScript.ModernHorizontal) "目录 · 横排" else "目录 · 竖排")
        if (state.isEmpty()) {
            InkEmptyState(message = "目录暂无章节", compact = true)
            return@D20PanelColumn
        }
        Column(verticalArrangement = Arrangement.spacedBy(ComponentTokens.bubbleGap)) {
            state.chapters.forEach { chapter ->
                val selected = state.selectedIndex == chapter.index
                InkButton(
                    text = chapter.title,
                    onClick = {
                        state.select(chapter.index)
                        onPick(chapter.index)
                    },
                    modifier = Modifier.fillMaxWidth(),
                    variant = if (selected) InkButtonVariant.PRIMARY else InkButtonVariant.SECONDARY,
                    leading = {
                        // 已读朱砂点：对齐既有目录已读标记口径，颜色取 token。
                        BasicText(
                            text = if (chapter.read) "●" else "○",
                            style = TextStyle(
                                color = if (chapter.read) ComponentTokens.textAccent else ComponentTokens.textTertiary,
                                fontSize = 12.sp,
                                fontFamily = TypographyTokens.resolveFamily(TypographyTokens.BODY),
                            ),
                        )
                    },
                )
            }
        }
    }
}
