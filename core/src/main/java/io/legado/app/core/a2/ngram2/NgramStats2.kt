package io.legado.app.core.a2.ngram2

/**
 * n-gram 统计画像只读快照。
 *
 * @param rounds 计数上报总轮次
 * @param plainCount 强计数（PLAIN）轮次
 * @param assumedCount 样本不足兜底（ASSUMED）轮次
 * @param clampedCount 阶数被上限钳制（CLAMPED）轮次
 * @param invalidCount 非法输入（INVALID）轮次
 * @param totalGrams 已上报元组条目总数（跨轮累加）
 * @param vocabSize 已上报去重词表规模累计（跨轮累加）
 * @param avgGramCount 每元组平均次数；无元组时为 0.0
 */
data class NgramStats2(
    val rounds: Long,
    val plainCount: Long,
    val assumedCount: Long,
    val clampedCount: Long,
    val invalidCount: Long,
    val totalGrams: Long,
    val vocabSize: Long,
    val avgGramCount: Double,
) {
    companion object {
        /** 空基线：计数归零、均值 0.0，避免下游对 null 快照拆字段。 */
        val Empty: NgramStats2 = NgramStats2(0, 0, 0, 0, 0, 0, 0, 0.0)

        /** 由累计计数与元组次数和装配快照；无元组时均值归零不除零。 */
        fun snapshot(
            rounds: Long,
            plain: Long,
            assumed: Long,
            clamped: Long,
            invalid: Long,
            totalGrams: Long,
            vocabSize: Long,
            gramCountSum: Long,
        ): NgramStats2 {
            val avg = if (totalGrams <= 0) 0.0 else gramCountSum.toDouble() / totalGrams
            return NgramStats2(
                rounds = rounds,
                plainCount = plain,
                assumedCount = assumed,
                clampedCount = clamped,
                invalidCount = invalid,
                totalGrams = totalGrams,
                vocabSize = vocabSize,
                avgGramCount = avg,
            )
        }
    }
}

/**
 * 可变累加器：各计数支路就地递增，取 [snapshot] 冻结一帧上报。
 *
 * 为什么三态计数分列：上层排障时要能看出是样本不足多还是阶数越界多，合并成一个
 * 「非 PLAIN」总数会丢掉这条信号；分列成本只是三个计数位。
 */
class NgramStats2Recorder {

    private var rounds = 0L
    private var plain = 0L
    private var assumed = 0L
    private var clamped = 0L
    private var invalid = 0L
    private var totalGrams = 0L
    private var vocabSize = 0L
    private var gramCountSum = 0L

    /** 上报一趟计数回执；按标记分流三态，元组与词表逐项累加。 */
    fun record(outcome: NgramOutcome) {
        rounds++
        when (outcome.mark) {
            NgramMark2.PLAIN -> plain++
            NgramMark2.ASSUMED -> assumed++
            NgramMark2.CLAMPED -> clamped++
            NgramMark2.INVALID -> invalid++
        }
        totalGrams += outcome.grams.size.toLong()
        vocabSize += outcome.vocabulary.size.toLong()
        outcome.grams.forEach { gramCountSum += it.count.toLong() }
    }

    /** 取当前计数只读快照。 */
    fun snapshot(): NgramStats2 = NgramStats2.snapshot(
        rounds = rounds,
        plain = plain,
        assumed = assumed,
        clamped = clamped,
        invalid = invalid,
        totalGrams = totalGrams,
        vocabSize = vocabSize,
        gramCountSum = gramCountSum,
    )
}
