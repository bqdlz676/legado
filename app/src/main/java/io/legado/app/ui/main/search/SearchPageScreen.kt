package io.legado.app.ui.main.search

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import io.legado.app.ui.card.EmptyKind
import io.legado.app.ui.card.EmptyStateCard

/**
 * 落文 · 搜索页整页壳（内容四档画面）。
 *
 * 〔承接口径〕
 *  - 检索编排 / 防抖 / 分页 / 去重 / 历史热门双路流全部归 [InkSearchViewModel] 与既有搜索栈，
 *    本壳只做整页画面分区挂载，不碰网络、不复制热门回落或翻页逻辑。
 *  - 分区构件全部复用 `ui.main.search` 既有族：历史/热门面板 [SearchHistoryPanel]、
 *    三点加载 [SearchLoadingDots]、结果列表 [SearchResultList]、兜底正文 [SearchFallbackBody]；
 *    空态卡复用共享件 [EmptyStateCard]，不在本壳新造面板。
 *  - 颜色 / 圆角只取 [SearchTokens] 与组件 token；本文件不引 MaterialTheme、不挂 Material ripple、
 *    不写裸 hex。
 *
 * 〔与书架浮层状态机的关系〕
 * [ShelfSearch.bodyOf] 的七分区（HIDDEN/HISTORY_HOT/LOADING/RESULTS/EMPTY/ERROR/OFFLINE）是
 * 开合 + 检索态的细粒度推导；本壳在此之上归并为任务口径的四档画面 [SearchPageStage]，两套口径正交：
 * 状态机仍锁七分区行为，本壳只负责四档正文挂载。
 */

/**
 * 四档画面枚举：
 * - [Ready]：空闲（历史 + 热门）或已有结果列表；
 * - [Loading]：首屏检索中；
 * - [Empty]：有查询词但无命中；
 * - [Error]：检索失败或离线，带缓存列与重试入口。
 */
enum class SearchPageStage {
    Ready,
    Loading,
    Empty,
    Error,
}

/**
 * 整页检索态 → 四档画面纯函数（纯 JVM，可单测）。
 *
 * 归并口径：[SearchLoadState.Idle] / [SearchLoadState.Content] 落 Ready；
 * [SearchLoadState.Loading] 落 Loading；[SearchLoadState.Empty] 落 Empty；
 * [SearchLoadState.Error] / [SearchLoadState.Offline] 落 Error。
 */
internal fun resolveSearchPageStage(loadState: SearchLoadState): SearchPageStage = when (loadState) {
    is SearchLoadState.Idle,
    is SearchLoadState.Content -> SearchPageStage.Ready
    is SearchLoadState.Loading -> SearchPageStage.Loading
    is SearchLoadState.Empty -> SearchPageStage.Empty
    is SearchLoadState.Error,
    is SearchLoadState.Offline -> SearchPageStage.Error
}

/**
 * 搜索页正文区（四档画面）。
 *
 * 宿主浮层把顶栏输入行、遮罩、拖拽与键盘避让留在壳外；本构件只按 [SearchUiState.loadState]
 * 挂载对应分区构件，回调原样透传给既有搜索栈入口。
 *
 * @param state 整页 UI 状态（搜索栈单源供给）。
 * @param query 输入框当前文本（原文透传，归一化归检索栈）。
 * @param onPickHistory 点选历史 / 热门词条：回填并检索。
 * @param onRemoveHistory 删除单条历史。
 * @param onClearHistory 清空全部历史。
 * @param onOpenItem 点开一条结果（本地书卷 / 未藏书卷分流由宿主承接）。
 * @param onRetry 失败 / 离线态显式重试。
 * @param onLoadMore 滚动到底请求下一页（并发守卫 / 去抖归分页编排器）。
 * @param onRetryLoadMore 分页失败脚注重试。
 * @param onOpenCompare 长按条目打开换源半屏。
 * @param onClose 退出搜索浮层：检索无果空态的出口键回调；与宿主返回键 / 遮罩收起走同一条
 *   「关浮层 + 清关键词」链路，不在本构件另造导航。
 */
