package io.legado.app.ui.main.search

import io.legado.app.core.host.searchhint.HintCandidate
import io.legado.app.core.host.searchhint.HintEvent
import io.legado.app.core.host.searchhint.HintHostState
import io.legado.app.core.host.searchhint.HintMark
import io.legado.app.core.host.searchhint.HintStage
import io.legado.app.core.host.searchhint.HintState
import io.legado.app.core.host.searchhint.RankedCandidate
import io.legado.app.core.host.searchhint.SearchhintHost
import io.legado.app.core.host.searchhint.SearchhintStats

/**
 * 搜索提示打分 app ↔ core 接线桥（纯 JVM，无容器 / Dispatcher 依赖）。
 *
 * 口径适配（差异全部收口在本桥，core 与 app 可见行为均不改）：
 * - 模型形状：core 按前缀 3000 / 包含 2000 / 首字母 1000 减词长修正打分，同分按词面
 *   字典序；app 无独立提示态规则体，提示条目上屏仍走既有空闲面板口径。
 * - 截断上限：[maxResults] 构造缝注入，默认取既有 [SearchTokens.HOT_LIMIT]；超出条数
 *   core 逐条计 dropped。未命中候选不进上屏清单。
 *
 * 持有方式：桥实例由 [InkSearchViewModel] 持有；Host 为桥内部私有字段。
 */
class SearchHintBridge(
    private val host: SearchhintHost = SearchhintHost(),
    /** 上屏截断上限（默认取既有 [SearchTokens.HOT_LIMIT]）。 */
    private val maxResults: Int = SearchTokens.HOT_LIMIT,
) {

    private var lastMark: HintMark = HintMark.OK

    private fun dispatch(event: HintEvent) {
        lastMark = host.accept(event).mark
    }

    /** 输入关键词：只改关键词并清空旧候选。 */
    fun input(keyword: String) {
        dispatch(HintEvent.Input(keyword))
    }

    /** 候选回执：core 三档打分排序后截断到 [maxResults] 条。 */
    fun result(candidates: List<HintCandidate>) {
        dispatch(HintEvent.Result(candidates, maxResults))
    }

    /** 数据缺失回执：携带原因码进入 Failed，后续正常回执可恢复。 */
    fun failure(reasonCode: String) {
        dispatch(HintEvent.Failure(reasonCode))
    }

    /** 清空关键词与候选。 */
    fun clear() {
        dispatch(HintEvent.Clear)
    }

    /** 复位：回到空关键词初始态；累计统计不清零。 */
    fun reset() {
        dispatch(HintEvent.Reset)
    }

    /** 当前状态只读副本。 */
    fun state(): HintHostState = host.state()

    /** 宿主四态。 */
    fun stage(): HintStage = host.stage()

    /** 打分后上屏条目只读序列。 */
    fun ranked(): List<RankedCandidate> = when (val s = host.state()) {
        is HintHostState.Ready -> s.snapshot.ranked
        is HintHostState.Degraded -> s.snapshot.ranked
        is HintHostState.Empty -> s.snapshot.ranked
        is HintHostState.Failed -> s.snapshot.ranked
    }

    /** 提示只读快照。 */
    fun snapshot(): HintState = when (val s = host.state()) {
        is HintHostState.Ready -> s.snapshot
        is HintHostState.Degraded -> s.snapshot
        is HintHostState.Empty -> s.snapshot
        is HintHostState.Failed -> HintState("", emptyList(), 0)
    }

    /** 最近一次处置标记。 */
    fun lastMark(): HintMark = lastMark

    /** 累计统计只读快照。 */
    fun stats(): SearchhintStats = host.stats()

    /** 上屏截断上限（观测用）。 */
    fun maxResults(): Int = maxResults
}
