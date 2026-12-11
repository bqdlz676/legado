package io.legado.app.ui.book.bookmark

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.data.entities.Bookmark
import io.legado.app.ui.components.ComponentTokens
import io.legado.app.ui.components.InkEmptyState
import io.legado.app.ui.components.ToolAction
import io.legado.app.ui.components.ToolPageScaffold
import io.legado.app.ui.components.ToolRow

/**
 * 落文 · 所有书签（Compose 自绘壳）。
 *
 * 对应旧 `AllBookmarkActivity` + `BookmarkAdapter`：按书籍分组的书签条目列表；
 * 条目点击进阅读（回传章节 / 位置），长按弹书签详情；顶栏导出 / 导出 Markdown。
 *
 * 兜底：无书签 → 空态文案，不允许空白崩屏。
 */
@Composable
fun AllBookmarkScreen(
    title: String,
    bookmarks: List<Bookmark>,
    exportLabel: String,
    exportMdLabel: String,
    onBack: () -> Unit,
    onExport: () -> Unit,
    onExportMd: () -> Unit,
    onItemClick: (Bookmark, Int) -> Unit,
    onItemLongClick: (Bookmark, Int) -> Unit,
) {
    ToolPageScaffold(
        title = title,
        onBack = onBack,
        actions = listOf(
            ToolAction(label = exportLabel, onClick = onExport),
            ToolAction(label = exportMdLabel, onClick = onExportMd),
        ),
    ) {
        if (bookmarks.isEmpty()) {
            InkEmptyState(message = "暂无书签", modifier = Modifier.fillMaxWidth())
        } else {
            LazyColumn(Modifier.fillMaxWidth()) {
                itemsIndexed(bookmarks, key = { _, item ->
                    "${item.bookName}|${item.bookAuthor}|${item.chapterIndex}|${item.chapterPos}|${item.time}"
                }) { index, bookmark ->
                    val showHeader = index == 0 ||
                        bookmarks[index - 1].bookName != bookmark.bookName ||
                        bookmarks[index - 1].bookAuthor != bookmark.bookAuthor
                    if (showHeader) {
                        BookHeader(bookmark = bookmark)
                    }
                    BookmarkRow(
                        bookmark = bookmark,
                        onClick = { onItemClick(bookmark, index) },
                        onLongClick = { onItemLongClick(bookmark, index) },
                    )
                }
            }
        }
    }
}

@Composable
private fun BookHeader(bookmark: Bookmark) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = ComponentTokens.spaceSm, end = ComponentTokens.spaceSm, top = ComponentTokens.spaceMd, bottom = ComponentTokens.spaceXs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        androidx.compose.foundation.text.BasicText(
            text = "${bookmark.bookName}(${bookmark.bookAuthor})",
            style = TextStyle(
                color = ComponentTokens.stoneBlue,
                fontSize = 14.sp,
                fontFamily = FontFamily.SansSerif,
                fontWeight = FontWeight.Medium,
            ),
        )
    }
}

@Composable
private fun BookmarkRow(
    bookmark: Bookmark,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = ComponentTokens.spaceSm, vertical = ComponentTokens.spaceXs),
    ) {
        ToolRow(
            onClick = onClick,
            onLongClick = onLongClick,
            modifier = Modifier.fillMaxWidth(),
            content = {
                Column(Modifier.fillMaxWidth()) {
                    androidx.compose.foundation.text.BasicText(
                        text = bookmark.chapterName,
                        style = TextStyle(
                            color = ComponentTokens.textPrimary,
                            fontSize = 15.sp,
                            fontFamily = FontFamily.Serif,
                            fontWeight = FontWeight.SemiBold,
                        ),
                    )
                    if (bookmark.bookText.isNotEmpty()) {
                        Spacer(Modifier.height(ComponentTokens.spaceXs))
                        androidx.compose.foundation.text.BasicText(
                            text = bookmark.bookText,
                            style = TextStyle(
                                color = ComponentTokens.textSecondary,
                                fontSize = 13.sp,
                                fontFamily = FontFamily.Serif,
                            ),
                        )
                    }
                    if (bookmark.content.isNotEmpty()) {
                        Spacer(Modifier.height(ComponentTokens.spaceXs))
                        androidx.compose.foundation.text.BasicText(
                            text = bookmark.content,
                            style = TextStyle(
                                color = ComponentTokens.textTertiary,
                                fontSize = 13.sp,
                                fontFamily = FontFamily.Serif,
                            ),
                        )
                    }
                }
            },
        )
    }
}
