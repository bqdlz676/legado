package io.legado.app.core.host.bonecarveform

/**
 * 坯料形制汇总 Stats。
 * 只消费 Host 产出的结果对象，不重新计算派生量；空批次返回零值快照，不抛异常。
 */
class BonecarveFormStats {

    /**
     * 汇总一批形制结果。
     * 为什么成器率极值只在有效项上取：非法项成器率被强制回零，混入会把最低成器率压成假零。
     */
    fun summarize(results: List<BonecarveFormResult>): BonecarveFormSummary {
        return summarizeWithInputs(results, emptyList())
    }

    /**
     * 带原始输入的汇总：壁厚配比需要从输入取，结果对象不回存三件尺寸。
     * 适用条件：调用方手上留有 Input 列表；只有结果时走 [summarize]，配比记零。
     */
    fun summarizeWithInputs(
        results: List<BonecarveFormResult>,
        inputs: List<BonecarveFormInput>
    ): BonecarveFormSummary {
        val total = results.size
        val valid = results.filter { it.isValid }
        val invalidCount = total - valid.size

        val totalArea = valid.sumOf { it.faceArea }
        val totalRemovable = valid.sumOf { it.removableVolume }
        val avgYield = if (valid.isEmpty()) 0.0 else valid.map { it.yieldRateClamped }.average()
        val minYield = if (valid.isEmpty()) 0.0 else valid.minOf { it.yieldRateClamped }
        val maxYield = if (valid.isEmpty()) 0.0 else valid.maxOf { it.yieldRateClamped }

        val host = BonecarveFormHost()
        val paired = valid.zip(inputs)
        val avgWallRatio = if (paired.isEmpty()) 0.0 else paired.map { host.wallRatio(it.second) }.average()

        return BonecarveFormSummary(
            total = total,
            validCount = valid.size,
            invalidCount = invalidCount,
            totalArea = totalArea,
            totalRemovable = totalRemovable,
            avgYield = avgYield,
            minYield = minYield,
            maxYield = maxYield,
            avgWallRatio = avgWallRatio
        )
    }

    /**
     * 成器率分桶：把有效坯料按低/中/高三档归档，供工艺台账看坯料利用率分布。
     * 桶界写死：[0,0.3) 低，[0.3,0.6) 中，[0.6,1.0] 高；边界归高档，理由与刻深边界口径一致。
     */
    fun yieldBuckets(results: List<BonecarveFormResult>): Map<String, Int> {
        val low = mutableListOf<BonecarveFormResult>()
        val mid = mutableListOf<BonecarveFormResult>()
        val high = mutableListOf<BonecarveFormResult>()
        results.filter { it.isValid }.forEach { r ->
            val y = r.yieldRateClamped
            when {
                y < BonecarveYieldBucket.MID.lower -> low.add(r)
                y < BonecarveYieldBucket.HIGH.lower -> mid.add(r)
                else -> high.add(r)
            }
        }
        return mapOf(
            BonecarveYieldBucket.LOW.label to low.size,
            BonecarveYieldBucket.MID.label to mid.size,
            BonecarveYieldBucket.HIGH.label to high.size
        )
    }

    /** 按错误码分组计数：定位是录入问题多还是原料超限多，便于回查数据源。 */
    fun countByStatus(results: List<BonecarveFormResult>): Map<BonecarveFormCode, Int> {
        val counter = HashMap<BonecarveFormCode, Int>()
        results.forEach { r ->
            counter[r.status] = (counter[r.status] ?: 0) + 1
        }
        return counter
    }

    /** 有效坯料的可去料量合计：估算一批料能下多少刻工活。 */
    fun totalRemovableVolume(results: List<BonecarveFormResult>): Double {
        return results.filter { it.isValid }.sumOf { it.removableVolume }
    }

    /** 有效率：有效项 / 全部项；空批次记零，避免除零。 */
    fun validRatio(results: List<BonecarveFormResult>): Double {
        if (results.isEmpty()) {
            return 0.0
        }
        return results.count { it.isValid }.toDouble() / results.size
    }

    /** 取出成器率最高的有效件下标；空批次回 -1，由调用方判负。 */
    fun bestYieldIndex(results: List<BonecarveFormResult>): Int {
        var bestIndex = -1
        var bestYield = Double.NEGATIVE_INFINITY
        results.forEachIndexed { index, r ->
            if (r.isValid && r.yieldRateClamped > bestYield) {
                bestYield = r.yieldRateClamped
                bestIndex = index
            }
        }
        return bestIndex
    }

    /** 成器率最低的有效件下标：定位最费料的坯料，优先安排省工刻法。 */
    fun worstYieldIndex(results: List<BonecarveFormResult>): Int {
        var worstIndex = -1
        var worstYield = Double.POSITIVE_INFINITY
        results.forEachIndexed { index, r ->
            if (r.isValid && r.yieldRateClamped < worstYield) {
                worstYield = r.yieldRateClamped
                worstIndex = index
            }
        }
        return worstIndex
    }

    /** 刻面面积分桶：小面 / 中面 / 大面，按批内有效面积的三分位粗分，空批次全零。 */
    fun areaBuckets(results: List<BonecarveFormResult>): Map<String, Int> {
        val valid = results.filter { it.isValid }
        if (valid.isEmpty()) {
            return mapOf("small" to 0, "mid" to 0, "large" to 0)
        }
        val maxArea = valid.maxOf { it.faceArea }
        val small = valid.count { it.faceArea < maxArea / 3.0 }
        val large = valid.count { it.faceArea > maxArea * 2.0 / 3.0 }
        val mid = valid.size - small - large
        return mapOf("small" to small, "mid" to mid, "large" to large)
    }

    /** 平均去料率：1 − 平均成器率，反映这批料大概要剔掉多少余量。 */
    fun avgWasteRate(results: List<BonecarveFormResult>): Double {
        val valid = results.filter { it.isValid }
        if (valid.isEmpty()) {
            return 0.0
        }
        return valid.map { it.wasteRate }.average()
    }
}
