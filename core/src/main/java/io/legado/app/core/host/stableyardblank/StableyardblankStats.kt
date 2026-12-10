package io.legado.app.core.host.stableyardblank

/**
 * 兜底统计件。
 * 口径：samples 为解析条目总数，stableCount 为回收后落在合法区间的条数；
 * 六种种类各计命中次数，repairedSum 为回收值累加和，avgRepaired 为条目均值；
 * severeCount 为较重级别（破上下限与方向填反）条数。统计件沿用 data class 默认实现。
 */
data class BlankStats(
    val samples: Int,
    val stableCount: Int,
    val repairedSum: Double,
    val avgRepaired: Double,
    val severeCount: Int,
    val emptyTackCount: Int,
    val zeroLoadCount: Int,
    val negativeShoulderCount: Int,
    val allNanCount: Int,
    val oversizeCount: Int,
    val undersizeCount: Int
) {

    /** 快照：留存当前统计副本，避免被后续兜底解析改动。 */
    fun snapshot(): BlankStats = copy()

    companion object {
        /** 空统计：计数与累加全零，均值记零。 */
        val Empty = BlankStats(
            samples = 0,
            stableCount = 0,
            repairedSum = 0.0,
            avgRepaired = 0.0,
            severeCount = 0,
            emptyTackCount = 0,
            zeroLoadCount = 0,
            negativeShoulderCount = 0,
            allNanCount = 0,
            oversizeCount = 0,
            undersizeCount = 0
        )

        /**
         * 从一批兜底状态汇总。
         * 为什么聚合放统计件：六类计数口径集中维护；新增种类时只改这一处映射。
         * 样本为零时均值归零，避免除零。
         */
        fun fromStates(states: List<BlankState>): BlankStats {
            var emptyTack = 0
            var zeroLoad = 0
            var negative = 0
            var allNan = 0
            var oversize = 0
            var undersize = 0
            var stable = 0
            var severe = 0
            var sum = 0.0
            for (state in states) {
                if (state.stable) stable += 1
                sum += state.repaired
                when (state.kind) {
                    BlankKind.EMPTY_TACK -> emptyTack += 1
                    BlankKind.ZERO_LOAD -> zeroLoad += 1
                    BlankKind.NEGATIVE_SHOULDER -> {
                        negative += 1
                        severe += 1
                    }
                    BlankKind.ALL_NAN -> allNan += 1
                    BlankKind.OVERSIZE -> {
                        oversize += 1
                        severe += 1
                    }
                    BlankKind.UNDERSIZE -> {
                        undersize += 1
                        severe += 1
                    }
                    null -> Unit
                }
            }
            val avg = if (states.isEmpty()) 0.0 else sum / states.size
            return BlankStats(
                samples = states.size,
                stableCount = stable,
                repairedSum = sum,
                avgRepaired = avg,
                severeCount = severe,
                emptyTackCount = emptyTack,
                zeroLoadCount = zeroLoad,
                negativeShoulderCount = negative,
                allNanCount = allNan,
                oversizeCount = oversize,
                undersizeCount = undersize
            )
        }

        /** 从修复明细汇总：差值累加留给需要复盘改动幅度的调用方。 */
        fun fromRepairs(repairs: List<BlankRepair>): BlankStats {
            val states = repairs.map { repair ->
                BlankState(
                    kind = repair.kind,
                    repaired = repair.repaired,
                    code = repair.code,
                    note = "",
                    stable = repair.severity != BlankSeverity.HIGH &&
                        repair.severity != BlankSeverity.MEDIUM
                )
            }
            return fromStates(states)
        }
    }
}
