package io.legado.app.ui.book.bookmark

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import io.legado.app.data.entities.Bookmark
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

/**
 * 书签列表档位：加载 / 失败可重试 / 空数据 / 筛选无命中 / 就绪。
 *
 * 纯枚举解析，不引用 Compose / Android 类型，普通 JVM 单测可直调断言。
 */
enum class BookmarkStage { LOADING, FAILED, EMPTY, FILTERED_EMPTY, READY }

/**
 * 书签列表档位解析：加载与失败优先于空态；未流出数据不算筛选无命中。
 */
internal fun resolveBookmarkStage(
    entries: List<Bookmark>,
    loading: Boolean,
    loadFailed: Boolean,
    hasFilterHit: Boolean,
): BookmarkStage = when {
    loading -> BookmarkStage.LOADING
    loadFailed -> BookmarkStage.FAILED
    entries.isEmpty() -> BookmarkStage.EMPTY
    hasFilterHit -> BookmarkStage.READY
    else -> BookmarkStage.FILTERED_EMPTY
}

/**
 * 落文 · 所有书签（Compose 自绘壳）。
 *
 * 对应旧 `AllBookmarkActivity` + `BookmarkAdapter`：按书籍分组的书签条目列表；
 * 条目点击进阅读（回传章节 / 位置），长按（或行尾「详情」）弹书签详情；顶栏导出 / 导出 Markdown。
 *
 * 〔状态〕加载档显金点；DAO 异常出失败态 + 重试；空数据 / 筛选无命中分文案兜底，不允许空白崩屏。
 * 〔批量〕多选模式下勾选条目，二次确认后交 ViewModel 回书签表真删，列表由全量 Flow 补发。
 */
