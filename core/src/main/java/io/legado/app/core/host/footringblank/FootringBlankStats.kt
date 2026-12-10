package io.legado.app.core.host.footringblank

/**
 * 六种兜底批量汇总（footringblank）。
 * 统计兜底占比与各原因标签条数，便于看整批坏样集中在哪一类。
 */

/** 批量汇总结果。counts 按原因标签计数，未命中的标签不出现键。 */
data class FootringBlankStats(
    val total: Int,
    val normal: Int,
    val fallback: Int,
    val fallbackRate: Double,
    val counts: Map<BlankReason, Int>
)

/** 汇总计算器：纯函数，同批输入重复汇总结果一致。 */
object FootringBlankStatsKeeper {

    /** 汇总兜底出参；正常样与兜底样分开计数，占比按总量除得。 */
    fun summarize(outcomes: List<FootringBlankOutcome>): FootringBlankStats {
        val total = outcomes.size
        val normal = outcomes.count { !it.isFallback }
        val fallback = total - normal
        val counts = outcomes.groupingBy { it.reason }.eachCount()
        val fallbackRate = if (total == 0) 0.0 else fallback.toDouble() / total
        return FootringBlankStats(
            total = total,
            normal = normal,
            fallback = fallback,
            fallbackRate = fallbackRate,
            counts = counts
        )
    }

    /** 直接对输入批次汇总。 */
    fun summarizeInputs(inputs: List<FootringBlankInput>): FootringBlankStats =
        summarize(FootringBlankHost.guardAll(inputs))

    /** 指定原因标签的条数；标签未出现返回 0，不抛异常。 */
    fun countReason(stats: FootringBlankStats, reason: BlankReason): Int =
        stats.counts[reason] ?: 0

    /** 可修复软兜底条数：夹值后可继续走流程。 */
    fun recoverableCount(outcomes: List<FootringBlankOutcome>): Int =
        outcomes.count { it.recoverable }

    /** 硬兜底条数：需重新采集坯体尺寸。 */
    fun hardFallbackCount(outcomes: List<FootringBlankOutcome>): Int =
        outcomes.count { FootringBlankHost.isHardFallback(it) }

    /** 出现次数最多的原因标签；全空返回 null。 */
    fun mostFrequentReason(outcomes: List<FootringBlankOutcome>): BlankReason? {
        if (outcomes.isEmpty()) return null
        return outcomes.groupingBy { it.reason }.eachCount()
            .maxByOrNull { it.value }?.key
    }

    /** 各原因标签拼成一行，供汇总报告展示。 */
    fun reasonsJoined(outcomes: List<FootringBlankOutcome>): String =
        outcomes.map { it.reason.label }.distinct().joinToString("、")

    /** 健康率：正常样占总量比例；空集返回 0。 */
    fun healthyRate(stats: FootringBlankStats): Double =
        if (stats.total == 0) 0.0 else stats.normal.toDouble() / stats.total

    /** 软兜底占兜底总量比例；无兜底返回 0。 */
    fun softFallbackRate(outcomes: List<FootringBlankOutcome>): Double {
        if (outcomes.isEmpty()) return 0.0
        val soft = outcomes.count { !FootringBlankHost.isHardFallback(it) }
        return soft.toDouble() / outcomes.size
    }

    /** 兜底出参是否全部有限可继续；逐条校验夹值。 */
    fun allDimensionsFinite(outcomes: List<FootringBlankOutcome>): Boolean =
        outcomes.all {
            it.clampedMouth.isFinite() && it.clampedBase.isFinite() && it.clampedHeight.isFinite()
        }

    /** 软兜底条数：不含硬兜底。 */
    fun softFallbackCount(outcomes: List<FootringBlankOutcome>): Int =
        outcomes.count { !FootringBlankHost.isHardFallback(it) }

    /** 硬兜底占总量比例；空集返回 0。 */
    fun hardFallbackRate(outcomes: List<FootringBlankOutcome>): Double {
        if (outcomes.isEmpty()) return 0.0
        return hardFallbackCount(outcomes).toDouble() / outcomes.size
    }

    /** 兜底口径夹值的平均值；空集返回 0。 */
    fun averageClampedMouth(outcomes: List<FootringBlankOutcome>): Double =
        if (outcomes.isEmpty()) 0.0 else outcomes.map { it.clampedMouth }.average()

    /** 整批是否干净：无任何兜底样。 */
    fun isBatchClean(stats: FootringBlankStats): Boolean = stats.fallback == 0

    /** 兜底率与健康率互为补数；返回健康率便于表头展示。 */
    fun healthSummary(stats: FootringBlankStats): Pair<Int, Double> =
        stats.normal to healthyRate(stats)

    /** 兜底底径夹值的平均值；空集返回 0。 */
    fun averageClampedBase(outcomes: List<FootringBlankOutcome>): Double =
        if (outcomes.isEmpty()) 0.0 else outcomes.map { it.clampedBase }.average()

    /** 兜底盆高夹值的平均值；空集返回 0。 */
    fun averageClampedHeight(outcomes: List<FootringBlankOutcome>): Double =
        if (outcomes.isEmpty()) 0.0 else outcomes.map { it.clampedHeight }.average()

    /** 指定原因的可修复性是否为软兜底。 */
    fun reasonSoft(reason: BlankReason): Boolean =
        FootringBlankHost.isRecoverable(reason)

    /** 全部兜底原因标签去重列表；空集返回空表。 */
    fun distinctReasons(outcomes: List<FootringBlankOutcome>): List<BlankReason> =
        outcomes.map { it.reason }.distinct()

    /** 正常样是否占多数；空集返回 false。 */
    fun majorityHealthy(stats: FootringBlankStats): Boolean =
        stats.total > 0 && stats.normal > stats.fallback

    /** 夹值口径最大值；空集返回 0。 */
    fun maxClampedMouth(outcomes: List<FootringBlankOutcome>): Double =
        outcomes.maxOfOrNull { it.clampedMouth } ?: 0.0

    /** 兜底原因种类数；无兜底返回 0。 */
    fun reasonKinds(outcomes: List<FootringBlankOutcome>): Int =
        distinctReasons(outcomes).size

    /** 兜底样占总量比例；与 fallbackRate 同源，便于表头单取。 */
    fun fallbackShare(stats: FootringBlankStats): Double =
        if (stats.total == 0) 0.0 else stats.fallback.toDouble() / stats.total

    /** 夹值底径最大值；空集返回 0。 */
    fun maxClampedBase(outcomes: List<FootringBlankOutcome>): Double =
        outcomes.maxOfOrNull { it.clampedBase } ?: 0.0

    /** 夹值盆高最大值；空集返回 0。 */
    fun maxClampedHeight(outcomes: List<FootringBlankOutcome>): Double =
        outcomes.maxOfOrNull { it.clampedHeight } ?: 0.0

    /** 三向夹值总平均；空集返回 0。 */
    fun averageClampedAll(outcomes: List<FootringBlankOutcome>): Double {
        if (outcomes.isEmpty()) return 0.0
        val sum = outcomes.sumOf { it.clampedMouth + it.clampedBase + it.clampedHeight }
        return sum / (outcomes.size * 3.0)
    }
}
