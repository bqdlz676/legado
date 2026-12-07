package io.legado.app.core.host.sundialstep

/**
 * 辰刻分阶统计：对一批落阶结果做计数、主导阶、覆盖跨度与相邻跃迁汇总。
 * 非法条目单列计数，不并入任何一阶；空输入产出零值报表，不抛异常。
 */

/** 批量分阶报表：计数、主导阶、边界命中、覆盖跨度、跃迁次数全部入档。 */
data class StepStatReport(
    /** 输入条目总数（含非法）。 */
    val total: Int,

    /** 落阶成立的条目数。 */
    val validCount: Int,

    /** 落阶失败的条目数。 */
    val invalidCount: Int,

    /** 五阶计数，按下标对应一更到五更。 */
    val counts: List<Int>,

    /** 计数最高的阶；全空回退 FIRST。 */
    val dominant: StepRank,

    /** 恰好压在边界上的条目数。 */
    val boundaryHits: Int,

    /** 有样本落人的阶次，按更次先后排列。 */
    val presentRanks: List<StepRank>,

    /** 覆盖跨度：最大阶下标减最小阶下标；无有效样本记 0。 */
    val span: Int,

    /** 相邻有效样本之间的阶次跃迁次数。 */
    val transitions: Int,

    /** 失败条目的错误码分布，便于回查非法入参。 */
    val invalidCodes: Map<StepCode, Int>,

    /** 各阶占有效样本的比例，按下标对应一更到五更。 */
    val rankRatios: List<Double>,

    /** 五阶中被覆盖到的比例 0..1，覆盖越全说明观测时段越宽。 */
    val coverageRatio: Double,

    /** 连续落在同一阶的最长段长度；无有效样本记 0。 */
    val longestRun: Int
)

class StepStats {

    /**
     * 汇总一批落阶结果。
     * 适用条件：results 来自 StepHost.classify / classifyAll；本函数不改写结果。
     */
    fun analyze(results: List<StepResult>): StepStatReport {
        val counts = IntArray(StepRank.entries.size)
        var valid = 0
        var invalid = 0
        var boundaryHits = 0
        val invalidCodes = HashMap<StepCode, Int>()

        // 逐条归桶：成立条目计入对应阶，失败条目累计错误码，互不干扰。
        for (r in results) {
            if (r.code == StepCode.OK) {
                valid += 1
                counts[r.index] += 1
                if (r.onBoundary) boundaryHits += 1
            } else {
                invalid += 1
                invalidCodes[r.code] = (invalidCodes[r.code] ?: 0) + 1
            }
        }

        val present = presentRanks(counts)
        val dominant = dominantRank(counts)
        val span = if (present.isEmpty()) 0 else present.last().index - present.first().index
        val transitions = countTransitions(results)

        // 各阶占比：分母为有效条数；全非法时比例记 0，避免除零。
        val ratios = counts.map { if (valid > 0) it.toDouble() / valid.toDouble() else 0.0 }
        val coverage = present.size.toDouble() / StepRank.entries.size
        val longest = longestRun(results)

        return StepStatReport(
            total = results.size,
            validCount = valid,
            invalidCount = invalid,
            counts = counts.toList(),
            dominant = dominant,
            boundaryHits = boundaryHits,
            presentRanks = present,
            span = span,
            transitions = transitions,
            invalidCodes = invalidCodes,
            rankRatios = ratios,
            coverageRatio = coverage,
            longestRun = longest
        )
    }

    /** 主导阶：计数最高者；平局取更次靠前的一阶，保证结论确定可复现。 */
    private fun dominantRank(counts: IntArray): StepRank {
        var best = StepRank.FIRST
        var bestCount = -1
        for (rank in StepRank.entries) {
            if (counts[rank.index] > bestCount) {
                best = rank
                bestCount = counts[rank.index]
            }
        }
        return best
    }

    /** 有样本的阶次列表，按下标先后排列。 */
    private fun presentRanks(counts: IntArray): List<StepRank> {
        val out = ArrayList<StepRank>()
        for (rank in StepRank.entries) {
            if (counts[rank.index] > 0) out.add(rank)
        }
        return out
    }

    /** 相邻跃迁：只在两条都成立的样本之间计数；失败条目打断相邻关系。 */
    private fun countTransitions(results: List<StepResult>): Int {
        var transitions = 0
        var previous: StepResult? = null
        for (r in results) {
            if (r.code != StepCode.OK) {
                // 失败条目视为断点：前一条状态清空，避免跨非法段误计跃迁。
                previous = null
                continue
            }
            val p = previous
            if (p != null && p.code == StepCode.OK && p.index != r.index) {
                transitions += 1
            }
            previous = r
        }
        return transitions
    }

    /** 最长同阶段：连续同阶计数；失败条目打断连续段，与跃迁口径保持一致。 */
    private fun longestRun(results: List<StepResult>): Int {
        var best = 0
        var current = 0
        var previousIndex = -1
        for (r in results) {
            if (r.code != StepCode.OK) {
                current = 0
                previousIndex = -1
                continue
            }
            current = if (r.index == previousIndex) current + 1 else 1
            previousIndex = r.index
            if (current > best) best = current
        }
        return best
    }
}
