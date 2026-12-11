package io.legado.app.ui.book.manage

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.R
import io.legado.app.data.entities.Book
import io.legado.app.data.entities.BookGroup
import io.legado.app.help.book.contains
import io.legado.app.help.book.isLocal
import io.legado.app.ui.components.ComponentTokens
import io.legado.app.ui.components.InkEmptyState
import io.legado.app.ui.components.SelectionAction
import io.legado.app.ui.components.SelectionActionBar
import io.legado.app.ui.components.SelectionState
import io.legado.app.ui.components.ToolAction
import io.legado.app.ui.components.ToolPageScaffold
import io.legado.app.ui.components.ToolRow

/**
 * 落文 · 书架批量管理（Compose 自绘壳）。
 *
 * 对应旧 `BookshelfManageActivity` + `BookAdapter`：书卷多选清单 + 批量动作条；
 * 批量换源 / 分组 / 删除 / 启停更新 / 清缓存 / 封面持久化与恢复 / 区间全选 / 目录更新 /
 * 更新任务创建的业务行为原样保留，数据流仍走 [BookshelfManageViewModel]。
 * 旧 RecyclerView / Adapter / XML 布局保留在仓内作 legacy 壳，画面层由本屏自绘。
 *
 * 兜底：无书、搜索无命中均有空态文案；选择态与列表过滤解耦，刷新后已选键不丢。
 */
@Composable
fun BookshelfManageScreen(
    title: String,
    books: List<Book>,
    groups: List<BookGroup>,
    currentGroupId: Long,
    selection: SelectionState<Book>,
    query: String,
    onQueryChange: (String) -> Unit,
    clickTitleOpensInfo: Boolean,
    topActions: List<ToolAction>,
    onBack: () -> Unit,
    onToggleSelect: (Book) -> Unit,
    onOpenBook: (Book) -> Unit,
    onDeleteBook: (Book) -> Unit,
    onEditGroup: (Book) -> Unit,
    onSwitchGroup: (BookGroup) -> Unit,
    mainSelectionAction: SelectionAction,
    selectionActions: List<SelectionAction>,
) {
    val displayBooks = books.filter { query.isBlank() || it.contains(query) }

    ToolPageScaffold(title = title, onBack = onBack, actions = topActions) {
        Column(Modifier.fillMaxSize()) {
            if (groups.isNotEmpty()) {
                GroupChips(
                    groups = groups,
                    currentGroupId = currentGroupId,
                    onSwitchGroup = onSwitchGroup,
                )
                Spacer(Modifier.height(ComponentTokens.spaceXs))
            }
            SearchField(query = query, onQueryChange = onQueryChange)
            Box(Modifier.weight(1f)) {
                if (displayBooks.isEmpty()) {
                    InkEmptyState(
                        message = if (query.isBlank()) {
                            "书架暂无书籍"
                        } else {
                            "未找到匹配书籍"
                        },
                        modifier = Modifier.fillMaxWidth(),
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(ComponentTokens.spaceXs),
                    ) {
                        items(displayBooks, key = { it.bookUrl.ifBlank { it.name + it.author } }) { book ->
                            BookRow(
                                book = book,
                                groups = groups,
                                selected = selection.isSelected(book),
                                clickTitleOpensInfo = clickTitleOpensInfo,
                                onClick = { onToggleSelect(book) },
                                onOpenBook = { onOpenBook(book) },
                                onDelete = { onDeleteBook(book) },
                                onEditGroup = { onEditGroup(book) },
                            )
                        }
                    }
                }
            }
            SelectionActionBar(
                state = selection,
                items = displayBooks,
                mainAction = mainSelectionAction,
                actions = selectionActions,
            )
        }
    }
}

/** 分组横滑 chips：等价旧顶栏分组子菜单，点按切换当前分组。 */
@Composable
private fun GroupChips(
    groups: List<BookGroup>,
    currentGroupId: Long,
    onSwitchGroup: (BookGroup) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = ComponentTokens.spaceSm, vertical = ComponentTokens.spaceXs),
        horizontalArrangement = Arrangement.spacedBy(ComponentTokens.spaceXs),
    ) {
        groups.forEach { group ->
            val selected = group.groupId == currentGroupId
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(ComponentTokens.chipRadius))
                    .background(if (selected) ComponentTokens.colorGlow else ComponentTokens.bgSurface)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                    ) { onSwitchGroup(group) }
                    .padding(horizontal = 12.dp, vertical = 6.dp),
            ) {
                androidx.compose.foundation.text.BasicText(
                    text = group.groupName,
                    style = TextStyle(
                        color = if (selected) ComponentTokens.textPrimary else ComponentTokens.textSecondary,
                        fontSize = 13.sp,
                        fontFamily = FontFamily.SansSerif,
                    ),
                )
            }
        }
    }
}

