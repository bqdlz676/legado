package io.legado.app.core.host.wickweight

/**
 * 灯位排序聚合：运行批次、合法率、方案分布、平均综合分与平均 TopK 规模。
 * 为什么可变状态只放在 Stats：Host 无状态可重入，方案口径与分数分布单独收口，便于对账。
 */
class WickWeightStats {

    private var runs: Int = 0
    private var validRuns: Int = 0
    private var invalidRuns: Int = 0
    private var scoreSum: Double = 0.0
    private var topKSizeSum: Int = 0
    private var itemCount: Int = 0
    private val schemeTally: MutableMap<WeightScheme, Int> = mutableMapOf()

    /** 记录一次排序结果；非法运行只进非法计数，不参与分数均值。 */
    fun record(result: WickWeightResult) {
        runs += 1
        if (result.isValid) {
            validRuns += 1
            schemeTally[result.scheme] = (schemeTally[result.scheme] ?: 0) + 1
            scoreSum += result.items.sumOf { it.score }
            topKSizeSum += result.topK.size
            itemCount += result.items.size
        } else {
            invalidRuns += 1
        }
    }

    /** 指定方案被使用的批次：供测试断言两套权重都被走到。 */
    fun schemeCount(scheme: WeightScheme): Int = schemeTally[scheme] ?: 0

    /** 非法运行批次：与合法批次互补，供失败占比断言。 */
    fun invalidCount(): Int = invalidRuns

    /** 平均综合分：按全部条目分数求均值；无合法条目返回 NaN。 */
    fun averageScore(): Double = if (itemCount == 0) Double.NaN else scoreSum / itemCount

    /** 平均 TopK 规模：按合法批次求均值；无合法批次返回 0。 */
    fun averageTopKSize(): Double =
        if (validRuns == 0) 0.0 else topKSizeSum.toDouble() / validRuns

    /** 方案使用批次按标签导出：List<方案标签, 批次>，供文案层消费。 */
    fun schemeUsageList(): List<Pair<String, Int>> =
        schemeTally.entries.map { it.key.label to it.value }

    /** TopK 条目累计总数：供清单规模统计复用。 */
    fun topKTotal(): Int = topKSizeSum

    /** 合法运行批次：= validRuns，供干净占比断言。 */
    fun cleanCount(): Int = validRuns

    /** 聚合是否为空：初始态判读，供空态测试与懒加载判断。 */
    fun isEmpty(): Boolean = runs == 0

    /** 合法条目总数：= itemCount，供清单规模对照。 */
    fun totalItems(): Int = itemCount

    /** 非法运行率：= 1 - 合法率，供失败占比展示；空聚合返回 0。 */
    fun invalidRate(): Double = if (runs == 0) 0.0 else invalidRuns.toDouble() / runs

    /** 照度优先方案批次：供主灯位策略占比断言。 */
    fun illumFirstCount(): Int = schemeCount(WeightScheme.ILLUM_FIRST)

    /** 损耗优先方案批次：供辅助灯位策略占比断言。 */
    fun lossFirstCount(): Int = schemeCount(WeightScheme.LOSS_FIRST)

    /** 平均条目规模：合法批次每批灯位数均值；无合法批次返回 0。 */
    fun averageItemCount(): Double =
        if (validRuns == 0) 0.0 else itemCount.toDouble() / validRuns

    /** 非法批次计数：= invalidRuns，供失败批次明细对照。 */
    fun invalidRunsCount(): Int = invalidRuns

    /** 运行批次总数：= runs，供批次规模对照与空态判读。 */
    fun totalRuns(): Int = runs

    /** 合法条目数对照：= itemCount，供清单规模与合法批次交叉核对。 */
    fun itemTotal(): Int = itemCount

    /** 快照：导出只读数据类；空聚合时均值为 NaN、方案表为空。 */
    fun snapshot(): Snapshot = Snapshot(
        runs = runs,
        validRuns = validRuns,
        invalidRuns = invalidRuns,
        schemeDistribution = schemeTally.toMap(),
        averageScore = averageScore(),
        averageTopKSize = averageTopKSize(),
        itemCount = itemCount,
        validRate = if (runs == 0) 0.0 else validRuns.toDouble() / runs
    )

    /** 聚合快照：方案分布用 Map 拷贝，外部改不回内部表。 */
    data class Snapshot(
        val runs: Int,
        val validRuns: Int,
        val invalidRuns: Int,
        val schemeDistribution: Map<WeightScheme, Int>,
        val averageScore: Double,
        val averageTopKSize: Double,
        val itemCount: Int,
        val validRate: Double
    ) {
        companion object {
            /** 空聚合：供初始态与测试占位，计数全零、分布空表，不抛空指针。 */
            val Empty: Snapshot = Snapshot(
                runs = 0,
                validRuns = 0,
                invalidRuns = 0,
                schemeDistribution = emptyMap(),
                averageScore = Double.NaN,
                averageTopKSize = 0.0,
                itemCount = 0,
                validRate = 0.0
            )
        }
    }
}
