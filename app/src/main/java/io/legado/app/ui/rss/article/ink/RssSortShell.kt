package io.legado.app.ui.rss.article.ink

import android.view.View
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.DisposableEffect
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
import androidx.fragment.app.Fragment
import androidx.fragment.app.FragmentContainerView
import androidx.fragment.app.FragmentManager
import androidx.compose.ui.viewinterop.AndroidView
import io.legado.app.ui.rss.ink.RssTopAction
import io.legado.app.ui.rss.ink.RssTopBar
import io.legado.app.ui.rss.ink.rssBodyFamily
import io.legado.app.ui.rss.ink.rssButtonRadius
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
 * 落文 · RSS 分类排序 Compose 新壳（替代旧 ViewPager + 代码拼线性标签 + TitleBar + SearchView）。
 *
 * 视觉：顶栏宋体标题 + 动作槽；分类为横向滑动暖金描边 chips；正文用 HorizontalPager 横向
 * 滑动切页，每页挂对应文章列表 Fragment（其内部仍是 Compose 时间轴壳）。整壳无 Material
 * ripple / 旧控件。
 *
 * 接线：分类表与 Fragment 由宿主 Activity 按旧 ViewModel / DAO 链路提供；壳内不复制文章
 * 数据状态，也不直接触发抓取 / 入库。
 */
@Composable
fun RssSortShell(
    title: String,
    tabs: List<Pair<String, String>>,
    currentIndex: Int,
    onTabSelect: (Int) -> Unit,
    searchVisible: Boolean,
    onSearchSubmit: (String) -> Unit,
    actions: List<RssTopAction>,
    fragmentProvider: (Int) -> Fragment,
    fragmentManager: FragmentManager,
) {
    // 分类分页状态：与宿主 currentIndex 双向同步；单分类时分页器退化为单页。
    val pagerState = rememberPagerState { tabs.size }
    LaunchedEffect(currentIndex, tabs.size) {
        if (pagerState.currentPage != currentIndex) pagerState.scrollToPage(currentIndex)
    }
    LaunchedEffect(pagerState.currentPage) {
        if (pagerState.currentPage != currentIndex) onTabSelect(pagerState.currentPage)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(rssPaper),
    ) {
        RssTopBar(title = title, actions = actions)
        if (searchVisible) {
            SortSearchField(onSubmit = onSearchSubmit)
        }
        if (tabs.size > 1) {
            SortChipRow(tabs = tabs, current = currentIndex, onSelect = onTabSelect)
        }
        HorizontalPager(
            state = pagerState,
            modifier = Modifier.fillMaxSize(),
        ) { page ->
            val fragment = remember(tabs, page) { fragmentProvider(page) }
            RssFragmentHost(fragment = fragment, fragmentManager = fragmentManager)
        }
    }
}

/** 分类 chips：横向滑动；选中暖金描边 + 暖金墨字，未选绢帛面次级字。 */
@Composable
private fun SortChipRow(
    tabs: List<Pair<String, String>>,
    current: Int,
    onSelect: (Int) -> Unit,
) {
    LazyRow(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = rssGap, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        items(tabs.withIndex().toList()) { (index, tab) ->
            val selected = index == current
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(rssButtonRadius))
                    .background(if (selected) rssGold.copy(alpha = 0.14f) else rssSurface)
                    .clickable(
                        indication = null,
                        interactionSource = remember { MutableInteractionSource() },
                    ) { onSelect(index) }
                    .padding(horizontal = 14.dp, vertical = 8.dp),
            ) {
                BasicText(
                    text = tab.first.ifBlank { "未命名分类" },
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

/** 壳内搜索框：绢帛描边圆角，提交交宿主按旧 searchUrl 链路重开搜索结果页。 */
@Composable
private fun SortSearchField(onSubmit: (String) -> Unit) {
    var query by remember { mutableStateOf("") }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = rssGap, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BasicTextField(
            value = query,
            onValueChange = { query = it },
            singleLine = true,
            textStyle = TextStyle(fontFamily = rssSerifFamily, fontSize = 14.sp, color = rssInk),
            modifier = Modifier
                .weight(1f)
                .clip(RoundedCornerShape(rssCardRadius))
                .background(rssSurface)
                .padding(horizontal = 14.dp, vertical = 10.dp),
            decorationBox = { inner ->
                if (query.isEmpty()) {
                    BasicText(
                        text = "搜索文章",
                        style = TextStyle(fontFamily = rssSerifFamily, fontSize = 14.sp, color = rssTertiary),
                    )
                }
                inner()
            },
        )
        Spacer(Modifier.width(8.dp))
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(rssButtonRadius))
                .clickable(
                    indication = null,
                    interactionSource = remember { MutableInteractionSource() },
                ) { onSubmit(query) }
                .padding(horizontal = 14.dp, vertical = 10.dp),
        ) {
            BasicText(
                text = "搜索",
                style = TextStyle(fontFamily = rssBodyFamily, fontSize = 13.sp, color = rssGold),
            )
        }
    }
}

/**
 * 文章列表 Fragment 宿主：FragmentContainerView 挂进 Compose 显示树；事务新增 / 移除口径
 * 与主壳 ShellPageSlot 一致，离开组合时在状态未保存前提下回收 Fragment。
 */
@Composable
private fun RssFragmentHost(
    fragment: Fragment,
    fragmentManager: FragmentManager,
    modifier: Modifier = Modifier,
) {
    val containerId = remember(fragment) { View.generateViewId() }
    LaunchedEffect(containerId) {
        if (!fragment.isAdded) {
            fragmentManager.beginTransaction()
                .add(containerId, fragment)
                .commitNow()
        }
    }
    DisposableEffect(containerId) {
        onDispose {
            if (!fragmentManager.isStateSaved && fragment.isAdded) {
                fragmentManager.beginTransaction()
                    .remove(fragment)
                    .commitNow()
            }
        }
    }
    AndroidView(
        modifier = modifier,
        factory = { ctx ->
            FragmentContainerView(ctx).apply { id = containerId }
        },
    )
}
