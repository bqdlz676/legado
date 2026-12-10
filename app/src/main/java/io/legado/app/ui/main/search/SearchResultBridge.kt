package io.legado.app.ui.main.search

import io.legado.app.core.host.searchresult.BookGroup
import io.legado.app.core.host.searchresult.Hit
import io.legado.app.core.host.searchresult.ResultEvent
import io.legado.app.core.host.searchresult.ResultMark
import io.legado.app.core.host.searchresult.ResultStage
import io.legado.app.core.host.searchresult.ResultState
import io.legado.app.core.host.searchresult.SearchResultHost
import io.legado.app.core.host.searchresult.SearchResultStats

/**
 * 搜索结果分组 / 分页 app ↔ core 接线桥（纯 JVM，无容器 / Dispatcher 依赖）。
 *
 * 口径适配（差异全部收口在本桥，core 与 app 可见行为均不改）：
 * - 排序键：core 组内按 (chapterIndex, offset) 升序、组间按命中数降序再按 bookId
 *   字典序；app 既有键为「书名前缀 > 书名包含 > 作者包含 > 正文片段」稳定保序。
 *   桥不替换 app 可见排序：上屏序列仍由 [SearchMatcher.rank] 按 app 既有键产出；
 *   core 分组 / 排序快照仅作并行规则观测与兜底分组。
 * - 页大小：core 内圈分片 [SearchResultHost.DEFAULT_PAGE_SIZE] = 20；app 外圈分页
 *   上限取既有 [SearchTokens.RESULT_PAGE_LIMIT]，构造缝注入，默认即 app 现状常量。
 * - 非法命中：chapterIndex / offset 为负由 core 丢弃并计 invalid；重复键由 core 去重
 *   计 deduped。app 条目不带章节几何量，桥以稳定原序下标作 offset 占位，章节序记 0，
 *   该占位不参与 app 可见排序。
 *
 * 持有方式：桥实例由 [InkSearchViewModel] 持有；Host 为桥内部私有字段，构造缝可测试替换。
 */
class SearchResultBridge(
    private val host: SearchResultHost = SearchResultHost(),
    /** app 外圈分页条数上限（默认取既有 [SearchTokens.RESULT_PAGE_LIMIT]）。 */
    private val appPageSize: Int = SearchTokens.RESULT_PAGE_LIMIT,
) {

    /** 结果就绪：app 条目翻译为 core 命中并交给 core 分组 / 去重 / 分页。 */
    fun dataReady(items: List<SearchResultItem>, titles: Map<String, String>) {
        val hits = items.mapIndexed { index, item ->
            Hit(
                bookId = item.id,
                chapterIndex = 0,
                offset = index,
                snippet = item.snippet,
            )
        }
        host.dispatch(ResultEvent.DataReady(hits, titles))
    }

    /** 数据源报缺 / 报错：携带原因码进入 Failed。 */
    fun dataMissing(reason: String) {
        host.dispatch(ResultEvent.DataMissing(reason))
    }

    /** 展开指定书籍分组。 */
    fun expand(bookId: String) {
        host.dispatch(ResultEvent.Expand(bookId))
    }

    /** 收起指定书籍分组。 */
    fun collapse(bookId: String) {
        host.dispatch(ResultEvent.Collapse(bookId))
    }

    /** 请求下一页；到底由 core 拒收并记 REJECTED。 */
    fun nextPage() {
        host.dispatch(ResultEvent.NextPage)
    }

    /** 清空结果，回到初始空态。 */
    fun reset() {
        host.dispatch(ResultEvent.Reset)
    }

    /** 当前分页快照只读副本。 */
    fun state(): ResultState = host.state

    /** core 分组只读序列（组间 core 键排序后的结果）。 */
    fun groups(): List<BookGroup> = host.state.groups

    /** 宿主四态。 */
    fun stage(): ResultStage = host.stage

    /** Empty / Failed 原因码；常规态为 null。 */
    fun reason(): String? = host.reason

    /** 最近一次处置标记。 */
    fun lastMark(): ResultMark = host.lastMark

    /** 最近一次可读提示码；无则 null。 */
    fun lastHint(): String? = host.lastHint

    /** 累计统计只读快照。 */
    fun stats(): SearchResultStats = host.stats

    /** app 外圈分页上限（观测用）。 */
    fun appPageSize(): Int = appPageSize

    /**
     * 上屏序列按 app 既有键重排：委托 [SearchMatcher.rank]，保持 app 稳定保序口径；
     * 本桥不另写第二套分值规则。
     */
    fun appRank(items: List<SearchResultItem>, query: String): List<SearchResultItem> =
        SearchMatcher.rank(items, query)
}
