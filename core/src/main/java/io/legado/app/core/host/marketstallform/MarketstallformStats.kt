package io.legado.app.core.host.marketstallform

/**
 * 摊面批量汇总：只统计成功测算，失败条目计入计数但不参与面积均值。
 *
 * 为什么分开计：失败输入本身就是越界样本，混入均值会把单档面积带偏；
 * 汇总侧同时保留成功/失败计数，调用方可以自己判断整批数据是否可信。
 */
data class FormBatchSummary(
    /** 参与汇总的输入总条数（含失败）。 */
    val count: Int,
    /** 测算成功的条数。 */
    val okCount: Int,
    /** 测算失败的条数。 */
    val failCount: Int,
    /** 全部成功样本的档位数之和。 */
    val totalStalls: Int,
    /** 成功样本单档面积平均值（平方米），无成功样本时为 0。 */
    val avgStallArea: Double,
    /** 成功样本中单档面积最大值，无成功样本时为 0。 */
    val maxStallArea: Double,
    /** 成功样本中单档面积最小值，无成功样本时为 0。 */
    val minStallArea: Double,
    /** 通道宽达标的成功样本条数。 */
    val passableCount: Int,
    /** 达标条数占成功样本的比例（0–1），无成功样本时为 0。 */
    val passableRatio: Double
)

/** 汇总计算器：纯函数，输入列表不被修改，重复调用结果一致。 */
object MarketstallformStats {

    /** 空批占位：所有计数为 0、比例为 0，不抛异常、不返回 null。 */
    val EMPTY = FormBatchSummary(
        count = 0,
        okCount = 0,
        failCount = 0,
        totalStalls = 0,
        avgStallArea = 0.0,
        maxStallArea = 0.0,
        minStallArea = 0.0,
        passableCount = 0,
        passableRatio = 0.0
    )

    /**
     * 逐分支遍历 [results]：成功样本累计面积与档位，失败样本只计失败条数。
     * 极值在遍历时同步更新，避免二次扫描；空列表直接返回 [EMPTY]。
     */
    fun summarize(results: List<FormOutcome>): FormBatchSummary {
        if (results.isEmpty()) {
            return EMPTY
        }
        var ok = 0
        var fail = 0
        var stalls = 0
        var areaSum = 0.0
        var areaMax = 0.0
        var areaMin = Double.MAX_VALUE
        var passable = 0
        for (result in results) {
            when (result) {
                is FormOutcome.Ok -> {
                    ok += 1
                    val measure = result.measure
                    stalls += measure.stalls
                    areaSum += measure.stallArea
                    areaMax = maxOf(areaMax, measure.stallArea)
                    areaMin = minOf(areaMin, measure.stallArea)
                    if (MarketstallformHost.isPassable(measure)) {
                        passable += 1
                    }
                }
                is FormOutcome.Fail -> fail += 1
            }
        }
        if (ok == 0) {
            return EMPTY.copy(count = results.size, failCount = fail)
        }
        val minArea = if (areaMin == Double.MAX_VALUE) 0.0 else areaMin
        return FormBatchSummary(
            count = results.size,
            okCount = ok,
            failCount = fail,
            totalStalls = stalls,
            avgStallArea = areaSum / ok,
            maxStallArea = areaMax,
            minStallArea = minArea,
            passableCount = passable,
            passableRatio = passable.toDouble() / ok
        )
    }

    /** 达标率对照：供测试与上层展示统一口径，避免各处自算比例。 */
    fun passableRatio(summary: FormBatchSummary): Double =
        summary.passableRatio

    /**
     * 面积分档分布：只统计成功样本，失败样本不进桶。
     * 三个桶按 [MarketstallformHost.stallTier] 口径划分，边界归属与 Host 一致。
     */
    fun tierDistribution(results: List<FormOutcome>): StallTierCount {
        var small = 0
        var standard = 0
        var large = 0
        for (result in results) {
            if (result is FormOutcome.Ok) {
                when (MarketstallformHost.stallTier(result.measure.stallArea)) {
                    StallTier.SMALL -> small += 1
                    StallTier.STANDARD -> standard += 1
                    StallTier.LARGE -> large += 1
                }
            }
        }
        return StallTierCount(small, standard, large)
    }

    /** 体感分级分布：按通道宽分级，供判断一批摊面的穿行舒适度结构。 */
    fun crowdDistribution(results: List<FormOutcome>): CrowdLevelCount {
        var loose = 0
        var comfortable = 0
        var crowded = 0
        for (result in results) {
            if (result is FormOutcome.Ok) {
                when (MarketstallformHost.crowdLevel(result.measure)) {
                    CrowdLevel.LOOSE -> loose += 1
                    CrowdLevel.COMFORTABLE -> comfortable += 1
                    CrowdLevel.CROWDED -> crowded += 1
                }
            }
        }
        return CrowdLevelCount(loose, comfortable, crowded)
    }

    /** 成功样本平均可容人流；无成功样本返回 0，不抛异常。 */
    fun averageCapacity(results: List<FormOutcome>): Double {
        var total = 0.0
        var count = 0
        for (result in results) {
            if (result is FormOutcome.Ok) {
                total += result.measure.capacity
                count += 1
            }
        }
        return if (count == 0) 0.0 else total / count
    }

    /** 拥挤档占比：拥挤条数 / 成功条数，供快速识别通行压力集中的批次。 */
    fun crowdedRatio(results: List<FormOutcome>): Double {
        val dist = crowdDistribution(results)
        val total = dist.loose + dist.comfortable + dist.crowded
        return if (total == 0) 0.0 else dist.crowded.toDouble() / total
    }
}
