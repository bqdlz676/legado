package io.legado.app.core.host.soakgrindstep

/**
 * SoakgrindStats —— 分阶批次统计。
 * 汇总一批测温记录落在哪一阶、各阶占比、主导阶与边界命中次数。
 */
class SoakgrindStats {

    /** 单阶计数条目：编号、中文名、条数、占比（0~1）。 */
    data class StageBucket(
        val stageCode: Int,
        val stageName: String,
        val count: Int,
        val share: Double,
    )

    /** 批次汇总：总条数、有效落阶条数、非法条数、边界命中条数、各阶桶、主导阶编号。 */
    data class StepSummary(
        val totalCount: Int,
        val validCount: Int,
        val invalidCount: Int,
        val boundaryHits: Int,
        val buckets: List<StageBucket>,
        val dominantStage: Int,
    ) {
        /** 主导阶中文名；无有效记录时为“未定阶”。 */
        val dominantName: String
            get() = SoakgrindName.of(dominantStage)
    }

    /**
     * 汇总整批测温记录。
     * 非法记录只计条数，不进任何温区桶，避免坏温度被算成某一阶的占比。
     */
    fun summarize(results: List<SoakgrindResult>): StepSummary {
        var valid = 0
        var invalid = 0
        var boundary = 0
        val counts = IntArray(5)

        for (r in results) {
            if (r.isValid) {
                valid += 1
                if (r.atBoundary) boundary += 1
                if (r.stageCode in 0..4) counts[r.stageCode] += 1
            } else {
                invalid += 1
            }
        }

        val buckets = buildBuckets(counts, valid)
        val dominant = dominantOf(counts)
        return StepSummary(
            totalCount = results.size,
            validCount = valid,
            invalidCount = invalid,
            boundaryHits = boundary,
            buckets = buckets,
            dominantStage = dominant,
        )
    }

    /** 按五阶固定顺序造桶；占比以有效条数为分母，空批记 0，防除零。 */
    private fun buildBuckets(counts: IntArray, valid: Int): List<StageBucket> {
        val codes = listOf(
            SoakgrindStage.GRIND,
            SoakgrindStage.STRAIN,
            SoakgrindStage.BOIL,
            SoakgrindStage.CURD,
            SoakgrindStage.REST,
        )
        return codes.map { code ->
            val count = counts[code]
            val share = if (valid == 0) 0.0 else count.toDouble() / valid
            StageBucket(code, SoakgrindName.of(code), count, share)
        }
    }

    /** 取条数最多的阶；并列时取编号较低（工艺较早）的一阶；空批返回 -1。 */
    private fun dominantOf(counts: IntArray): Int {
        var best = -1
        var bestCount = 0
        for (i in counts.indices) {
            if (counts[i] > bestCount) {
                best = i
                bestCount = counts[i]
            }
        }
        return best
    }

    /** 某一阶的条数：没有则记 0。 */
    fun countOf(results: List<SoakgrindResult>, stageCode: Int): Int =
        summarize(results).buckets.firstOrNull { it.stageCode == stageCode }?.count ?: 0

    /** 边界命中条数：压在四条边界上的有效记录数。 */
    fun boundaryCount(results: List<SoakgrindResult>): Int =
        summarize(results).boundaryHits

    /** 非法条数：NaN 与负温合计。 */
    fun invalidCount(results: List<SoakgrindResult>): Int =
        results.count { !it.isValid }

    /** 整批是否全部落阶：空批不算全可用，避免没录数据被当成合格批次。 */
    fun allClassified(results: List<SoakgrindResult>): Boolean {
        if (results.isEmpty()) return false
        return results.all { it.isValid }
    }

    /** 挑出边界记录：供工艺复核临界温度是否归属正确。 */
    fun boundaryOnly(results: List<SoakgrindResult>): List<SoakgrindResult> =
        results.filter { it.isValid && it.atBoundary }

    /** 各阶占比一览：返回编号到占比的映射，空批各项为 0。 */
    fun shareByStage(results: List<SoakgrindResult>): Map<Int, Double> =
        summarize(results).buckets.associate { it.stageCode to it.share }

    /** 各阶平均温度：只统计落在该阶的有效记录；空阶记 0，防除零。 */
    fun avgTempByStage(results: List<SoakgrindResult>): Map<Int, Double> {
        val byStage = results.filter { it.isValid }.groupBy { it.stageCode }
        return byStage.mapValues { (_, list) -> list.sumOf { it.tempC } / list.size }
    }

    /**
     * 出窗条数：落阶正确但温度偏离该阶常规窗口的记录数。
     * 用途：区分“判错阶”和“工艺参数偏离”，两类问题排障路径不同。
     */
    fun outOfWindowCount(results: List<SoakgrindResult>, host: SoakgrindHost): Int =
        results.count { it.isValid && !host.inWindow(it.stageCode, it.tempC) }

    /**
     * 相邻工序推进次数：按记录顺序，后一条恰好是前一条的下一道即记一次。
     * 适用条件：记录顺序即工艺时间顺序；乱序录入会把跳跃误判，调用侧需先排序。
     */
    fun adjacentTransitionCount(results: List<SoakgrindResult>, host: SoakgrindHost): Int {
        val valid = results.filter { it.isValid }
        var count = 0
        for (i in 1 until valid.size) {
            if (host.isAdjacent(valid[i - 1].stageCode, valid[i].stageCode)) count += 1
        }
        return count
    }

    /** 有效记录的阶段序列：按录入顺序展开，供核对工艺流程是否走全五阶。 */
    fun stageSequence(results: List<SoakgrindResult>): List<Int> =
        results.filter { it.isValid }.map { it.stageCode }

    /** 是否走全五阶：五个阶段编号都至少出现一次。 */
    fun coversAllStages(results: List<SoakgrindResult>): Boolean {
        val seen = stageSequence(results).toSet()
        return SoakgrindOrder.sequence().all { it in seen }
    }

    /** 回退次数：后一条阶段编号小于前一条，说明工序倒流或记录错位。 */
    fun backwardCount(results: List<SoakgrindResult>, host: SoakgrindHost): Int {
        val valid = results.filter { it.isValid }
        var count = 0
        for (i in 1 until valid.size) {
            if (!host.isForward(valid[i - 1].stageCode, valid[i].stageCode) &&
                valid[i - 1].stageCode != valid[i].stageCode
            ) count += 1
        }
        return count
    }
}
