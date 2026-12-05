package io.legado.app.core.a2.attrs2

/**
 * 属性串解析画像只读快照。
 *
 * 为什么按形态分项计数：上层要对账「条目几个、引号包裹几个、重复键几个、
 * 空值几个」，混在一个条目总数里无法定位切分支路。
 *
 * @param rounds 解析轮次
 * @param entryCount 属性条目总数
 * @param quotedCount 引号包裹条目数
 * @param duplicateCount 重复出现条目数
 * @param emptyValueCount 空值条目数
 * @param assumedCount 推定态条目数
 * @param clampedCount 钳制态条目数
 * @param invalidCount 非法态属性串数
 */
data class Attrs2Stats2(
    val rounds: Int,
    val entryCount: Int,
    val quotedCount: Int,
    val duplicateCount: Int,
    val emptyValueCount: Int,
    val assumedCount: Int,
    val clampedCount: Int,
    val invalidCount: Int,
) {

    companion object {
        /** 空基线：各项归零，避免下游对 null 快照拆字段。 */
        val Empty: Attrs2Stats2 = Attrs2Stats2(0, 0, 0, 0, 0, 0, 0, 0)

        /** 由各计数直接组帧。 */
        fun snapshot(
            rounds: Int,
            entryCount: Int,
            quotedCount: Int,
            duplicateCount: Int,
            emptyValueCount: Int,
            assumedCount: Int,
            clampedCount: Int,
            invalidCount: Int,
        ): Attrs2Stats2 = Attrs2Stats2(
            rounds = rounds,
            entryCount = entryCount,
            quotedCount = quotedCount,
            duplicateCount = duplicateCount,
            emptyValueCount = emptyValueCount,
            assumedCount = assumedCount,
            clampedCount = clampedCount,
            invalidCount = invalidCount,
        )
    }
}

/**
 * 可变累加器：属性回执就地递增，取 [snapshot] 冻结一帧上报。
 */
class Attrs2Stats2Recorder {

    private var rounds = 0
    private var entryCount = 0
    private var quotedCount = 0
    private var duplicateCount = 0
    private var emptyValueCount = 0
    private var assumedCount = 0
    private var clampedCount = 0
    private var invalidCount = 0

    /** 上报一条属性串回执。 */
    fun recordResult(result: Attrs2Result2) {
        rounds++
        entryCount += result.entries.size
        quotedCount += result.entries.count { it.quoted }
        duplicateCount += result.entries.count { it.duplicate }
        emptyValueCount += result.entries.count { QuoteEscape2.isEmptyValue(it.value) }
        assumedCount += result.entries.count { it.mark == Attrs2Mark2.ASSUMED }
        clampedCount += result.entries.count { it.mark == Attrs2Mark2.CLAMPED }
        if (result.mark == Attrs2Mark2.INVALID) invalidCount++
    }

    /** 取当前计数只读快照。 */
    fun snapshot(): Attrs2Stats2 = Attrs2Stats2.snapshot(
        rounds = rounds,
        entryCount = entryCount,
        quotedCount = quotedCount,
        duplicateCount = duplicateCount,
        emptyValueCount = emptyValueCount,
        assumedCount = assumedCount,
        clampedCount = clampedCount,
        invalidCount = invalidCount,
    )
}
