package io.legado.app.core.host.stockpilestep

/**
 * 水位阶汇总 Stats：统计各阶样本数、缺粮/超仓计数、平均水位比与主导阶，纯函数。
 * 为什么只统计 isValid 的结果：非法样本没有落阶，混进计数会污染阶别分布。
 * 适用条件：输入为 Host 判定结果列表；空列表返回零值汇总，不抛异常。
 */
data class StepStats(
    val totalCount: Int,
    val validCount: Int,
    val countsByLevel: Map<StepLevel, Int>,
    val understockedCount: Int,
    val highWaterCount: Int,
    val overflowedCount: Int,
    val avgRatio: Double,
    val maxRatio: Double,
    val dominantLevel: StepLevel?
)

class StockpilestepStats {

    /**
     * 汇总一批落阶结果：逐阶计数；空+薄计为缺粮，溢计为超仓；
     * 水位比在合法样本上取算术平均并记最大值，主导阶取样本最多者。
     */
    fun summarize(results: List<StepResult>): StepStats {
        if (results.isEmpty()) {
            return emptyStats()
        }
        val counts = mutableMapOf<StepLevel, Int>()
        var valid = 0
        var ratioSum = 0.0
        var maxRatio = 0.0
        var understocked = 0
        var highWater = 0
        var overflowed = 0
        for (r in results) {
            if (!r.isValid) continue
            valid += 1
            ratioSum += r.ratio
            if (r.ratio > maxRatio) maxRatio = r.ratio
            counts[r.level] = (counts[r.level] ?: 0) + 1
            when (r.level) {
                StepLevel.EMPTY, StepLevel.THIN -> understocked += 1
                StepLevel.FULL -> highWater += 1
                StepLevel.OVERFLOW -> {
                    highWater += 1
                    overflowed += 1
                }
                StepLevel.NORMAL -> {}
            }
        }
        if (valid == 0) {
            return emptyStats()
        }
        val dominant = dominantOf(counts)
        return StepStats(
            totalCount = results.size,
            validCount = valid,
            countsByLevel = counts,
            understockedCount = understocked,
            highWaterCount = highWater,
            overflowedCount = overflowed,
            avgRatio = ratioSum / valid,
            maxRatio = maxRatio,
            dominantLevel = dominant
        )
    }

    /** 主导阶：遍历枚举顺序取计数最大者，并列时靠前的阶胜出，口径确定可复现。 */
    private fun dominantOf(counts: Map<StepLevel, Int>): StepLevel? {
        var best: StepLevel? = null
        var bestCount = -1
        for (level in StepCatalog.all()) {
            val c = counts[level] ?: 0
            if (c > bestCount) {
                bestCount = c
                best = level
            }
        }
        return best
    }

    /** 空态汇总：全零、无主导阶；调用方可据此判断是否有有效落阶。 */
    private fun emptyStats(): StepStats {
        return StepStats(
            totalCount = 0,
            validCount = 0,
            countsByLevel = emptyMap(),
            understockedCount = 0,
            highWaterCount = 0,
            overflowedCount = 0,
            avgRatio = 0.0,
            maxRatio = 0.0,
            dominantLevel = null
        )
    }
}
