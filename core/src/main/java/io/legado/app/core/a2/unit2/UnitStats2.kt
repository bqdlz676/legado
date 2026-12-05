package io.legado.app.core.a2.unit2

/**
 * 单位换算画像只读快照。
 *
 * 为什么按量纲与状态分项计数：上层要对账「长度 / 重量 / 容量各换几次、推定 /
 * 钳制 / 非法各几处、年代未明几例」，混在一个换算总数里无法分桶定位。
 *
 * @param conversionCount 换算调用次数
 * @param plainCount 正常态回执个数
 * @param assumedCount 推定态回执个数
 * @param clampedCount 钳制态回执个数
 * @param invalidCount 非法态回执个数
 * @param lengthCount 长度换算次数
 * @param weightCount 重量换算次数
 * @param capacityCount 容量换算次数
 * @param eraUnknownCount 年代未明触发推定的次数
 */
data class UnitStats2(
    val conversionCount: Int,
    val plainCount: Int,
    val assumedCount: Int,
    val clampedCount: Int,
    val invalidCount: Int,
    val lengthCount: Int,
    val weightCount: Int,
    val capacityCount: Int,
    val eraUnknownCount: Int,
) {

    companion object {
        /** 空基线：各项归零，避免下游对 null 快照拆字段。 */
        val Empty: UnitStats2 = UnitStats2(0, 0, 0, 0, 0, 0, 0, 0, 0)

        /** 由各计数直接组帧。 */
        fun snapshot(
            conversionCount: Int,
            plainCount: Int,
            assumedCount: Int,
            clampedCount: Int,
            invalidCount: Int,
            lengthCount: Int,
            weightCount: Int,
            capacityCount: Int,
            eraUnknownCount: Int,
        ): UnitStats2 = UnitStats2(
            conversionCount = conversionCount,
            plainCount = plainCount,
            assumedCount = assumedCount,
            clampedCount = clampedCount,
            invalidCount = invalidCount,
            lengthCount = lengthCount,
            weightCount = weightCount,
            capacityCount = capacityCount,
            eraUnknownCount = eraUnknownCount,
        )
    }
}

/**
 * 可变累加器：换算回执就地递增，取 [snapshot] 冻结一帧上报。
 * 由上层按需持有，不构成模块级可变全局。
 */
class UnitStats2Recorder {

    private var conversionCount = 0
    private var plainCount = 0
    private var assumedCount = 0
    private var clampedCount = 0
    private var invalidCount = 0
    private var lengthCount = 0
    private var weightCount = 0
    private var capacityCount = 0
    private var eraUnknownCount = 0

    /** 上报一次换算回执。 */
    fun recordResult(mark: UnitMark2, kind: UnitKind2, eraUnknown: Boolean) {
        conversionCount++
        when (mark) {
            UnitMark2.PLAIN -> plainCount++
            UnitMark2.ASSUMED -> assumedCount++
            UnitMark2.CLAMPED -> clampedCount++
            UnitMark2.INVALID -> invalidCount++
        }
        when (kind) {
            UnitKind2.LENGTH -> lengthCount++
            UnitKind2.WEIGHT -> weightCount++
            UnitKind2.CAPACITY -> capacityCount++
        }
        if (eraUnknown) eraUnknownCount++
    }

    /** 取当前计数只读快照。 */
    fun snapshot(): UnitStats2 = UnitStats2.snapshot(
        conversionCount = conversionCount,
        plainCount = plainCount,
        assumedCount = assumedCount,
        clampedCount = clampedCount,
        invalidCount = invalidCount,
        lengthCount = lengthCount,
        weightCount = weightCount,
        capacityCount = capacityCount,
        eraUnknownCount = eraUnknownCount,
    )
}
