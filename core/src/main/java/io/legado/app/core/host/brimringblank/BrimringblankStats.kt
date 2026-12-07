package io.legado.app.core.host.brimringblank

/**
 * 兜底结果汇总 Stats：按六类兜底码计数，并给出安全笠径均值。
 * 空集合时计数归零、均值退回 0.0；统计只读产物字段，不再次折算。
 */

/** 汇总产物：兜底总数、各类计数、安全笠径均值、被兜底比率。 */
data class BlankStatsResult(
    val total: Int,
    val countEmpty: Int,
    val countZeroDiameter: Int,
    val countNegativeRibs: Int,
    val countAllNan: Int,
    val countOversized: Int,
    val countUndersized: Int,
    val averageSafeDiameter: Double
)

class BrimringblankStats {

    /** 归集：按 fallbackCode 累加，六类之外的码不计数。 */
    fun summarize(outcomes: List<BlankOutcome>): BlankStatsResult {
        var cEmpty = 0
        var cZero = 0
        var cNeg = 0
        var cNan = 0
        var cOver = 0
        var cUnder = 0

        for (o in outcomes) {
            when (o.fallbackCode) {
                BlankLimits.CODE_EMPTY -> cEmpty += 1
                BlankLimits.CODE_ZERO_DIAMETER -> cZero += 1
                BlankLimits.CODE_NEGATIVE_RIBS -> cNeg += 1
                BlankLimits.CODE_ALL_NAN -> cNan += 1
                BlankLimits.CODE_OVERSIZED -> cOver += 1
                BlankLimits.CODE_UNDERSIZED -> cUnder += 1
            }
        }

        val averageDiameter = if (outcomes.isEmpty()) {
            0.0
        } else {
            outcomes.map { it.safeDiameter }.sum() / outcomes.size
        }

        return BlankStatsResult(
            total = outcomes.size,
            countEmpty = cEmpty,
            countZeroDiameter = cZero,
            countNegativeRibs = cNeg,
            countAllNan = cNan,
            countOversized = cOver,
            countUndersized = cUnder,
            averageSafeDiameter = averageDiameter
        )
    }

    /** 全部兜底是否都已落定：产物 handled 必须全为 true，供验收闸核对。 */
    fun allHandled(outcomes: List<BlankOutcome>): Boolean {
        return outcomes.all { it.handled }
    }

    /** 安全骨数均值：空列表退回 0，供看兜底后骨架疏密的总体水平。 */
    fun averageSafeRibs(outcomes: List<BlankOutcome>): Int {
        if (outcomes.isEmpty()) {
            return 0
        }
        return outcomes.map { it.safeRibs }.sum() / outcomes.size
    }

    /** 回中性默认的样本数（空笠面 + 全 NaN）：与压边界兜底分开统计。 */
    fun defaultBackedCount(outcomes: List<BlankOutcome>): Int {
        return outcomes.count {
            it.fallbackCode == BlankLimits.CODE_EMPTY || it.fallbackCode == BlankLimits.CODE_ALL_NAN
        }
    }

    /** 安全笠径最小值：空列表退回 0.0，供检查兜底后没有出现过小笠面。 */
    fun minSafeDiameter(outcomes: List<BlankOutcome>): Double {
        return outcomes.minOfOrNull { it.safeDiameter } ?: 0.0
    }

    /** 安全骨数最大值：空列表退回 0，供检查兜底后骨架没有超密。 */
    fun maxSafeRibs(outcomes: List<BlankOutcome>): Int {
        return outcomes.maxOfOrNull { it.safeRibs } ?: 0
    }

    /** 出现过的兜底码种类数：供验收确认一批输入覆盖到了哪几类兜底。 */
    fun distinctFallbackCodes(outcomes: List<BlankOutcome>): Int {
        return outcomes.map { it.fallbackCode }.distinct().size
    }

    /** 回默认样本占比：空列表退回 0.0，供评估兜底口径偏保守还是偏钳制。 */
    fun defaultBackedRatio(outcomes: List<BlankOutcome>): Double {
        if (outcomes.isEmpty()) {
            return 0.0
        }
        return defaultBackedCount(outcomes).toDouble() / outcomes.size
    }

    /** 被钳制到上限的样本数：质检用，区分"回默认"与"压边界"两类兜底。 */
    fun clampedToMax(outcomes: List<BlankOutcome>): Int {
        return outcomes.count { it.safeDiameter == BlankLimits.DIAMETER_MAX }
    }
}
