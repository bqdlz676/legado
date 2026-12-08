package io.legado.app.core.host.glazewashstep

/**
 * 施釉分阶批次统计宿主。
 * 口径：只统计 OK 条目；非法条目单独计数。空列表返回零值确定对象，禁止除零。
 */

/**
 * 分阶批次聚合结果。
 * @param totalCount 收到条目总数（含非法）
 * @param usableCount 可统计的合法条目数
 * @param invalidCount 非法条目数
 * @param stageCounts 各阶条目数，键为阶序 1–5
 * @param stageShares 各阶占合法条目的比例，0–1；无合法条目时全为 0
 * @param dominantIndex 占比最高的阶序；空批次回退 1
 * @param boundaryHitCount 恰好压线的合法条目数
 * @param earliestIndex 进度最靠前（阶序最小）的合法阶序；空批次回退 1
 * @param latestIndex 进度最靠后（阶序最大）的合法阶序；空批次回退 1
 */
data class GlazeStepStats(
    val totalCount: Int,
    val usableCount: Int,
    val invalidCount: Int,
    val stageCounts: Map<Int, Int>,
    val stageShares: Map<Int, Double>,
    val dominantIndex: Int,
    val boundaryHitCount: Int,
    val earliestIndex: Int,
    val latestIndex: Int
)

object GlazeWashStepStats {

    /** 按阶序生成空计数表，保证五阶键位齐全，调用方不必判空键。 */
    private fun emptyCounts(): Map<Int, Int> =
        GlazeStage.values().associate { it.index to 0 }

    /**
     * 批次聚合主入口：一次遍历完成计数与压线标注，二次遍历再算占比。
     * 占比分母为合法条目数，为零时直接给零占比，避免 0/0。
     */
    fun summarize(results: List<GlazeStepResult>): GlazeStepStats {
        val total = results.size
        val usable = results.filter { GlazeWashStepHost.isUsable(it) }
        val invalid = total - usable.size

        if (usable.isEmpty()) {
            return GlazeStepStats(
                totalCount = total,
                usableCount = 0,
                invalidCount = invalid,
                stageCounts = emptyCounts(),
                stageShares = emptyCounts().mapValues { 0.0 },
                dominantIndex = GlazeStage.CLAY.index,
                boundaryHitCount = 0,
                earliestIndex = GlazeStage.CLAY.index,
                latestIndex = GlazeStage.CLAY.index
            )
        }

        val counts = emptyCounts().toMutableMap()
        usable.forEach { counts[it.stageIndex] = (counts[it.stageIndex] ?: 0) + 1 }

        val shares = counts.mapValues { (_, count) -> count.toDouble() / usable.size }
        val dominant = counts.maxByOrNull { it.value }?.key ?: GlazeStage.CLAY.index
        val hits = usable.count { it.boundaryHit }
        val earliest = usable.minOf { it.stageIndex }
        val latest = usable.maxOf { it.stageIndex }

        return GlazeStepStats(
            totalCount = total,
            usableCount = usable.size,
            invalidCount = invalid,
            stageCounts = counts,
            stageShares = shares,
            dominantIndex = dominant,
            boundaryHitCount = hits,
            earliestIndex = earliest,
            latestIndex = latest
        )
    }

    /** 指定阶序的条目数；只计 OK 条目，空批次或未出现阶序返回 0，避免非法条计入阶序分布。 */
    fun countOf(results: List<GlazeStepResult>, stage: GlazeStage): Int =
        results.count { GlazeWashStepHost.isUsable(it) && it.stageIndex == stage.index }

    /** 批次是否全部抵达入窑阶；空批次不算完工，返回 false 避免空态误报完工。 */
    fun allInKiln(results: List<GlazeStepResult>): Boolean {
        val usable = results.filter { GlazeWashStepHost.isUsable(it) }
        if (usable.isEmpty()) return false
        return usable.all { it.stageIndex == GlazeStage.KILN.index }
    }

    /** 批次工艺进度均值（阶序 1–5 的平均）；空批次回退 1 阶占位。 */
    fun averageStageIndex(results: List<GlazeStepResult>): Double {
        val usable = results.filter { GlazeWashStepHost.isUsable(it) }
        if (usable.isEmpty()) return GlazeStage.CLAY.index.toDouble()
        return usable.sumOf { it.stageIndex }.toDouble() / usable.size
    }

    /** 各阶进度量均值；空阶记 0，供批次对照每阶用料厚薄。 */
    fun averageMetricPerStage(results: List<GlazeStepResult>): Map<Int, Double> {
        val usable = results.filter { GlazeWashStepHost.isUsable(it) }
        return GlazeStage.values().associate { stage ->
            val inStage = usable.filter { it.stageIndex == stage.index }
            val avg = if (inStage.isEmpty()) 0.0 else inStage.sumOf { it.metric } / inStage.size
            stage.index to avg
        }
    }

    /**
     * 序列中相邻阶段的合规流转次数：相邻两条若前后相接记一次。
     * 输入按工艺时间顺序排列；非法条目跳过，不参与流转计数。
     */
    fun adjacentTransitionCount(sequence: List<GlazeStepResult>): Int {
        val usable = sequence.filter { GlazeWashStepHost.isUsable(it) }
        if (usable.size < 2) return 0
        var count = 0
        for (i in 1 until usable.size) {
            val previous = GlazeStage.byIndex(usable[i - 1].stageIndex)
            val current = GlazeStage.byIndex(usable[i].stageIndex)
            if (GlazeWashStepHost.isAdjacent(previous, current)) count += 1
        }
        return count
    }

    /** 批次出现过的工序名，按阶序去重排列；只取 OK 条目，空批次返回空表，报告不补全未出现阶名。 */
    fun orderedStageLabels(results: List<GlazeStepResult>): List<String> {
        val present = results
            .filter { GlazeWashStepHost.isUsable(it) }
            .map { it.stageLabel }
            .toSet()
        return StageFlow.orderedLabels().filter { it in present }
    }

    /** 非法条目占比：空批次为 0，避免 0/0 出 NaN。 */
    fun invalidRate(results: List<GlazeStepResult>): Double {
        if (results.isEmpty()) return 0.0
        val invalid = results.count { !GlazeWashStepHost.isUsable(it) }
        return invalid.toDouble() / results.size
    }

    /**
     * 正点条数：进度量落在本阶中段（区间四分之一到四分之三处）记为正点。
     * 用于注记批次是否既不贴边界压线、也不贴近阶末拖尾。
     */
    fun onTimeCount(results: List<GlazeStepResult>): Int {
        val usable = results.filter { GlazeWashStepHost.isUsable(it) }
        return usable.count {
            val progress = GlazeWashStepHost.progressInStage(it.metric)
            progress in 0.25..0.75
        }
    }

    /** 各阶占比按 1–5 顺序排成列表；空批次全 0，便于报告折线对照。 */
    fun stageRatioList(results: List<GlazeStepResult>): List<Double> {
        val stats = summarize(results)
        return GlazeStage.values().map { stage ->
            stats.stageShares[stage.index] ?: 0.0
        }
    }

    /** 各阶计数按 1–5 顺序排成列表；与占比表一一对应，便于交叉核对。 */
    fun stageCountList(results: List<GlazeStepResult>): List<Int> {
        val stats = summarize(results)
        return GlazeStage.values().map { stage ->
            stats.stageCounts[stage.index] ?: 0
        }
    }
}
