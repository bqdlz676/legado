package io.legado.app.ui.book.bookmark

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.R
import io.legado.app.data.entities.Bookmark
import io.legado.app.ui.components.ComponentTokens
import io.legado.app.ui.components.InkEmptyState
import io.legado.app.ui.components.ToolAction
import io.legado.app.ui.components.ToolPageScaffold
import io.legado.app.ui.components.ToolRow
import io.legado.app.ui.components.toolListArrangement

/**
 * 落文 · 全部书签列表页（Compose 自绘）。
 *
 * 功能对照旧 `AllBookmarkActivity` + `BookmarkAdapter` + `BookmarkDecoration`：
 * 按书名 / 作者分组的首行标题、章节名、原文摘录、备注；点击进书定位，长按打开编辑弹窗。
 * 兜底：无书签 → 空态；字段缺失不渲染空行。
 */
@Composable
fun AllBookmarkScreen(
    bookmarks: List<Bookmark>,
    onBack: () -> Unit,
    onExportJson: () -> Unit,
    onExportMd: () -> Unit,
    onOpen: (Bookmark, Int) -> Unit,
    onEdit: (Bookmark, Int) -> Unit,
) {
    ToolPageScaffold(
        title = androidx.compose.ui.res.stringResource(R.string.all_bookmark),
        onBack = onBack,
        actions = listOf(
            ToolAction(
                label = androidx.compose.ui.res.stringResource(R.string.export),
                onClick = onExportJson,
            ),
            ToolAction(
                label = androidx.compose.ui.res.stringResource(R.string.export_md),
                onClick = onExportMd,
            ),
        ),
    ) {
        if (bookmarks.isEmpty()) {
            InkEmptyState(message = androidx.compose.ui.res.stringResource(R.string.bookmark))
            return@ToolPageScaffold
        }
        LazyColumn(
            verticalArrangement = toolListArrangement,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp),
        ) {
            itemsIndexed(bookmarks, key = { _, item -> "${item.bookName}-${item.chapterIndex}-${item.chapterPos}" }) { index, bookmark ->
                val showHeader = index == 0 ||
                    bookmarks[index - 1].bookName != bookmark.bookName ||
                    bookmarks[index - 1].bookAuthor != bookmark.bookAuthor
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (showHeader) {
                        androidx.compose.foundation.text.BasicText(
                            text = "${bookmark.bookName}(${bookmark.bookAuthor})",
                            style = TextStyle(
                                color = ComponentTokens.stoneBlue,
                                fontSize = 13.sp,
                                fontFamily = FontFamily.SansSerif,
                            ),
                            modifier = Modifier.padding(start = 4.dp, top = 4.dp),
                        )
                    }
                    ToolRow(
                        onClick = { onOpen(bookmark, index) },
                        onLongClick = { onEdit(bookmark, index) },
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            androidx.compose.foundation.text.BasicText(
                                text = bookmark.chapterName,
                                style = TextStyle(
                                    color = ComponentTokens.textPrimary,
                                    fontSize = 15.sp,
                                    fontFamily = FontFamily.Serif,
                                ),
                            )
                            if (bookmark.bookText.isNotBlank()) {
                                androidx.compose.foundation.text.BasicText(
                                    text = bookmark.bookText,
                                    style = TextStyle(
                                        color = ComponentTokens.textSecondary,
                                        fontSize = 13.sp,
                                        fontFamily = FontFamily.Serif,
                                        lineHeight = 18.sp,
                                    ),
                                )
                            }
                            if (bookmark.content.isNotBlank()) {
                                androidx.compose.foundation.text.BasicText(
                                    text = bookmark.content,
                                    style = TextStyle(
                                        color = ComponentTokens.textTertiary,
                                        fontSize = 12.sp,
                                        fontFamily = FontFamily.SansSerif,
                                        lineHeight = 17.sp,
                                    ),
                                )
                            }
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(12.dp))
    }
}
