package io.legado.app.ui.main.marks

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import io.legado.app.ui.components.ComponentTokens
import io.legado.app.ui.components.InkButton
import io.legado.app.ui.components.InkButtonVariant
import io.legado.app.ui.components.InkEmptyState
import io.legado.app.ui.components.ToolAction
import io.legado.app.ui.components.ToolPageScaffold
import io.legado.app.ui.components.ToolRow
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** 书目键：同名不同作者区分开，筛选 / 分组都按 书名+作者。 */
private data class BookKey(val name: String, val author: String)

/**
 * 书摘统一管理屏：书签 + 划线按书分组，可按类型（书签 / 划线）与书目筛选。
 *
 * 〔条目〕章节名 + 原文片段 + 批注 + 时间；点击回跳原书原位（[onOpen]），
 * 单条删除走二次确认弹窗后真删（[onDelete]）。
 *
 * 〔边界〕无数据 → 空态引导；DAO 异常 → 失败态 + 重试回调；不留空白崩屏。
 */
@Composable
fun MarksScreen(
    entries: List<MarkEntry>,
    loadFailed: Boolean,
    onBack: () -> Unit,
    onOpen: (MarkEntry) -> Unit,
    onDelete: (MarkEntry) -> Unit,
    onExport: () -> Unit,
    onRetry: () -> Unit,
) {
    var typeFilter by remember { mutableStateOf(MarkFilter.ALL) }
    var bookFilter by remember { mutableStateOf<BookKey?>(null) }
    var pendingDelete by remember { mutableStateOf<MarkEntry?>(null) }

    val books = remember(entries) {
        entries.distinctBy { it.bookName to it.bookAuthor }
            .map { BookKey(it.bookName, it.bookAuthor) }
    }

    val filtered = remember(entries, typeFilter, bookFilter) {
        val filter = bookFilter
        entries.filter { typeFilter == MarkFilter.ALL || it.type == typeFilter }
            .filter { entry ->
                filter == null ||
                    (entry.bookName == filter.name && entry.bookAuthor == filter.author)
            }
            .sortedWith(
                compareBy(
                    { it.bookName },
                    { it.bookAuthor },
                    { it.chapterIndex },
                    { it.time },
                ),
            )
    }

    ToolPageScaffold(
        title = "书摘 · 书签与划线",
        onBack = onBack,
        actions = listOf(ToolAction(label = "导出", onClick = onExport)),
    ) {
        Column(Modifier.fillMaxWidth()) {
            FilterRow(
                books = books,
                typeFilter = typeFilter,
                bookFilter = bookFilter,
                onTypeFilter = { typeFilter = it },
                onBookFilter = { bookFilter = it },
            )

            when {
                loadFailed -> InkEmptyState(
                    message = "读取书摘失败，请重试",
                    actionLabel = "重试",
                    onAction = onRetry,
                    modifier = Modifier.fillMaxWidth(),
                )

                filtered.isEmpty() -> InkEmptyState(
                    message = if (entries.isEmpty()) "暂无书签与划线" else "当前筛选下没有书摘",
                    modifier = Modifier.fillMaxWidth(),
                )

                else -> LazyColumn(Modifier.fillMaxWidth()) {
                    itemsIndexed(filtered, key = { _, entry -> entry.key }) { index, entry ->
                        val previous = filtered.getOrNull(index - 1)
                        val showHeader = previous == null ||
                            previous.bookName != entry.bookName ||
                            previous.bookAuthor != entry.bookAuthor
                        if (showHeader) {
                            BookHeader(entry.bookName, entry.bookAuthor)
                        }
                        MarkRow(
                            entry = entry,
                            onClick = { onOpen(entry) },
                            onDelete = { pendingDelete = entry },
                        )
                    }
                }
            }
        }
    }

    pendingDelete?.let { entry ->
        DeleteConfirmDialog(
            entry = entry,
            onConfirm = {
                pendingDelete = null
                onDelete(entry)
            },
            onDismiss = { pendingDelete = null },
        )
    }
}

@Composable
private fun FilterRow(
    books: List<BookKey>,
    typeFilter: MarkFilter,
    bookFilter: BookKey?,
    onTypeFilter: (MarkFilter) -> Unit,
    onBookFilter: (BookKey?) -> Unit,
) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp)) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip("全部", typeFilter == MarkFilter.ALL) { onTypeFilter(MarkFilter.ALL) }
            FilterChip("书签", typeFilter == MarkFilter.BOOKMARK) { onTypeFilter(MarkFilter.BOOKMARK) }
            FilterChip("划线", typeFilter == MarkFilter.HIGHLIGHT) { onTypeFilter(MarkFilter.HIGHLIGHT) }
        }
        if (books.isNotEmpty()) {
            Spacer(Modifier.height(6.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip("全部书目", bookFilter == null) { onBookFilter(null) }
                books.forEach { book ->
                    FilterChip(book.name, bookFilter == book) { onBookFilter(book) }
                }
            }
        }
    }
}

