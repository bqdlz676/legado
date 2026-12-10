package io.legado.app.core.a2.starmag2

/**
 * 星等画像只读快照：换算次数、invisible/capped/clamped/invalid 计数、平均亮度与最亮星等。
 *
 * 为什么用不可变快照：亮度回执在星图链路里持续累加，直接暴露可变字段会让上层
 * 读到半更新状态；取快照时刻冻结一帧，对账基于同一帧数字。
 *
 * @param conversionCount 星等换算次数
 * @param invisibleCount 缩放过小不可见次数
 * @param cappedCount 半径超上限被钳制次数
 * @param clampedCount 星等越界被钳制次数
 * @param invalidCount 非法回执次数
 * @param avgBrightness 有效回执平均亮度；无有效记录时为 0，不除零
 * @param brightestMag 有效记录中最小星等（最亮）；无记录时为 null
 */
data class MagStats(
    val conversionCount: Long,
    val invisibleCount: Long,
    val cappedCount: Long,
    val clampedCount: Long,
    val invalidCount: Long,
    val avgBrightness: Double,
    val brightestMag: Double?,
) {

    /** 空基线：计数归零、均值 0、最亮星等 null，避免下游对 null 快照拆字段。 */
    companion object {
        val Empty: MagStats = MagStats(0, 0, 0, 0, 0, 0.0, null)
    }
}

/**
 * 可变累加器：星等回执与半径回执分录入账，取 [snapshot] 冻结一帧。
 * 本层只计数与求均值，亮度换算归 [Mag]，半径求解归 [Size]。
 */
class MagStatsRecorder {

    private var conversionCount = 0L
    private var invisibleCount = 0L
    private var cappedCount = 0L
    private var clampedCount = 0L
    private var invalidCount = 0L
    private var totalBrightness = 0.0
    private var validBrightnessCount = 0L
    private var brightest: Double? = null

    /**
     * 上报一次星等换算回执。
     * invalid 回执不计亮度、不参与最亮星等竞争；clamped 单独累计便于对账越界支路。
     */
    fun recordMagnitude(magnitude: Double, brightness: Double, clamped: Boolean, invalid: Boolean) {
        conversionCount++
        if (clamped) clampedCount++
        if (invalid) {
            invalidCount++
            return
        }
        totalBrightness += brightness
        validBrightnessCount++
        brightest = brightest?.let { minOf(it, magnitude) } ?: magnitude
    }

    /** 上报一次半径回执；invisible / capped / invalid 标记分别归集。 */
    fun recordSize(invisible: Boolean, capped: Boolean, invalid: Boolean) {
        if (invisible) invisibleCount++
        if (capped) cappedCount++
        if (invalid) invalidCount++
    }

    /** 取当前计数只读快照；平均亮度按有效换算记录摊，无记录返 0 不除零。 */
    fun snapshot(): MagStats {
        val avg = if (validBrightnessCount == 0L) 0.0 else totalBrightness / validBrightnessCount
        return MagStats(
            conversionCount = conversionCount,
            invisibleCount = invisibleCount,
            cappedCount = cappedCount,
            clampedCount = clampedCount,
            invalidCount = invalidCount,
            avgBrightness = avg,
            brightestMag = brightest,
        )
    }
}
