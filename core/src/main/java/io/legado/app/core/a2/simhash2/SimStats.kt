package io.legado.app.core.a2.simhash2

/**
 * 指纹比对只读统计快照。
 *
 * @param computeCount 完成的指纹比对次数
 * @param boundaryCount 距离正好等于阈值的比对次数（临界带单独留痕）
 * @param emptyInputCount 参与比对的空输入指纹个数；两端各算一次，便于对账空集支路
 * @param avgDistance 平均汉明距离 = 距离总和 / 比对次数；无比对为 0，不做除零
 */
data class SimStats(
    val computeCount: Int,
    val boundaryCount: Int,
    val emptyInputCount: Int,
    val avgDistance: Double,
) {

    companion object {

        /** 空集归零快照：计数全 0、均值 0。
         *  为什么显式造一份：上层展示统计时不必再判空，空集口径唯一。 */
        val Empty: SimStats = SimStats(
            computeCount = 0,
            boundaryCount = 0,
            emptyInputCount = 0,
            avgDistance = 0.0,
        )

        /** 由累加器装快照；比对次数为零时均值交归零口径，堵住除零异常。 */
        fun snapshot(
            computeCount: Int,
            boundaryCount: Int,
            emptyInputCount: Int,
            distanceSum: Int,
        ): SimStats {
            val avg = if (computeCount > 0) distanceSum.toDouble() / computeCount else 0.0
            return SimStats(
                computeCount = computeCount,
                boundaryCount = boundaryCount,
                emptyInputCount = emptyInputCount,
                avgDistance = avg,
            )
        }
    }
}

/**
 * 比对期统计累加器：只增不改，与只读快照分开。
 *
 * 为什么累加器独立成类：快照不能边比对边写；可变计数收进 recorder，读统计时取
 * 不可变快照，避免快照被后续比对污染。
 */
class SimStatsRecorder {

    private var computes = 0
    private var boundaries = 0
    private var empties = 0
    private var distanceSum = 0

    /** 记一次比对；emptyPair 表示该比对涉及的指纹有一端为空输入。 */
    fun addSimilar(result: SimilarityResult, emptyPair: Boolean) {
        computes += 1
        if (result.boundary) boundaries += 1
        if (emptyPair) empties += 1
        distanceSum += result.distance
    }

    /** 单独记一个空输入指纹；供指纹侧散件直接留痕。 */
    fun addEmptyInput() {
        empties += 1
    }

    /** 复制当前计数为只读快照。 */
    fun snapshot(): SimStats = SimStats.snapshot(
        computeCount = computes,
        boundaryCount = boundaries,
        emptyInputCount = empties,
        distanceSum = distanceSum,
    )
}
