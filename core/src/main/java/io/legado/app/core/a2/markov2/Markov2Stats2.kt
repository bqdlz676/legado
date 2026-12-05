package io.legado.app.core.a2.markov2

/**
 * markov2 统计画像只读快照。
 *
 * 为什么用不可变快照：链可能被上层反复查询，直接暴露可变字段会让下游读到半更新状态；
 * 取快照时刻冻结一帧，对账基于同一帧数字。
 *
 * @param rounds 入账轮次
 * @param buildCount 构造回执次数
 * @param rowCount 整行查询次数
 * @param queryCount 单点概率查询次数
 * @param predictCount 排序预测次数
 * @param legalityCount 合法性校验次数
 * @param assumedCount 推定态次数
 * @param clampedCount 钳制态次数
 * @param invalidCount 非法态次数
 */
data class Markov2Stats2(
    val rounds: Long,
    val buildCount: Long,
    val rowCount: Long,
    val queryCount: Long,
    val predictCount: Long,
    val legalityCount: Long,
    val assumedCount: Long,
    val clampedCount: Long,
    val invalidCount: Long,
) {
    companion object {
        /** 空基线：计数归零，避免下游对 null 快照拆字段。 */
        val Empty: Markov2Stats2 = Markov2Stats2(0, 0, 0, 0, 0, 0, 0, 0, 0)
    }
}

/**
 * 可变累加器：运算回执就地上报，取 [snapshot] 冻结一帧。
 * 本层只计数；转移计数与归一归 [MarkovChain2]。
 */
class Markov2Stats2Recorder {

    private var rounds = 0L
    private var buildCount = 0L
    private var rowCount = 0L
    private var queryCount = 0L
    private var predictCount = 0L
    private var legalityCount = 0L
    private var assumed = 0L
    private var clamped = 0L
    private var invalid = 0L

    private fun bump(mark: MarkovMark2) {
        when (mark) {
            MarkovMark2.ASSUMED -> assumed++
            MarkovMark2.CLAMPED -> clamped++
            MarkovMark2.INVALID -> invalid++
            MarkovMark2.PLAIN -> Unit
        }
    }

    /** 上报一次构造回执。 */
    fun recordBuild(mark: MarkovMark2) {
        rounds++
        buildCount++
        bump(mark)
    }

    /** 上报一次整行查询回执。 */
    fun recordRow(mark: MarkovMark2) {
        rounds++
        rowCount++
        bump(mark)
    }

    /** 上报一次单点概率查询回执。 */
    fun recordQuery(mark: MarkovMark2) {
        rounds++
        queryCount++
        bump(mark)
    }

    /** 上报一次预测回执。 */
    fun recordPredict(mark: MarkovMark2) {
        rounds++
        predictCount++
        bump(mark)
    }

    /** 上报一次合法性校验回执。 */
    fun recordLegality(mark: MarkovMark2) {
        rounds++
        legalityCount++
        bump(mark)
    }

    /** 取当前计数只读快照。 */
    fun snapshot(): Markov2Stats2 =
        Markov2Stats2(
            rounds = rounds,
            buildCount = buildCount,
            rowCount = rowCount,
            queryCount = queryCount,
            predictCount = predictCount,
            legalityCount = legalityCount,
            assumedCount = assumed,
            clampedCount = clamped,
            invalidCount = invalid,
        )
}
