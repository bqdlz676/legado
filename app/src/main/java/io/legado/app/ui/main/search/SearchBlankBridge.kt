package io.legado.app.ui.main.search

import io.legado.app.core.host.searchblank.BlankCopy
import io.legado.app.core.host.searchblank.BlankEvent
import io.legado.app.core.host.searchblank.BlankHostState
import io.legado.app.core.host.searchblank.BlankMark
import io.legado.app.core.host.searchblank.BlankScenario
import io.legado.app.core.host.searchblank.BlankStage
import io.legado.app.core.host.searchblank.BlankState
import io.legado.app.core.host.searchblank.SearchblankHost
import io.legado.app.core.host.searchblank.SearchblankStats
import io.legado.app.core.port.ClockPort

/**
 * 搜索空态装配 app ↔ core 接线桥（纯 JVM，无容器 / Dispatcher 依赖）。
 *
 * 口径适配（差异全部收口在本桥，core 与 app 可见行为均不改）：
 * - 阈值：core 重试达 RETRY_DEGRADED = 3 次后降级弱引导；app 无独立降级阈值。降级阈值
 *   由 core 内部固定，桥只回读累计 attempts 与四态，不在 app 侧另写第二套阈值。
 * - 场景文案：core 按场景映射文案键 / 重试建议键；app 兜底正文仍由既有
 *   [SearchFallbackBody] 装配，桥只供给场景码与重试计数，不替换视觉文案。
 * - 时钟：回执时刻经 [ClockPort] 注入，core 不读系统钟。
 * - 标记：core 标记随 [SearchblankHost.accept] 回执返回，桥内留痕最近一次 mark。
 *
 * 持有方式：桥实例由 [InkSearchViewModel] 持有；Host 为桥内部私有字段。
 */
class SearchBlankBridge(
    private val clock: ClockPort,
    private val host: SearchblankHost = SearchblankHost(),
) {

    private var lastMark: BlankMark = BlankMark.OK

    private fun dispatch(event: BlankEvent) {
        lastMark = host.accept(event).mark
    }

    /** 上报已知场景：装配对应文案与重试建议。 */
    fun report(scenario: BlankScenario) {
        dispatch(BlankEvent.Report(scenario, clock.nowMillis()))
    }

    /** 上报原始场景码；未登记码进入 Failed 并计 rejected。 */
    fun reportRaw(code: String) {
        dispatch(BlankEvent.ReportRaw(code, clock.nowMillis()))
    }

    /** 发起一次重试：空闲态 / 不可重试场景由 core 拦截。 */
    fun retry() {
        dispatch(BlankEvent.Retry)
    }

    /** 关闭空态提示，回到空闲态。 */
    fun dismiss() {
        dispatch(BlankEvent.Dismiss)
    }

    /** 复位：回到空闲态；累计统计不清零。 */
    fun reset() {
        dispatch(BlankEvent.Reset)
    }

    /** 当前状态只读副本。 */
    fun state(): BlankHostState = host.state()

    /** 宿主四态。 */
    fun stage(): BlankStage = host.stage()

    /** 空态文案装配结果只读副本。 */
    fun copy(): BlankCopy? = when (val s = host.state()) {
        is BlankHostState.Ready -> BlankCopy(s.snapshot.copyKey, s.snapshot.retryKey, s.snapshot.retryable)
        is BlankHostState.Degraded -> BlankCopy(s.snapshot.copyKey, s.snapshot.retryKey, s.snapshot.retryable)
        is BlankHostState.Empty -> null
        is BlankHostState.Failed -> null
    }

    /** 累计重试次数（观测用）。 */
    fun attempts(): Int = host.state().let {
        when (it) {
            is BlankHostState.Ready -> it.snapshot.attemptCount
            is BlankHostState.Degraded -> it.snapshot.attemptCount
            is BlankHostState.Empty -> 0
            is BlankHostState.Failed -> 0
        }
    }

    /** 只读快照。 */
    fun snapshot(): BlankState = when (val s = host.state()) {
        is BlankHostState.Ready -> s.snapshot
        is BlankHostState.Degraded -> s.snapshot
        is BlankHostState.Empty -> s.snapshot
        is BlankHostState.Failed -> s.snapshot
    }

    /** 最近一次处置标记。 */
    fun lastMark(): BlankMark = lastMark

    /** 累计统计只读快照。 */
    fun stats(): SearchblankStats = host.stats()
}
