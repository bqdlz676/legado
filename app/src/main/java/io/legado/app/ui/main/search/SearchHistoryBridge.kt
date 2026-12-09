package io.legado.app.ui.main.search

import io.legado.app.core.host.searchhistory.HistoryEntry
import io.legado.app.core.host.searchhistory.HistoryEvent
import io.legado.app.core.host.searchhistory.HistoryHostState
import io.legado.app.core.host.searchhistory.HistoryResult
import io.legado.app.core.host.searchhistory.HistoryStage
import io.legado.app.core.host.searchhistory.HistoryState
import io.legado.app.core.host.searchhistory.SearchHistoryHost
import io.legado.app.core.host.searchhistory.SearchHistoryStats
import io.legado.app.core.port.ClockPort

/**
 * 搜索历史 app ↔ core 接线桥（纯 JVM，无容器 / Dispatcher 依赖）。
 *
 * 职责：把壳层调用面翻译成 core [SearchHistoryHost] 事件；归一 / 去重 / 置顶 / 逐出 /
 * 排序规则全部收口在 core，本桥不重复实现第二份。时钟由 [ClockPort] 注入——生产走
 * 平台系统时钟，测试可注入固定 / 可进退时钟；持久化仍归 appDb.searchKeywordDao，
 * core 不碰存储。
 *
 * 持有方式：桥实例由壳层持有；Host 为桥内部私有字段，构造缝可在测试替换。事件单向流进
 * [host.accept]，快照经只读访问器回读，壳层不直接改 Host 内部表。
 */
class SearchHistoryBridge(
    private val clock: ClockPort,
    private val host: SearchHistoryHost = SearchHistoryHost(),
) {

    /** 记录一次检索：空白词由 Host 驳回、快照不动；重复归一键刷新时刻、hits +1。 */
    fun record(keyword: String?): HistoryResult =
        host.accept(HistoryEvent.Record(keyword ?: "", clock.nowMillis()))

    /** 移除指定历史词；归一后不存在则驳回，快照不动。 */
    fun remove(keyword: String): HistoryResult =
        host.accept(HistoryEvent.Remove(keyword))

    /** 清空全部历史；容量与累计统计保留。 */
    fun clear(): HistoryResult = host.accept(HistoryEvent.Clear)

    /** 数据就绪：用外部历史条目全量替换内部清单；同归一键去重合并。 */
    fun dataReady(entries: List<HistoryEntry>): HistoryResult =
        host.accept(HistoryEvent.DataReady(entries))

    /** 调整容量上限；小于 5 由 Host 回落 5 并记非法。 */
    fun setCapacity(n: Int): HistoryResult =
        host.accept(HistoryEvent.SetCapacity(n))

    /** 当前历史条目只读快照（Ready / Degraded / Empty 携带快照；Failed 分支当前不可达）。 */
    fun snapshot(): List<HistoryEntry> = snapshotOf(host.state()).entries

    /** 当前宿主显式状态枚举。 */
    fun stage(): HistoryStage = host.stage()

    /** 当前累计统计只读快照。 */
    fun stats(): SearchHistoryStats = host.stats()

    /** 当前状态只读副本（透传 core 四态，供壳层按态分流）。 */
    fun state(): HistoryHostState = host.state()

    private fun snapshotOf(state: HistoryHostState): HistoryState = when (state) {
        is HistoryHostState.Ready -> state.snapshot
        is HistoryHostState.Degraded -> state.snapshot
        is HistoryHostState.Empty -> state.snapshot
        is HistoryHostState.Failed -> HistoryState(emptyList(), 0)
    }
}
