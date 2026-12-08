package io.legado.app.core.host.orchisblank

/**
 * 兰纹空态批量统计只读快照：按四态计数，另归集六种兜底场景条数。
 * 纯整数计数；本类不参与状态判定，只做观测打点。
 */
data class OrchisBlankStats(
    val total: Int = 0,
    val normal: Int = 0,
    val emptyList: Int = 0,
    val identical: Int = 0,
    val nanCoord: Int = 0,
    val single: Int = 0,
    val dense: Int = 0,
    val sparse: Int = 0,
    val failed: Int = 0,
) {

    /** 只读打点快照：键名稳定，供后续接线观测。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "total" to total,
        "normal" to normal,
        "emptyList" to emptyList,
        "identical" to identical,
        "nanCoord" to nanCoord,
        "single" to single,
        "dense" to dense,
        "sparse" to sparse,
        "failed" to failed,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: OrchisBlankStats = OrchisBlankStats()
    }
}

/** 统计汇流器：逐态累加，不引入空集合兜底。 */
class OrchisBlankStatsFunnel {

    /** 遍历全部空态状态，按子型与场景码分支计数。 */
    fun tally(items: List<BlankState>): OrchisBlankStats {
        var total = 0
        var normal = 0
        var emptyList = 0
        var identical = 0
        var nanCoord = 0
        var single = 0
        var dense = 0
        var sparse = 0
        var failed = 0
        for (item in items) {
            total += 1
            when (item) {
                is BlankState.Ready -> normal += 1
                is BlankState.Degraded -> when (item.model.code) {
                    1 -> emptyList += 1
                    2 -> identical += 1
                    3 -> nanCoord += 1
                    4 -> single += 1
                    5 -> dense += 1
                    6 -> sparse += 1
                    else -> Unit
                }
                is BlankState.Empty -> emptyList += 1
                is BlankState.Failed -> failed += 1
            }
        }
        return OrchisBlankStats(
            total,
            normal,
            emptyList,
            identical,
            nanCoord,
            single,
            dense,
            sparse,
            failed,
        )
    }
}
