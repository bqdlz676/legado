package io.legado.app.core.host.cuppastep

/**
 * 铸座分阶批量汇总。
 *
 * 为什么按阶号固定出满五档：台账对比各批备料时，空档也要显式记 0，
 * 避免“缺档”被误读成“漏统计”；非法记录单列计数，不进档位均值。
 */
data class StepStats(
    /** 传入记录总数，含非法。 */
    val total: Int,
    /** 落阶成功条数。 */
    val classifiedCount: Int,
    /** 落阶非法条数。 */
    val invalidCount: Int,
    /** 各阶计数，键为阶号 1–5，空档记 0。 */
    val countByStage: Map<Int, Int>,
    /** 各阶平均直径，键为阶号；该阶无记录时不出现于映射。 */
    val avgDiameterByStage: Map<Int, Double>,
    /** 有效记录最大直径；无有效记录时为 0.0。 */
    val maxDiameter: Double,
    /** 全部有效记录平均直径；无有效记录时为 0.0。 */
    val overallAvgDiameter: Double,
    /** 件数最多的阶号；无有效记录时为 0。 */
    val mostFrequentStage: Int,
    /** 件数最少的阶号；无有效记录时为 0。 */
    val leastFrequentStage: Int,
    /** 有件落入的阶数；空档不计入。 */
    val nonEmptyStageCount: Int,
    /** 档位均衡度：众数件数 / 最少件数；全空或最少件数为零时为 1.0。 */
    val balanceRatio: Double,
    /** 非法记录按错误码分组计数，键为 StepCode 取值。 */
    val invalidByCode: Map<Int, Int>
)

/**
 * 分阶汇总器。
 * 适用条件：批量工序注记；空列表返回全零确定对象，不抛异常。
 */
class CuppastepStats {

    /**
     * 汇总一组落阶记录。
     * 计数按阶号累加；各阶直径均值只统计落入该阶的有效记录。
     */
    fun summarize(records: List<StepRecord>): StepStats {
        val valid = records.filter { it.valid }
        val invalid = records.filter { !it.valid }

        // 先把五档计数初始化为 0，保证空档显式可见。
        val countByStage = LinkedHashMap<Int, Int>()
        for (stageCode in 1..5) {
            countByStage[stageCode] = 0
        }
        for (item in valid) {
            countByStage[item.stageCode] = (countByStage[item.stageCode] ?: 0) + 1
        }

        // 各阶直径均值：先分阶求和与条数，再相除；阶内无记录则不写均值项。
        val sumByStage = LinkedHashMap<Int, Double>()
        val sizeByStage = LinkedHashMap<Int, Int>()
        for (item in valid) {
            sumByStage[item.stageCode] = (sumByStage[item.stageCode] ?: 0.0) + item.diameter
            sizeByStage[item.stageCode] = (sizeByStage[item.stageCode] ?: 0) + 1
        }
        val avgByStage = LinkedHashMap<Int, Double>()
        for ((stageCode, sum) in sumByStage) {
            val size = sizeByStage[stageCode] ?: 0
            if (size > 0) {
                avgByStage[stageCode] = sum / size
            }
        }

        val maxDiameter = if (valid.isEmpty()) 0.0 else valid.maxOf { it.diameter }
        val overallAvg = averageDiameter(valid)

        // 众数与稀 mode：在有计数的阶号里取最大 / 最小；全空时回落 0。
        var mostStage = 0
        var leastStage = 0
        if (valid.isNotEmpty()) {
            mostStage = countByStage.entries.maxByOrNull { it.value }?.key ?: 0
            leastStage = countByStage.entries.minByOrNull { it.value }?.key ?: 0
        }

        // 非法记录按错误码累加，便于按部件返工。
        val byCode = LinkedHashMap<Int, Int>()
        for (item in invalid) {
            byCode[item.code] = (byCode[item.code] ?: 0) + 1
        }

        // 空档识别：计数大于零的阶数；均衡度衡量各档件数是否悬殊。
        val nonEmpty = countByStage.values.count { it > 0 }
        val mostCount = countByStage.values.maxOrNull() ?: 0
        val leastCount = countByStage.values.minOrNull() ?: 0
        val ratio = if (leastCount > 0) mostCount.toDouble() / leastCount else 1.0

        return StepStats(
            total = records.size,
            classifiedCount = valid.size,
            invalidCount = invalid.size,
            countByStage = countByStage,
            avgDiameterByStage = avgByStage,
            maxDiameter = maxDiameter,
            overallAvgDiameter = overallAvg,
            mostFrequentStage = mostStage,
            leastFrequentStage = leastStage,
            nonEmptyStageCount = nonEmpty,
            balanceRatio = ratio,
            invalidByCode = byCode
        )
    }

    /** 有效记录直径算术平均；空集返回 0.0，避免除零。 */
    private fun averageDiameter(valid: List<StepRecord>): Double {
        if (valid.isEmpty()) {
            return 0.0
        }
        var sum = 0.0
        for (item in valid) {
            sum += item.diameter
        }
        return sum / valid.size
    }
}
