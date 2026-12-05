package io.legado.app.core.a2.syllable2

/**
 * 音节切分画像只读快照。
 *
 * 为什么按三态与音节总数分列：上层要对账「切了多少词、出了多少音节段、
 * 直出 / 推定 / 夹取 / 非法各几例」，混在一个切词总数里无法分桶定位。
 *
 * @property rounds 切词调用轮次
 * @property splitCount 出音节段成功数（含推定与夹取，不含非法）
 * @property syllableTotal 累计音节段个数
 * @property plainCount 直出条数
 * @property assumedCount 推定条数
 * @property clampedCount 夹取条数
 * @property invalidCount 非法条数
 */
data class Syllable2Stats2(
    val rounds: Int,
    val splitCount: Int,
    val syllableTotal: Int,
    val plainCount: Int,
    val assumedCount: Int,
    val clampedCount: Int,
    val invalidCount: Int,
) {

    companion object {
        /** 空基线：各项归零，避免下游对 null 快照拆字段。 */
        val Empty: Syllable2Stats2 = Syllable2Stats2(0, 0, 0, 0, 0, 0, 0)

        /** 由各计数直接组帧。 */
        fun snapshot(
            rounds: Int,
            splitCount: Int,
            syllableTotal: Int,
            plainCount: Int,
            assumedCount: Int,
            clampedCount: Int,
            invalidCount: Int,
        ): Syllable2Stats2 = Syllable2Stats2(
            rounds = rounds,
            splitCount = splitCount,
            syllableTotal = syllableTotal,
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
class Syllable2Stats2Recorder {

    private var rounds = 0
    private var splitCount = 0
    private var syllableTotal = 0
    private var plainCount = 0
    private var assumedCount = 0
    private var clampedCount = 0
    private var invalidCount = 0

    /** 上报一次切分回执。 */
    fun record(out: SyllableOut2) {
        rounds++
        if (out.mark != SyllMark2.INVALID) splitCount++
        syllableTotal += out.count
        when (out.mark) {
            SyllMark2.PLAIN -> plainCount++
            SyllMark2.ASSUMED -> assumedCount++
            SyllMark2.CLAMPED -> clampedCount++
            SyllMark2.INVALID -> invalidCount++
        }
    }

    /** 取当前计数只读快照。 */
    fun snapshot(): Syllable2Stats2 = Syllable2Stats2.snapshot(
        rounds = rounds,
        splitCount = splitCount,
        syllableTotal = syllableTotal,
        plainCount = plainCount,
        assumedCount = assumedCount,
        clampedCount = clampedCount,
        invalidCount = invalidCount,
    )
}
