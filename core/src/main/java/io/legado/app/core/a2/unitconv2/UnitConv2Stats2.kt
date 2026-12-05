package io.legado.app.core.a2.unitconv2

/**
 * 度量换算画像只读快照。
 *
 * 为什么按量纲与三态分列：上层要对账「长度 / 质量 / 温度各换几次、
 * 直出 / 推定 / 夹取 / 非法各几例」，混在一个换算总数里无法分桶定位。
 *
 * @property rounds 换算调用轮次
 * @property lengthCount 长度换算次数
 * @property massCount 质量换算次数
 * @property tempCount 温度换算次数
 * @property plainCount 直出条数
 * @property assumedCount 推定条数
 * @property clampedCount 夹取条数
 * @property invalidCount 非法条数
 */
data class UnitConv2Stats2(
    val rounds: Int,
    val lengthCount: Int,
    val massCount: Int,
    val tempCount: Int,
    val plainCount: Int,
    val assumedCount: Int,
    val clampedCount: Int,
    val invalidCount: Int,
) {

    companion object {
        /** 空基线：各项归零，避免下游对 null 快照拆字段。 */
        val Empty: UnitConv2Stats2 = UnitConv2Stats2(0, 0, 0, 0, 0, 0, 0, 0)

        /** 由各计数直接组帧。 */
        fun snapshot(
            rounds: Int,
            lengthCount: Int,
            massCount: Int,
            tempCount: Int,
            plainCount: Int,
            assumedCount: Int,
            clampedCount: Int,
            invalidCount: Int,
        ): UnitConv2Stats2 = UnitConv2Stats2(
            rounds = rounds,
            lengthCount = lengthCount,
            massCount = massCount,
            tempCount = tempCount,
            plainCount = plainCount,
            assumedCount = assumedCount,
            clampedCount = clampedCount,
            invalidCount = invalidCount,
        )
    }
}

/**
 * 可变累加器：各通路就地递增，取 [snapshot] 冻结一帧上报。
 * 纯内存计数，无 IO、无线程、无可变全局。
 */
class UnitConv2Stats2Recorder {

    private var rounds = 0
    private var lengthCount = 0
    private var massCount = 0
    private var tempCount = 0
    private var plainCount = 0
    private var assumedCount = 0
    private var clampedCount = 0
    private var invalidCount = 0

    /** 上报一次换算回执。 */
    fun record(out: ConvOut2) {
        rounds++
        when (out.dim) {
            Dim2.LENGTH -> lengthCount++
            Dim2.MASS -> massCount++
            Dim2.TEMPERATURE -> tempCount++
            null -> Unit
        }
        when (out.mark) {
            ConvMark2.PLAIN -> plainCount++
            ConvMark2.ASSUMED -> assumedCount++
            ConvMark2.CLAMPED -> clampedCount++
            ConvMark2.INVALID -> invalidCount++
        }
    }

    /** 取当前计数只读快照。 */
    fun snapshot(): UnitConv2Stats2 = UnitConv2Stats2.snapshot(
        rounds = rounds,
        lengthCount = lengthCount,
        massCount = massCount,
        tempCount = tempCount,
        plainCount = plainCount,
        assumedCount = assumedCount,
        clampedCount = clampedCount,
        invalidCount = invalidCount,
    )
}
