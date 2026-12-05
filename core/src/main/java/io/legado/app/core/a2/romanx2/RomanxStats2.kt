package io.legado.app.core.a2.romanx2

/**
 * 罗马数字画像只读快照。
 *
 * 为什么按三态分列计数：上层要看章节号里有多少原件规范、多少靠大小写 / 空白
 * 推定、多少越界钳制；混在一个「总数」里无法分桶对账，推定串会被当成原件放过。
 *
 * @property rounds 互转轮次（整数转罗马 + 罗马转整数合计）
 * @property convertedCount 整数转罗马成功数（含钳制）
 * @property parsedCount 罗马转整数成功数（含推定）
 * @property plainCount 规范通过条数
 * @property assumedCount 推定条数（小写 / 首尾空白）
 * @property clampedCount 钳制条数（越界到 3999）
 * @property invalidCount 非法条数
 */
data class RomanxStats2(
    val rounds: Int,
    val convertedCount: Int,
    val parsedCount: Int,
    val plainCount: Int,
    val assumedCount: Int,
    val clampedCount: Int,
    val invalidCount: Int,
) {

    companion object {
        /** 空基线：各项归零，避免下游对 null 快照拆字段。 */
        val Empty: RomanxStats2 = RomanxStats2(0, 0, 0, 0, 0, 0, 0)

        /** 由各计数直接组帧。 */
        fun snapshot(
            rounds: Int,
            convertedCount: Int,
            parsedCount: Int,
            plainCount: Int,
            assumedCount: Int,
            clampedCount: Int,
            invalidCount: Int,
        ): RomanxStats2 = RomanxStats2(
            rounds = rounds,
            convertedCount = convertedCount,
            parsedCount = parsedCount,
            plainCount = plainCount,
            assumedCount = assumedCount,
            clampedCount = clampedCount,
            invalidCount = invalidCount,
        )
    }
}

/**
 * 可变累加器：转罗马与解析两条支路就地递增，取 [snapshot] 冻结一帧上报。
 * 本件为纯内存计数，无 IO、无线程、无可变全局。
 */
class RomanxStats2Recorder {

    private var rounds = 0
    private var convertedCount = 0
    private var parsedCount = 0
    private var plainCount = 0
    private var assumedCount = 0
    private var clampedCount = 0
    private var invalidCount = 0

    /** 上报一次整数转罗马回执。 */
    fun recordConvert(out: RomanxOut2) {
        rounds++
        if (out.value != null) convertedCount++
        bucket(out.mark)
    }

    /** 上报一次罗马转整数回执。 */
    fun recordParse(out: RomanxOut2) {
        rounds++
        if (out.value != null) parsedCount++
        bucket(out.mark)
    }

    private fun bucket(mark: RomanxMark2) {
        when (mark) {
            RomanxMark2.PLAIN -> plainCount++
            RomanxMark2.ASSUMED -> assumedCount++
            RomanxMark2.CLAMPED -> clampedCount++
            RomanxMark2.INVALID -> invalidCount++
        }
    }

    /** 取当前计数只读快照。 */
    fun snapshot(): RomanxStats2 = RomanxStats2.snapshot(
        rounds = rounds,
        convertedCount = convertedCount,
        parsedCount = parsedCount,
        plainCount = plainCount,
        assumedCount = assumedCount,
        clampedCount = clampedCount,
        invalidCount = invalidCount,
    )
}
