package io.legado.app.ui.main.search

import io.legado.app.core.host.searchsuggest.SearchSuggestHost
import io.legado.app.core.host.searchsuggest.SearchSuggestStats
import io.legado.app.core.host.searchsuggest.SuggestEvent
import io.legado.app.core.host.searchsuggest.SuggestHostState
import io.legado.app.core.host.searchsuggest.SuggestItem
import io.legado.app.core.host.searchsuggest.SuggestMark
import io.legado.app.core.host.searchsuggest.SuggestStage
import io.legado.app.core.host.searchsuggest.SuggestState

/**
 * 搜索建议 app ↔ core 接线桥（纯 JVM，无容器 / Dispatcher 依赖）。
 *
 * 口径适配（差异全部收口在本桥，core 与 app 可见行为均不改）：
 * - 模型形状：app 三档回落 USAGE / HISTORY / SEED 并标记来源；core 无来源分档，
 *   只按 weight 降序、同权按 text 字典序排序。桥保留 app 来源标记到 [SuggestItem.source]
 *   仅作上屏留痕，不参与 core 排序；app 可见热门档序列仍由 [SearchHotResolver] 既有口径产出。
 * - 前缀兜底：非当前关键词前缀的条目 core 保留置后，逐条计 deprioritized；超时 core
 *   保持 pending=true 并清条目。
 *
 * 持有方式：桥实例由 [InkSearchViewModel] 持有；Host 为桥内部私有字段。
 */
class SearchSuggestBridge(
    private val host: SearchSuggestHost = SearchSuggestHost(),
) {

    private var lastMark: SuggestMark = SuggestMark.OK

    private fun dispatch(event: SuggestEvent) {
        lastMark = host.accept(event).mark
    }

    /** 输入关键词：只改关键词并置 pending，不自行生成结果。 */
    fun input(keyword: String) {
        dispatch(SuggestEvent.Input(keyword))
    }

    /** 建议结果回执：core 排序后前缀在前、兜底置后。 */
    fun result(items: List<SuggestItem>) {
        dispatch(SuggestEvent.Result(items))
    }

    /** 等待超时：pending=true，条目清空。 */
    fun timeout() {
        dispatch(SuggestEvent.Timeout)
    }

    /** 清空关键词、条目与等待态。 */
    fun clear() {
        dispatch(SuggestEvent.Clear)
    }

    /** 复位：回到空关键词初始态；累计统计不清零。 */
    fun reset() {
        dispatch(SuggestEvent.Reset)
    }

    /** 当前状态只读副本。 */
    fun state(): SuggestHostState = host.state()

    /** 宿主四态。 */
    fun stage(): SuggestStage = host.stage()

    /** 建议只读快照。 */
    fun snapshot(): SuggestState = when (val s = host.state()) {
        is SuggestHostState.Ready -> s.snapshot
        is SuggestHostState.Degraded -> s.snapshot
        is SuggestHostState.Empty -> s.snapshot
        is SuggestHostState.Failed -> SuggestState("", emptyList(), pending = false)
    }

    /** 累计统计只读快照。 */
    fun stats(): SearchSuggestStats = host.stats()

    /** 最近一次处置标记。 */
    fun lastMark(): SuggestMark = lastMark
}
