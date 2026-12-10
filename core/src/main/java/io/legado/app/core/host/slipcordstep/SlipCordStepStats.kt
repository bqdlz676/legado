package io.legado.app.core.host.slipcordstep

/**
 * 编次阶批次统计宿主。
 *
 * 按五阶归集归阶成功的批次；越界单列，不计入任何等次，
 * 主等次取计数最多的一阶，平票时按枚举先后取先出现者。
 */
class SlipCordStepStats {

    /** 批次汇总：各阶计数、越界数、主等次。 */
    data class StepBatchStats(
        val total: Int,
        val validCount: Int,
        val invalidCount: Int,
        val byTier: Map<StepTier, Int>,
        val dominantTier: StepTier?,
        val dominantCount: Int,
        val slipsByTier: Map<StepTier, Long>,
        val averageSlipsPerValid: Double
    )

    /**
     * 汇总一批归阶结果。
     *
     * 适用条件：列表可为空；空批各阶计数为零，主等次为空对象，不抛异常。
     */
    fun summarize(results: List<StepResult>): StepBatchStats {
        val byTier = linkedMapOf<StepTier, Int>()
        val slipsByTier = linkedMapOf<StepTier, Long>()
        StepTier.values().forEach {
            byTier[it] = 0
            slipsByTier[it] = 0L
        }
        var invalid = 0
        var validSlips = 0L
        results.forEach { r ->
            if (r.isValid && r.tier != null) {
                byTier[r.tier] = (byTier[r.tier] ?: 0) + 1
                slipsByTier[r.tier] = (slipsByTier[r.tier] ?: 0L) + r.slipCount
                validSlips += r.slipCount
            } else {
                invalid++
            }
        }
        val dominant = byTier.entries.maxByOrNull { it.value }
        val dominantTier = if (dominant != null && dominant.value > 0) dominant.key else null
        val dominantCount = dominant?.value ?: 0
        val average = if (results.size - invalid == 0) 0.0
        else validSlips.toDouble() / (results.size - invalid)
        return StepBatchStats(
            total = results.size,
            validCount = results.size - invalid,
            invalidCount = invalid,
            byTier = byTier,
            dominantTier = dominantTier,
            dominantCount = dominantCount,
            slipsByTier = slipsByTier,
            averageSlipsPerValid = average
        )
    }

    /** 某阶数量占成形批次的比例；无成形批次记 0，避免除零。 */
    fun tierRatio(results: List<StepResult>, tier: StepTier): Double {
        val valid = results.count { it.isValid }
        if (valid == 0) return 0.0
        val inTier = results.count { it.isValid && it.tier == tier }
        return inTier.toDouble() / valid
    }

    /** 各阶占比全表：成形为零时全表记 0。 */
    fun tierRatioMap(results: List<StepResult>): Map<StepTier, Double> {
        val valid = results.count { it.isValid }
        if (valid == 0) return StepTier.values().associateWith { 0.0 }
        return StepTier.values().associateWith { tier ->
            results.count { it.isValid && it.tier == tier }.toDouble() / valid
        }
    }

    /** 越界结果按错误码归集，区分零枚、负枚、非整数与非数。 */
    fun groupByError(results: List<StepResult>): Map<Int, Int> {
        val grouped = linkedMapOf<Int, Int>()
        results.filter { !it.isValid }.forEach { r ->
            grouped[r.errorCode] = grouped.getOrDefault(r.errorCode, 0) + 1
        }
        return grouped
    }

    /** 最常见越界码：无越界返回 null。 */
    fun dominantError(results: List<StepResult>): Int? {
        return groupByError(results).maxByOrNull { it.value }?.key
    }

    /** 成形简枚数清单：供上层排序或落表，越界不计入。 */
    fun validSlipCounts(results: List<StepResult>): List<Long> {
        return results.filter { it.isValid }.map { it.slipCount }
    }

    /** 批次总枚数：只计成形；空批记 0。 */
    fun totalValidSlips(results: List<StepResult>): Long {
        return validSlipCounts(results).sum()
    }

    /** 成形结果清单：供上层进入编次流程。 */
    fun validResults(results: List<StepResult>): List<StepResult> {
        return results.filter { it.isValid }
    }

    /** 越界结果清单：供坏料回查与补录。 */
    fun invalidResults(results: List<StepResult>): List<StepResult> {
        return results.filter { !it.isValid }
    }

    /** 批次最多一枚的简数：空批记 0。 */
    fun maxSlips(results: List<StepResult>): Long {
        val counts = validSlipCounts(results)
        return if (counts.isEmpty()) 0L else counts.max()
    }

    /** 各阶计数有序表：按枚举先后陈列，空阶记 0。 */
    fun orderedTierCounts(results: List<StepResult>): List<Pair<StepTier, Int>> {
        val byTier = summarize(results).byTier
        return StepTier.values().map { it to (byTier[it] ?: 0) }
    }

    /** 错误码标签归集：码到人话，供坏料分类展示。 */
    fun errorLabelMap(results: List<StepResult>): Map<String, Int> {
        return groupByError(results).mapKeys { StepCode.labelOf(it.key) }
    }
}
