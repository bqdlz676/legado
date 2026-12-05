package io.legado.app.core.host.fontfallback

import io.legado.app.core.host.fontfallback.CHAIN_CAP
import io.legado.app.core.host.fontfallback.FontChain
import io.legado.app.core.host.fontfallback.Coverage
import io.legado.app.core.host.fontfallback.FontEvent
import io.legado.app.core.host.fontfallback.FontFallbackStats
import io.legado.app.core.host.fontfallback.FontMark
import io.legado.app.core.host.fontfallback.FontStage
import io.legado.app.core.host.fontfallback.ResolveResult
import io.legado.app.core.host.fontfallback.ResolveState

/**
 * 字体缺字回退状态机迁移器（纯 JVM，可单测）。
 *
 * 迁移要点（对应派单判据）：
 * - 裁决按 主字体 → fallbacks 顺序下探，第一个覆盖码位者命中即停（判据①）；
 * - 全链不覆盖回执 tofu=true、family=null，计 miss（判据②）；
 * - 注册时回退条数超 [CHAIN_CAP] - 1 截断，计 clamped（判据③）；
 * - 回退与主字体 / 已出现家族重复判为环，去重保留首见，计 cycle（判据④）；
 * - 覆盖表注册即合并升序区间，裁决走二分查找（判据⑤）；
 * - 状态派生：有截断或环为 Degraded；未注册为 Empty；主字体名为空进 Failed（判据⑥）。
 *
 * 边界兜底：裁决 / 注销未知家族不崩，分别计 miss 与 rejected；重复注册同名家族覆盖旧链。
 */
class FontFallbackHost {

    /** 当前字体库快照（不可变，外部只读）。 */
    var state: ResolveState = ResolveState.Empty
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: FontStage = FontStage.Empty
        private set

    /** Failed / Degraded 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: FontMark = FontMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: FontFallbackStats = FontFallbackStats.Empty
        private set

    /** 最近一次裁决回执；尚无裁决时为 null。 */
    var lastResult: ResolveResult? = null
        private set

    private val chains: MutableMap<String, FontChain> = mutableMapOf()
    private val coverage: MutableMap<String, Coverage> = mutableMapOf()

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: FontEvent): ResolveState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        lastMark = FontMark.PLAIN
        return when (event) {
            is FontEvent.Register -> onRegister(event.chain, event.coverage)
            is FontEvent.Resolve -> onResolve(event.family, event.codePoint)
            is FontEvent.Unregister -> onUnregister(event.family)
            FontEvent.Reset -> onReset()
        }
    }

    private fun onRegister(chain: FontChain, coverage: Coverage): ResolveState {
        if (chain.primary.isBlank()) {
            stage = FontStage.Failed
            reason = "注册主字体名为空"
            lastMark = FontMark.INVALID
            stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
            return snapshot()
        }
        val seen = mutableSetOf(chain.primary)
        val cleaned = mutableListOf<String>()
        var cycle = false
        for (fallback in chain.fallbacks) {
            if (fallback == chain.primary || fallback in seen) {
                cycle = true
                continue
            }
            seen.add(fallback)
            cleaned.add(fallback)
        }
        var clamped = false
        val fallbackBudget = CHAIN_CAP - 1
        if (cleaned.size > fallbackBudget) {
            clamped = true
            while (cleaned.size > fallbackBudget) {
                cleaned.removeAt(cleaned.size - 1)
            }
        }
        chains[chain.primary] = FontChain(chain.primary, cleaned)
        this.coverage[chain.primary] = Coverage.merge(coverage.ranges)
        if (cycle) {
            stats = stats.copy(cycleCount = stats.cycleCount + 1)
        }
        if (clamped) {
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        stage = deriveStage()
        stats = stats.copy(successCount = stats.successCount + 1)
        return snapshot()
    }

    private fun onResolve(family: String, codePoint: Int): ResolveState {
        val chain = chains[family]
        if (chain == null) {
            lastResult = ResolveResult(null, tofu = true)
            lastMark = FontMark.MISS
            stats = stats.copy(missCount = stats.missCount + 1)
            return snapshot()
        }
        val probes = listOf(chain.primary) + chain.fallbacks
        for (probe in probes) {
            val table = coverage[probe]
            if (table != null && table.contains(codePoint)) {
                lastResult = ResolveResult(probe, tofu = false)
                lastMark = FontMark.PLAIN
                stats = stats.copy(successCount = stats.successCount + 1)
                return snapshot()
            }
        }
        lastResult = ResolveResult(null, tofu = true)
        lastMark = FontMark.MISS
        stats = stats.copy(missCount = stats.missCount + 1)
        return snapshot()
    }

    private fun onUnregister(family: String): ResolveState {
        if (family !in chains) {
            lastMark = FontMark.REJECTED
            stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
            return snapshot()
        }
        chains.remove(family)
        coverage.remove(family)
        stage = deriveStage()
        stats = stats.copy(successCount = stats.successCount + 1)
        return snapshot()
    }

    private fun onReset(): ResolveState {
        chains.clear()
        coverage.clear()
        lastResult = null
        stage = FontStage.Empty
        reason = null
        stats = stats.copy(successCount = stats.successCount + 1)
        return snapshot()
    }

    private fun deriveStage(): FontStage {
        if (chains.isEmpty()) {
            return FontStage.Empty
        }
        if (stats.clampedCount > 0 || stats.cycleCount > 0) {
            return FontStage.Degraded
        }
        return FontStage.Ready
    }

    private fun snapshot(): ResolveState = ResolveState(
        chains = chains.toMap(),
        coverage = coverage.toMap(),
    )
}
