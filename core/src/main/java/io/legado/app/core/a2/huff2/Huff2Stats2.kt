package io.legado.app.core.a2.huff2

/**
 * huff2 统计画像只读快照。
 *
 * 为什么用不可变快照：上层可能反复建树 / 编解码，直接暴露可变字段会让下游读到
 * 半更新状态；取快照时刻冻结一帧，对账基于同一帧数字。
 *
 * @param rounds 入账轮次
 * @param buildCount 建树次数
 * @param encodeCount 编码次数
 * @param decodeCount 解码次数
 * @param validateCount 前缀自校验次数
 * @param assumedCount 推定态次数
 * @param clampedCount 钳制态次数
 * @param invalidCount 非法态次数
 */
data class Huff2Stats2(
    val rounds: Long,
    val buildCount: Long,
    val encodeCount: Long,
    val decodeCount: Long,
    val validateCount: Long,
    val assumedCount: Long,
    val clampedCount: Long,
    val invalidCount: Long,
) {
    companion object {
        /** 空基线：计数归零，避免下游对 null 快照拆字段。 */
        val Empty: Huff2Stats2 = Huff2Stats2(0, 0, 0, 0, 0, 0, 0, 0)
    }
}

/**
 * 可变累加器：运算回执就地上报，取 [snapshot] 冻结一帧。
 * 本层只计数；建树与往返归 [Huffman2]。
 */
class Huff2Stats2Recorder {

    private var rounds = 0L
    private var buildCount = 0L
    private var encodeCount = 0L
    private var decodeCount = 0L
    private var validateCount = 0L
    private var assumed = 0L
    private var clamped = 0L
    private var invalid = 0L

    private fun bump(mark: HuffMark2) {
        when (mark) {
            HuffMark2.ASSUMED -> assumed++
            HuffMark2.CLAMPED -> clamped++
            HuffMark2.INVALID -> invalid++
            HuffMark2.PLAIN -> Unit
        }
    }

    /** 上报一次建树回执。 */
    fun recordBuild(mark: HuffMark2) {
        rounds++
        buildCount++
        bump(mark)
    }

    /** 上报一次编码回执。 */
    fun recordEncode(mark: HuffMark2) {
        rounds++
        encodeCount++
        bump(mark)
    }

    /** 上报一次解码回执。 */
    fun recordDecode(mark: HuffMark2) {
        rounds++
        decodeCount++
        bump(mark)
    }

    /** 上报一次前缀自校验回执。 */
    fun recordValidate(mark: HuffMark2) {
        rounds++
        validateCount++
        bump(mark)
    }

    /** 取当前计数只读快照。 */
    fun snapshot(): Huff2Stats2 =
        Huff2Stats2(
            rounds = rounds,
            buildCount = buildCount,
            encodeCount = encodeCount,
            decodeCount = decodeCount,
            validateCount = validateCount,
            assumedCount = assumed,
            clampedCount = clamped,
            invalidCount = invalid,
        )
}
