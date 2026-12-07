package io.legado.app.core.host.incisecraftstep

/**
 * 刻纹分阶汇总 Stats。
 * 只消费 Host 结果，空批次返回零值快照，不抛异常。
 */
class IncisecraftStepStats {

    /**
     * 汇总一批落阶结果。
     * 平均刻深只在有效项上取：非法项刻深被回零，混入会拉低均值造成假相。
     */
    fun summarize(results: List<IncisecraftStepResult>): IncisecraftStepSummary {
        val valid = results.filter { it.isValid }
        val stageCounts = HashMap<Int, Int>()
        valid.forEach { r ->
            stageCounts[r.stageIndex] = (stageCounts[r.stageIndex] ?: 0) + 1
        }
        val avgDepth = if (valid.isEmpty()) 0.0 else valid.map { it.depth }.average()
        val boundaryHits = valid.count { it.hitBoundary }
        val shallowest = if (valid.isEmpty()) 0.0 else valid.minOf { it.depth }
        val deepest = if (valid.isEmpty()) 0.0 else valid.maxOf { it.depth }
        return IncisecraftStepSummary(
            total = results.size,
            validCount = valid.size,
            stageCounts = stageCounts,
            avgDepth = avgDepth,
            boundaryHits = boundaryHits,
            shallowestDepth = shallowest,
            deepestDepth = deepest
        )
    }

    /** 各阶件数按阶号 1..5 补齐零值：画分布图时缺档也要显示零，而不是缺键。 */
    fun fullStageCounts(results: List<IncisecraftStepResult>): Map<Int, Int> {
        val base = mapOf(1 to 0, 2 to 0, 3 to 0, 4 to 0, 5 to 0)
        val merged = HashMap(base)
        results.filter { it.isValid }.forEach { r ->
            merged[r.stageIndex] = (merged[r.stageIndex] ?: 0) + 1
        }
        return merged
    }

    /** 边界命中件清单（结果原样返回）：交人工复核，不做二次升档。 */
    fun boundaryHitResults(results: List<IncisecraftStepResult>): List<IncisecraftStepResult> {
        return results.filter { it.isValid && it.hitBoundary }
    }

    /** 某一阶的平均刻深；该阶无件回零，除零保护。 */
    fun avgDepthOfStage(results: List<IncisecraftStepResult>, stageIndex: Int): Double {
        val items = results.filter { it.isValid && it.stageIndex == stageIndex }
        if (items.isEmpty()) {
            return 0.0
        }
        return items.map { it.depth }.average()
    }

    /** 某一阶刻深区间 [最浅, 最深]；该阶无件回 [0,0]，供台账看档位内离散度。 */
    fun depthRangeOfStage(results: List<IncisecraftStepResult>, stageIndex: Int): Pair<Double, Double> {
        val items = results.filter { it.isValid && it.stageIndex == stageIndex }
        if (items.isEmpty()) {
            return 0.0 to 0.0
        }
        return items.minOf { it.depth } to items.maxOf { it.depth }
    }

    /** 各阶件数占比 0..1：用于环形分布图；空批次全零。 */
    fun stageRatio(results: List<IncisecraftStepResult>): Map<Int, Double> {
        val valid = results.filter { it.isValid }
        if (valid.isEmpty()) {
            return mapOf(1 to 0.0, 2 to 0.0, 3 to 0.0, 4 to 0.0, 5 to 0.0)
        }
        return fullStageCounts(results).mapValues { entry ->
            entry.value.toDouble() / valid.size
        }
    }

    /** 按阶号统计边界命中件数：定位哪一档的临界件最集中。 */
    fun boundaryCountByStage(results: List<IncisecraftStepResult>): Map<Int, Int> {
        val counter = HashMap<Int, Int>()
        results.filter { it.isValid && it.hitBoundary }.forEach { r ->
            counter[r.stageIndex] = (counter[r.stageIndex] ?: 0) + 1
        }
        return counter
    }

    /** 有效率：有效项 / 全部项；空批次记零。 */
    fun validRatio(results: List<IncisecraftStepResult>): Double {
        if (results.isEmpty()) {
            return 0.0
        }
        return results.count { it.isValid }.toDouble() / results.size
    }

    /** 刻深最深的有效件下标；空批次回 -1。 */
    fun deepestIndex(results: List<IncisecraftStepResult>): Int {
        var bestIndex = -1
        var bestDepth = Double.NEGATIVE_INFINITY
        results.forEachIndexed { index, r ->
            if (r.isValid && r.depth > bestDepth) {
                bestDepth = r.depth
                bestIndex = index
            }
        }
        return bestIndex
    }

    /** 刻深最浅的有效件下标：定位刚开坯的活计，便于安排下一道工序。 */
    fun shallowestIndex(results: List<IncisecraftStepResult>): Int {
        var bestIndex = -1
        var bestDepth = Double.POSITIVE_INFINITY
        results.forEachIndexed { index, r ->
            if (r.isValid && r.depth < bestDepth) {
                bestDepth = r.depth
                bestIndex = index
            }
        }
        return bestIndex
    }

    /** 按阶号 1..5 输出有序分布清单：画图时按工序顺序排列，不依赖哈希序。 */
    fun orderedDistribution(results: List<IncisecraftStepResult>): List<Pair<Int, Int>> {
        val counts = fullStageCounts(results)
        return IncisecraftStage.values().map { it.index to (counts[it.index] ?: 0) }
    }
}
