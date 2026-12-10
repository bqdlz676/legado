package io.legado.app.ui.main.explore

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.utils.toTimeAgo

/**
 * 落文 · 发现页（主壳 EXPLORE 槽挂载页）
 *
 * 四区块，数据全部来自既有书架 / 分组 / 书源只读流（见 [rememberExploreLoadState]）：
 * 1. 继续阅读：最近在读的书，点击回阅读页；
 * 2. 我的分组：分组名 + 组内前若干本竖排书名小卡，点击分组进书架管理落点，点击单本进阅读页；
 * 3. 内容库入口：字典 / 地名 / 人物可达；典故 / 名物无独立宿主，置灰并标注现状落点；
 * 4. 书源与搜索：检索入口 + 已启用书源摘要行。
 *
 * 空态规则：整页空态只在书架真的一本书都没有时出现；子区无数据只隐藏该子区，不留空壳。
 * 不引 MaterialTheme / Material ripple；颜色只取 [InkExploreTokens]。
 */

@Composable
fun InkExploreScreen(
    state: ExploreLoadState,
    modifier: Modifier = Modifier,
    onOpenBook: (String) -> Unit = {},
    onOpenGroup: (Long) -> Unit = {},
    onSearch: () -> Unit = {},
    onOpenLibrary: (ContentLibraryEntry) -> Unit = {},
    onRetry: () -> Unit = {},
) {
    when (state) {
        ExploreLoadState.Loading -> ExploreSkeleton(modifier)
        ExploreLoadState.Empty -> ExploreEmptyState(
            title = "书架还没有书",
            hint = "从书源检索导入，或把本地书籍加入书架后，这里会显示最近在读与我的分组。",
            modifier = modifier,
            actionLabel = "去检索",
            onAction = onSearch,
        )
        is ExploreLoadState.Error -> ExploreEmptyState(
            title = "加载失败",
            hint = state.message.ifBlank { "数据暂时取不到，可重试一次" },
            modifier = modifier,
            actionLabel = "重试",
            onAction = onRetry,
        )
        ExploreLoadState.Offline -> ExploreEmptyState(
            title = "当前离线",
            hint = "离线状态下仅保留本地已缓存内容，联网后可再刷新。",
            modifier = modifier,
        )
        is ExploreLoadState.Content -> ExploreBody(
            state = state,
            modifier = modifier,
            onOpenBook = onOpenBook,
            onOpenGroup = onOpenGroup,
            onSearch = onSearch,
            onOpenLibrary = onOpenLibrary,
        )
    }
}

@Composable
private fun ExploreBody(
    state: ExploreLoadState.Content,
    modifier: Modifier,
    onOpenBook: (String) -> Unit,
    onOpenGroup: (Long) -> Unit,
    onSearch: () -> Unit,
    onOpenLibrary: (ContentLibraryEntry) -> Unit,
) {
    Column(
        modifier = modifier
            .verticalScroll(rememberScrollState())
            .padding(horizontal = InkExploreTokens.PagePadding, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(InkExploreTokens.CardGap),
    ) {
        HeaderBar()
        SearchSourceCard(
            summary = state.sourceSummary,
            onSearch = onSearch,
        )
        if (state.continueReading.isNotEmpty()) {
            ContinueSection(books = state.continueReading, onOpenBook = onOpenBook)
        }
        if (state.groups.isNotEmpty()) {
            GroupSection(groups = state.groups, onOpenGroup = onOpenGroup, onOpenBook = onOpenBook)
        }
        LibrarySection(entries = state.libraryEntries, onOpen = onOpenLibrary)
    }
}

@Composable
private fun HeaderBar() {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier
                    .width(3.dp)
                    .height(20.dp)
                    .background(InkExploreTokens.TextAccent)
            )
            Spacer(Modifier.width(8.dp))
            BasicText(
                text = "发 现",
                style = TextStyle(
                    fontSize = 18.sp,
                    color = InkExploreTokens.TextPrimary,
                    fontFamily = FontFamily.Serif,
                    fontWeight = FontWeight.SemiBold,
                ),
            )
        }
        BasicText(
            text = "书架 · 分组 · 内容库",
            style = TextStyle(fontSize = 10.sp, color = InkExploreTokens.TextTertiary),
        )
    }
}

