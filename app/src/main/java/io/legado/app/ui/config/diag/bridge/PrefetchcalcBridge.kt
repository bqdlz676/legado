package io.legado.app.ui.config.diag.bridge

import io.legado.app.core.host.prefetchcalc.EstimateEvent
import io.legado.app.core.host.prefetchcalc.EstimateRule
import io.legado.app.core.host.prefetchcalc.PrefetchcalcHost
import io.legado.app.ui.config.diag.DiagBlock

/**
 * 预取收益估算 app ↔ core 接线桥（纯 JVM，整数运算）。
 *
 * 职责：把章节字数表与历史翻页速度翻译成 core [PrefetchcalcHost.dispatch] 估算事件；
 * 折页 / 节省毫秒 / 优先级排序收口在 core，本桥只回读估算快照与统计。
 */
class PrefetchcalcBridge(
    private val host: PrefetchcalcHost = PrefetchcalcHost(),
) {

    /** 批量估算一组章节；速度低于下限或字数为负由 core 判 Failed，规则为空落 Empty。 */
    fun estimate(rules: List<EstimateRule>, speedPagesPerMin: Int, nowMs: Long) {
        host.dispatch(EstimateEvent.Estimate(rules, speedPagesPerMin, nowMs))
    }

    /** 复位：回到无估算初始态，累计统计不清零。 */
    fun reset() {
        host.dispatch(EstimateEvent.Reset)
    }

    /** 当前 core 显式状态名。 */
    fun stageName(): String = host.stage.name

    /** Failed / Degraded 携带的原因；正常通过为空串。 */
    fun reason(): String = host.reason

    /** 最近一次处置标记。 */
    fun lastMark(): String = host.lastMark.name

    /** 累计统计只读快照。 */
    fun stats(): Map<String, Long> =
        host.stats.snapshot().mapValues { it.value.toLong() }

    /** 收口为面板只读视图模型。 */
    fun diag(): DiagBlock {
        val state = host.state
        val summary = if (state.entries.isEmpty()) {
            "尚未输入章节字数表"
        } else {
            "章节 ${state.entries.size} · 累计节省 ${state.totalSavedMs}ms · 速度 ${state.speedPagesPerMin} 页/分"
        }
        return DiagBlock(
            hostKey = "prefetchcalc",
            title = "收益估算",
            stage = stageName(),
            reason = reason(),
            summary = summary,
            stats = stats(),
        )
    }
}