@Composable
fun SearchPageBody(
    state: SearchUiState,
    query: String,
    onPickHistory: (String) -> Unit,
    onRemoveHistory: (String) -> Unit,
    onClearHistory: () -> Unit,
    onOpenItem: (SearchResultItem) -> Unit,
    onRetry: () -> Unit,
    onLoadMore: () -> Unit,
    onRetryLoadMore: () -> Unit,
    onOpenCompare: (SearchResultItem) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    when (resolveSearchPageStage(state.loadState)) {
        SearchPageStage.Ready -> when (state.loadState) {
            is SearchLoadState.Content -> SearchResultList(
                results = state.visibleResults,
                query = query,
                blocking = false,
                paging = state.paging,
                hasMore = state.hasMore,
                onItemClick = onOpenItem,
                onLoadMore = onLoadMore,
                onRetryLoadMore = onRetryLoadMore,
                onOpenCompare = onOpenCompare,
                modifier = modifier,
            )

            else -> Column(
                modifier = modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
            ) {
                SearchHistoryPanel(
                    history = state.history,
                    hot = state.hot,
                    hotSource = state.hotSource,
                    onPick = onPickHistory,
                    onRemove = onRemoveHistory,
                    onClearHistory = onClearHistory,
                )
            }
        }

        SearchPageStage.Loading -> SearchLoadingDots(modifier = modifier)

        SearchPageStage.Empty -> EmptyStateCard(
            kind = EmptyKind.NotFound,
            detailText = SearchTokens.EMPTY_MESSAGE,
            recommendations = state.hot,
            // 推荐词行可点重搜：回调接既有 onPickHistory，与历史 / 热门面板同一条回填检索链路，不另造导航。
            onPickRecommendation = onPickHistory,
            // 出口键退出浮层：回调即宿主 onClose，与返回键 / 遮罩收起同链路（关浮层 + 清关键词），
            // 不空 lambda、不新造导航；键文案回落默认「去书架翻翻」= 退回书架。
            onAction = onClose,
            modifier = modifier,
        )

        SearchPageStage.Error -> SearchPageFallbackWithCache(
            state = state,
            onRetry = onRetry,
            onOpenItem = onOpenItem,
            modifier = modifier,
        )
    }
}

/**
 * 失败 / 离线兜底：兜底正文 + 可重试入口；有缓存结果时在下方列出。
 *
 * 缓存列表不可翻页——分页态空闲、收口、到底与重试回调均置空，口径与旧独立搜索页一致；
 * 阻塞态不响应条目点击。
 */
@Composable
private fun SearchPageFallbackWithCache(
    state: SearchUiState,
    onRetry: () -> Unit,
    onOpenItem: (SearchResultItem) -> Unit,
    modifier: Modifier = Modifier,
) {
    val offline = state.loadState is SearchLoadState.Offline
    val message = when (val load = state.loadState) {
        is SearchLoadState.Error -> load.message.ifBlank { SearchTokens.ERROR_MESSAGE }
        is SearchLoadState.Offline -> SearchTokens.OFFLINE_MESSAGE
        else -> SearchTokens.ERROR_MESSAGE
    }
    Column(modifier = modifier.fillMaxWidth()) {
        SearchFallbackBody(
            message = message,
            offline = offline,
            error = !offline,
            actionLabel = SearchTokens.RETRY_LABEL,
            onAction = onRetry,
        )
        if (state.visibleResults.isNotEmpty()) {
            SearchResultList(
                results = state.visibleResults,
                query = "",
                blocking = true,
                paging = SearchPagingState.Idle,
                hasMore = false,
                onItemClick = onOpenItem,
                onLoadMore = {},
                onRetryLoadMore = {},
            )
        }
    }
}
