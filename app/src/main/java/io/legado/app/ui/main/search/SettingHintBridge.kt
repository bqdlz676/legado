package io.legado.app.ui.main.search

import io.legado.app.core.host.settinghint.HintCandidate
import io.legado.app.core.host.settinghint.HintEvent
import io.legado.app.core.host.settinghint.HintHostState
import io.legado.app.core.host.settinghint.HintMark
import io.legado.app.core.host.settinghint.HintSource
import io.legado.app.core.host.settinghint.HintStage
import io.legado.app.core.host.settinghint.HintState
import io.legado.app.core.host.settinghint.RankedHint
import io.legado.app.core.host.settinghint.SettinghintHost
import io.legado.app.core.host.settinghint.SettinghintStats
import io.legado.app.core.port.ClockPort

/**
 * 设置提示混排 app ↔ core 接线桥（纯 JVM，无容器 / Dispatcher 依赖）。
 *
 * 口径适配（差异全部收口在本桥，core 与 app 可见行为均不改）：
 * - 模型形状：core 前缀 10000 > 最近访问 5000 + 新鲜度（0–1000）> 建议 3000，同分按
 *   词面字典序；app 设置页无独立提示态规则体，混排规则收口在 core。
 * - 截断上限：[maxResults] 构造缝注入，默认取既有 [SearchTokens.HOT_LIMIT]；超出条数
 *   core 逐条计 dropped。
 * - 时钟：访问 / 供给时刻经 [ClockPort] 注入，core 不读系统钟。
 *
 * 持有方式：桥实例由设置页装配侧持有；Host 为桥内部私有字段，构造缝可测试替换。
 */
class SettingHintBridge(
    private val clock: ClockPort,
    private val host: SettinghintHost = SettinghintHost(),
    /** 上屏截断上限（默认取既有 [SearchTokens.HOT_LIMIT]）。 */
    private val maxResults: Int = SearchTokens.HOT_LIMIT,
) {

    private var lastMark: HintMark = HintMark.OK

    private fun dispatch(event: HintEvent) {
        lastMark = host.accept(event).mark
    }

    /** 输入关键词：只改关键词，不自行生成候选。 */
    fun input(keyword: String) {
        dispatch(HintEvent.Input(keyword))
    }

    /** 候选回执：前缀候选与最近访问项混排后截断到 [maxResults] 条。 */
    fun supply(candidates: List<HintCandidate>) {
        dispatch(HintEvent.Supply(candidates, maxResults, clock.nowMillis()))
    }

    /** 记录一次最近访问。 */
    fun visit(text: String) {
        dispatch(HintEvent.Visit(text, clock.nowMillis()))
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

    /** 混排后上屏条目只读序列。 */
    fun ranked(): List<RankedHint> = when (val s = host.state()) {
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
    fun stats(): SettinghintStats = host.stats()

    /** 来源档位（观测用，透传 core 枚举）。 */
    fun sourceOf(item: RankedHint): HintSource = item.source

    /** 上屏截断上限（观测用）。 */
    fun maxResults(): Int = maxResults
}
