package io.legado.app.core.a2.entropy2

/**
 * entropy2 统计画像只读快照。
 *
 * 为什么用不可变快照：上层可能反复调用熵 / 散度口径，直接暴露可变字段会让下游读到
 * 半更新状态；取快照时刻冻结一帧，对账基于同一帧数字。
 *
 * @param rounds 入账轮次
 * @param entropyCount 香农熵计算次数
 * @param conditionalCount 条件熵计算次数
 * @param miCount 互信息计算次数
 * @param klCount KL 散度计算次数
 * @param assumedCount 推定态次数
 * @param clampedCount 钳制态次数
 * @param invalidCount 非法态次数
 */
data class Entropy2Stats2(
    val rounds: Long,
    val entropyCount: Long,
    val conditionalCount: Long,
    val miCount: Long,
    val klCount: Long,
    val assumedCount: Long,
    val clampedCount: Long,
    val invalidCount: Long,
) {
    companion object {
        /** 空基线：计数归零，避免下游对 null 快照拆字段。 */
        val Empty: Entropy2Stats2 = Entropy2Stats2(0, 0, 0, 0, 0, 0, 0, 0)
    }
}

/**
 * 可变累加器：运算回执就地上报，取 [snapshot] 冻结一帧。
 * 本层只计数；熵与散度公式归 [Entropy2]。
 */
class Entropy2Stats2Recorder {

    private var rounds = 0L
    private var entropyCount = 0L
    private var conditionalCount = 0L
    private var miCount = 0L
    private var klCount = 0L
    private var assumed = 0L
    private var clamped = 0L
    private var invalid = 0L

    private fun bump(mark: EntropyMark2) {
        when (mark) {
            EntropyMark2.ASSUMED -> assumed++
            EntropyMark2.CLAMPED -> clamped++
            EntropyMark2.INVALID -> invalid++
            EntropyMark2.PLAIN -> Unit
        }
    }

    /** 上报一次香农熵回执。 */
    fun recordEntropy(mark: EntropyMark2) {
        rounds++
        entropyCount++
        bump(mark)
    }

    /** 上报一次条件熵回执。 */
    fun recordConditional(mark: EntropyMark2) {
        rounds++
        conditionalCount++
        bump(mark)
    }

    /** 上报一次互信息回执。 */
    fun recordMi(mark: EntropyMark2) {
        rounds++
        miCount++
        bump(mark)
    }

    /** 上报一次 KL 散度回执。 */
    fun recordKl(mark: EntropyMark2) {
        rounds++
        klCount++
        bump(mark)
    }

    /** 取当前计数只读快照。 */
    fun snapshot(): Entropy2Stats2 =
        Entropy2Stats2(
            rounds = rounds,
            entropyCount = entropyCount,
            conditionalCount = conditionalCount,
            miCount = miCount,
            klCount = klCount,
            assumedCount = assumed,
            clampedCount = clamped,
            invalidCount = invalid,
        )
}
