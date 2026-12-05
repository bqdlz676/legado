package io.legado.app.core.a2.sim2

/**
 * 相似度比对画像只读快照。
 *
 * @param comparisons 比对上报总轮次
 * @param identical 完全相同（IDENTICAL）轮次
 * @param close 接近（CLOSE）轮次
 * @param partial 部分相似（PARTIAL）轮次
 * @param distant 疏远（DISTANT）轮次
 * @param invalid 非法输入（INVALID）轮次
 * @param avgScore 有效轮次平均余弦相似度；无有效轮次为 0.0
 */
data class SimStats2(
    val comparisons: Long,
    val identical: Long,
    val close: Long,
    val partial: Long,
    val distant: Long,
    val invalid: Long,
    val avgScore: Double,
) {
    companion object {
        /** 空基线：计数归零、均值 0.0，避免下游对 null 快照拆字段。 */
        val Empty: SimStats2 = SimStats2(0, 0, 0, 0, 0, 0, 0.0)

        /** 由分级计数与分数和装配快照；无有效轮次时均值归零不除零。 */
        fun snapshot(
            comparisons: Long,
            identical: Long,
            close: Long,
            partial: Long,
            distant: Long,
            invalid: Long,
            scoreSum: Double,
        ): SimStats2 {
            val valid = comparisons - invalid
            val avg = if (valid <= 0) 0.0 else scoreSum.toDouble() / valid
            return SimStats2(
                comparisons = comparisons,
                identical = identical,
                close = close,
                partial = partial,
                distant = distant,
                invalid = invalid,
                avgScore = avg,
            )
        }
    }
}

/**
 * 可变累加器：各分级支路就地递增，取 [snapshot] 冻结一帧上报。
 *
 * 为什么分级计数分列：上层排障时要能看出临界带落在哪一档，合并成一个「非疏远」
 * 总数会丢掉阈值附近的分布信号；分列成本只是五个计数位。
 */
class SimStats2Recorder {

    private var comparisons = 0L
    private var identical = 0L
    private var close = 0L
    private var partial = 0L
    private var distant = 0L
    private var invalid = 0L
    private var scoreSum = 0.0

    /** 上报一趟比对回执；按分级带分流，余弦分数累计进均值。 */
    fun record(outcome: SimOutcome) {
        comparisons++
        when (outcome.band) {
            SimBand2.IDENTICAL -> identical++
            SimBand2.CLOSE -> close++
            SimBand2.PARTIAL -> partial++
            SimBand2.DISTANT -> distant++
            SimBand2.INVALID -> invalid++
        }
        if (outcome.band != SimBand2.INVALID) {
            scoreSum += outcome.cosine
        }
    }

    /** 取当前计数只读快照。 */
    fun snapshot(): SimStats2 = SimStats2.snapshot(
        comparisons = comparisons,
        identical = identical,
        close = close,
        partial = partial,
        distant = distant,
        invalid = invalid,
        scoreSum = scoreSum,
    )
}
