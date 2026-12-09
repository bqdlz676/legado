package io.legado.app.ui.rss.favorites.ink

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
import androidx.compose.foundation.lazy.LazyRow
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
import io.legado.app.data.entities.RssStar
import io.legado.app.ui.rss.ink.RssEmptyState
import io.legado.app.ui.rss.ink.RssErrorBanner
import io.legado.app.ui.rss.ink.RssErrorState
import io.legado.app.ui.rss.ink.RssOfflineBanner
import io.legado.app.ui.rss.ink.RssOfflineState
import io.legado.app.ui.rss.ink.RssTopAction
import io.legado.app.ui.rss.ink.RssTopBar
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
 * 落文 · 收藏夹 Compose 新壳。
 *
 * 顶栏“收藏夹” + 删除分组 / 清空收藏动作；上部分组横向 chips（暖金描边，选中暖金墨字）；
 * 下部书卷条目：标题 + 发布时间 + 分组，单击阅读，溢出点删除收藏。整壳无 Material ripple /
 * 实心彩色按钮。有收藏条目时离线 / 失败只出顶部轻提示；无条目才整页兜底，断网不白屏。
 *
 * 接线：分组与收藏条目由宿主 DAO 流喂入；删除分组 / 清空收藏的库操作仍在宿主调用。
 */
@Composable
fun RssFavoritesShell(
    groups: List<String>,
    currentGroup: String,
    stars: List<RssStar>,
    offline: Boolean,
    errorMessage: String?,
    onGroupSelect: (String) -> Unit,
    onRead: (RssStar) -> Unit,
    onDelete: (RssStar) -> Unit,
    onDeleteGroup: () -> Unit,
    onDeleteAll: () -> Unit,
    onRetry: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(rssPaper),
    ) {
        RssTopBar(
            title = "收藏夹",
            actions = listOf(
                RssTopAction(label = "删分组", danger = true, onClick = onDeleteGroup),
                RssTopAction(label = "清空", danger = true, onClick = onDeleteAll),
            ),
        )
        if (groups.size > 1) {
            GroupChipRow(groups = groups, current = currentGroup, onSelect = onGroupSelect)
        }
        if (stars.isNotEmpty()) {
            // 收藏条目为本地库数据：离线 / 错误只出顶部轻提示条，收藏列表照常渲染滚动。
            if (offline) RssOfflineBanner(onRetry = onRetry)
            errorMessage?.let { RssErrorBanner(message = it, onRetry = onRetry) }
            FavoriteList(stars = stars, onRead = onRead, onDelete = onDelete)
        } else {
            when {
                offline -> RssOfflineState(onRetry = onRetry, modifier = Modifier.fillMaxSize())
                errorMessage != null -> RssErrorState(
                    message = errorMessage,
                    onRetry = onRetry,
                    modifier = Modifier.fillMaxSize(),
                )
                else -> RssEmptyState(
                    title = "收藏夹为空",
                    subtitle = "阅读时收藏的条目会归集到这里",
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
    }
}

/** 收藏条目书卷列表：标题 + 时间 / 分组；右侧动作点删除收藏。 */
@Composable
private fun FavoriteList(
    stars: List<RssStar>,
    onRead: (RssStar) -> Unit,
    onDelete: (RssStar) -> Unit,
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = rssGap, vertical = rssGap),
        verticalArrangement = Arrangement.spacedBy(rssGap),
    ) {
        items(stars, key = { it.link.ifBlank { it.title } }) { star ->
            FavoriteRow(
                star = star,
                onClick = { onRead(star) },
                onDelete = { onDelete(star) },
            )
        }
    }
}

/** 分组横向 chips：绢帛描边圆角，选中暖金。 */
@Composable
private fun GroupChipRow(
    groups: List<String>,
    current: String,
    onSelect: (String) -> Unit,
) {
    LazyRow(
        modifier = Modifier.fillMaxWidth().padding(horizontal = rssGap, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        items(groups) { group ->
            val selected = group == current
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(rssCardRadius))
                    .background(if (selected) rssGold.copy(alpha = 0.14f) else rssSurface)
                    .clickable(indication = null, interactionSource = remember { MutableInteractionSource() }) { onSelect(group) }
                    .padding(horizontal = 14.dp, vertical = 8.dp),
            ) {
                BasicText(
                    text = group,
                    style = TextStyle(
                        fontFamily = rssSerifFamily,
                        fontSize = 13.sp,
                        color = if (selected) rssGold else rssSecondary,
                    ),
                )
            }
        }
    }
}

/** 收藏条目：标题 + 时间 / 分组；右侧溢出点删除。 */
@Composable
private fun FavoriteRow(
    star: RssStar,
    onClick: () -> Unit,
    onDelete: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(rssCardRadius))
            .background(rssSurface)
            .clickable(indication = null, interactionSource = remember { MutableInteractionSource() }) { onClick() }
            .padding(horizontal = 14.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.width(2.dp).height(30.dp).background(rssGold))
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            BasicText(
                text = star.title.ifBlank { "无标题" },
                style = TextStyle(fontFamily = rssSerifFamily, fontSize = 16.sp, color = rssInk),
            )
            val snippet = stripHtmlToText(star.description).lineSequence().firstOrNull().orEmpty()
            if (snippet.isNotBlank()) {
                Spacer(Modifier.height(6.dp))
                BasicText(
                    text = snippet.take(80),
                    style = TextStyle(fontFamily = rssBodyFamily, fontSize = 12.sp, color = rssTertiary),
                )
            }
            Spacer(Modifier.height(4.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (!star.pubDate.isNullOrBlank()) {
                    BasicText(
                        text = star.pubDate!!,
                        style = TextStyle(fontFamily = rssBodyFamily, fontSize = 12.sp, color = rssTertiary),
                    )
                    Spacer(Modifier.width(10.dp))
                }
                BasicText(
                    text = star.group,
                    style = TextStyle(fontFamily = rssBodyFamily, fontSize = 12.sp, color = rssSecondary),
                )
            }
        }
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(4.dp))
                .clickable(indication = null, interactionSource = remember { MutableInteractionSource() }) { onDelete() }
                .padding(8.dp),
        ) {
            BasicText(
                text = "藏",
                style = TextStyle(fontFamily = rssSerifFamily, fontSize = 12.sp, color = rssTertiary),
            )
        }
    }
}
