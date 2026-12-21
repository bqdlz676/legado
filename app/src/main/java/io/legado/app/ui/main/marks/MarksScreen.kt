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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import io.legado.app.ui.book.read.ink.InkFonts
import io.legado.app.ui.components.ComponentTokens
import io.legado.app.ui.components.InkButton
import io.legado.app.ui.components.InkButtonVariant
import io.legado.app.ui.components.InkEmptyState
import io.legado.app.ui.components.ToolAction
import io.legado.app.ui.components.ToolPageScaffold
import io.legado.app.ui.components.ToolRow
import io.legado.app.ui.components.contract.ComponentSystemParams
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** 书目键：同名不同作者区分开，筛选 / 分组都按 书名+作者。 */
private data class BookKey(val name: String, val author: String)

/**
 * 书摘列表档位：加载 / 失败可重试 / 空数据 / 筛选无命中 / 就绪。
 * 纯枚举解析，不引用 Compose / Android 类型，普通 JVM 单测可直调断言。
 */
enum class MarkStage { LOADING, FAILED, EMPTY, FILTERED_EMPTY, READY }

/** 书摘档位解析：加载与失败优先于空态；未流出数据不算筛选无命中。 */
internal fun resolveMarkStage(
    entries: List<MarkEntry>,
    loading: Boolean,
    loadFailed: Boolean,
    hasFilterHit: Boolean,
): MarkStage = when {
    loading -> MarkStage.LOADING
    loadFailed -> MarkStage.FAILED
    entries.isEmpty() -> MarkStage.EMPTY
    hasFilterHit -> MarkStage.READY
    else -> MarkStage.FILTERED_EMPTY
}

/**
 * 书摘统一管理屏：书签 + 划线按书分组，可按类型（书签 / 划线）、书目与关键字过滤，
 * 支持单条二次确认删除与勾选批量删除。
 *
 * 〔条目〕章节名 + 原文片段 + 批注 + 时间；点击回跳原书原位（[onOpen]），
 * 单条删除走二次确认弹窗后真删（[onDelete]）；批量删除勾选后二次确认交 [onBatchDelete]。
 *
 * 〔搜索〕关键字同时匹配原文（excerpt）与批注（note），忽略大小写；与类型 / 书目筛选
 * 叠加（AND），不是替换。空结果按「无数据 / 筛选无命中 / 关键字无命中」分文案说明。
 *
 * 〔边界〕无数据 → 空态引导；DAO 异常 → 失败态 + 重试回调；不留空白崩屏。
 */
