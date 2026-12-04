package io.legado.app.core.a2.banner2

/**
 * 军旗阵列画像只读快照。
 *
 * @param flagCount 上报军旗总数
 * @param blankCount 无字占位旗（blank）次数
 * @param tieCount 尊卑并列（tie）次数
 * @param overflowCount 阵列越界（overflow）次数
 * @param invalidCount 行列口径非法被兜底（invalid）次数
 * @param avgDensity 平均阵列密度：旗数 / 槽位数，按阵列摊；无阵列记录为 0
 */
data class BannerStats(
    val flagCount: Long,
    val blankCount: Long,
    val tieCount: Long,
    val overflowCount: Long,
    val invalidCount: Long,
    val avgDensity: Double,
) {

    companion object {
        /** 空基线：计数归零、密度 0，避免下游对 null 快照拆字段。 */
        val Empty: BannerStats = BannerStats(0, 0, 0, 0, 0, 0.0)
    }
}

/**
 * 军旗累加器：旗目清单与阵列结果同条到达，就地递增后取快照冻结一帧。
 *
 * 为什么密度按阵列平均而不是总旗 / 总槽：各阵列槽位编制不同，混在一起摊会把
 * 稀疏大阵的低密度转嫁到密阵上；逐条记密度再平均，画像才反映每一阵的填充松紧。
 */
class BannerStatsRecorder {

    private var flagCount = 0L
    private var blankCount = 0L
    private var tieCount = 0L
    private var overflowCount = 0L
    private var invalidCount = 0L
    private var arrayCount = 0L
    private var densitySum = 0.0

    /**
     * 上报一组军旗与对应阵列：累计旗数、标记计数与阵内密度。
     */
    fun record(flags: List<BannerFlag>, array: ArrayResult) {
        flagCount += flags.size
        for (flag in flags) {
            if (flag.blank) blankCount++
            if (flag.tie) tieCount++
        }
        if (array.overflow) overflowCount++
        if (array.invalid) invalidCount++

        arrayCount++
        val density = if (array.slots.isEmpty()) 0.0 else flags.size.toDouble() / array.slots.size
        densitySum += density
    }

    /** 取当前计数只读快照；密度按阵列数摊，零记录返 0，不除零。 */
    fun snapshot(): BannerStats {
        val avg = if (arrayCount == 0L) 0.0 else densitySum / arrayCount
        return BannerStats(
            flagCount = flagCount,
            blankCount = blankCount,
            tieCount = tieCount,
            overflowCount = overflowCount,
            invalidCount = invalidCount,
            avgDensity = avg,
        )
    }
}