// ─────────────────────────── 区块四：书源与搜索 ───────────────────────────

@Composable
private fun SearchSourceCard(
    summary: SourceSummary?,
    onSearch: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(InkExploreTokens.BgSurface)
            .border(1.dp, InkExploreTokens.BrandGold.copy(alpha = 0.35f), RoundedCornerShape(14.dp))
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onSearch),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            BasicText(
                text = "⌕",
                style = TextStyle(fontSize = 16.sp, color = InkExploreTokens.TextSecondary),
            )
            BasicText(
                text = "检索书名、作者",
                style = TextStyle(fontSize = 13.sp, color = InkExploreTokens.TextTertiary),
            )
        }
        BasicText(
            text = summaryLine(summary),
            style = TextStyle(fontSize = 10.sp, color = InkExploreTokens.TextSecondary),
        )
    }
}

private fun summaryLine(summary: SourceSummary?): String {
    if (summary == null || summary.enabledSourceCount == 0) return "暂无已启用书源"
    val update = if (summary.latestUpdateTime > 0) summary.latestUpdateTime.toTimeAgo() + "前" else "暂无更新记录"
    return "已启用书源 ${summary.enabledSourceCount} 个 · 可发现 ${summary.enabledExploreCount} 个 · 最近更新 $update"
}

// ─────────────────────────── 区块一：继续阅读 ───────────────────────────

@Composable
private fun ContinueSection(
    books: List<ContinueReadingBook>,
    onOpenBook: (String) -> Unit,
) {
    SectionHeader("继续阅读")
    Row(
        modifier = Modifier.horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(InkExploreTokens.CardGap),
    ) {
        books.forEach { book ->
            ContinueReadingCard(book = book, onClick = { onOpenBook(book.bookUrl) })
        }
    }
}

@Composable
private fun ContinueReadingCard(
    book: ContinueReadingBook,
    onClick: () -> Unit,
) {
    Column(
        modifier = Modifier
            .width(200.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(InkExploreTokens.BgSurface)
            .border(1.dp, InkExploreTokens.BrandGold.copy(alpha = 0.35f), RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        BasicText(
            text = book.title,
            style = TextStyle(
                fontSize = 15.sp,
                color = InkExploreTokens.TextPrimary,
                fontFamily = FontFamily.Serif,
                fontWeight = FontWeight.SemiBold,
            ),
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        BasicText(
            text = "${book.author} · ${book.chapterText}",
            style = TextStyle(fontSize = 11.sp, color = InkExploreTokens.TextSecondary),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ProgressBar(progress = book.progress)
            BasicText(
                text = book.percentText,
                style = TextStyle(fontSize = 10.sp, color = InkExploreTokens.TextTertiary),
            )
        }
    }
}

@Composable
private fun ProgressBar(progress: Float) {
    Box(
        modifier = Modifier
            .width(88.dp)
            .height(3.dp)
            .clip(RoundedCornerShape(2.dp))
            .background(InkExploreTokens.ColorDivider),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth(progress.coerceIn(0f, 1f))
                .height(3.dp)
                .background(InkExploreTokens.BrandGold),
        )
    }
}

// ─────────────────────────── 区块二：我的分组 ───────────────────────────

@Composable
private fun GroupSection(
    groups: List<ShelfGroupCard>,
    onOpenGroup: (Long) -> Unit,
    onOpenBook: (String) -> Unit,
) {
    SectionHeader("我的分组")
    Column(verticalArrangement = Arrangement.spacedBy(InkExploreTokens.CardGap)) {
        groups.forEach { group ->
            GroupCard(
                group = group,
                onClickGroup = { onOpenGroup(group.groupId) },
                onClickBook = onOpenBook,
            )
        }
    }
}

@Composable
private fun GroupCard(
    group: ShelfGroupCard,
    onClickGroup: () -> Unit,
    onClickBook: (String) -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(InkExploreTokens.BgSurface)
            .border(1.dp, InkExploreTokens.BrandGold.copy(alpha = 0.35f), RoundedCornerShape(14.dp))
            .clickable(onClick = onClickGroup)
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            BasicText(
                text = group.name,
                style = TextStyle(
                    fontSize = 15.sp,
                    color = InkExploreTokens.TextPrimary,
                    fontFamily = FontFamily.Serif,
                    fontWeight = FontWeight.SemiBold,
                ),
            )
            BasicText(
                text = "${group.bookCount} 卷",
                style = TextStyle(fontSize = 10.sp, color = InkExploreTokens.TextTertiary),
            )
        }
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            group.books.forEach { book ->
                GroupBookChip(book = book, onClick = { onClickBook(book.bookUrl) })
            }
        }
    }
}