@Composable
fun MarksScreen(
    entries: List<MarkEntry>,
    loading: Boolean = false,
    loadFailed: Boolean = false,
    onBack: () -> Unit,
    onOpen: (MarkEntry) -> Unit,
    onDelete: (MarkEntry) -> Unit,
    onBatchDelete: (List<MarkEntry>) -> Unit,
    onExport: () -> Unit,
    onRetry: () -> Unit,
) {
    var typeFilter by remember { mutableStateOf(MarkFilter.ALL) }
    var bookFilter by remember { mutableStateOf<BookKey?>(null) }
    var query by remember { mutableStateOf("") }
    var selectionMode by remember { mutableStateOf(false) }
    var selectedKeys by remember { mutableStateOf<Set<String>>(emptySet()) }
    var pendingDelete by remember { mutableStateOf<MarkEntry?>(null) }
    var pendingBatchDelete by remember { mutableStateOf(false) }

    val books = remember(entries) {
        entries.distinctBy { it.bookName to it.bookAuthor }
            .map { BookKey(it.bookName, it.bookAuthor) }
    }

    val filtered = remember(entries, typeFilter, bookFilter, query) {
        val key = query.trim()
        val filter = bookFilter
        entries.filter { typeFilter == MarkFilter.ALL || it.type == typeFilter }
            .filter { entry ->
                filter == null ||
                    (entry.bookName == filter.name && entry.bookAuthor == filter.author)
            }
            .filter { entry ->
                key.isBlank() ||
                    entry.excerpt.contains(key, ignoreCase = true) ||
                    entry.note.contains(key, ignoreCase = true)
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

    // 选中子集随 entries / selectedKeys 记忆：避免每次重组对全量条目重跑 filter。
    val selectedEntries = remember(entries, selectedKeys) {
        entries.filter { it.key in selectedKeys }
    }
    val allFilteredSelected = filtered.isNotEmpty() && filtered.all { it.key in selectedKeys }

    val actions = if (selectionMode) {
        listOf(
            ToolAction(
                label = if (allFilteredSelected) "取消全选" else "全选",
                onClick = {
                    selectedKeys = if (allFilteredSelected) emptySet()
                    else filtered.map { it.key }.toSet()
                },
            ),
            ToolAction(
                label = "删除(${selectedKeys.size})",
                onClick = { pendingBatchDelete = true },
                danger = true,
                enabled = selectedKeys.isNotEmpty(),
            ),
            ToolAction(
                label = "退出",
                onClick = {
                    selectionMode = false
                    selectedKeys = emptySet()
                },
            ),
        )
    } else {
        listOf(
            ToolAction(label = "导出", onClick = onExport),
            ToolAction(label = "多选", onClick = { selectionMode = true }),
        )
    }

    val stage = resolveMarkStage(entries, loading, loadFailed, filtered.isNotEmpty())

    ToolPageScaffold(
        title = "书摘 · 书签与划线（${entries.size}）",
        onBack = onBack,
        actions = actions,
    ) {
        Column(Modifier.fillMaxWidth()) {
            SearchField(query = query, onQueryChange = { query = it })

            FilterRow(
                books = books,
                typeFilter = typeFilter,
                bookFilter = bookFilter,
                onTypeFilter = { typeFilter = it },
                onBookFilter = { bookFilter = it },
            )

            when (stage) {
                MarkStage.LOADING -> LoadingStage("加载中…")

                MarkStage.FAILED -> InkEmptyState(
                    message = "读取书摘失败，请重试",
                    actionLabel = "重试",
                    onAction = onRetry,
                    modifier = Modifier.fillMaxWidth(),
                )

                MarkStage.EMPTY -> InkEmptyState(
                    message = "暂无书签与划线",
                    modifier = Modifier.fillMaxWidth(),
                )

                MarkStage.FILTERED_EMPTY -> InkEmptyState(
                    message = if (query.isNotBlank()) {
                        "未找到包含「${query.trim()}」的书摘"
                    } else {
                        "当前筛选下没有书摘"
                    },
                    modifier = Modifier.fillMaxWidth(),
                )

                MarkStage.READY -> LazyColumn(Modifier.fillMaxWidth()) {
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
                            selectionMode = selectionMode,
                            selected = entry.key in selectedKeys,
                            onClick = {
                                if (selectionMode) {
                                    selectedKeys = if (entry.key in selectedKeys) {
                                        selectedKeys - entry.key
                                    } else {
                                        selectedKeys + entry.key
                                    }
                                } else {
                                    onOpen(entry)
                                }
                            },
                            onLongClick = {
                                selectionMode = true
                                selectedKeys = selectedKeys + entry.key
                            },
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

    if (pendingBatchDelete) {
        DeleteBatchConfirmDialog(
            count = selectedKeys.size,
            onConfirm = {
                pendingBatchDelete = false
                onBatchDelete(selectedEntries)
                selectedKeys = emptySet()
                selectionMode = false
            },
            onDismiss = { pendingBatchDelete = false },
        )
    }
}

/** 加载态：暖金按钮形加载文案，不允许空白。 */
@Composable
private fun LoadingStage(label: String) {
    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        InkButton(
            text = label,
            variant = InkButtonVariant.SECONDARY,
            loading = true,
            enabled = false,
            onClick = {},
        )
    }
}

/** 关键字搜索框：原文 / 批注双字段匹配；空词不过滤。 */
@Composable
private fun SearchField(query: String, onQueryChange: (String) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .weight(1f)
                .clip(RoundedCornerShape(ComponentTokens.pillRadius))
                .background(ComponentTokens.bgSurface)
                .padding(horizontal = 12.dp, vertical = 10.dp),
        ) {
            if (query.isBlank()) {
                BasicText(
                    text = "搜索原文 / 批注",
                    style = TextStyle(
                        color = ComponentTokens.textTertiary,
                        fontSize = 13.sp,
                        fontFamily = InkFonts.composeSansFamily,
                    ),
                )
            }
            BasicTextField(
                value = query,
                onValueChange = onQueryChange,
                singleLine = true,
                textStyle = TextStyle(
                    color = ComponentTokens.textPrimary,
                    fontSize = 13.sp,
                    fontFamily = InkFonts.composeSansFamily,
                ),
                modifier = Modifier.fillMaxWidth(),
            )
        }
        if (query.isNotBlank()) {
            Box(
                modifier = Modifier
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = { onQueryChange("") },
                    )
                    .padding(horizontal = 10.dp, vertical = 10.dp),
                contentAlignment = Alignment.Center,
            ) {
                BasicText(
                    text = "清除",
                    style = TextStyle(
                        color = ComponentTokens.textAccent,
                        fontSize = 12.sp,
                        fontFamily = InkFonts.composeSansFamily,
                    ),
                )
            }
        }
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
                fontFamily = InkFonts.composeSansFamily,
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
                fontFamily = InkFonts.composeSansFamily,
                fontWeight = FontWeight.Medium,
            ),
        )
    }
}

