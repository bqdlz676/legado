package io.legado.app.ui.book.explore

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
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.R
import io.legado.app.data.entities.SearchBook
import io.legado.app.ui.components.ComponentTokens
import io.legado.app.ui.components.InkEmptyState
import io.legado.app.ui.components.ToolAction
import io.legado.app.ui.components.ToolPageScaffold
import io.legado.app.ui.components.ToolRow
import io.legado.app.ui.image.CoverImage
import io.legado.app.ui.widget.LabelsFlowRow

/**
 * 落文 · 发现分类分页（Compose 自绘壳）。
 *
 * 承接发现分类分页宿主：分类横排 chips + 书卷条目列表；
 * 下拉加载更多、上滑回翻上一页、空态 / 错误态 / 分页页码、条目点击进详情。
 * 本屏只承担渲染与手势编排，旧 RecyclerView 适配器已随 Compose 壳拆除。
 *
 * 兜底：无书且非加载中 → 空态引导文案，不允许空白崩屏；条目封面经统一图片件
 * [CoverImage] 加载，加载中 / 无图 / 失败三态走素绢占位，与详情封面同一口径。
 */
@Composable
fun ExploreShowScreen(
    title: String,
    books: List<SearchBook>,
    categories: List<ExploreCategory>,
    selectedCategory: ExploreCategory?,
    page: Int,
    addBooksBusy: Boolean,
    categoriesVisible: Boolean,
    readRecordChecked: Boolean,
    loadingBottom: Boolean,
    loadingTop: Boolean,
    bottomMessage: String?,
    topMessage: String?,
    hasMore: Boolean,
    onBack: () -> Unit,
    onToggleCategories: () -> Unit,
    onToggleReadRecord: () -> Unit,
    onAddLoadedBooks: () -> Unit,
    onPickPage: () -> Unit,
    onSelectCategory: (ExploreCategory) -> Unit,
    onBookClick: (SearchBook) -> Unit,
    onLoadMore: () -> Unit,
    onLoadTop: () -> Unit,
    inBookshelf: (SearchBook) -> Boolean,
    hasReadRecord: (SearchBook) -> Boolean,
    listState: LazyListState,
    actions: List<ToolAction>,
) {
    ToolPageScaffold(
        title = title,
        onBack = onBack,
        actions = actions,
    ) {
        Column(Modifier.fillMaxSize()) {
            if (categoriesVisible && categories.isNotEmpty()) {
                CategoryChips(
                    categories = categories,
                    selectedCategory = selectedCategory,
                    onSelect = onSelectCategory,
                )
                Spacer(Modifier.height(ComponentTokens.spaceXs))
            }
            if (books.isEmpty() && !loadingBottom && !loadingTop) {
                InkEmptyState(message = bottomMessage ?: "", modifier = Modifier.fillMaxWidth())
            } else {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(ComponentTokens.spaceXs),
                ) {
                    if (page > 1) {
                        item(key = "top-load-more") {
                            LoadMoreRow(
                                message = topMessage,
                                loading = loadingTop,
                                onClick = onLoadTop,
                            )
                        }
                    }
                    items(books, key = { it.bookUrl.ifBlank { it.name + it.author } }) { book ->
                        BookRow(
                            book = book,
                            inShelf = inBookshelf(book),
                            recordDot = !inBookshelf(book) && hasReadRecord(book),
                            onClick = { onBookClick(book) },
                        )
                    }
                    item(key = "bottom-load-more") {
                        LoadMoreRow(
                            message = bottomMessage,
                            loading = loadingBottom,
                            enabled = hasMore,
                            onClick = onLoadMore,
                        )
                    }
                }
            }
        }
    }
}

/** 分类 chips：最多三行，每行横滑；选中项朱砂描边 + 暖金底。 */
@Composable
private fun CategoryChips(
    categories: List<ExploreCategory>,
    selectedCategory: ExploreCategory?,
    onSelect: (ExploreCategory) -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = ComponentTokens.spaceSm),
        verticalArrangement = Arrangement.spacedBy(ComponentTokens.spaceXs),
    ) {
        splitExploreCategoryRows(categories).forEach { row ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(ComponentTokens.spaceXs),
            ) {
                row.forEach { category ->
                    val selected = category == selectedCategory
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(ComponentTokens.chipRadius))
                            .background(
                                if (selected) ComponentTokens.colorGlow else ComponentTokens.bgSurface,
                            )
                            .padding(horizontal = 12.dp, vertical = 6.dp)
                            .height(40.dp)
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                                onClick = { onSelect(category) },
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        androidx.compose.foundation.text.BasicText(
                            text = category.title,
                            style = TextStyle(
                                color = if (selected) ComponentTokens.textAccent
                                else ComponentTokens.textSecondary,
                                fontSize = 13.sp,
                                fontFamily = FontFamily.SansSerif,
                            ),
                        )
                    }
                }
            }
        }
    }
}

/**
 * 书卷条目：封面经 [CoverImage] 加载 + 书名 / 作者 / 标签 / 最新章 / 简介
 * + 书架 / 阅读记录圆点 + 来源数徽标。
 *
 * 序位口径回到旧链 `item_search.xml`：标题行 封面 → 书架圆点 → 记录圆点 → 书名 → 徽标；
 * 元信息链 作者 → 标签独立行 → 最新章 → 简介。纯数据快照见 [BookRowUiState]。
 */