/** 搜索输入框：按书名 / 作者过滤当前列表。 */
@Composable
private fun SearchField(query: String, onQueryChange: (String) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = ComponentTokens.spaceSm, vertical = ComponentTokens.spaceXs),
    ) {
        androidx.compose.foundation.text.BasicTextField(
            value = query,
            onValueChange = onQueryChange,
            singleLine = true,
            textStyle = TextStyle(
                color = ComponentTokens.textPrimary,
                fontSize = 14.sp,
                fontFamily = FontFamily.Serif,
            ),
            cursorBrush = androidx.compose.ui.graphics.SolidColor(ComponentTokens.textAccent),
            decorationBox = { inner ->
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(ComponentTokens.cardRadius))
                        .background(ComponentTokens.bgSurface)
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                ) {
                    if (query.isBlank()) {
                        androidx.compose.foundation.text.BasicText(
                            text = "搜索书名 / 作者",
                            style = TextStyle(
                                color = ComponentTokens.textTertiary,
                                fontSize = 14.sp,
                                fontFamily = FontFamily.Serif,
                            ),
                        )
                    }
                    inner()
                }
            },
        )
    }
}

/** 书卷行：选择框 + 书名 / 作者 + 分组 / 来源 + 分组 / 删除尾钮。 */
@Composable
private fun BookRow(
    book: Book,
    groups: List<BookGroup>,
    selected: Boolean,
    clickTitleOpensInfo: Boolean,
    onClick: () -> Unit,
    onOpenBook: () -> Unit,
    onDelete: () -> Unit,
    onEditGroup: () -> Unit,
) {
    ToolRow(
        onClick = onClick,
        selected = selected,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            SelectionCheck(checked = selected)
            Spacer(Modifier.width(ComponentTokens.spaceSm))
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                androidx.compose.foundation.text.BasicText(
                    text = book.name,
                    style = TextStyle(
                        color = ComponentTokens.textPrimary,
                        fontSize = 15.sp,
                        fontFamily = FontFamily.Serif,
                        fontWeight = FontWeight.Medium,
                    ),
                    modifier = Modifier.clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        enabled = clickTitleOpensInfo,
                        onClick = onOpenBook,
                    ),
                )
                val authorLine = book.author.ifBlank { "" }
                if (authorLine.isNotBlank()) {
                    androidx.compose.foundation.text.BasicText(
                        text = authorLine,
                        style = TextStyle(
                            color = ComponentTokens.textTertiary,
                            fontSize = 12.sp,
                            fontFamily = FontFamily.SansSerif,
                        ),
                    )
                }
                val groupNames = groupNames(groups, book.group)
                val originLine = buildOriginLine(
                    book = book,
                    groupNames = groupNames,
                    localLabel = stringResource(R.string.local_book),
                )
                if (originLine.isNotBlank()) {
                    androidx.compose.foundation.text.BasicText(
                        text = originLine,
                        style = TextStyle(
                            color = ComponentTokens.textSecondary,
                            fontSize = 12.sp,
                            fontFamily = FontFamily.SansSerif,
                        ),
                    )
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(ComponentTokens.spaceXs)) {
                RowGlyphButton(label = "#", contentDescription = "分组", onClick = onEditGroup)
                RowGlyphButton(label = "✕", contentDescription = "删除", danger = true, onClick = onDelete)
            }
        }
    }
}

/** 自绘选择框：暖金底 + 朱砂勾；未选云灰描边。 */
@Composable
private fun SelectionCheck(checked: Boolean) {
    Box(
        modifier = Modifier
            .size(20.dp)
            .clip(RoundedCornerShape(4.dp))
            .background(if (checked) ComponentTokens.brandGold else ComponentTokens.bgPage),
        contentAlignment = Alignment.Center,
    ) {
        if (checked) {
            androidx.compose.foundation.text.BasicText(
                text = "✓",
                style = TextStyle(
                    color = ComponentTokens.textPrimary,
                    fontSize = 12.sp,
                    fontFamily = FontFamily.SansSerif,
                    fontWeight = FontWeight.Bold,
                ),
            )
        }
    }
}

/** 行内尾钮：40dp 触达区，朱砂色用于删除。 */
@Composable
private fun RowGlyphButton(
    label: String,
    contentDescription: String,
    danger: Boolean = false,
    onClick: () -> Unit,
) {
    val gestureModifier = Modifier.clickable(
        interactionSource = remember { MutableInteractionSource() },
        indication = null,
        onClick = onClick,
    )
    Box(
        modifier = Modifier
            .size(40.dp)
            .clip(RoundedCornerShape(ComponentTokens.buttonRadius))
            .then(gestureModifier)
            .padding(4.dp),
        contentAlignment = Alignment.Center,
    ) {
        androidx.compose.foundation.text.BasicText(
            text = label,
            style = TextStyle(
                color = if (danger) ComponentTokens.textAccent else ComponentTokens.stoneBlue,
                fontSize = 15.sp,
                fontFamily = FontFamily.Serif,
            ),
        )
    }
}

private fun groupNames(groups: List<BookGroup>, groupId: Long): String =
    groups.filter { it.groupId > 0 && it.groupId and groupId > 0 }
        .joinToString(",") { it.groupName }

private fun buildOriginLine(book: Book, groupNames: String, localLabel: String): String {
    val origin = if (book.isLocal) localLabel else book.originName
    return listOf(groupNames, origin).filter { it.isNotBlank() }.joinToString(" · ")
}
