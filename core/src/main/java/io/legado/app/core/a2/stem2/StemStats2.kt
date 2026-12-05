package io.legado.app.core.a2.stem2

/**
 * 词缀切分画像只读快照。
 *
 * @param rounds 剥离上报总轮次
 * @param plainCount 合法输入（PLAIN）轮次
 * @param assumedCount 剩余词干过短兜底（ASSUMED）轮次
 * @param clampedCount 词长被上限截断（CLAMPED）轮次
 * @param invalidCount 非法输入（INVALID）轮次
 * @param strippedPrefix 命中前缀的轮次
 * @param strippedSuffix 命中后缀的轮次
 * @param avgStemLen 有效轮次平均词干长度；无有效轮次为 0.0
 */
data class StemStats2(
    val rounds: Long,
    val plainCount: Long,
    val assumedCount: Long,
    val clampedCount: Long,
    val invalidCount: Long,
    val strippedPrefix: Long,
    val strippedSuffix: Long,
    val avgStemLen: Double,
) {
    companion object {
        /** 空基线：计数归零、均值 0.0，避免下游对 null 快照拆字段。 */
        val Empty: StemStats2 = StemStats2(0, 0, 0, 0, 0, 0, 0, 0.0)

        /** 由累计计数与词干长度和装配快照；无有效轮次时均值归零不除零。 */
        fun snapshot(
            rounds: Long,
            plain: Long,
            assumed: Long,
            clamped: Long,
            invalid: Long,
            prefix: Long,
            suffix: Long,
            stemLenSum: Long,
        ): StemStats2 {
            val valid = rounds - invalid
            val avg = if (valid <= 0) 0.0 else stemLenSum.toDouble() / valid
            return StemStats2(
                rounds = rounds,
                plainCount = plain,
                assumedCount = assumed,
                clampedCount = clamped,
                invalidCount = invalid,
                strippedPrefix = prefix,
                strippedSuffix = suffix,
                avgStemLen = avg,
            )
        }
    }
}

/**
 * 可变累加器：各剥离支路就地递增，取 [snapshot] 冻结一帧上报。
 *
 * 为什么三态计数分列：上层排障时要能看出是兜底多还是截断多，合并成一个「非 PLAIN」
 * 总数会丢掉这条信号；分列成本只是三个计数位。
 */
class StemStats2Recorder {

    private var rounds = 0L
    private var plain = 0L
    private var assumed = 0L
    private var clamped = 0L
    private var invalid = 0L
    private var prefix = 0L
    private var suffix = 0L
    private var stemLenSum = 0L

    /** 上报一趟剥离回执；按标记分流三态，命中词缀与词干长度逐项累加。 */
    fun record(outcome: StemOutcome) {
        rounds++
        when (outcome.mark) {
            StemMark2.PLAIN -> plain++
            StemMark2.ASSUMED -> assumed++
            StemMark2.CLAMPED -> clamped++
            StemMark2.INVALID -> invalid++
        }
        if (outcome.strippedPrefix.isNotEmpty()) prefix++
        if (outcome.strippedSuffix.isNotEmpty()) suffix++
        outcome.chosen?.let { stemLenSum += it.stem.length.toLong() }
    }

    /** 取当前计数只读快照。 */
    fun snapshot(): StemStats2 = StemStats2.snapshot(
        rounds = rounds,
        plain = plain,
        assumed = assumed,
        clamped = clamped,
        invalid = invalid,
        prefix = prefix,
        suffix = suffix,
        stemLenSum = stemLenSum,
    )
}
