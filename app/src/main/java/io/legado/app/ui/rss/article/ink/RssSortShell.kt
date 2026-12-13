package io.legado.app.ui.rss.article.ink

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import io.legado.app.data.entities.RssArticle
import io.legado.app.ui.components.list.RssArticleRow
import io.legado.app.ui.components.list.RssArticleVariant
import io.legado.app.ui.rss.ink.RssEmptyState
import io.legado.app.ui.rss.ink.RssErrorBanner
import io.legado.app.ui.rss.ink.RssErrorState
import io.legado.app.ui.rss.ink.RssGoldDot
import io.legado.app.ui.rss.ink.RssTopAction
import io.legado.app.ui.rss.ink.RssTopBar
import io.legado.app.ui.rss.ink.rssCaptionSize
import io.legado.app.ui.rss.ink.rssGap
import io.legado.app.ui.rss.ink.rssGold
import io.legado.app.ui.rss.ink.rssInk
import io.legado.app.ui.rss.ink.rssSecondary
import io.legado.app.ui.rss.ink.rssBodyFamily
import io.legado.app.ui.rss.ink.rssPaperBackground
import io.legado.app.ui.rss.ink.rssSurface

/**
 * 落文 · RSS 源分组排序 + 文章列表 Compose 新壳（`RssSortActivity` 宿主）。
 *
 * 旧实现：顶部多行标签组 + ViewPager 分页碎片；本壳保留“分组标签切换 + 文章列表”两层结构，
 * 标签条目来自源配置的排序项（`sortUrl` / `sortUrls()`），列表条目由宿主 DAO 流喂入。
 * 已读条目降透明度，收藏条目以暖金小点标注；图片暂走素绢占位块（与收藏列表同口径）。
 */
@Composable
fun RssSortShell(
    title: String,
    tabs: List<Pair<String, String>>,
    selectedIndex: Int,
    onSelectTab: (Int) -> Unit,
    articles: List<RssArticle>,
    favorited: Set<String>,
    variant: RssArticleVariant,
    loading: Boolean,
    errorMessage: String?,
    searchVisible: Boolean,
    searchQuery: String,
    onSearchQueryChange: (String) -> Unit,
    onSearchSubmit: () -> Unit,
    actions: List<RssTopAction>,
    onArticleClick: (RssArticle) -> Unit,
    onReachBottom: () -> Unit,
    onRefresh: () -> Unit,
    onBack: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .rssPaperBackground(),
    ) {
        RssTopBar(title = title, onBack = onBack, actions = actions)

        if (searchVisible) {
            SearchRow(
                query = searchQuery,
                onQueryChange = onSearchQueryChange,
                onSubmit = onSearchSubmit,
            )
        }

        if (tabs.size > 1) {
            TabChips(tabs = tabs, selectedIndex = selectedIndex, onSelectTab = onSelectTab)
        }

        when {
            errorMessage != null && articles.isEmpty() -> RssErrorState(
                message = errorMessage,
                onRetry = onRefresh,
            )

            articles.isEmpty() -> RssEmptyState(
                title = "暂无文章",
                subtitle = loading.let { if (it) "正在拉取订阅…" else "本地暂无缓存内容，联网后重试即可" },
                actionLabel = "重试",
                onAction = onRefresh,
            )

            else -> ArticleList(
                articles = articles,
                favorited = favorited,
                variant = variant,
                loading = loading,
                errorMessage = errorMessage,
                onArticleClick = onArticleClick,
                onReachBottom = onReachBottom,
                onRefresh = onRefresh,
            )
        }
    }
}

@Composable
private fun SearchRow(
    query: String,
    onQueryChange: (String) -> Unit,
    onSubmit: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = rssGap, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BasicTextField(
            value = query,
            onValueChange = onQueryChange,
            singleLine = true,
            textStyle = TextStyle(color = rssInk, fontFamily = rssBodyFamily),
            modifier = Modifier
                .weight(1f)
                .background(rssSurface)
                .padding(horizontal = 12.dp, vertical = 8.dp),
            decorationBox = { inner ->
                if (query.isEmpty()) {
                    androidx.compose.foundation.text.BasicText(
                        text = "搜索订阅",
                        style = TextStyle(color = rssSecondary, fontSize = rssCaptionSize),
                    )
                }
                inner()
            },
        )
        Spacer(Modifier.width(8.dp))
        Box(
            modifier = Modifier
                .clickable(
                    indication = null,
                    interactionSource = remember { MutableInteractionSource() },
                    onClick = onSubmit,
                )
                .padding(horizontal = 12.dp, vertical = 8.dp),
        ) {
            androidx.compose.foundation.text.BasicText(
                text = "搜索",
                style = TextStyle(color = rssGold, fontFamily = rssBodyFamily),
            )
        }
    }
}

@Composable
private fun TabChips(
    tabs: List<Pair<String, String>>,
    selectedIndex: Int,
    onSelectTab: (Int) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = rssGap, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        tabs.forEachIndexed { index, tab ->
            val selected = index == selectedIndex
            Box(
                modifier = Modifier
                    .background(
                        if (selected) rssGold.copy(alpha = 0.12f) else rssSurface,
                        shape = androidx.compose.foundation.shape.RoundedCornerShape(16.dp),
                    )
                    .clickable(
                        indication = null,
                        interactionSource = remember { MutableInteractionSource() },
                        onClick = { onSelectTab(index) },
                    )
                    .padding(horizontal = 12.dp, vertical = 6.dp),
            ) {
                androidx.compose.foundation.text.BasicText(
                    text = tab.first.ifBlank { "订阅" },
                    style = TextStyle(
                        color = if (selected) rssGold else rssSecondary,
                        fontFamily = rssBodyFamily,
                        fontSize = rssCaptionSize,
                    ),
                )
            }
        }
    }
}

@Composable
private fun ArticleList(
    articles: List<RssArticle>,
    favorited: Set<String>,
    variant: RssArticleVariant,
    loading: Boolean,
    errorMessage: String?,
    onArticleClick: (RssArticle) -> Unit,
    onReachBottom: () -> Unit,
    onRefresh: () -> Unit,
) {
    val listState = rememberLazyListState()
    Box(modifier = Modifier.fillMaxSize()) {
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(vertical = 8.dp),
        ) {
            if (errorMessage != null) {
                item { RssErrorBanner(message = errorMessage, onRetry = onRefresh) }
            }
            items(articles, key = { it.link.ifBlank { it.title } }) { article ->
                val isFav = favorited.contains(articleOriginLink(article))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .alpha(if (article.read) 0.55f else 1f)
                        .padding(horizontal = rssGap, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(modifier = Modifier.weight(1f)) {
                        RssArticleRow(
                            title = article.title,
                            pubDate = article.pubDate ?: "",
                            imagePainter = null,
                            variant = variant,
                            onRow = { onArticleClick(article) },
                        )
                    }
                    if (isFav) {
                        Spacer(Modifier.width(6.dp))
                        RssGoldDot()
                    }
                }
            }
            if (loading) {
                item {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        horizontalArrangement = Arrangement.Center,
                    ) {
                        androidx.compose.foundation.text.BasicText(
                            "正在加载…",
                            style = TextStyle(
                                color = rssSecondary,
                                fontFamily = rssBodyFamily,
                                fontSize = rssCaptionSize,
                            ),
                        )
                    }
                }
            }
        }
        // 触底加载更多：接近列表尾部即回调宿主翻页
        if (listState.canScrollForward.not() && articles.isNotEmpty()) {
            onReachBottom()
        }
    }
}

private fun articleOriginLink(article: RssArticle): String =
    "${article.origin}|${article.link}"
