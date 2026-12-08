package io.legado.app.core.host.lodestoneblank

/**
 * 兜底结果统计：累计提交、兜底件与正常件计数、各情形分布、兜底占比。
 *
 * 口径：正常件与兜底件都计入提交总数；情形分布按情形标识累计。
 */
class LodestoneBlankStats {

    private var submissions: Int = 0
    private var fallbackCount: Int = 0
    private var normalCount: Int = 0
    private val caseCount: MutableMap<String, Int> = mutableMapOf()

    /** 记录一次兜底识别结果。
     *  为什么正常件也计 submissions：兜底率是流程健壮性指标，
     *  分母必须含全部提交；异常件单独累计到兜底计数。 */
    fun record(result: LodestoneBlankFallback) {
        submissions += 1
        caseCount[result.case.key] = (caseCount[result.case.key] ?: 0) + 1
        if (result.handled) {
            fallbackCount += 1
        } else {
            normalCount += 1
        }
    }

    /** 批量记录：逐条委托 [record]。 */
    fun recordAll(results: List<LodestoneBlankFallback>) {
        results.forEach { record(it) }
    }

    /** 兜底占比：兜底件 / 全部提交；空账回落 0.0。 */
    fun fallbackRate(): Double {
        if (submissions == 0) return 0.0
        return fallbackCount.toDouble() / submissions.toDouble()
    }

    /** 兜底件总数。 */
    fun fallbackTotal(): Int = fallbackCount

    /** 正常件总数。 */
    fun normalTotal(): Int = normalCount

    /** 指定情形的条数；未出现回落 0。 */
    fun countOfCase(case: LodestoneBlankCase): Int {
        return caseCount[case.key] ?: 0
    }

    /** 情形分布不可变快照。 */
    fun caseDistribution(): Map<String, Int> = caseCount.toMap()

    /** 导出只读快照。 */
    fun snapshot(): LodestoneBlankStatsSnapshot {
        return LodestoneBlankStatsSnapshot(
            submissions = submissions,
            fallbackCount = fallbackCount,
            normalCount = normalCount,
            fallbackRate = fallbackRate(),
            caseDistribution = caseCount.toMap()
        )
    }

    /** 清空累计：复位全部计数与分布表。 */
    fun reset() {
        submissions = 0
        fallbackCount = 0
        normalCount = 0
        caseCount.clear()
    }

    /** 合并另一统计：计数相加，情形分布按标识累加。 */
    fun merge(other: LodestoneBlankStats) {
        submissions += other.submissions
        fallbackCount += other.fallbackCount
        normalCount += other.normalCount
        other.caseCount.forEach { (key, c) ->
            caseCount[key] = (caseCount[key] ?: 0) + c
        }
    }
}

/** 统计只读快照：字段全部为 val。 */
data class LodestoneBlankStatsSnapshot(
    val submissions: Int,
    val fallbackCount: Int,
    val normalCount: Int,
    val fallbackRate: Double,
    val caseDistribution: Map<String, Int>
) {
    companion object {
        /** 空账快照：字段全零，分布表为空。 */
        val Empty: LodestoneBlankStatsSnapshot = LodestoneBlankStatsSnapshot(
            submissions = 0,
            fallbackCount = 0,
            normalCount = 0,
            fallbackRate = 0.0,
            caseDistribution = emptyMap()
        )
    }

    /** 是否空账。 */
    fun isEmpty(): Boolean = submissions == 0

    /** 出现最多的情形标识；空账回落空串。 */
    fun dominantCase(): String {
        if (caseDistribution.isEmpty()) return ""
        return caseDistribution.entries.maxByOrNull { it.value }?.key ?: ""
    }
}
