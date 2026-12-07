package io.legado.app.core.host.reflectblank

/**
 * 空态批次统计结果。
 * 六类坏输入分别计数，恢复率反映兜底覆盖程度；未恢复项单列，便于发现漏网空态。
 */
data class BlankGuardStats(
    val total: Int,
    val okCount: Int,
    val recoveredCount: Int,
    val kindCounts: Map<String, Int>,
    val actionCounts: Map<String, Int>,
    val avgSafeDiameter: Double,
    val closedLoop: Boolean,
    val recoveryRate: Double,
    val unresolvedCount: Int
)

/** 批次汇总器：纯函数聚合，不持有跨批次状态。 */
class BlankGuardStatsAggregator {

    /** 汇总入口：空列表返回零值统计，不返回 null。 */
    fun summarize(models: List<BlankGuardModel>): BlankGuardStats {
        if (models.isEmpty()) return zeroStats()
        val ok = models.filter { it.kind == BlankKind.OK }
        val recovered = models.filter { it.kind.needsRecovery() }
        // 未恢复：标记需要兜底但 safe 字段仍非有限的样例，正常应为 0。
        val unresolved = models.filter { it.needsRecoveryButUnsafe() }

        val kindCounts = models.groupBy { it.kind.label }.mapValues { it.value.size }
        val actionCounts = models.groupBy { it.action.label }.mapValues { it.value.size }
        val avgSafeDiameter = if (models.isEmpty()) 0.0 else models.map { it.safeDiameter }.average()
        val closedLoop = models.all { it.safeAllFinite() }
        val recoveryRate = if (models.isEmpty()) 0.0 else recovered.size.toDouble() / models.size

        return BlankGuardStats(
            total = models.size,
            okCount = ok.size,
            recoveredCount = recovered.size,
            kindCounts = kindCounts,
            actionCounts = actionCounts,
            avgSafeDiameter = avgSafeDiameter,
            closedLoop = closedLoop,
            recoveryRate = recoveryRate,
            unresolvedCount = unresolved.size
        )
    }

    /** 某类空态占比：按标签取计数，缺失记 0，避免上层判空。 */
    fun ratioOf(stats: BlankGuardStats, kind: BlankKind): Double {
        if (stats.total == 0) return 0.0
        val count = stats.kindCounts[kind.label] ?: 0
        return count.toDouble() / stats.total
    }

    /** 缺值恢复占比：补默认与取正样在总批次中的比例，反映输入缺值的普遍程度。 */
    fun fillRecoveryRatio(stats: BlankGuardStats): Double {
        if (stats.total == 0) return 0.0
        val fill = stats.actionCounts[RecoveryAction.FILL_DEFAULT.label] ?: 0
        val positive = stats.actionCounts[RecoveryAction.POSITIVE_DEFAULT.label] ?: 0
        return (fill + positive).toDouble() / stats.total
    }

    /** 闭环结论：closedLoop 为真且未恢复项为 0，才判定兜底全部闭环。 */
    fun isFullyClosed(stats: BlankGuardStats): Boolean {
        return stats.closedLoop && stats.unresolvedCount == 0
    }

    /** 零值统计：计数清零、分布空表、恢复率 0。 */
    private fun zeroStats(): BlankGuardStats {
        return BlankGuardStats(
            total = 0,
            okCount = 0,
            recoveredCount = 0,
            kindCounts = emptyMap(),
            actionCounts = emptyMap(),
            avgSafeDiameter = 0.0,
            closedLoop = true,
            recoveryRate = 0.0,
            unresolvedCount = 0
        )
    }

    /** 扩展判定：需要恢复但 safe 仍非有限，视为兜底未闭环。 */
    private fun BlankGuardModel.needsRecoveryButUnsafe(): Boolean {
        return kind.needsRecovery() && !safeAllFinite()
    }
}
