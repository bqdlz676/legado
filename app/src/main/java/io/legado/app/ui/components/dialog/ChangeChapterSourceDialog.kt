package io.legado.app.ui.components.dialog

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.ui.book.read.ink.InkFonts
import io.legado.app.ui.components.ComponentTokens
import io.legado.app.ui.components.InkEmptyState

/**
 * 章节换源弹窗（对应旧 `dialog_chapter_change_source.xml`）。
 *
 * 旧链路口径（ChangeChapterSourceDialog.kt）：
 * - 顶栏标题 = 当前章节，副标题 = 批量进度 / 已选章节数；返回关闭；
 * - 搜索框过滤源列表；顶部进度条反映搜索态；
 * - 源列表行：来源 / 作者 / 最新章节；当前源高亮；
 * - 底栏：状态文案（点击回跳当前源）、回顶、回底；
 * - 目录面板（默认隐藏）：关闭入口 + 章节目录列表；批量模式下底部三键：跳过本章 / 缓存并下一章 / 完成；
 * - 目录加载态走居中指示器。
 *
 * 本组件只收纯展示状态与回调；自动化 / 缓存落库归宿主，组件不碰 DAO / SP。
 */
data class ChapterSourceRowUi(
    val key: Int,
    val originName: String,
    val author: String,
    val lastChapter: String,
    val current: Boolean,
)

data class TocRowUi(
    val key: Int,
    val title: String,
    val checked: Boolean,
)

data class ChapterSourceState(
    val title: String,
    val subtitle: String,
    val loading: Boolean,
    val sourceRows: List<ChapterSourceRowUi>,
    val statusLabel: String,
    val tocVisible: Boolean,
    val tocRows: List<TocRowUi>,
    val tocLoading: Boolean,
    val batchMode: Boolean,
    val batchActionsVisible: Boolean,
    val filterQuery: String = "",
    val emptyMessage: String = "暂无可用书源",
)

@Composable
fun ChangeChapterSourceDialog(
    state: ChapterSourceState,
    onBack: () -> Unit,
    onFilterChange: (String) -> Unit,
    onRowClick: (ChapterSourceRowUi) -> Unit,
    onScrollTop: () -> Unit,
    onScrollBottom: () -> Unit,
    onScrollToDur: () -> Unit,
    onHideToc: () -> Unit,
    onTocRowClick: (TocRowUi) -> Unit,
    onBatchSkip: () -> Unit,
    onBatchCacheNext: () -> Unit,
    onBatchFinish: () -> Unit,
) {
    DialogPanel {
        DialogHeader(title = state.title, subtitle = state.subtitle, onClose = onBack)

        DialogTextField(
            hint = "搜索书源",
            value = state.filterQuery,
            onValueChange = onFilterChange,
            singleLine = true,
        )

        if (!state.tocVisible) {
            when {
                state.loading && state.sourceRows.isEmpty() -> Box(
                    Modifier
                        .fillMaxWidth()
                        .heightIn(min = 96.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    BasicText(
                        "搜索中…",
                        style = TextStyle(color = ComponentTokens.textTertiary, fontSize = 14.sp),
                    )
                }

                state.sourceRows.isEmpty() -> InkEmptyState(
                    message = state.emptyMessage,
                    modifier = Modifier.fillMaxWidth(),
                )

                else -> LazyColumn(
                    Modifier
                        .fillMaxWidth()
                        .heightIn(max = 260.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    itemsIndexed(state.sourceRows) { _, row ->
                        ChapterSourceRow(row = row, onClick = { onRowClick(row) })
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                BasicText(
                    state.statusLabel,
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(ComponentTokens.bubbleRadius))
                        .clickableNoRipple(onScrollToDur)
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    style = TextStyle(
                        color = ComponentTokens.textSecondary,
                        fontSize = 12.sp,
                        fontFamily = InkFonts.composeSansFamily,
                    ),
                )
                DialogIconButton(glyph = "▲", label = "go_to_top", onClick = onScrollTop)
                DialogIconButton(glyph = "▼", label = "go_to_bottom", onClick = onScrollBottom)
            }
        } else {
            TocPanel(
                state = state,
                onHideToc = onHideToc,
                onTocRowClick = onTocRowClick,
                onBatchSkip = onBatchSkip,
                onBatchCacheNext = onBatchCacheNext,
                onBatchFinish = onBatchFinish,
            )
        }
    }
}

@Composable
private fun ChapterSourceRow(row: ChapterSourceRowUi, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(ComponentTokens.cardRadius))
            .background(if (row.current) ComponentTokens.colorGlow else ComponentTokens.bgSurface)
            .clickableNoRipple(onClick)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Column(Modifier.weight(1f)) {
            BasicText(
                row.originName.ifBlank { "未命名来源" },
                style = TextStyle(
                    color = ComponentTokens.textPrimary,
                    fontSize = 15.sp,
                    fontFamily = InkFonts.composeFamily,
                ),
            )
            BasicText(
                row.author,
                style = TextStyle(color = ComponentTokens.textSecondary, fontSize = 12.sp),
            )
            if (row.lastChapter.isNotBlank()) {
                BasicText(
                    row.lastChapter,
                    style = TextStyle(color = ComponentTokens.textTertiary, fontSize = 12.sp),
                )
            }
        }
        if (row.current) {
            BasicText(
                "✓",
                style = TextStyle(color = ComponentTokens.brandGold, fontSize = 14.sp, fontFamily = InkFonts.composeFamily),
            )
        }
    }
}

@Composable
private fun TocPanel(
    state: ChapterSourceState,
    onHideToc: () -> Unit,
    onTocRowClick: (TocRowUi) -> Unit,
    onBatchSkip: () -> Unit,
    onBatchCacheNext: () -> Unit,
    onBatchFinish: () -> Unit,
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        BasicText(
            "目录",
            modifier = Modifier.weight(1f),
            style = TextStyle(
                color = ComponentTokens.textPrimary,
                fontSize = 15.sp,
                fontFamily = InkFonts.composeFamily,
            ),
        )
        DialogIconButton(glyph = "▼", label = "close", onClick = onHideToc)
    }

    if (state.tocLoading) {
        Box(
            Modifier
                .fillMaxWidth()
                .heightIn(min = 96.dp),
            contentAlignment = Alignment.Center,
        ) {
            BasicText(
                "目录加载中…",
                style = TextStyle(color = ComponentTokens.textTertiary, fontSize = 14.sp),
            )
        }
    } else {
        LazyColumn(
            Modifier
                .fillMaxWidth()
                .heightIn(max = 220.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            itemsIndexed(state.tocRows) { _, toc ->
                DialogCheckRow(
                    label = toc.title,
                    checked = toc.checked,
                    onCheckedChange = { onTocRowClick(toc) },
                )
            }
        }
    }

    if (state.batchActionsVisible) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            DialogGhostButton(
                "Skip chapter",
                onClick = onBatchSkip,
                modifier = Modifier.weight(1f),
            )
            DialogGhostButton(
                "Cache and next",
                onClick = onBatchCacheNext,
                modifier = Modifier.weight(1f),
            )
            DialogPrimaryButton(
                "Finished",
                onClick = onBatchFinish,
                modifier = Modifier.weight(1f),
            )
        }
    }
}
