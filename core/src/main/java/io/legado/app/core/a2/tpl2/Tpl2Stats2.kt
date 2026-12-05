package io.legado.app.core.a2.tpl2

/**
 * 模板替换画像只读快照。
 *
 * 为什么按形态分项计数：上层要对账「占位几个、命中替换几个、缺省兜底几个、
 * 非法占位几个」，混在一个占位总数里无法定位替换支路。
 *
 * @param rounds 渲染轮次
 * @param slotCount 占位总数
 * @param replacedCount 命中变量替换的占位数
 * @param missingCount 缺省走兜底串的占位数
 * @param illegalCount 非法占位数
 * @param assumedCount 推定态占位数
 * @param clampedCount 钳制态占位数
 * @param invalidCount 非法态模板数
 */
data class Tpl2Stats2(
    val rounds: Int,
    val slotCount: Int,
    val replacedCount: Int,
    val missingCount: Int,
    val illegalCount: Int,
    val assumedCount: Int,
    val clampedCount: Int,
    val invalidCount: Int,
) {

    companion object {
        /** 空基线：各项归零，避免下游对 null 快照拆字段。 */
        val Empty: Tpl2Stats2 = Tpl2Stats2(0, 0, 0, 0, 0, 0, 0, 0)

        /** 由各计数直接组帧。 */
        fun snapshot(
            rounds: Int,
            slotCount: Int,
            replacedCount: Int,
            missingCount: Int,
            illegalCount: Int,
            assumedCount: Int,
            clampedCount: Int,
            invalidCount: Int,
        ): Tpl2Stats2 = Tpl2Stats2(
            rounds = rounds,
            slotCount = slotCount,
            replacedCount = replacedCount,
            missingCount = missingCount,
            illegalCount = illegalCount,
            assumedCount = assumedCount,
            clampedCount = clampedCount,
            invalidCount = invalidCount,
        )
    }
}

/**
 * 可变累加器：模板回执就地递增，取 [snapshot] 冻结一帧上报。
 */
class Tpl2Stats2Recorder {

    private var rounds = 0
    private var slotCount = 0
    private var replacedCount = 0
    private var missingCount = 0
    private var illegalCount = 0
    private var assumedCount = 0
    private var clampedCount = 0
    private var invalidCount = 0

    /** 上报一条模板回执。 */
    fun recordResult(result: Tpl2Result2) {
        rounds++
        slotCount += result.slots.size
        replacedCount += result.replacedCount
        missingCount += result.missingCount
        illegalCount += result.illegalCount
        assumedCount += result.slots.count { it.mark == Tpl2Mark2.ASSUMED }
        clampedCount += result.slots.count { it.mark == Tpl2Mark2.CLAMPED }
        if (result.mark == Tpl2Mark2.INVALID) invalidCount++
    }

    /** 取当前计数只读快照。 */
    fun snapshot(): Tpl2Stats2 = Tpl2Stats2.snapshot(
        rounds = rounds,
        slotCount = slotCount,
        replacedCount = replacedCount,
        missingCount = missingCount,
        illegalCount = illegalCount,
        assumedCount = assumedCount,
        clampedCount = clampedCount,
        invalidCount = invalidCount,
    )
}
