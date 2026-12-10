package io.legado.app.core.host.towerblank

/**
 * 退化场景批次汇总快照。
 * 为什么单列兜底计数：空态与退化是本模块的主口径，兜底占比直接反映输入质量，
 * 正常样本与兜底样本分开统计才看得出退化是否集中在某一类。
 */
data class TowerBlankStatsSnapshot(
    val total: Int,
    val handledCount: Int,
    val fallbackCount: Int,
    val fallbackRate: Double,
    val avgSafeLength: Double,
    val avgSafeTurns: Double,
    val normalCount: Int,
    val fallbackCategoryCount: Int,
    val byCategory: Map<BlankCategory, Int>,
    val crashFree: Boolean
)

/**
 * 退化输入统计宿主。
 * 口径：七类固定出齐计数，兜底样本指非 NORMAL 的全部类别；空批次各计数归零。
 */
object TowerBlankStats {

    /** 按类别计数：七类固定出齐，缺类记 0，落榜列序稳定。 */
    fun countCategory(outcomes: List<BlankOutcome>): Map<BlankCategory, Int> {
        return BlankCategory.values().associateWith { category ->
            outcomes.count { it.category == category }
        }
    }

    /** 兜底样本数：类别非 NORMAL 即视为走了兜底路径。 */
    fun fallbackCount(outcomes: List<BlankOutcome>): Int =
        outcomes.count { it.category != BlankCategory.NORMAL }

    /** 兜底占比；空批次返回 0.0。 */
    fun fallbackRate(outcomes: List<BlankOutcome>): Double {
        if (outcomes.isEmpty()) return 0.0
        return fallbackCount(outcomes).toDouble() / outcomes.size
    }

    /** 安全总长均值：退化样本长度已归零，均值天然不会被 NaN 污染。 */
    fun avgSafeLength(outcomes: List<BlankOutcome>): Double {
        if (outcomes.isEmpty()) return 0.0
        return outcomes.sumOf { it.safeLength } / outcomes.size
    }

    /** 各类别中点数最大值：用于复核超量与极短样本的原始规模。 */
    fun maxPointCount(outcomes: List<BlankOutcome>): Int {
        if (outcomes.isEmpty()) return 0
        return outcomes.maxOf { it.pointCount }
    }

    /** 正常样本数：类别为 NORMAL 的条数。 */
    fun normalCount(outcomes: List<BlankOutcome>): Int =
        outcomes.count { it.category == BlankCategory.NORMAL }

    /** 各类别占比：七类固定出齐，空批次全零。 */
    fun categoryRate(outcomes: List<BlankOutcome>): Map<BlankCategory, Double> {
        if (outcomes.isEmpty()) {
            return BlankCategory.values().associateWith { 0.0 }
        }
        return BlankCategory.values().associateWith { category ->
            outcomes.count { it.category == category }.toDouble() / outcomes.size
        }
    }

    /** 安全转折数均值：退化样本转折数已归零，均值不会被异常值抬高。 */
    fun avgSafeTurns(outcomes: List<BlankOutcome>): Double {
        if (outcomes.isEmpty()) return 0.0
        return outcomes.sumOf { it.safeTurns.toDouble() } / outcomes.size
    }

    /** 出现过的兜底类别去重列表：按枚举顺序排列，供排查退化集中在哪一档。 */
    fun fallbackCategories(outcomes: List<BlankOutcome>): List<BlankCategory> {
        return BlankCategory.values().filter { category ->
            outcomes.any { it.category == category && TowerBlankHost.isDegenerate(category) }
        }
    }

    /** 正常样本占比；空批次返回 0.0。 */
    fun normalRate(outcomes: List<BlankOutcome>): Double {
        if (outcomes.isEmpty()) return 0.0
        return normalCount(outcomes).toDouble() / outcomes.size
    }

    /** 最大安全总长；空批次返回 0.0。 */
    fun maxSafeLength(outcomes: List<BlankOutcome>): Double {
        if (outcomes.isEmpty()) return 0.0
        return outcomes.maxOf { it.safeLength }
    }

    /** 平均安全围合度；退化样本围合已归零，均值不被污染。 */
    fun avgClosure(outcomes: List<BlankOutcome>): Double {
        if (outcomes.isEmpty()) return 0.0
        return outcomes.sumOf { it.closure } / outcomes.size
    }

    /** 出现类别汉文串：顿号连接去重类别，供落榜一眼看全退化构成。 */
    fun categoriesText(outcomes: List<BlankOutcome>): String {
        val labels = outcomes.map { it.category }.distinct()
        return labels.joinToString("、") { TowerBlankHost.categoryLabel(it) }
    }

    /** 零长重合样本数：全部点重合的退化档。 */
    fun zeroLengthCount(outcomes: List<BlankOutcome>): Int =
        outcomes.count { it.category == BlankCategory.ZERO_LENGTH }

    /** NaN 样本数：含全部与部分 NaN 的退化档。 */
    fun nanCount(outcomes: List<BlankOutcome>): Int =
        outcomes.count { it.category == BlankCategory.ALL_NAN }

    /** 空折线样本数：无任何墙段的退化档。 */
    fun emptyCount(outcomes: List<BlankOutcome>): Int =
        outcomes.count { it.category == BlankCategory.EMPTY }

    /** 单点样本数：构不成线段的退化档。 */
    fun singleCount(outcomes: List<BlankOutcome>): Int =
        outcomes.count { it.category == BlankCategory.SINGLE }

    /** 极多段样本数：超过段数上限的退化档。 */
    fun overflowCount(outcomes: List<BlankOutcome>): Int =
        outcomes.count { it.category == BlankCategory.OVERFLOW }

    /** 极短样本数：总长低于短折线阈值的退化档。 */
    fun tooShortCount(outcomes: List<BlankOutcome>): Int =
        outcomes.count { it.category == BlankCategory.TOO_SHORT }

    /**
     * 批次汇总主入口。
     * crashFree 恒为 true：宿主层契约是任何输入都返确定对象，不抛异常、不返 null。
     */
    fun summarize(outcomes: List<BlankOutcome>): TowerBlankStatsSnapshot {
        val fallback = fallbackCount(outcomes)
        return TowerBlankStatsSnapshot(
            total = outcomes.size,
            handledCount = outcomes.size,
            fallbackCount = fallback,
            fallbackRate = fallbackRate(outcomes),
            avgSafeLength = avgSafeLength(outcomes),
            avgSafeTurns = avgSafeTurns(outcomes),
            normalCount = normalCount(outcomes),
            fallbackCategoryCount = fallbackCategories(outcomes).size,
            byCategory = countCategory(outcomes),
            crashFree = true
        )
    }
}
