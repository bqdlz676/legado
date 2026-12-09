package io.legado.app.ui.main.rss.ink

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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.data.entities.RssSource
import io.legado.app.ui.rss.ink.RssEmptyState
import io.legado.app.ui.rss.ink.RssErrorBanner
import io.legado.app.ui.rss.ink.RssErrorState
import io.legado.app.ui.rss.ink.RssGoldDot
import io.legado.app.ui.rss.ink.RssOfflineBanner
import io.legado.app.ui.rss.ink.RssOfflineState
import io.legado.app.ui.rss.ink.formatUpdateTime
import io.legado.app.ui.rss.ink.rssCardRadius
import io.legado.app.ui.rss.ink.rssGap
import io.legado.app.ui.rss.ink.rssGold
import io.legado.app.ui.rss.ink.rssInk
import io.legado.app.ui.rss.ink.rssPaper
import io.legado.app.ui.rss.ink.rssSecondary
import io.legado.app.ui.rss.ink.rssSerifFamily
import io.legado.app.ui.rss.ink.rssSurface
import io.legado.app.ui.rss.ink.rssTertiary

/**
 * 落文 · 订阅首页（书本式书卷列表）Compose 新壳。
 *
 * 视觉：绢帛纸底；每条左侧 2dp 暖金竖细线作“书脊”，右侧源名（宋体）+ 最近更新时间 +
 * 分组；有待读时以暖金小点表示，不用旧版红色角标。整壳不挂 Material ripple / elevation。
 *
 * 接线：本壳只渲染宿主喂入的 [RssSource] 列表与回调；拉取 / 分组 / 入库调用仍在宿主
 * Fragment 的 ViewModel / DAO 链路，壳内不复制数据状态。
 */
@Composable
fun RssSubscriptionShell(
    sources: List<RssSource>,
    loading: Boolean,
    errorMessage: String?,
    offline: Boolean,
    onOpenRuleSub: () -> Unit,
    onOpen: (RssSource) -> Unit,
    onOverflow: (RssSource) -> Unit,
    onRetry: () -> Unit,
    onQueryChange: (String) -> Unit,
) {
    var query by remember { mutableStateOf("") }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(rssPaper),
    ) {
        RssSearchField(
            query = query,
            onQueryChange = {
                query = it
                onQueryChange(it)
            },
        )
        if (sources.isNotEmpty()) {
            // 本地源流已有条目：离线 / 错误只出顶部轻提示条，源列表照常渲染滚动。
            if (offline) RssOfflineBanner(onRetry = onRetry)
            errorMessage?.let { RssErrorBanner(message = it, onRetry = onRetry) }
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = rssGap, vertical = rssGap),
                verticalArrangement = Arrangement.spacedBy(rssGap),
            ) {
                // 规则订阅入口：固定置于列表顶部，与旧版头条目同口径。
                item { RuleSubEntry(onClick = onOpenRuleSub) }
                items(sources, key = { it.sourceUrl }) { source ->
                    SubscriptionRow(
                        source = source,
                        onOpen = { onOpen(source) },
                        onOverflow = { onOverflow(source) },
                    )
                }
            }
        } else {
            when {
                offline -> RssOfflineState(onRetry = onRetry, modifier = Modifier.fillMaxSize())
                errorMessage != null -> RssErrorState(
                    message = errorMessage,
                    onRetry = onRetry,
                    modifier = Modifier.fillMaxSize(),
                )
                !loading -> RssEmptyState(
                    title = "书架空空",
                    subtitle = "尚未订阅任何 RSS 源，可从规则订阅导入，或新增订阅源",
                    actionLabel = "规则订阅",
                    onAction = onOpenRuleSub,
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

/** 顶部搜索框：绢帛描边圆角，宋体输入；回调宿主按关键字重查订阅流。 */
@Composable
private fun RssSearchField(
    query: String,
    onQueryChange: (String) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = rssGap, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BasicTextField(
            value = query,
            onValueChange = onQueryChange,
            singleLine = true,
            textStyle = TextStyle(fontFamily = rssSerifFamily, fontSize = 14.sp, color = rssInk),
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(rssCardRadius))
                .background(rssSurface)
                .padding(horizontal = 14.dp, vertical = 10.dp),
            decorationBox = { inner ->
                if (query.isEmpty()) {
                    BasicText(
                        text = "搜索订阅源",
                        style = TextStyle(fontFamily = rssSerifFamily, fontSize = 14.sp, color = rssTertiary),
                    )
                }
                inner()
            },
        )
    }
}

/** 规则订阅头条目：暖金书脊 + 入口名，点击进规则订阅页。 */
@Composable
private fun RuleSubEntry(onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(rssCardRadius))
            .background(rssSurface)
            .clickable(indication = null, interactionSource = remember { MutableInteractionSource() }) { onClick() }
            .padding(horizontal = 14.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.width(2.dp).height(18.dp).background(rssGold))
        Spacer(Modifier.width(12.dp))
        BasicText(
            text = "规则订阅",
            style = TextStyle(fontFamily = rssSerifFamily, fontSize = 16.sp, color = rssInk),
        )
        Spacer(Modifier.weight(1f))
        BasicText(
            text = "导入 / 更新订阅规则",
            style = TextStyle(fontFamily = rssSerifFamily, fontSize = 12.sp, color = rssTertiary),
        )
    }
}

/**
 * 订阅源书卷条目：书脊 + 源名 + 更新时间 + 分组；右侧暖金小点表示有待读。
 * 单击打开源；右侧溢出点交宿主弹行动菜单（编辑 / 置顶 / 登录 / 停用 / 删除）。
 */
@Composable
private fun SubscriptionRow(
    source: RssSource,
    onOpen: () -> Unit,
    onOverflow: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(rssCardRadius))
            .background(rssSurface)
            .clickable(indication = null, interactionSource = remember { MutableInteractionSource() }) { onOpen() }
            .padding(horizontal = 14.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.width(2.dp).height(34.dp).background(rssGold))
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            BasicText(
                text = source.sourceName.ifBlank { source.sourceUrl },
                style = TextStyle(fontFamily = rssSerifFamily, fontSize = 16.sp, color = rssInk),
            )
            Spacer(Modifier.height(4.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                BasicText(
                    text = formatUpdateTime(source.lastUpdateTime),
                    style = TextStyle(fontFamily = rssSerifFamily, fontSize = 12.sp, color = rssTertiary),
                )
                if (!source.sourceGroup.isNullOrBlank()) {
                    Spacer(Modifier.width(10.dp))
                    BasicText(
                        text = source.sourceGroup!!,
                        style = TextStyle(fontFamily = rssSerifFamily, fontSize = 12.sp, color = rssSecondary),
                    )
                }
            }
        }
        if (source.enabled) {
            RssGoldDot()
        }
        Spacer(Modifier.width(8.dp))
        Row(
            modifier = Modifier
                .clip(RoundedCornerShape(4.dp))
                .clickable(indication = null, interactionSource = remember { MutableInteractionSource() }) { onOverflow() },
            horizontalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            repeat(3) {
                Box(Modifier.width(3.dp).height(3.dp).background(rssSecondary))
            }
        }
    }
}
