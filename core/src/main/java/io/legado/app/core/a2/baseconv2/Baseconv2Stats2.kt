package io.legado.app.core.a2.baseconv2

/**
 * 进制互转画像只读快照。
 *
 * @param rounds 累计回执条数
 * @param converted 成功换算回执条数（含推定 / 钳制支路）
 * @param plainCount 正常条目数
 * @param assumedCount 推定条目数（前导零剥离 / 补零对齐）
 * @param clampedCount 钳制条目数（进制越界夹取）
 * @param invalidCount 非法条目数（空串 / 仅符号位 / 非法数码 / 数码超进制）
 */
data class Baseconv2Stats2(
    val rounds: Int,
    val converted: Int,
    val plainCount: Int,
    val assumedCount: Int,
    val clampedCount: Int,
    val invalidCount: Int,
) {

    companion object {
        /** 空基线：各项归零，避免下游对 null 快照拆字段。 */
        val Empty: Baseconv2Stats2 = Baseconv2Stats2(0, 0, 0, 0, 0, 0)

        /** 由各计数直接组帧。 */
        fun snapshot(
            rounds: Int,
            converted: Int,
            plainCount: Int,
            assumedCount: Int,
            clampedCount: Int,
            invalidCount: Int,
        ): Baseconv2Stats2 = Baseconv2Stats2(
            rounds = rounds,
            converted = converted,
            plainCount = plainCount,
            assumedCount = assumedCount,
            clampedCount = clampedCount,
            invalidCount = invalidCount,
        )
    }
}

/**
 * 可变累加器：逐份换算回执就地递增，取 [snapshot] 冻结一帧上报。
 * 实例内部可变，不挂全局单例，跨回执互不串账。
 */
class Baseconv2Stats2Recorder {

    private var rounds = 0
    private var converted = 0
    private var plainCount = 0
    private var assumedCount = 0
    private var clampedCount = 0
    private var invalidCount = 0

    /** 上报一份换算回执，按三态分列累计。 */
    fun record(out: ConvOut2) {
        rounds++
        if (out.mark != ConvMark2.INVALID) converted++
        when (out.mark) {
            ConvMark2.PLAIN -> plainCount++
            ConvMark2.ASSUMED -> assumedCount++
            ConvMark2.CLAMPED -> clampedCount++
            ConvMark2.INVALID -> invalidCount++
        }
    }

    /** 取当前计数只读快照。 */
    fun snapshot(): Baseconv2Stats2 = Baseconv2Stats2.snapshot(
        rounds = rounds,
        converted = converted,
        plainCount = plainCount,
        assumedCount = assumedCount,
        clampedCount = clampedCount,
        invalidCount = invalidCount,
    )
}
