package io.legado.app.core.host.pavilionstep

import kotlin.math.isFinite

/**
 * 意境阶判定门面。
 * 设计取向：先判有限性，再判区间越界，最后落阶；任何非法输入都返回确定结果，不抛异常。
 * 等值归属在 inRange 里写死：下界含、上界默认不含，最高阶上界含，调用方无需重复约定。
 */
class StepHost {

    /** 校验层次分：返回 StepCode 中的错误码，通过返回 OK。 */
    fun validate(score: Double): Int {
        if (!score.isFinite()) {
            return StepCode.NON_FINITE
        }
        if (score < StepConstants.MIN_SCORE) {
            return StepCode.BELOW_ZERO
        }
        if (score > StepConstants.MAX_SCORE) {
            return StepCode.ABOVE_HUNDRED
        }
        return StepCode.OK
    }

    /** 主入口：给一个层次分，返回落阶结果。非法时 rank 为 null，label 写“非法”，边界写“-”。 */
    fun classify(score: Double): StepResult {
        val code = validate(score)
        if (code != StepCode.OK) {
            return StepResult(null, 0, "非法", score, "-", code)
        }
        val rank = rankAt(score) ?: StepRank.ZHANG
        return StepResult(rank, rank.code, rank.label, score, rank.rangeText, StepCode.OK)
    }

    /** 重载入口：带备注的输入走这里，备注不参与落阶，只透传。 */
    fun classify(input: StepInput): StepResult = classify(input.score)

    /** 批量落阶：逐条独立判定，非法条目带错误码进结果列表，整体不抛异常。 */
    fun batchClassify(scores: List<Double>): List<StepResult> {
        return scores.map { classify(it) }
    }

    /**
     * 逐阶匹配落阶。
     * 为什么用枚举顺序遍历：五阶在枚举里已按递进顺序排好，边界互斥且连续，命中第一个即结果。
     */
    internal fun rankAt(score: Double): StepRank? {
        return StepRank.values().firstOrNull { inRange(it, score) }
    }

    /**
     * 单阶区间判定：下界含；上界按枚举的 inclusiveHigh 决定是否含。
     * 等值归属写死在这一处：20.0 不属障而属透，40.0 不属透而属漏，60.0 不属漏而属借，80.0 不属借而属对。
     */
    internal fun inRange(rank: StepRank, score: Double): Boolean {
        val lowerHit = score >= rank.low
        val upperHit = if (rank.inclusiveHigh) score <= rank.high else score < rank.high
        return lowerHit && upperHit
    }

    /** 相邻阶对照：返回当前阶的上一阶与下一阶；首阶上一阶为空，末阶下一阶为空。 */
    fun adjacency(rank: StepRank): StepAdjacency {
        val values = StepRank.values()
        val index = rank.ordinal
        val previous = if (index > 0) values[index - 1] else null
        val next = if (index < values.size - 1) values[index + 1] else null
        return StepAdjacency(rank, next, previous)
    }

    /**
     * 两阶走向：按递进权重比方向。
     * 适用条件：两个结果均成功；任一非法返回 FLAT，不臆造方向。
     */
    fun moveBetween(from: StepResult, to: StepResult): StepMove {
        val fromRank = from.rank
        val toRank = to.rank
        if (!from.isOk || !to.isOk || fromRank == null || toRank == null) {
            return StepMove.FLAT
        }
        return when {
            toRank.weight > fromRank.weight -> StepMove.UP
            toRank.weight < fromRank.weight -> StepMove.DOWN
            else -> StepMove.FLAT
        }
    }

    /** 两个层次分是否落在同一阶；任一非法返回 false。 */
    fun sameRank(a: Double, b: Double): Boolean {
        val ra = classify(a)
        val rb = classify(b)
        return ra.isOk && rb.isOk && ra.rank == rb.rank
    }

    /** 阶区间中点：上下界算术平均，供刻度轴定位；最高阶上界闭不影响中点取值。 */
    fun midpoint(rank: StepRank): Double = (rank.low + rank.high) / 2.0

    /** 是否落在边界刻度上：与 BOUNDARIES 逐点相等；NaN 不等于任何边界。 */
    fun isBoundary(score: Double): Boolean {
        if (!score.isFinite()) {
            return false
        }
        return StepConstants.BOUNDARIES.any { it == score }
    }

    /** 分数收敛到 [0,100]：越界截断，NaN 回落 0；供需要确定入参的下游使用。 */
    fun clamp(score: Double): Double {
        if (!score.isFinite()) {
            return StepConstants.MIN_SCORE
        }
        if (score < StepConstants.MIN_SCORE) {
            return StepConstants.MIN_SCORE
        }
        if (score > StepConstants.MAX_SCORE) {
            return StepConstants.MAX_SCORE
        }
        return score
    }

    /** 错误码到中文缘由，集中一处保证文案口径一致。 */
    internal fun messageOf(code: Int): String {
        return when (code) {
            StepCode.NON_FINITE -> "层次分必须是有限数值"
            StepCode.BELOW_ZERO -> "层次分不能小于 0"
            StepCode.ABOVE_HUNDRED -> "层次分不能大于 100"
            else -> "落阶成功"
        }
    }
}