@Composable
private fun GroupBookChip(
    book: ShelfGroupBook,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(InkExploreTokens.BgPage)
            .border(1.dp, InkExploreTokens.ColorDivider, RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 6.dp),
    ) {
        BasicText(
            text = book.title,
            style = TextStyle(fontSize = 11.sp, color = InkExploreTokens.TextSecondary),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

// ─────────────────────────── 区块三：内容库入口 ───────────────────────────

@Composable
private fun LibrarySection(
    entries: List<ContentLibraryEntry>,
    onOpen: (ContentLibraryEntry) -> Unit,
) {
    SectionHeader("内容库")
    Column(verticalArrangement = Arrangement.spacedBy(InkExploreTokens.CardGap)) {
        entries.chunked(3).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(InkExploreTokens.CardGap)) {
                row.forEach { entry ->
                    LibraryEntryCard(entry = entry, onClick = { onOpen(entry) })
                }
            }
        }
    }
}

@Composable
private fun LibraryEntryCard(
    entry: ContentLibraryEntry,
    onClick: () -> Unit,
) {
    val ready = entry.status == LibraryEntryStatus.READY
    val interaction = rememberInkCardInteraction(disabled = !ready)
    Column(
        modifier = Modifier
            .weight(1f)
            .clip(RoundedCornerShape(14.dp))
            .background(InkExploreTokens.BgSurface)
            .border(
                1.dp,
                if (ready) InkExploreTokens.BrandGold.copy(alpha = 0.35f) else InkExploreTokens.ColorDivider,
                RoundedCornerShape(14.dp),
            )
            .inkClickable(interaction, onClick.takeIf { ready })
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        BasicText(
            text = entry.title,
            style = TextStyle(
                fontSize = 15.sp,
                color = if (ready) InkExploreTokens.TextPrimary else InkExploreTokens.TextTertiary,
                fontFamily = FontFamily.Serif,
                fontWeight = FontWeight.SemiBold,
            ),
        )
        BasicText(
            text = entry.subtitle,
            style = TextStyle(fontSize = 10.sp, color = InkExploreTokens.TextTertiary),
        )
        if (!ready) {
            BasicText(
                text = entry.gapNote,
                style = TextStyle(fontSize = 10.sp, color = InkExploreTokens.TextTertiary),
            )
        }
    }
}

// ─────────────────────────── 骨架与公共件 ───────────────────────────

@Composable
private fun SectionHeader(title: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier
                .width(3.dp)
                .height(14.dp)
                .background(InkExploreTokens.BrandGold)
        )
        Spacer(Modifier.width(8.dp))
        BasicText(
            text = title,
            style = TextStyle(
                fontSize = 13.sp,
                color = InkExploreTokens.TextSecondary,
                fontFamily = FontFamily.Serif,
                fontWeight = FontWeight.SemiBold,
            ),
        )
    }
}

@Composable
private fun ExploreSkeleton(modifier: Modifier) {
    Column(
        modifier = modifier
            .padding(horizontal = InkExploreTokens.PagePadding, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(InkExploreTokens.CardGap),
    ) {
        repeat(3) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(96.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(InkExploreTokens.BgSurface),
            )
        }
    }
}
