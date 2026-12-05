package io.legado.app.core.a2.hmsfmt2

/**
 * 时分秒画像只读快照。
 *
 * 为什么按三态分列计数：上层要看时间串里有多少原件规范、多少靠空白 / 符号推定、
 * 多少越界钳制；混在一个「总数」里无法分桶对账，推定串会被当成原件放过。
 *
 * @property rounds 入账轮次（解析 + 生成合计）
 * @property parseCount 解析条数（含推定 / 钳制）
 * @property formatCount 生成规范形条数
 * @property plainCount 规范通过条数
 * @property assumedCount 推定条数（空白 / 正号 / 负号时长）
 * @property clampedCount 钳制条数（分 / 秒段夹回 0..59）
 * @property invalidCount 非法条数
 */
data class HmsFmtStats2(
    val rounds: Int,
    val parseCount: Int,
    val formatCount: Int,
    val plainCount: Int,
    val assumedCount: Int,
    val clampedCount: Int,
    val invalidCount: Int,
) {

    companion object {
        /** 空基线：各项归零，避免下游对 null 快照拆字段。 */
        val Empty: HmsFmtStats2 = HmsFmtStats2(0, 0, 0, 0, 0, 0, 0)

        /** 由各计数直接组帧。 */
        fun snapshot(
            rounds: Int,
            parseCount: Int,
            formatCount: Int,
            plainCount: Int,
            assumedCount: Int,
            clampedCount: Int,
            invalidCount: Int,
        ): HmsFmtStats2 = HmsFmtStats2(
            rounds = rounds,
            parseCount = parseCount,
            formatCount = formatCount,
            plainCount = plainCount,
            assumedCount = assumedCount,
            clampedCount = clampedCount,
            invalidCount = invalidCount,
        )
    }
}

/**
 * 可变累加器：解析与生成两条支路就地递增，取 [snapshot] 冻结一帧上报。
 * 本件为纯内存计数，无 IO、无线程、无可变全局。
 */
class HmsFmtStats2Recorder {

    private var rounds = 0
    private var parseCount = 0
    private var formatCount = 0
    private var plainCount = 0
    private var assumedCount = 0
    private var clampedCount = 0
    private var invalidCount = 0

    /** 上报一次解析回执。 */
    fun recordParse(out: HmsOut2) {
        rounds++
        parseCount++
        bucket(out.mark)
    }

    /** 上报一次生成回执。 */
    fun recordFormat(out: HmsOut2) {
        rounds++
        formatCount++
        bucket(out.mark)
    }

    private fun bucket(mark: HmsMark2) {
        when (mark) {
            HmsMark2.PLAIN -> plainCount++
            HmsMark2.ASSUMED -> assumedCount++
            HmsMark2.CLAMPED -> clampedCount++
            HmsMark2.INVALID -> invalidCount++
        }
    }

    /** 取当前计数只读快照。 */
    fun snapshot(): HmsFmtStats2 = HmsFmtStats2.snapshot(
        rounds = rounds,
        parseCount = parseCount,
        formatCount = formatCount,
        plainCount = plainCount,
        assumedCount = assumedCount,
        clampedCount = clampedCount,
        invalidCount = invalidCount,
    )
}
