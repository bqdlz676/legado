package io.legado.app.ui.book.read.ink

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import io.legado.app.ui.components.ComponentTokens
import io.legado.app.ui.components.InkEmptyState
import io.legado.app.ui2.typo.typeface.TypographyTokens

/**
 * D20 目录面板（交付 3 壳层接线）。
 *
 * 与外部全量目录（`ui/book/toc/TocActivity`）共存：本面板为阅读壳内的章节行入口；
 * 方向与阅读预设同源，切换不丢选中项与滚动锚定（状态层 [D20TocState]）。
 *
 * 兜底：章节列表为空时走既有 [InkEmptyState]，不出空白列表；页码缺项记 `-1`，不显示页码位。
 * 全量章节数据源由宿主从 BookChapterDao 灌入（见报告边界）。
 *
 * A-8：打开目录仅定位一次到当前章（锚定标志位节流，阅读推进中不再每帧滚动）；当前章高亮，
 * 条目行显示章节序号 + 标题 + 页码（缺页留空），已读 / 未读分两级墨色。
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

        val listState = rememberLazyListState()
        // 仅在面板打开后定位一次到当前章；锚定标志位防止阅读进度推进时反复滚动（节流 / 不每帧滚动）。
        val anchored = remember { mutableStateOf(false) }
        LaunchedEffect(state.currentIndex, state.chapters.size) {
            val target = state.currentIndex?.takeIf { it in state.chapters.indices } ?: return@LaunchedEffect
            if (!anchored.value) {
                listState.scrollToItem(target)
                anchored.value = true
            }
        }

        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxWidth()
                .height(ComponentTokens.tocListHeight),
            verticalArrangement = Arrangement.spacedBy(ComponentTokens.bubbleGap),
        ) {
            items(state.chapters) { chapter ->
                val selected = state.selectedIndex == chapter.index
                val current = state.currentIndex == chapter.index
                TocChapterRow(
                    chapter = chapter,
                    highlighted = selected || current,
                    onClick = {
                        state.select(chapter.index)
                        onPick(chapter.index)
                    },
                )
            }
        }
    }
}

/**
 * 目录条目行：已读朱砂点 + 章节序号 / 标题 + 右侧页码；已读墨色实、未读墨色灰，当前章反色高亮。
 *
 * @param highlighted 点中选中或当前阅读章；套 PRIMARY 反色样式。
 */
@Composable
private fun TocChapterRow(
    chapter: TocChapter,
    highlighted: Boolean,
    onClick: () -> Unit,
) {
    val dotColor = if (chapter.read) ComponentTokens.textAccent else ComponentTokens.textTertiary
    val labelColor = when {
        highlighted -> ComponentTokens.bgPage
        chapter.read -> ComponentTokens.textPrimary
        else -> ComponentTokens.textTertiary
    }
    val pageColor = if (highlighted) ComponentTokens.bgPage else ComponentTokens.textSecondary
    val shape = RoundedCornerShape(ComponentTokens.buttonRadius)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(if (highlighted) ComponentTokens.textPrimary else ComponentTokens.bgSurface)
            .then(
                if (highlighted) {
                    Modifier
                } else {
                    Modifier.border(ComponentTokens.borderWidth, ComponentTokens.colorDivider, shape)
                },
            )
            .clickable(onClick = onClick)
            .semantics { contentDescription = chapter.title }
            .padding(horizontal = ComponentTokens.spaceMd, vertical = ComponentTokens.spaceSm),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // 已读朱砂点：对齐既有目录已读标记口径，颜色取 token。
        BasicText(
            text = if (chapter.read) "●" else "○",
            style = TextStyle(
                color = dotColor,
                fontSize = ComponentTokens.fontSize12,
                fontFamily = TypographyTokens.resolveFamily(TypographyTokens.BODY),
            ),
        )
        Spacer(Modifier.width(ComponentTokens.spaceSm))
        BasicText(
            text = "${chapter.index + 1}. ${chapter.title}",
            style = TextStyle(
                color = labelColor,
                fontSize = ComponentTokens.fontSize15,
                fontFamily = TypographyTokens.resolveFamily(TypographyTokens.BODY),
                fontWeight = ComponentTokens.weightMedium,
            ),
            maxLines = 1,
        )
        Spacer(Modifier.weight(1f))
        // 页码位：缺页（hasPage 假）留空，不渲染占位符。
        if (chapter.hasPage) {
            BasicText(
                text = chapter.page.toString(),
                style = TextStyle(
                    color = pageColor,
                    fontSize = ComponentTokens.fontSize12,
                    fontFamily = TypographyTokens.resolveFamily(TypographyTokens.BODY),
                ),
            )
        }
    }
}
