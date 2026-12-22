package io.legado.app.ui.book.read.ink

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.TextStyle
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
        // 横排目录空判定走契约口径（可用章节名计数，不认 size==0）；竖排沿用既有 size 判定。
        val tocEmpty = if (state.orientation == ReaderScript.ModernHorizontal) {
            HorizontalEmptyStates.isTocEmpty(state.chapters.map { it.title })
        } else {
            state.isEmpty()
        }
        if (tocEmpty) {
            if (state.orientation == ReaderScript.ModernHorizontal) {
                // 横排空态文案取契约唯一出处 hintFor(TOC)，不在面板写死标题 / 说明。
                HorizontalEmptyHintBlock(HorizontalEmptyStates.hintFor(HorizontalEmptyStates.Slot.TOC))
            } else {
                InkEmptyState(message = "目录暂无章节", compact = true)
            }
            return@D20PanelColumn
        }
        Column(verticalArrangement = Arrangement.spacedBy(ComponentTokens.bubbleGap)) {
            state.chapters.forEach { chapter ->
                val selected = state.selectedIndex == chapter.index
                // A-8：当前阅读章与点中选中态同套 PRIMARY 高亮；当前章由宿主灌 currentIndex。
                val current = state.currentIndex == chapter.index
                InkButton(
                    text = "${chapter.index + 1}. ${chapter.title}",
                    onClick = {
                        state.select(chapter.index)
                        onPick(chapter.index)
                    },
                    modifier = Modifier.fillMaxWidth(),
                    variant = if (selected || current) InkButtonVariant.PRIMARY else InkButtonVariant.SECONDARY,
                    leading = {
                        // 已读朱砂点：对齐既有目录已读标记口径，颜色取 token。
                        BasicText(
                            text = if (chapter.read) "●" else "○",
                            style = TextStyle(
                                color = if (chapter.read) ComponentTokens.textAccent else ComponentTokens.textTertiary,
                                fontSize = ComponentTokens.fontSize12,
                                fontFamily = TypographyTokens.resolveFamily(TypographyTokens.BODY),
                            ),
                        )
                    },
                )
            }
        }
    }
}
