package io.legado.app.core.host.eaveform

/**
 * 檐·举折批量统计只读快照：按四态计数，另归集三类降级（过窄 / 过宽 / 偏矮）条数。
 * 纯整数计数；本类不参与状态判定，只做观测打点。
 */
data class EaveFormStats(
    val total: Int = 0,
    val ready: Int = 0,
    val degraded: Int = 0,
    val empty: Int = 0,
    val failed: Int = 0,
    val narrowCount: Int = 0,
    val wideCount: Int = 0,
    val shortCount: Int = 0,
) {

    /** 只读打点快照：键名稳定，供后续接线观测。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "total" to total,
        "ready" to ready,
        "degraded" to degraded,
        "empty" to empty,
        "failed" to failed,
        "narrowCount" to narrowCount,
        "wideCount" to wideCount,
        "shortCount" to shortCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: EaveFormStats = EaveFormStats()
    }
}

/** 统计汇流器：逐态累加，不引入空集合兜底。 */
class EaveFormStatsFunnel {

    /** 遍历全部举折状态，按子型分支计数并归集降级原因。 */
    fun tally(items: List<EaveState>): EaveFormStats {
        var total = 0
        var ready = 0
        var degraded = 0
        var empty = 0
        var failed = 0
        var narrow = 0
        var wide = 0
        var short = 0
        for (item in items) {
            total += 1
            when (item) {
                is EaveState.Ready -> ready += 1
                is EaveState.Degraded -> {
                    degraded += 1
                    when (item.reason) {
                        "bay_too_narrow" -> narrow += 1
                        "bay_too_wide" -> wide += 1
                        "column_too_short" -> short += 1
                        else -> Unit
                    }
                }
                is EaveState.Empty -> empty += 1
                is EaveState.Failed -> failed += 1
            }
        }
        return EaveFormStats(total, ready, degraded, empty, failed, narrow, wide, short)
    }
}