@Composable
private fun BookRow(
    book: SearchBook,
    inShelf: Boolean,
    recordDot: Boolean,
    onClick: () -> Unit,
) {
    val context = LocalContext.current
    // RTL 方向参与布局裁决：旧链约束全部走 Start/End（无 Left/Right 硬约束），
    // Compose 按 start/end 自动镜像；方向快照写入纯契约供单测断言。
    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val kinds = book.getKindList()
    val latestChapter = book.latestChapterTitle?.takeIf { it.isNotEmpty() }
    val intro = book.trimIntro(context)
    val originCount = book.origins.size
    val rowState = BookRowUiState.from(
        name = book.name,
        author = context.getString(R.string.author_show, book.author),
        latestChapterTitle = latestChapter,
        intro = intro,
        kinds = kinds,
        shelfIndicatorVisible = inShelf,
        recordIndicatorVisible = recordDot,
        originCount = originCount,
        isRtl = isRtl,
    )
    ToolRow(onClick = onClick, modifier = Modifier.fillMaxWidth()) {
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            CoverImage(
                coverUrl = book.coverUrl,
                name = book.name,
                author = book.author,
                sourceOrigin = book.origin,
                modifier = Modifier.size(
                    width = rowState.coverWidthDp.dp,
                    height = rowState.coverHeightDp.dp,
                ),
            )
            Spacer(Modifier.width(ComponentTokens.spaceSm))
            Column(Modifier.weight(1f).fillMaxWidth()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (rowState.shelfIndicatorVisible) {
                        Dot(ComponentTokens.brandGold)
                    }
                    if (rowState.recordIndicatorVisible) {
                        Dot(ComponentTokens.textAccent)
                    }
                    androidx.compose.foundation.text.BasicText(
                        text = book.name,
                        style = TextStyle(
                            color = ComponentTokens.textPrimary,
                            fontSize = 15.sp,
                            fontFamily = FontFamily.Serif,
                            fontWeight = FontWeight.SemiBold,
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                }
                androidx.compose.foundation.text.BasicText(
                    text = rowState.author,
                    style = TextStyle(
                        color = ComponentTokens.textSecondary,
                        fontSize = 13.sp,
                        fontFamily = FontFamily.Serif,
                    ),
                )
                if (kinds.isNotEmpty()) {
                    Spacer(Modifier.height(ComponentTokens.spaceXs))
                    LabelsFlowRow(labels = kinds)
                }
                if (latestChapter != null) {
                    Spacer(Modifier.height(ComponentTokens.spaceXs))
                    androidx.compose.foundation.text.BasicText(
                        text = context.getString(R.string.lasted_show, latestChapter),
                        style = TextStyle(
                            color = ComponentTokens.textTertiary,
                            fontSize = 12.sp,
                            fontFamily = FontFamily.Serif,
                        ),
                    )
                }
                if (intro.isNotEmpty()) {
                    Spacer(Modifier.height(ComponentTokens.spaceXs))
                    androidx.compose.foundation.text.BasicText(
                        text = intro,
                        style = TextStyle(
                            color = ComponentTokens.textTertiary,
                            fontSize = 12.sp,
                            fontFamily = FontFamily.Serif,
                        ),
                        maxLines = rowState.introMaxLines,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            if (rowState.originCount > 0) {
                OriginBadge(rowState.originCount)
            }
        }
    }
}

/** 来源数徽标（旧 `bv_originCount`）：锚定标题行 end；count=0 按旧 BadgeView 口径隐藏。 */
@Composable
private fun OriginBadge(count: Int) {
    Box(
        modifier = Modifier
            .padding(start = ComponentTokens.spaceXs)
            .clip(CircleShape)
            .background(ComponentTokens.colorDivider)
            .padding(horizontal = 6.dp, vertical = 2.dp),
    ) {
        androidx.compose.foundation.text.BasicText(
            text = count.toString(),
            style = TextStyle(
                color = ComponentTokens.textSecondary,
                fontSize = 11.sp,
                fontFamily = FontFamily.SansSerif,
            ),
        )
    }
}

@Composable
private fun Dot(color: androidx.compose.ui.graphics.Color) {
    Box(
        modifier = Modifier
            .padding(start = ComponentTokens.spaceXs)
            .size(8.dp)
            .clip(CircleShape)
            .background(color),
    )
}

/** 分页脚注 / 顶注：在途、错误可点重试、已收口三态，与旧 LoadMoreView 等价。 */
@Composable
private fun LoadMoreRow(
    message: String?,
    loading: Boolean,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = ComponentTokens.spaceSm),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val text = when {
            loading -> "加载中…"
            !message.isNullOrEmpty() -> message
            !enabled -> "已经到底啦"
            else -> "加载更多"
        }
        androidx.compose.foundation.text.BasicText(
            text = text,
            style = TextStyle(
                color = if (loading) ComponentTokens.textAccent else ComponentTokens.textTertiary,
                fontSize = 12.sp,
                fontFamily = FontFamily.Serif,
            ),
            modifier = Modifier.clickable(enabled = enabled && !loading, onClick = onClick),
        )
    }
}