@Composable
private fun FilterChip(label: String, selected: Boolean, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(ComponentTokens.pillRadius))
            .background(if (selected) ComponentTokens.colorGlow else ComponentTokens.bgSurface)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick,
            )
            .padding(horizontal = 12.dp, vertical = 6.dp),
    ) {
        BasicText(
            text = label,
            style = TextStyle(
                color = if (selected) ComponentTokens.textPrimary else ComponentTokens.textSecondary,
                fontSize = 13.sp,
                fontFamily = FontFamily.SansSerif,
            ),
        )
    }
}

@Composable
private fun BookHeader(bookName: String, bookAuthor: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 12.dp, end = 12.dp, top = 12.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BasicText(
            text = "$bookName($bookAuthor)",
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
private fun MarkRow(
    entry: MarkEntry,
    onClick: () -> Unit,
    onDelete: () -> Unit,
) {
    val dateFormat = remember { SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault()) }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ToolRow(
            onClick = onClick,
            modifier = Modifier.weight(1f),
            content = {
                Column(Modifier.fillMaxWidth()) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        BasicText(
                            text = entry.chapterName.ifBlank { "未命名章节" },
                            style = TextStyle(
                                color = ComponentTokens.textPrimary,
                                fontSize = 15.sp,
                                fontFamily = FontFamily.Serif,
                                fontWeight = FontWeight.SemiBold,
                            ),
                        )
                        BasicText(
                            text = if (entry.type == MarkFilter.BOOKMARK) " · 书签" else " · 划线",
                            style = TextStyle(
                                color = ComponentTokens.textTertiary,
                                fontSize = 12.sp,
                                fontFamily = FontFamily.SansSerif,
                            ),
                        )
                    }
                    if (entry.excerpt.isNotBlank()) {
                        Spacer(Modifier.height(ComponentTokens.spaceXs))
                        BasicText(
                            text = entry.excerpt,
                            style = TextStyle(
                                color = ComponentTokens.textSecondary,
                                fontSize = 13.sp,
                                fontFamily = FontFamily.Serif,
                            ),
                        )
                    }
                    if (entry.note.isNotBlank()) {
                        Spacer(Modifier.height(ComponentTokens.spaceXs))
                        BasicText(
                            text = "批注：${entry.note}",
                            style = TextStyle(
                                color = ComponentTokens.textTertiary,
                                fontSize = 13.sp,
                                fontFamily = FontFamily.Serif,
                            ),
                        )
                    }
                    Spacer(Modifier.height(ComponentTokens.spaceXs))
                    BasicText(
                        text = dateFormat.format(Date(entry.time)),
                        style = TextStyle(
                            color = ComponentTokens.textTertiary,
                            fontSize = 12.sp,
                            fontFamily = FontFamily.SansSerif,
                        ),
                    )
                }
            },
        )
        Box(
            modifier = Modifier
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onDelete,
                )
                .padding(horizontal = 8.dp, vertical = 10.dp),
            contentAlignment = Alignment.Center,
        ) {
            BasicText(
                text = "删除",
                style = TextStyle(
                    color = ComponentTokens.textAccent,
                    fontSize = 13.sp,
                    fontFamily = FontFamily.SansSerif,
                ),
            )
        }
    }
}

/** 单条删除二次确认：取消回列表；确认才交 DAO 真删。 */
@Composable
private fun DeleteConfirmDialog(
    entry: MarkEntry,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    Dialog(onDismissRequest = onDismiss) {
        Column(
            Modifier
                .fillMaxWidth()
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            BasicText(
                text = "删除这条书摘？",
                style = TextStyle(
                    color = ComponentTokens.textPrimary,
                    fontFamily = FontFamily.Serif,
                    fontSize = 16.sp,
                ),
            )
            BasicText(
                text = entry.excerpt.ifBlank { entry.chapterName.ifBlank { "未命名章节" } },
                style = TextStyle(
                    color = ComponentTokens.textSecondary,
                    fontFamily = FontFamily.Serif,
                    fontSize = 13.sp,
                ),
            )
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                InkButton(
                    text = "取消",
                    onClick = onDismiss,
                    variant = InkButtonVariant.GHOST,
                )
                Spacer(Modifier.width(8.dp))
                InkButton(
                    text = "确认删除",
                    onClick = onConfirm,
                    variant = InkButtonVariant.PRIMARY,
                )
            }
        }
    }
}
