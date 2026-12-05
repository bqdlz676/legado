package io.legado.app.core.a2.nparse2

/**
 * 数字解析画像只读快照。
 *
 * 为什么按通路与三态分列：上层要看目录 / 正文中带后缀、带百分比的条目占比，
 * 以及推定、反转、非法各桶数量；混在一个「解析总数」里无法分桶对账。
 *
 * @property rounds 解析轮次（单值 + 区间合计）
 * @property parsedCount 单值成功条数
 * @property rangeCount 区间回执条数
 * @property percentCount 带百分比条数
 * @property suffixCount 带单位后缀条数
 * @property assumedCount 推定条数（首尾空白剥离）
 * @property clampedCount 钳制条数（区间反转）
 * @property invalidCount 非法条数
 */
data class NparseStats2(
    val rounds: Int,
    val parsedCount: Int,
    val rangeCount: Int,
    val percentCount: Int,
    val suffixCount: Int,
    val assumedCount: Int,
    val clampedCount: Int,
    val invalidCount: Int,
) {

    companion object {
        /** 空基线：各项归零，避免下游对 null 快照拆字段。 */
        val Empty: NparseStats2 = NparseStats2(0, 0, 0, 0, 0, 0, 0, 0)

        /** 由各计数直接组帧。 */
        fun snapshot(
            rounds: Int,
            parsedCount: Int,
            rangeCount: Int,
            percentCount: Int,
            suffixCount: Int,
            assumedCount: Int,
            clampedCount: Int,
            invalidCount: Int,
        ): NparseStats2 = NparseStats2(
            rounds = rounds,
            parsedCount = parsedCount,
            rangeCount = rangeCount,
            percentCount = percentCount,
            suffixCount = suffixCount,
            assumedCount = assumedCount,
            clampedCount = clampedCount,
            invalidCount = invalidCount,
        )
    }
}

/**
 * 可变累加器：单值与区间两条支路就地递增，取 [snapshot] 冻结一帧上报。
 * 纯内存计数，无 IO、无线程、无可变全局。
 */
class NparseStats2Recorder {

    private var rounds = 0
    private var parsedCount = 0
    private var rangeCount = 0
    private var percentCount = 0
    private var suffixCount = 0
    private var assumedCount = 0
    private var clampedCount = 0
    private var invalidCount = 0

    /** 上报一个单值回执。 */
    fun recordNum(out: NumOut2) {
        rounds++
        if (out.value != null) parsedCount++
        if (out.percent) percentCount++
        if (out.suffix != null) suffixCount++
        bucket(out.mark)
    }

    /** 上报一个区间回执。 */
    fun recordRange(out: RangeOut2) {
        rounds++
        rangeCount++
        bucket(out.mark)
    }

    private fun bucket(mark: NparseMark2) {
        when (mark) {
            NparseMark2.PLAIN -> Unit
            NparseMark2.ASSUMED -> assumedCount++
            NparseMark2.CLAMPED -> clampedCount++
            NparseMark2.INVALID -> invalidCount++
        }
    }

    /** 取当前计数只读快照。 */
    fun snapshot(): NparseStats2 = NparseStats2.snapshot(
        rounds = rounds,
        parsedCount = parsedCount,
        rangeCount = rangeCount,
        percentCount = percentCount,
        suffixCount = suffixCount,
        assumedCount = assumedCount,
        clampedCount = clampedCount,
        invalidCount = invalidCount,
    )
}
