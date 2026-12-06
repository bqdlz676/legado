package io.legado.app.core.reading.pagecache.prefetch

/**
 * 连续翻页抑制门：快速连续翻页时抑制批量预取，降级为顺序取下一页。
 *
 * 〔口径〕
 * - 距上次翻页间隔 < [thresholdMs] 判为快速翻页：[Decision.prefetch] = false，
 *   只保留下一页顺序读取；间隔 ≥ 阈值放行批量预取。
 * - 首次翻页（[lastTurnMs] < 0，无上次时刻）放行；阈值 ≤ 0 视为不抑制（总放行）。
 * - 纯数值判定，时刻由入参注入，不读系统钟；reason 仅作留痕，不参与分支判断。
 */
object PrefetchGate {

    /** 门禁回执：是否放行批量预取 + 原因码。 */
    data class Decision(val prefetch: Boolean, val reason: String)

    fun decide(lastTurnMs: Long, nowMs: Long, thresholdMs: Long): Decision {
        if (thresholdMs <= 0) return Decision(true, "threshold-off")
        if (lastTurnMs < 0) return Decision(true, "first-turn")
        val gap = nowMs - lastTurnMs
        return if (gap < thresholdMs) Decision(false, "fast-flip") else Decision(true, "steady")
    }

    /** 是否放行批量预取；降级时调用方只顺序取下一页。 */
    fun shouldPrefetch(lastTurnMs: Long, nowMs: Long, thresholdMs: Long): Boolean =
        decide(lastTurnMs, nowMs, thresholdMs).prefetch
}