@Composable
fun AllBookmarkScreen(
    title: String,
    bookmarks: List<Bookmark>,
    exportLabel: String,
    exportMdLabel: String,
    loading: Boolean = false,
    loadFailed: Boolean = false,
    onBack: () -> Unit,
    onExport: () -> Unit,
    onExportMd: () -> Unit,
    onRetry: () -> Unit = {},
    onItemClick: (Bookmark, Int) -> Unit,
    onItemLongClick: (Bookmark, Int) -> Unit,
    onBatchDelete: (List<Bookmark>) -> Unit = {},
) {
    var query by remember { mutableStateOf("") }
    var selectionMode by remember { mutableStateOf(false) }
    var selectedKeys by remember { mutableStateOf<Set<String>>(emptySet()) }
    var pendingBatchDelete by remember { mutableStateOf(false) }

    val filtered = remember(bookmarks, query) {
        val key = query.trim()
        bookmarks.filter { b ->
            key.isBlank() ||
                b.chapterName.contains(key, ignoreCase = true) ||
                b.bookText.contains(key, ignoreCase = true) ||
                b.content.contains(key, ignoreCase = true)
        }
    }

    val selectedEntries = bookmarks.filter { it.markKey() in selectedKeys }
    val allFilteredSelected = filtered.isNotEmpty() && filtered.all { it.markKey() in selectedKeys }
    val stage = resolveBookmarkStage(bookmarks, loading, loadFailed, filtered.isNotEmpty())

    val actions = if (selectionMode) {
        listOf(
            ToolAction(
                label = if (allFilteredSelected) "取消全选" else "全选",
                onClick = {
                    selectedKeys = if (allFilteredSelected) {
                        emptySet()
                    } else {
                        filtered.map { it.markKey() }.toSet()
                    }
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
            ToolAction(label = exportLabel, onClick = onExport),
            ToolAction(label = exportMdLabel, onClick = onExportMd),
            ToolAction(label = "多选", onClick = { selectionMode = true }),
        )
    }

    ToolPageScaffold(
        title = "${title}（${filtered.size}）",
        onBack = onBack,
        actions = actions,
    ) {
        Column(Modifier.fillMaxWidth()) {
            SearchField(query = query, onQueryChange = { query = it })
            when (stage) {
                BookmarkStage.LOADING -> LoadingStage("加载中…")
                BookmarkStage.FAILED -> InkEmptyState(
                    message = "读取书签失败，请重试",
                    actionLabel = "重试",
                    onAction = onRetry,
                    modifier = Modifier.fillMaxWidth(),
                )

                BookmarkStage.EMPTY -> InkEmptyState(
                    message = "暂无书签",
                    modifier = Modifier.fillMaxWidth(),
                )

                BookmarkStage.FILTERED_EMPTY -> InkEmptyState(
                    message = if (query.isNotBlank()) {
                        "未找到包含「${query.trim()}」的书签"
                    } else {
                        "当前筛选下没有书签"
                    },
                    modifier = Modifier.fillMaxWidth(),
                )

                BookmarkStage.READY -> LazyColumn(Modifier.fillMaxWidth()) {
                    itemsIndexed(filtered, key = { _, item -> item.markKey() }) { index, bookmark ->
                        val previous = filtered.getOrNull(index - 1)
                        val showHeader = previous == null ||
                            previous.bookName != bookmark.bookName ||
                            previous.bookAuthor != bookmark.bookAuthor
                        if (showHeader) {
                            BookHeader(bookmark = bookmark)
                        }
                        BookmarkRow(
                            bookmark = bookmark,
                            index = index,
                            selectionMode = selectionMode,
                            selected = bookmark.markKey() in selectedKeys,
                            onClick = {
                                if (selectionMode) {
                                    selectedKeys = if (bookmark.markKey() in selectedKeys) {
                                        selectedKeys - bookmark.markKey()
                                    } else {
                                        selectedKeys + bookmark.markKey()
                                    }
                                } else {
                                    onItemClick(bookmark, index)
                                }
                            },
                            onLongClick = { if (!selectionMode) onItemLongClick(bookmark, index) },
                            onDetail = { onItemLongClick(bookmark, index) },
                        )
                    }
                }
            }
        }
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

/** 条目稳定键：书名 + 作者 + 章节 + 位置 + 时间，避免同章多条书签串位。 */
private fun Bookmark.markKey(): String =
    "$bookName|$bookAuthor|$chapterIndex|$chapterPos|$time"

/** 关键字搜索框：章节名 / 原文 / 备注三字段匹配；空词不过滤。 */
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
                    text = "搜索章节 / 原文 / 备注",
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
                    .heightIn(min = ComponentSystemParams.MIN_TOUCH_TARGET_DP.dp)
                    .padding(horizontal = 10.dp),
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
private fun BookHeader(bookmark: Bookmark) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 12.dp, end = 12.dp, top = 12.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BasicText(
            text = "${bookmark.bookName}(${bookmark.bookAuthor})",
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
private fun BookmarkRow(
    bookmark: Bookmark,
    index: Int,
    selectionMode: Boolean,
    selected: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onDetail: () -> Unit,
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
                    BasicText(
                        text = bookmark.chapterName.ifBlank { "未命名章节" },
                        style = TextStyle(
                            color = ComponentTokens.textPrimary,
                            fontSize = 15.sp,
                            fontFamily = InkFonts.composeTitleFamily,
                            fontWeight = FontWeight.SemiBold,
                        ),
                    )
                    if (bookmark.bookText.isNotBlank()) {
                        Spacer(Modifier.height(ComponentTokens.spaceXs))
                        BasicText(
                            text = bookmark.bookText,
                            style = TextStyle(
                                color = ComponentTokens.textSecondary,
                                fontSize = 13.sp,
                                fontFamily = InkFonts.composeFamily,
                            ),
                        )
                    }
                    if (bookmark.content.isNotBlank()) {
                        Spacer(Modifier.height(ComponentTokens.spaceXs))
                        BasicText(
                            text = "备注：${bookmark.content}",
                            style = TextStyle(
                                color = ComponentTokens.textTertiary,
                                fontSize = 13.sp,
                                fontFamily = InkFonts.composeFamily,
                            ),
                        )
                    }
                    Spacer(Modifier.height(ComponentTokens.spaceXs))
                    BasicText(
                        text = dateFormat.format(Date(bookmark.time)),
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
                        onClick = onDetail,
                    )
                    .heightIn(min = ComponentSystemParams.MIN_TOUCH_TARGET_DP.dp)
                    .padding(horizontal = 8.dp),
                contentAlignment = Alignment.Center,
            ) {
                BasicText(
                    text = "详情",
                    style = TextStyle(
                        color = ComponentTokens.textSecondary,
                        fontSize = 13.sp,
                        fontFamily = InkFonts.composeSansFamily,
                    ),
                )
            }
        }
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
                text = "批量删除 $count 条书签？",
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
                Spacer(Modifier.height(8.dp))
                InkButton(
                    text = "确认删除",
                    onClick = onConfirm,
                    variant = InkButtonVariant.PRIMARY,
                )
            }
        }
    }
}
