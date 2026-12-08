package io.legado.app.core.host.ravineweight

import kotlin.math.abs

/**
 * ravineweight 状态机与计算层：识别局部高点，按体积与坡度双权重排序，
 * 输出 TopK 与逐峰贡献分解；权重方案可切换，非法输入返回错误码不抛异常。
 */

/** 状态机阶段：IDLE → VALIDATING → PEAKING → SCORING → DONE / FAILED。 */
enum class WeightState { IDLE, VALIDATING, PEAKING, SCORING, DONE, FAILED }

class RavineWeightHost {
    var state: WeightState = WeightState.IDLE
        private set

    var lastStats: RavineWeightStats = emptyStats(WeightError.EMPTY_GRID, WeightScheme.BALANCED)
        private set

    /** 入口：识别峰体、按指定方案打分排序并取 TopK；同输入重复调用结果一致。 */
    fun compute(
        grid: WeightGrid,
        scheme: WeightScheme = WeightScheme.BALANCED,
        topK: Int = 5
    ): RavineWeightStats {
        state = WeightState.VALIDATING
        val err = validate(grid)
        if (err != WeightError.OK) {
            state = WeightState.FAILED
            lastStats = emptyStats(err, scheme)
            return lastStats
        }
        state = WeightState.PEAKING
        val bodies = detectPeaks(grid)
        if (bodies.isEmpty()) {
            state = WeightState.FAILED
            lastStats = emptyStats(WeightError.NO_PEAK, scheme)
            return lastStats
        }
        state = WeightState.SCORING
        val stats = score(bodies, scheme, topK)
        state = WeightState.DONE
        lastStats = stats
        return stats
    }

    /** 校验顺序：空表 → 形状 → 全缺测。 */
    private fun validate(grid: WeightGrid): WeightError {
        if (grid.rows <= 0 || grid.cols <= 0 || grid.heights.isEmpty()) return WeightError.EMPTY_GRID
        if (!grid.isValidDims) return WeightError.BAD_DIMS
        return if (grid.validCount == 0) WeightError.ALL_NAN else WeightError.OK
    }

    /** 峰体识别：严格高于全部有效八邻域；边界只与存在邻点比较，平手不记峰。 */
    private fun detectPeaks(grid: WeightGrid): List<PeakBody> {
        val out = ArrayList<PeakBody>()
        var id = 0
        for (r in 0 until grid.rows) {
            for (c in 0 until grid.cols) {
                val h = grid.at(r, c)
                if (!h.isFinite()) continue
                if (!isPeak(grid, r, c, h)) continue
                val (volume, slope, neighbors) = neighborhood(grid, r, c, h)
                out.add(PeakBody(id, r, c, h, volume, slope, neighbors))
                id += 1
            }
        }
        return out
    }

    private fun isPeak(grid: WeightGrid, r: Int, c: Int, h: Double): Boolean {
        for (dr in -1..1) {
            for (dc in -1..1) {
                if (dr == 0 && dc == 0) continue
                val n = grid.at(r + dr, c + dc)
                if (n.isFinite() && h <= n) return false
            }
        }
        return true
    }

    /**
     * 邻域度量：
     * 体积代理量 = 各有效邻点相对顶点的隆起高度之和（只计正贡献，凹陷不计负体积）；
     * 平均坡度 = 各有效邻点高差绝对值的均值；邻点数量一并记录，供退化维度判断。
     */
    private fun neighborhood(grid: WeightGrid, r: Int, c: Int, h: Double): Triple<Double, Double, Int> {
        var volume = 0.0
        var slopeSum = 0.0
        var neighbors = 0
        for (dr in -1..1) {
            for (dc in -1..1) {
                if (dr == 0 && dc == 0) continue
                val n = grid.at(r + dr, c + dc)
                if (!n.isFinite()) continue
                neighbors += 1
                volume += maxOf(0.0, h - n)
                slopeSum += abs(h - n)
            }
        }
        val slope = if (neighbors == 0) 0.0 else slopeSum / neighbors
        return Triple(volume, slope, neighbors)
    }

    /** 打分：体积、坡度各自 min-max 归一到 [0,1]，再按方案权重合成总分并拆出贡献额。 */
    private fun score(
        bodies: List<PeakBody>,
        scheme: WeightScheme,
        topK: Int
    ): RavineWeightStats {
        val minV = bodies.minOf { it.volumeProxy }
        val maxV = bodies.maxOf { it.volumeProxy }
        val minS = bodies.minOf { it.meanSlope }
        val maxS = bodies.maxOf { it.meanSlope }

        val scores = bodies.map { body ->
            val vN = normalize(body.volumeProxy, minV, maxV)
            val sN = normalize(body.meanSlope, minS, maxS)
            val volumePart = scheme.wVolume * vN
            val slopePart = scheme.wSlope * sN
            val total = volumePart + slopePart
            WeightScore(body.id, vN, sN, volumePart, slopePart, total, scheme)
        }

        // 降序排总分；同分时编号升序，保证排名稳定可复现。
        val ranked = scores.sortedWith(
            compareByDescending<WeightScore> { it.totalScore }.thenBy { it.bodyId }
        )
        val k = topK.coerceIn(0, ranked.size)
        val top = ranked.take(k)
        val threshold = top.lastOrNull()?.totalScore ?: 0.0
        val ties = countTieGroups(ranked)
        val average = if (ranked.isEmpty()) 0.0 else ranked.map { it.totalScore }.average()

        return RavineWeightStats(
            error = WeightError.OK,
            scheme = scheme,
            bodies = bodies,
            ranked = ranked,
            topK = top,
            peakCount = bodies.size,
            volumeMax = maxV,
            slopeMax = maxS,
            topKThreshold = threshold,
            tieGroupCount = ties,
            schemeLabel = scheme.label,
            averageTotal = average
        )
    }

    /** min-max 归一化；极值相等时维度无区分度，该维统一记 1.0，避免除零压成 0。 */
    private fun normalize(value: Double, min: Double, max: Double): Double {
        if (max - min <= 0.0) return 1.0
        return ((value - min) / (max - min)).coerceIn(0.0, 1.0)
    }

    /** 统计总分相同的分组数；浮点分数按 1e-9 容差判等，避免抖动制造伪同分。 */
    private fun countTieGroups(ranked: List<WeightScore>): Int {
        if (ranked.isEmpty()) return 0
        var groups = 1
        for (i in 1 until ranked.size) {
            if (abs(ranked[i].totalScore - ranked[i - 1].totalScore) > 1e-9) groups += 1
        }
        return groups
    }

    /** 错误快照：空排名与空 TopK，极值取零；scheme 透传便于上层回显。 */
    private fun emptyStats(err: WeightError, scheme: WeightScheme): RavineWeightStats =
        RavineWeightStats(
            error = err,
            scheme = scheme,
            bodies = emptyList(),
            ranked = emptyList(),
            topK = emptyList(),
            peakCount = 0,
            volumeMax = 0.0,
            slopeMax = 0.0,
            topKThreshold = 0.0,
            tieGroupCount = 0,
            schemeLabel = scheme.label,
            averageTotal = 0.0
        )
}
