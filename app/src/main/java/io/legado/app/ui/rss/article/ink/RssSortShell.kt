package io.legado.app.ui.rss.article.ink

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.R
import io.legado.app.data.entities.RssArticle
import io.legado.app.ui.components.ComponentTokens
import io.legado.app.ui.components.InkDivider
import io.legado.app.ui.components.InkDividerVariant
import io.legado.app.ui.components.InkEmptyState
import io.legado.app.ui.components.InkLoadingDots
import io.legado.app.ui.components.list.RssArticleThumb
import io.legado.app.ui.components.list.RssArticleVariant
import io.legado.app.ui.components.motion.InkMotion
import io.legado.app.ui.rss.ink.RssErrorBanner
import io.legado.app.ui.rss.ink.RssErrorState
import io.legado.app.ui.rss.ink.RssGoldDot
import io.legado.app.ui.rss.ink.RssTopAction
import io.legado.app.ui.rss.ink.RssTopBar
import io.legado.app.ui.rss.ink.rssBodyFamily
import io.legado.app.ui.rss.ink.rssCaptionSize
import io.legado.app.ui.rss.ink.rssGap
import io.legado.app.ui.rss.ink.rssGold
import io.legado.app.ui.rss.ink.rssInk
import io.legado.app.ui.rss.ink.rssPaper
import io.legado.app.ui.rss.ink.rssPaperBackground
import io.legado.app.ui.rss.ink.rssSecondary
import io.legado.app.ui.rss.ink.rssSerifFamily
import io.legado.app.ui.rss.ink.rssSurface
import io.legado.app.ui.rss.ink.stripHtmlToText
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * 落文 · RSS 源分组排序 + 文章时间轴列表 Compose 新壳（`RssSortActivity` 宿主）。
 *
 * 旧实现：顶部多行标签组 + ViewPager 分页碎片；本壳保留“分组标签切换 + 文章列表”两层结构，
 * 标签条目来自源配置的排序项（`sortUrl` / `sortUrls()`），列表条目由宿主 DAO 流喂入。
 *
 * 视觉口径（与书架 / 漫画 / 视频列表统一的落文语言）：
 *  - 条目卡：绢帛磨砂底 [ComponentTokens.bgSurface] + 1dp 暖金描边（[ComponentTokens.brandGold] 派生 45% 透），
 *    圆角取既有卡片圆角 [ComponentTokens.cardRadius]，不另造 dp；
 *  - 时间轴：按发布日期分组，分组头为石青窄标签 + 云灰发丝线，滚动时 stickyHeader 吸顶；
 *  - 未读：标题前一点古铜 [ComponentTokens.brandCopper] 轻强调，不放大字号；已读：标题 / 摘要
 *    降到云灰 [ComponentTokens.textTertiary]，不套整行透明度；
 *  - 摘要：`description` 优先、`content` 兜底，HTML 经 `stripHtmlToText` 压纯文本，最多两行省略；
 *  - 三态闭环：整页失败 [RssErrorState] 可点重试；空态 [InkEmptyState] 带重试入口；列表底部
 *    加载 [InkLoadingDots]；非空列表出错叠 [RssErrorBanner] 轻提示，不整屏打断。
 *
 * 回调语义与旧壳逐条对齐：条目点击、触底翻页、刷新 / 重试、返回、标签切换、搜索输入与提交、
 * 顶栏动作槽均原样保留；本件只换视觉与手感，不改数据链路。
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

            articles.isEmpty() -> InkEmptyState(
                message = if (loading) {
                    stringResource(R.string.rss_article_loading)
                } else {
                    stringResource(R.string.rss_article_offline_empty)
                },
                offline = !loading,
                actionLabel = stringResource(R.string.retry),
                onAction = onRefresh,
                modifier = Modifier.fillMaxSize(),
            )

            else -> ArticleList(
                articles = articles,
                favorited = favorited,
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
        // 语义 lambda 非 @Composable，搜索动作读屏名先在组合层求值。
        val searchActionDesc = stringResource(R.string.rss_article_search_action)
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
                    BasicText(
                        text = stringResource(R.string.rss_article_search),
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
                .semantics {
                    role = Role.Button
                    contentDescription = searchActionDesc
                }
                .padding(horizontal = 12.dp, vertical = 8.dp),
        ) {
            BasicText(
                text = stringResource(R.string.rss_article_search_action),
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
    // 类目横滑走 LazyRow：带惯性甩动与子项预取，替代旧 Row + horizontalScroll 自管滚动。
    LazyRow(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = rssGap, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        itemsIndexed(tabs) { index, tab ->
            val selected = index == selectedIndex
            // 语义 lambda 非 @Composable，兜底页签文案先在组合层求值。
            val tabLabel = tab.first.ifBlank { stringResource(R.string.rss_article_fallback_tab) }
            Box(
                modifier = Modifier
                    .background(
                        if (selected) rssGold.copy(alpha = 0.12f) else rssSurface,
                        RoundedCornerShape(ComponentTokens.cardRadius),
                    )
                    .clickable(
                        indication = null,
                        interactionSource = remember { MutableInteractionSource() },
                        onClick = { onSelectTab(index) },
                    )
                    .semantics {
                        role = Role.Tab
                        contentDescription = tabLabel
                    }
                    .padding(horizontal = 12.dp, vertical = 6.dp),
            ) {
                BasicText(
                    text = tabLabel,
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

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ArticleList(
    articles: List<RssArticle>,
    favorited: Set<String>,
    loading: Boolean,
    errorMessage: String?,
    onArticleClick: (RssArticle) -> Unit,
    onReachBottom: () -> Unit,
    onRefresh: () -> Unit,
) {
    val listState = rememberLazyListState()
    val groups = remember(articles) { groupByArticleDate(articles) }
    Box(modifier = Modifier.fillMaxSize()) {
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (errorMessage != null) {
                item { RssErrorBanner(message = errorMessage, onRetry = onRefresh) }
            }
            groups.forEach { group ->
                stickyHeader(key = "head-${group.key}") {
                    DateGroupHeader(label = group.label)
                }
                items(group.articles, key = { it.link.ifBlank { it.title } }) { article ->
                    ArticleCard(
                        article = article,
                        favorited = favorited.contains(articleOriginLink(article)),
                        onClick = { onArticleClick(article) },
                    )
                }
            }
            if (loading) {
                item {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        InkLoadingDots(modifier = Modifier.padding(vertical = 4.dp))
                    }
                }
            }
        }
        // 触底加载更多：接近列表尾部即回调宿主翻页（口径与旧壳一致，Composition 内直读 listState）
        if (listState.canScrollForward.not() && articles.isNotEmpty()) {
            onReachBottom()
        }
    }
}

/** 日期分组头：石青窄标签 + 云灰发丝线；吸顶时铺绢帛底，遮住下方滚过的条目。 */
@Composable
private fun DateGroupHeader(label: String, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .background(rssPaper)
            .padding(horizontal = rssGap, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .clip(RoundedCornerShape(ComponentTokens.tagRadius))
                .background(ComponentTokens.bgOverlay)
                .padding(horizontal = 10.dp, vertical = 3.dp),
        ) {
            BasicText(
                text = label,
                style = TextStyle(
                    color = ComponentTokens.stoneBlue,
                    fontSize = rssCaptionSize,
                    fontFamily = rssSerifFamily,
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.width(10.dp))
        InkDivider(
            variant = InkDividerVariant.CLOUD_LINE,
            modifier = Modifier.weight(1f),
            thickness = ComponentTokens.borderWidth,
        )
    }
}

/**
 * 文章条目卡：绢帛底 + 暖金描边；未读古铜小点轻强调，已读整卡文字降云灰。
 * 按压金辉泛色走既有微过渡回落，不压尺寸、不挂 Material ripple。
 */
@Composable
private fun ArticleCard(
    article: RssArticle,
    favorited: Boolean,
    onClick: () -> Unit,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    // 按压泛色：金辉 16% 覆盖，120ms 既有微过渡回落；不压尺寸（对齐书架卡片口径，避免多行文字抖动）。
    val overlayAlpha by animateFloatAsState(
        targetValue = if (pressed) 1f else 0f,
        animationSpec = InkMotion.pressFadeTween(),
        label = "rss-article-press",
    )

    val read = article.read
    val titleColor = if (read) ComponentTokens.textTertiary else ComponentTokens.textPrimary
    val summaryColor = if (read) ComponentTokens.textTertiary else ComponentTokens.textSecondary
    val summary = stripHtmlToText(article.description).ifBlank { stripHtmlToText(article.content) }
    val cardShape = RoundedCornerShape(ComponentTokens.cardRadius)
    // 封面图：独立字段优先，旧缓存条目回退正文首图；为空则整条按整宽文字布局渲染，不留图位空洞。
    val thumbUrl = articleThumbUrl(article)

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(cardShape)
            .background(ComponentTokens.bgSurface)
            // 旧 goldStroke=品牌金 45% 描边；组件库无独立描金槽，按已验收 InkBottomSheet 口径由 brandGold 派生 45% 透
            .border(ComponentTokens.borderWidth, ComponentTokens.brandGold.copy(alpha = 0.45f), cardShape)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick,
            )
            .semantics {
                role = Role.Button
                contentDescription = article.title
            }
            .padding(horizontal = 14.dp, vertical = 12.dp),
    ) {
        if (overlayAlpha > 0f) {
            Box(
                Modifier
                    .matchParentSize()
                    // 旧 goldGlow=暖金按压辉光；组件库对应槽 colorGlow，保留「槽位自带 alpha × 按压透明度」旧叠加结构，不改泛色语义
                    .background(ComponentTokens.colorGlow.copy(alpha = ComponentTokens.colorGlow.alpha * overlayAlpha)),
            )
        }
        if (thumbUrl.isNullOrBlank()) {
            ArticleCardText(
                article = article,
                summary = summary,
                read = read,
                titleColor = titleColor,
                summaryColor = summaryColor,
                favorited = favorited,
            )
        } else {
            Row(verticalAlignment = Alignment.Top) {
                ArticleCardText(
                    article = article,
                    summary = summary,
                    read = read,
                    titleColor = titleColor,
                    summaryColor = summaryColor,
                    favorited = favorited,
                    modifier = Modifier.weight(1f),
                )
                Spacer(Modifier.width(12.dp))
                // 图位 110×68 靠右（对齐旧 item_rss_article 与 RssArticleRow.SIDE_IMAGE 成例）；
                // 加载中 / 失败 / 离线由桥件在同槽位画既有占位图，尺寸不变、不跳不空。
                RssArticleThumb(
                    imageUrl = thumbUrl,
                    origin = article.origin,
                    modifier = Modifier
                        .width(110.dp)
                        .height(68.dp)
                        .clip(RoundedCornerShape(ComponentTokens.bubbleRadius)),
                )
            }
        }
    }
}

/** 卡片文字主体：标题 / 摘要 / 日期行；有无封面都复用同一份排版，避免两套样式漂移。 */
@Composable
private fun ArticleCardText(
    article: RssArticle,
    summary: String,
    read: Boolean,
    titleColor: androidx.compose.ui.graphics.Color,
    summaryColor: androidx.compose.ui.graphics.Color,
    favorited: Boolean,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (!read) {
                Box(
                    Modifier
                        .size(4.dp)
                        .clip(RoundedCornerShape(50))
                        .background(ComponentTokens.brandCopper),
                )
                Spacer(Modifier.width(8.dp))
            }
            BasicText(
                text = article.title,
                style = TextStyle(
                    color = titleColor,
                    fontSize = 16.sp,
                    fontFamily = rssSerifFamily,
                    fontWeight = FontWeight.SemiBold,
                ),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
        }
        if (summary.isNotBlank()) {
            BasicText(
                text = summary,
                style = TextStyle(
                    color = summaryColor,
                    fontSize = 13.sp,
                    fontFamily = rssBodyFamily,
                ),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (!article.pubDate.isNullOrBlank()) {
                BasicText(
                    text = article.pubDate!!,
                    style = TextStyle(
                        color = ComponentTokens.textTertiary,
                        fontSize = rssCaptionSize,
                        fontFamily = rssBodyFamily,
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
            } else {
                Spacer(Modifier.weight(1f))
            }
            if (favorited) {
                RssGoldDot()
            }
        }
    }
}

// ── 日期分组工具 ──────────────────────────────────────────────────────────

private data class ArticleDateGroup(
    val key: String,
    val label: String,
    val articles: List<RssArticle>,
)

/** 按发布日期分组；保留列表原有先后顺序（DAO 流 `order` 降序），组内不二次排序。 */
private fun groupByArticleDate(articles: List<RssArticle>): List<ArticleDateGroup> {
    val keys = LinkedHashMap<String, MutableList<RssArticle>>()
    val labels = linkedMapOf<String, String>()
    articles.forEach { article ->
        val (key, label) = articleDateKey(article.pubDate)
        keys.getOrPut(key) { mutableListOf() }.add(article)
        labels.putIfAbsent(key, label)
    }
    return keys.map { (key, list) -> ArticleDateGroup(key, labels[key] ?: key, list) }
}

private val isoDateFormatter by lazy {
    SimpleDateFormat("yyyy-MM-dd", Locale.getDefault())
}

private val rfc822Parsers by lazy {
    listOf(
        SimpleDateFormat("EEE, dd MMM yyyy HH:mm:ss z", Locale.ENGLISH),
        SimpleDateFormat("EEE, dd MMM yyyy HH:mm:ss", Locale.ENGLISH),
        SimpleDateFormat("EEE, dd MMM yyyy HH:mm z", Locale.ENGLISH),
    )
}

/**
 * 从原始 `pubDate` 派生分组键与标签。
 * 口径：ISO `yyyy-MM-dd` 前缀直取；RFC822（带 / 不带时区）解析后归一为日期；
 * 解析不了的原始串整串成组、标签截 12 字；空串归「日期不详」。不抛异常、不留空白组。
 */
private fun articleDateKey(pubDate: String?): Pair<String, String> {
    val raw = pubDate?.trim().orEmpty()
    if (raw.isEmpty()) return "unknown" to "日期不详"
    Regex("""^(\d{4})[-/](\d{2})[-/](\d{2})""").find(raw)?.let { match ->
        val iso = "${match.groupValues[1]}-${match.groupValues[2]}-${match.groupValues[3]}"
        return iso to iso
    }
    rfc822Parsers.forEach { parser ->
        runCatching { parser.parse(raw) }.getOrNull()?.let { date: Date ->
            val iso = isoDateFormatter.format(date)
            return iso to iso
        }
    }
    return raw to raw.take(12)
}

private fun articleOriginLink(article: RssArticle): String =
    "${article.origin}|${article.link}"

/**
 * 封面图取数口径：
 * 1. 优先条目独立图片字段 [RssArticle.image]——解析器入库时已从 description / content
 *    首图回填（`RssParserDefault` L65-73）；
 * 2. 字段为空的旧缓存条目，按同一既有正则从 description、content 抽首图 src
 *    （同 `RssParserDefault.getImageUrl` L122-134），不自造 HTML 解析器。
 */
private fun articleThumbUrl(article: RssArticle): String? =
    article.image?.takeIf { it.isNotBlank() }
        ?: firstImageSrc(article.description)
        ?: firstImageSrc(article.content)

/** 抽正文首枚 `<img>` 的 src；与解析器既有实现同正则，抽不到返回 null。 */
private fun firstImageSrc(html: String?): String? {
    if (html.isNullOrBlank()) return null
    val tag = Regex("""<img [^>]*>""").find(html)?.value ?: return null
    return Regex("""src\s*=\s*"([^"]+)"""").find(tag)?.groupValues?.getOrNull(1)?.trim()
        ?.takeIf { it.isNotEmpty() }
}