@Composable
private fun MarkRow(
    entry: MarkEntry,
    selectionMode: Boolean,
    selected: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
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
            selected = selected,
            onLongClick = onLongClick,
            content = {
                Column(Modifier.fillMaxWidth()) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        BasicText(
                            text = entry.chapterName.ifBlank { "未命名章节" },
                            style = TextStyle(
                                color = ComponentTokens.textPrimary,
                                fontSize = 15.sp,
                                fontFamily = InkFonts.composeTitleFamily,
                                fontWeight = FontWeight.SemiBold,
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        BasicText(
                            text = if (entry.type == MarkFilter.BOOKMARK) " · 书签" else " · 划线",
                            style = TextStyle(
                                color = ComponentTokens.textTertiary,
                                fontSize = 12.sp,
                                fontFamily = InkFonts.composeSansFamily,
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
                                fontFamily = InkFonts.composeFamily,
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
                                fontFamily = InkFonts.composeFamily,
                            ),
                        )
                    }
                    Spacer(Modifier.height(ComponentTokens.spaceXs))
                    BasicText(
                        text = dateFormat.format(Date(entry.time)),
                        style = TextStyle(
                            color = ComponentTokens.textTertiary,
                            fontSize = 12.sp,
                            fontFamily = InkFonts.composeSansFamily,
                        ),
                    )
                }
            },
        )
        if (selectionMode) {
            Box(
                modifier = Modifier
                    .heightIn(min = ComponentSystemParams.MIN_TOUCH_TARGET_DP.dp)
                    .padding(horizontal = 8.dp),
                contentAlignment = Alignment.Center,
            ) {
                BasicText(
                    text = if (selected) "✓" else "○",
                    style = TextStyle(
                        color = if (selected) ComponentTokens.stoneBlue
                        else ComponentTokens.textTertiary,
                        fontSize = 16.sp,
                        fontFamily = InkFonts.composeSansFamily,
                    ),
                )
            }
        } else {
            Box(
                modifier = Modifier
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = onDelete,
                    )
                    .heightIn(min = ComponentSystemParams.MIN_TOUCH_TARGET_DP.dp)
                    .padding(horizontal = 8.dp),
                contentAlignment = Alignment.Center,
            ) {
                BasicText(
                    text = "删除",
                    style = TextStyle(
                        color = ComponentTokens.textAccent,
                        fontSize = 13.sp,
                        fontFamily = InkFonts.composeSansFamily,
                    ),
                )
            }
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
                    fontFamily = InkFonts.composeTitleFamily,
                    fontSize = 16.sp,
                ),
            )
            BasicText(
                text = entry.excerpt.ifBlank { entry.chapterName.ifBlank { "未命名章节" } },
                style = TextStyle(
                    color = ComponentTokens.textSecondary,
                    fontFamily = InkFonts.composeFamily,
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

/** 批量删除二次确认：显勾选条数；取消不删，确认才交 DAO 按勾选真删。 */
@Composable
private fun DeleteBatchConfirmDialog(
    count: Int,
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
                text = "批量删除 $count 条书摘？",
                style = TextStyle(
                    color = ComponentTokens.textPrimary,
                    fontFamily = InkFonts.composeTitleFamily,
                    fontSize = 16.sp,
                ),
            )
            BasicText(
                text = "删除后不可恢复，请确认已勾选无误。",
                style = TextStyle(
                    color = ComponentTokens.textSecondary,
                    fontFamily = InkFonts.composeFamily,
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
