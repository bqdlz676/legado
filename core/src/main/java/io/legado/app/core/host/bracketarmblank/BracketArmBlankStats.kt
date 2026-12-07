package io.legado.app.core.host.bracketarmblank

/**
 * 兜底案例汇总：统计各案例条数、回收动作分布、兜底回收率与回填极值。
 * 适用条件：供异常数据概览；空列表返回全零确定汇总，不抛异常、不返回 null。
 */
class BracketArmBlankStats {

    /** 汇总结果数据类：recoveryRate 为兜底条数占比，无样本时取 0；极值无样本时取 0。 */
    data class Summary(
        val total: Int,                         // 样本总数
        val recovered: Int,                   // 经过回填或钳制的条数
        val normal: Int,                      // 直通条数
        val recoveryRate: Double,              // 兜底回收率 0..1
        val caseCounts: Map<BlankCase, Int>,    // 各案例条数
        val actionCounts: Map<RecoveryAction, Int>, // 各回收动作条数
        val minRecoveredHeight: Double,        // 兜底样本最小檐高
        val maxRecoveredHeight: Double,        // 兜底样本最大檐高
        val minRecoveredDiameter: Double,      // 兜底样本最小柱径
        val maxRecoveredDiameter: Double,      // 兜底样本最大柱径
        val fillDefaultCount: Int,             // 回填缺省值的条数
        val clampCount: Int,                   // 上下钳制的条数
        val recoveredCases: Set<BlankCase>      // 出现过的兜底案例集合
    )

    /**
     * 汇总入口：遍历兜底结果，按案例与动作分桶并统计回收率与回填极值。
     * 回收率 = 兜底条数 / 总条数；总条数为零时置 0，避免除零。
     */
    fun summarize(results: List<BlankFallback>): Summary {
        var recovered = 0
        var normal = 0
        val caseCounts = mutableMapOf<BlankCase, Int>()
        val actionCounts = mutableMapOf<RecoveryAction, Int>()

        // 先把案例与动作枚举全部置零，避免上层取到缺失键。
        for (case in BlankCase.values()) {
            caseCounts[case] = 0
        }
        for (action in RecoveryAction.values()) {
            actionCounts[action] = 0
        }

        var minHeight = Double.MAX_VALUE
        var maxHeight = Double.MIN_VALUE
        var minDiameter = Double.MAX_VALUE
        var maxDiameter = Double.MIN_VALUE
        val recoveredCaseSet = mutableSetOf<BlankCase>()

        for (fallback in results) {
            if (fallback.recovered) {
                recovered += 1
                recoveredCaseSet.add(fallback.case)
                // 极值只在兜底样本内统计，直通样本不污染回填区间概览。
                if (fallback.eaveHeight < minHeight) minHeight = fallback.eaveHeight
                if (fallback.eaveHeight > maxHeight) maxHeight = fallback.eaveHeight
                if (fallback.columnDiameter < minDiameter) minDiameter = fallback.columnDiameter
                if (fallback.columnDiameter > maxDiameter) maxDiameter = fallback.columnDiameter
            } else {
                normal += 1
            }
            caseCounts[fallback.case] = (caseCounts[fallback.case] ?: 0) + 1
            actionCounts[fallback.action] = (actionCounts[fallback.action] ?: 0) + 1
        }

        val recoveryRate = if (results.isEmpty()) 0.0 else recovered.toDouble() / results.size
        // 无兜底样本时极值回 0，不把 Double 边界值漏给上层。
        val safeMinHeight = if (recovered == 0) 0.0 else minHeight
        val safeMaxHeight = if (recovered == 0) 0.0 else maxHeight
        val safeMinDiameter = if (recovered == 0) 0.0 else minDiameter
        val safeMaxDiameter = if (recovered == 0) 0.0 else maxDiameter
        // 回填条数与钳制条数按动作分桶汇总；钳制为上下钳两类之和。
        val fillDefaultCount = actionCounts[RecoveryAction.FILL_DEFAULT] ?: 0
        val clampCount = (actionCounts[RecoveryAction.CLAMP_LOWER] ?: 0) +
            (actionCounts[RecoveryAction.CLAMP_UPPER] ?: 0)

        return Summary(
            total = results.size,
            recovered = recovered,
            normal = normal,
            recoveryRate = recoveryRate,
            caseCounts = caseCounts,
            actionCounts = actionCounts,
            minRecoveredHeight = safeMinHeight,
            maxRecoveredHeight = safeMaxHeight,
            minRecoveredDiameter = safeMinDiameter,
            maxRecoveredDiameter = safeMaxDiameter,
            fillDefaultCount = fillDefaultCount,
            clampCount = clampCount,
            recoveredCases = recoveredCaseSet
        )
    }
}
