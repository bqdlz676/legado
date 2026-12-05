package io.legado.app.core.a2.morph2

/**
 * 词形归一画像只读快照。
 *
 * @param rounds 归一上报总轮次
 * @param plainCount 强归一（PLAIN）轮次
 * @param assumedCount 兜底推定（ASSUMED）轮次
 * @param clampedCount 键被上限截断（CLAMPED）轮次
 * @param invalidCount 非法输入（INVALID）轮次
 * @param redupCount 发生叠字折叠的轮次
 * @param suffixCount 剥离语气尾的轮次
 * @param convertedCount 命中简繁 / 异体表的轮次
 * @param unmappedChars 未覆盖符号字符累计数（按字符计）
 * @param avgKeyLen 有效轮次平均词形键长；无有效轮次为 0.0
 */
data class MorphStats2(
    val rounds: Long,
    val plainCount: Long,
    val assumedCount: Long,
    val clampedCount: Long,
    val invalidCount: Long,
    val redupCount: Long,
    val suffixCount: Long,
    val convertedCount: Long,
    val unmappedChars: Long,
    val avgKeyLen: Double,
) {
    companion object {
        /** 空基线：计数归零、均值 0.0，避免下游对 null 快照拆字段。 */
        val Empty: MorphStats2 = MorphStats2(0, 0, 0, 0, 0, 0, 0, 0, 0, 0.0)

        /** 由累计计数与键长和装配快照；有效轮次为 0 时均值归零不除零。 */
        fun snapshot(
            rounds: Long,
            plain: Long,
            assumed: Long,
            clamped: Long,
            invalid: Long,
            redup: Long,
            suffix: Long,
            converted: Long,
            unmapped: Long,
            keyLenSum: Long,
        ): MorphStats2 {
            val valid = rounds - invalid
            val avg = if (valid <= 0) 0.0 else keyLenSum.toDouble() / valid
            return MorphStats2(
                rounds = rounds,
                plainCount = plain,
                assumedCount = assumed,
                clampedCount = clamped,
                invalidCount = invalid,
                redupCount = redup,
                suffixCount = suffix,
                convertedCount = converted,
                unmappedChars = unmapped,
                avgKeyLen = avg,
            )
        }
    }
}

/**
 * 可变累加器：各归一支路就地递增，取 [snapshot] 冻结一帧上报。
 *
 * 为什么三态计数分列：上层排障时要能看出是兜底多还是截断多，合并成一个「非 PLAIN」
 * 总数会丢掉这条信号；分列成本只是三个计数位。
 */
class MorphStats2Recorder {

    private var rounds = 0L
    private var plain = 0L
    private var assumed = 0L
    private var clamped = 0L
    private var invalid = 0L
    private var redup = 0L
    private var suffix = 0L
    private var converted = 0L
    private var unmapped = 0L
    private var keyLenSum = 0L

    /** 上报一轮归一回执；按标记分流三态，副信号逐项累加。 */
    fun record(outcome: MorphOutcome) {
        rounds++
        when (outcome.mark) {
            MorphMark2.PLAIN -> plain++
            MorphMark2.ASSUMED -> assumed++
            MorphMark2.CLAMPED -> clamped++
            MorphMark2.INVALID -> invalid++
        }
        if (outcome.redupCollapsed) redup++
        if (outcome.suffixStripped) suffix++
        if (outcome.converted) converted++
        unmapped += outcome.unmapped.size.toLong()
        if (outcome.mark != MorphMark2.INVALID) keyLenSum += outcome.key.length
    }

    /** 取当前计数只读快照。 */
    fun snapshot(): MorphStats2 = MorphStats2.snapshot(
        rounds = rounds,
        plain = plain,
        assumed = assumed,
        clamped = clamped,
        invalid = invalid,
        redup = redup,
        suffix = suffix,
        converted = converted,
        unmapped = unmapped,
        keyLenSum = keyLenSum,
    )
}
