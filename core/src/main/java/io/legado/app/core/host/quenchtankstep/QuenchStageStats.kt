package io.legado.app.core.host.quenchtankstep

/**
 * 分阶结果汇总统计。
 * 用途：一批剑坯落阶后，看各阶分布是否符合预期，高阶扎堆说明来料成分偏硬。
 */
data class StageStats(
    val totalCount: Int,
    val countsByStage: Map<QuenchStage, Int>,
    val boundaryHits: Int,
    val averageCarbonByStage: Map<QuenchStage, Double>
)

/** 汇总器：分阶计数、边界命中数、各阶平均碳含量。 */
class QuenchStageStats {

    /** 空批兜底：计数全零，映射为空，避免调用方拿到 null。 */
    fun summarize(results: List<StageResult>, samples: List<CarbonSample>): StageStats {
        if (results.isEmpty()) {
            return StageStats(
                totalCount = 0,
                countsByStage = emptyMap(),
                boundaryHits = 0,
                averageCarbonByStage = emptyMap()
            )
        }

        // 按阶计数：五阶都列出来，即使该阶为零，台账上也能看出空档。
        val counts = mutableMapOf<QuenchStage, Int>()
        enumValues<QuenchStage>().forEach { counts[it] = 0 }
        results.forEach { counts[it.stage] = (counts[it.stage] ?: 0) + 1 }

        // 边界命中数：恰落在阈值上的样本，工艺交接处最容易起争议，单独统计。
        val boundaryHits = results.count { it.side == BoundarySide.ON_BOUNDARY }

        // 各阶平均碳含量：结果与样本按下标对齐；下标错位时只取较短一侧，避免越界。
        val paired = results.zip(samples).take(minOf(results.size, samples.size))
        val avgByStage = mutableMapOf<QuenchStage, Double>()
        enumValues<QuenchStage>().forEach { stage ->
            val members = paired.filter { it.first.stage == stage }
            avgByStage[stage] = if (members.isEmpty()) {
                0.0
            } else {
                members.sumOf { it.second.carbonPct } / members.size
            }
        }

        return StageStats(
            totalCount = results.size,
            countsByStage = counts.toMap(),
            boundaryHits = boundaryHits,
            averageCarbonByStage = avgByStage.toMap()
        )
    }

    /** 某阶数量：查表缺省返回零，不抛异常。 */
    fun countOf(stage: QuenchStage, results: List<StageResult>): Int =
        results.count { it.stage == stage }

    /** 高阶占比：淬火与回火合计占比；空批记零，避免除零。 */
    fun advancedStageRatio(results: List<StageResult>): Double {
        if (results.isEmpty()) return 0.0
        val advanced = results.count {
            it.stage == QuenchStage.QUENCH || it.stage == QuenchStage.TEMPER
        }
        return advanced.toDouble() / results.size
    }

    /** 边界争议清单：返回恰在边界上的样本下标，供工艺员复核归属。 */
    fun boundaryIndices(results: List<StageResult>): List<Int> =
        results.mapIndexedNotNull { index, result ->
            if (result.side == BoundarySide.ON_BOUNDARY) index else null
        }

    /** 最大阶序分布：返回靠后的阶段，便于排产先安排高阶工序。 */
    fun furthestStage(results: List<StageResult>): QuenchStage? =
        results.maxByOrNull { it.stage.ordinalIndex() }?.stage

    /** 碳档次计数：按低/中/高碳分组，不依赖落阶结果，避免两套口径互相覆盖。 */
    fun tierCounts(samples: List<CarbonSample>, host: QuenchStageHost): Map<CarbonTier, Int> {
        val counts = mutableMapOf<CarbonTier, Int>()
        enumValues<CarbonTier>().forEach { counts[it] = 0 }
        samples.forEach {
            val tier = host.tierOf(it.carbonPct)
            counts[tier] = (counts[tier] ?: 0) + 1
        }
        return counts.toMap()
    }

    /** 低碳占比：冶炼与锻打档合计占比；空批记零。 */
    fun lowCarbonRatio(results: List<StageResult>): Double {
        if (results.isEmpty()) return 0.0
        val low = results.count {
            it.stage == QuenchStage.SMELT || it.stage == QuenchStage.FOLD_FORGE
        }
        return low.toDouble() / results.size
    }

    /** 参考工时合计：按各阶画像工时累加，用于整批排产预估。 */
    fun totalReferenceHours(results: List<StageResult>, host: QuenchStageHost): Double =
        results.sumOf { host.profileFor(it.stage).referenceHours }

    /** 阶序是否单调推进：给定结果序列，检查阶序不回退；回退处返回下标。 */
    fun regressionIndices(results: List<StageResult>): List<Int> {
        val indices = mutableListOf<Int>()
        for (i in 1 until results.size) {
            if (results[i].stage.ordinalIndex() < results[i - 1].stage.ordinalIndex()) {
                indices.add(i)
            }
        }
        return indices.toList()
    }

    /** 画像工时极差：批次内参考工时最大值减最小值；不足两件回零。 */
    fun profileHourSpread(results: List<StageResult>, host: QuenchStageHost): Double {
        if (results.size < 2) return 0.0
        val hours = results.map { host.profileFor(it.stage).referenceHours }
        val maxHour = hours.maxOrNull() ?: 0.0
        val minHour = hours.minOrNull() ?: 0.0
        return maxHour - minHour
    }
}
