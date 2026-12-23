package io.legado.app.core.host.orchisform

/**
 * 兰纹形态批量统计只读快照：按四态计数，另汇总镜像 / 旋转对称条数。
 * 纯整数计数；本类不参与状态判定，只做观测打点。
 */
data class OrchisFormStats(
    val total: Int = 0,
    val ready: Int = 0,
    val degraded: Int = 0,
    val empty: Int = 0,
    val failed: Int = 0,
    val mirrorCount: Int = 0,
    val rotationalCount: Int = 0,
    val noneCount: Int = 0,
) {

    /** 只读打点快照：键名稳定，供后续接线观测。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "total" to total,
        "ready" to ready,
        "degraded" to degraded,
        "empty" to empty,
        "failed" to failed,
        "mirrorCount" to mirrorCount,
        "rotationalCount" to rotationalCount,
        "noneCount" to noneCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: OrchisFormStats = OrchisFormStats()
    }
}

/** 统计汇流器：逐态累加，不引入空集合兜底。 */
class OrchisFormStatsFunnel {

    /** 遍历全部形态状态，按子型分支计数并归集对称类别。 */
    fun tally(items: List<FormState>): OrchisFormStats {
        var total = 0
        var ready = 0
        var degraded = 0
        var empty = 0
        var failed = 0
        var mirror = 0
        var rotational = 0
        var none = 0
        for (item in items) {
            total += 1
            when (item) {
                is FormState.Ready -> {
                    ready += 1
                    mirror += mirrorCount(item.model.symmetry)
                    rotational += rotationalCount(item.model.symmetry)
                    none += noneCount(item.model.symmetry)
                }
                is FormState.Degraded -> {
                    degraded += 1
                    mirror += mirrorCount(item.model.symmetry)
                    rotational += rotationalCount(item.model.symmetry)
                    none += noneCount(item.model.symmetry)
                }
                is FormState.Empty -> empty += 1
                is FormState.Failed -> failed += 1
            }
        }
        return OrchisFormStats(total, ready, degraded, empty, failed, mirror, rotational, none)
    }

    private fun mirrorCount(kind: SymmetryKind): Int = if (kind == SymmetryKind.MIRROR) 1 else 0

    private fun rotationalCount(kind: SymmetryKind): Int =
        if (kind == SymmetryKind.ROTATIONAL) 1 else 0

    private fun noneCount(kind: SymmetryKind): Int = if (kind == SymmetryKind.NONE) 1 else 0
}
