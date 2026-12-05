package io.legado.app.core.a2.sci2

/**
 * 科学计数法画像只读快照。
 *
 * 为什么按三态分列计数：上层要看数值串里有多少原件规范、多少靠大小写 / 空白 / 裸数
 * 推定、多少越界钳制；混在一个「总数」里无法分桶对账，推定串会被当成原件放过。
 *
 * @property rounds 入账轮次（解析 + 生成合计）
 * @property parseCount 解析条数（含推定 / 钳制）
 * @property formatCount 生成规范形条数
 * @property plainCount 规范通过条数
 * @property assumedCount 推定条数（小写 e / 首尾空白 / 裸十进制）
 * @property clampedCount 钳制条数（超出有限范围到 ±MAX_VALUE）
 * @property invalidCount 非法条数
 */
data class SciStats2(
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
        val Empty: SciStats2 = SciStats2(0, 0, 0, 0, 0, 0, 0)

        /** 由各计数直接组帧。 */
        fun snapshot(
            rounds: Int,
            parseCount: Int,
            formatCount: Int,
            plainCount: Int,
            assumedCount: Int,
            clampedCount: Int,
            invalidCount: Int,
        ): SciStats2 = SciStats2(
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
class SciStats2Recorder {

    private var rounds = 0
    private var parseCount = 0
    private var formatCount = 0
    private var plainCount = 0
    private var assumedCount = 0
    private var clampedCount = 0
    private var invalidCount = 0

    /** 上报一次解析回执。 */
    fun recordParse(out: SciOut2) {
        rounds++
        parseCount++
        bucket(out.mark)
    }

    /** 上报一次生成回执。 */
    fun recordFormat(out: SciOut2) {
        rounds++
        formatCount++
        bucket(out.mark)
    }

    private fun bucket(mark: SciMark2) {
        when (mark) {
            SciMark2.PLAIN -> plainCount++
            SciMark2.ASSUMED -> assumedCount++
            SciMark2.CLAMPED -> clampedCount++
            SciMark2.INVALID -> invalidCount++
        }
    }

    /** 取当前计数只读快照。 */
    fun snapshot(): SciStats2 = SciStats2.snapshot(
        rounds = rounds,
        parseCount = parseCount,
        formatCount = formatCount,
        plainCount = plainCount,
        assumedCount = assumedCount,
        clampedCount = clampedCount,
        invalidCount = invalidCount,
    )
}
