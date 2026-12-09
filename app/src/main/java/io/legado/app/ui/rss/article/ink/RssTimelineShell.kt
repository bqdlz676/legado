package io.legado.app.ui.rss.article.ink

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.data.entities.RssArticle
import io.legado.app.ui.rss.ink.RssEmptyState
import io.legado.app.ui.rss.ink.RssErrorBanner
import io.legado.app.ui.rss.ink.RssErrorState
import io.legado.app.ui.rss.ink.RssOfflineBanner
import io.legado.app.ui.rss.ink.RssOfflineState
import io.legado.app.ui.rss.ink.rssBodyFamily
import io.legado.app.ui.rss.ink.rssCardRadius
import io.legado.app.ui.rss.ink.rssGap
import io.legado.app.ui.rss.ink.rssGold
import io.legado.app.ui.rss.ink.rssInk
import io.legado.app.ui.rss.ink.rssPaper
import io.legado.app.ui.rss.ink.rssSecondary
import io.legado.app.ui.rss.ink.rssSerifFamily
import io.legado.app.ui.rss.ink.rssSurface
import io.legado.app.ui.rss.ink.rssTertiary
import io.legado.app.ui.rss.ink.stripHtmlToText

/**
 * 落文 · RSS 文章时间轴 Compose 新壳。
 *
 * 视觉：按发布日期分组，左侧一条墨色细竖线串起日期节点；节点为暖金小方点，日期茶褐小字。
 * 条目：宋体标题（已读压淡为云灰）+ 描述摘要；单击交宿主打开阅读。整壳无 Material ripple。
 *
 * 接线：列表数据由宿主按源 / 分类从 DAO 流喂入；分页加载、入库、已读回写仍在宿主
 * ViewModel 链路，壳内不复制文章状态。
 */
@Composable
fun RssTimelineShell(
    articles: List<RssArticle>,
    loading: Boolean,
    errorMessage: String?,
    offline: Boolean,
    sourceName: String?,
    onRead: (RssArticle) -> Unit,
    onRetry: () -> Unit,
) {
    // 按发布日期字符串分组；pubDate 为空归入“未注明日期”。分组顺序沿用流内先后。
    val groups = remember(articles) {
        articles.groupBy { it.pubDate?.takeIf { d -> d.isNotBlank() } ?: "未注明日期" }
    }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(rssPaper),
    ) {
        if (articles.isNotEmpty()) {
            // 有缓存条目：离线 / 错误只出顶部轻提示条，时间轴列表照常渲染滚动，不被整页面板遮挡。
            if (offline) RssOfflineBanner(onRetry = onRetry)
            errorMessage?.let { RssErrorBanner(message = it, onRetry = onRetry) }
            TimelineList(groups = groups, onRead = onRead)
        } else {
            when {
                offline -> RssOfflineState(onRetry = onRetry, modifier = Modifier.fillMaxSize())
                errorMessage != null -> RssErrorState(
                    message = errorMessage,
                    onRetry = onRetry,
                    modifier = Modifier.fillMaxSize(),
                )
                !loading -> RssEmptyState(
                    title = "暂无文章",
                    subtitle = sourceName?.let { "「$it」还没有可阅读的文章，下拉重试" } ?: "还没有可阅读的文章",
                    actionLabel = "重试",
                    onAction = onRetry,
                    modifier = Modifier.fillMaxSize(),
                )
                // 加载中且列表为空：留空 LazyColumn 占位，避免提前弹出空态。
                else -> LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(horizontal = rssGap, vertical = rssGap),
                    verticalArrangement = Arrangement.spacedBy(rssGap),
                ) {
                    // 加载中且列表为空：空内容占位，避免提前弹空态
                }
            }
        }
    }
}

/** 时间轴书卷列表：按发布日期分组渲染条目。 */
@Composable
private fun TimelineList(
    groups: Map<String, List<RssArticle>>,
    onRead: (RssArticle) -> Unit,
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = rssGap, vertical = rssGap),
        verticalArrangement = Arrangement.spacedBy(rssGap),
    ) {
        groups.forEach { (date, items) ->
            item(key = "head-$date") {
                TimelineDateNode(date = date)
            }
            items(items, key = { it.link.ifBlank { it.title } }) { article ->
                TimelineArticleRow(
                    article = article,
                    onClick = { onRead(article) },
                )
            }
        }
    }
}

/** 日期节点：墨色竖线 + 暖金方点 + 日期茶褐小字。 */
@Composable
private fun TimelineDateNode(date: String) {
    Row(
        modifier = Modifier.padding(start = 6.dp, top = 8.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .width(7.dp)
                .height(7.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(rssGold),
        )
        Spacer(Modifier.width(10.dp))
        BasicText(
            text = date,
            style = TextStyle(fontFamily = rssSerifFamily, fontSize = 12.sp, color = rssSecondary),
        )
    }
}

/** 文章条目：宋体标题 + 描述摘要；已读标题压淡，未读主墨。左侧墨色竖线由时间轴贯通。 */
@Composable
private fun TimelineArticleRow(
    article: RssArticle,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(rssCardRadius))
            .background(rssSurface)
            .clickable(indication = null, interactionSource = remember { MutableInteractionSource() }) { onClick() }
            .padding(horizontal = 14.dp, vertical = 14.dp),
        verticalAlignment = Alignment.Top,
    ) {
        // 时间轴竖线：贴左缘，贯通日期节点与各条目。
        Box(Modifier.width(1.dp).height(40.dp).background(rssSecondary.copy(alpha = 0.35f)))
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            BasicText(
                text = article.title.ifBlank { "无标题" },
                style = TextStyle(
                    fontFamily = rssSerifFamily,
                    fontSize = 16.sp,
                    color = if (article.read) rssTertiary else rssInk,
                ),
            )
            val snippet = stripHtmlToText(article.description).lineSequence().firstOrNull().orEmpty()
            if (snippet.isNotBlank()) {
                Spacer(Modifier.height(6.dp))
                BasicText(
                    text = snippet.take(80),
                style = TextStyle(fontFamily = rssBodyFamily, fontSize = 12.sp, color = rssTertiary),
                )
            }
        }
    }
}
