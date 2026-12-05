package io.legado.app.core.a2.numfmt2

/**
 * 数字格式画像只读快照。
 *
 * 为什么按三态与通路分列：上层要看展示链路里有多少直出、多少参数推定回退、
 * 多少非法落空，以及科学计数通路占比；混在一个「格式化总数」里无法分桶对账。
 *
 * @property rounds 格式化轮次
 * @property formattedCount 出串成功数（含推定回退）
 * @property plainCount 直出条数
 * @property assumedCount 参数推定回退条数
 * @property invalidCount 非法条数
 * @property scientificCount 科学计数通路条数
 */
data class NumFmtStats2(
    val rounds: Int,
    val formattedCount: Int,
    val plainCount: Int,
    val assumedCount: Int,
    val invalidCount: Int,
    val scientificCount: Int,
) {

    companion object {
        /** 空基线：各项归零，避免下游对 null 快照拆字段。 */
        val Empty: NumFmtStats2 = NumFmtStats2(0, 0, 0, 0, 0, 0)

        /** 由各计数直接组帧。 */
        fun snapshot(
            rounds: Int,
            formattedCount: Int,
            plainCount: Int,
            assumedCount: Int,
            invalidCount: Int,
            scientificCount: Int,
        ): NumFmtStats2 = NumFmtStats2(
            rounds = rounds,
            formattedCount = formattedCount,
            plainCount = plainCount,
            assumedCount = assumedCount,
            invalidCount = invalidCount,
            scientificCount = scientificCount,
        )
    }
}

/**
 * 可变累加器：普通分组与科学计数两条通路就地递增，取 [snapshot] 冻结一帧上报。
 * 纯内存计数，无 IO、无线程、无可变全局。
 */
class NumFmtStats2Recorder {

    private var rounds = 0
    private var formattedCount = 0
    private var plainCount = 0
    private var assumedCount = 0
    private var invalidCount = 0
    private var scientificCount = 0

    /**
     * 上报一次格式化回执。
     * @param scientific true 表示该次走科学计数通路
     */
    fun record(out: FmtOut2, scientific: Boolean) {
        rounds++
        if (out.text != null) formattedCount++
        when (out.mark) {
            FmtMark2.PLAIN -> plainCount++
            FmtMark2.ASSUMED -> assumedCount++
            FmtMark2.CLAMPED -> Unit
            FmtMark2.INVALID -> invalidCount++
        }
        if (scientific) scientificCount++
    }

    /** 取当前计数只读快照。 */
    fun snapshot(): NumFmtStats2 = NumFmtStats2.snapshot(
        rounds = rounds,
        formattedCount = formattedCount,
        plainCount = plainCount,
        assumedCount = assumedCount,
        invalidCount = invalidCount,
        scientificCount = scientificCount,
    )
}
