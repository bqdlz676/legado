package io.legado.app.core.host.dingstep

/**
 * dingstep 等级汇总宿主：分阶计数、平均 rank 与踩界次数聚合。
 * 适用条件：输入为 DingstepHost 产出的 StepResult 列表，允许混入非法落阶。
 * 聚合口径：非法结果只计入 invalid，不参与平均 rank，避免错误分值拉低等级概览。
 */
class DingstepStats {

    /** 汇总入口：一趟遍历完成分桶、rank 累加与踩界计数，顺序结果可复现。 */
    fun tally(results: List<StepResult>): StepStats {
        val byTier = mutableMapOf<StepTier, Int>()
        var valid = 0
        var invalid = 0
        var rankSum = 0.0
        var boundaryHits = 0
        for (result in results) {
            val bucket = byTier[result.tier] ?: 0
            byTier[result.tier] = bucket + 1
            if (result.error == StepError.OK) {
                valid += 1
                rankSum += result.tier.rank.toDouble()
                if (result.onBoundary) {
                    boundaryHits += 1
                }
            } else {
                invalid += 1
            }
        }
        val avgRank = if (valid > 0) rankSum / valid else 0.0
        return StepStats(
            total = results.size,
            valid = valid,
            invalid = invalid,
            byTier = byTier.toMap(),
            avgRank = avgRank,
            boundaryHits = boundaryHits
        )
    }

    /** 单阶计数：供图谱按等级下钻，未出现的阶返回零而不是缺键。 */
    fun countByTier(results: List<StepResult>, target: StepTier): Int {
        var count = 0
        for (result in results) {
            if (result.tier == target) {
                count += 1
            }
        }
        return count
    }

    /** 踩界占比：空列表返回零；占比只作复核展示，不回写落阶判定。 */
    fun boundaryRatio(results: List<StepResult>): Double {
        if (results.isEmpty()) {
            return 0.0
        }
        var hits = 0
        for (result in results) {
            if (result.onBoundary) {
                hits += 1
            }
        }
        return hits.toDouble() / results.size
    }

    /** 阶位排列顺序：按 rank 升序固定，保证多次汇总的图谱顺序一致。 */
    fun orderedTiers(): List<StepTier> {
        return StepTier.values().toList()
    }

    /** 阶位占比：每阶计数占有效落阶比例，空概览返回空表。 */
    fun tierFractions(results: List<StepResult>): Map<StepTier, Double> {
        val total = results.count { it.error == StepError.OK }
        val out = mutableMapOf<StepTier, Double>()
        if (total == 0) {
            return out
        }
        for (entry in tally(results).byTier) {
            out[entry.key] = entry.value.toDouble() / total
        }
        return out
    }

    /** 最高阶位：空列表返回庶阶，保证榜单表头总有阶位。 */
    fun highestTier(results: List<StepResult>): StepTier {
        val valid = results.filter { it.error == StepError.OK }
        if (valid.isEmpty()) {
            return StepTier.COMMONER
        }
        return valid.maxByOrNull { it.tier.rank }?.tier ?: StepTier.COMMONER
    }

    /** 非法落阶占比：供质量概览查看录入异常比例，空列表返回零。 */
    fun invalidRatio(results: List<StepResult>): Double {
        if (results.isEmpty()) {
            return 0.0
        }
        val invalid = results.count { it.error != StepError.OK }
        return invalid.toDouble() / results.size
    }

    /** 近界样本数：统计距阶界不足阈值的有效落阶，供礼制复核抽样。 */
    fun nearBoundaryCount(results: List<StepResult>): Int {
        var count = 0
        for (result in results) {
            if (result.error == StepError.OK && DingstepHost().nearBoundary(result)) {
                count += 1
            }
        }
        return count
    }
}
