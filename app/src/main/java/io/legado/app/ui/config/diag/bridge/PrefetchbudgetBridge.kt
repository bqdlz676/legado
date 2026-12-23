package io.legado.app.ui.config.diag.bridge

import io.legado.app.core.host.prefetchbudget.AllocateEvent
import io.legado.app.core.host.prefetchbudget.PrefetchbudgetHost
import io.legado.app.ui.config.diag.DiagBlock

/**
 * 预取预算分配 app ↔ core 接线桥（纯 JVM，整数 KB 口径）。
 *
 * 职责：把总可用内存 / 预留内存翻译成 core [PrefetchbudgetHost.dispatch] 分配事件；
 * 档位映射、章数上限与压缩策略收口在 core，本桥只回读分配快照与统计。
 */
class PrefetchbudgetBridge(
    private val host: PrefetchbudgetHost = PrefetchbudgetHost(),
) {

    /** 按总可用内存与预留内存分配预算；负值或扣减后余量为负由 core 判 Failed。 */
    fun allocate(freeMemKb: Int, reservedKb: Int, nowMs: Long) {
        host.dispatch(AllocateEvent.Allocate(freeMemKb, reservedKb, nowMs))
    }

    /** 复位：回到无分配初始态，累计统计不清零。 */
    fun reset() {
        host.dispatch(AllocateEvent.Reset)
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
        val summary = if (state.freeKb == 0 && state.chapterCap == 0 && state.reason.isBlank()) {
            "尚未输入内存参数"
        } else {
            "余量 ${state.freeKb}KB · 档位 ${state.tier.name} · 预取 ${state.chapterCap} 章 · 策略 ${state.policy.name}"
        }
        return DiagBlock(
            hostKey = "prefetchbudget",
            title = "预取预算",
            stage = stageName(),
            reason = reason(),
            summary = summary,
            stats = stats(),
        )
    }
}
