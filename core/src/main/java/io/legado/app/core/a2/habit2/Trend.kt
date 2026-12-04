package io.legado.app.core.a2.habit2

/**
 * 趋势判定结果方向：上升 / 平稳 / 下降。
 */
enum class TrendVerdict {
    /** 斜率显著为正：阅读时长走高。 */
    RISING,

    /** 斜率在阈值带内：时长持平。 */
    FLAT,

    /** 斜率显著为负：阅读时长走低。 */
    FALLING,
}

/**
 * 一条趋势样本：自然日序号 + 当日阅读分钟数。
 *
 * @param epochDay 自然日序号
 * @param minutes 当日阅读分钟数
 */
data class TrendSample(
    val epochDay: Long,
    val minutes: Long,
)

/**
 * 趋势判定结果：方向 + 稀疏/非法标记 + 斜率与样本基数。
 *
 * @param verdict 趋势方向；样本不足或参数非法时为 null
 * @param sparse 样本数不足近 N 日要求：不判方向，避免拿一两天波动下结论
 * @param invalid 窗口长度 N ≤ 0：参数非法，不判方向
 * @param slope 最小二乘斜率（分钟 / 日）；不判定时记 0
 * @param sampleSize 参与拟合的样本数
 */
data class TrendResult(
    val verdict: TrendVerdict?,
    val sparse: Boolean,
    val invalid: Boolean,
    val slope: Double,
    val sampleSize: Int,
)

/**
 * 趋势判定器：按近 N 日阅读分钟数的线性斜率判方向。
 *
 * 为什么用最小二乘斜率而不是首尾差值：首尾差值受单日极值拉动太大，拟合斜率
 * 照顾整条序列的走向，习惯趋势要看的是方向而不是某一天的起落。
 */
object Trend {

    /**
     * 默认平稳带宽：斜率绝对值 ≤ 1 分钟/日视为持平。
     *
     * 为什么带阈值而不是见正就升：日级分钟数有抖动，零附近的正负摆动不构成
     * 趋势；带宽外露为常量，上层可按数据颗粒度收紧或放宽。
     */
    const val DEFAULT_SLOPE_THRESHOLD: Double = 1.0

    /**
     * 判定 [samples] 的近 N 日趋势。
     *
     * 口径：
     * 1. 窗口长度 [n] ≤ 0 → invalid，不判方向；
     * 2. 同日样本合并分钟数后按日序取近 N 条；条数 < N → sparse，不判方向；
     * 3. 以样本序号为 x、分钟数为 y 做最小二乘拟合；
     * 4. 斜率 > 带宽判 RISING，< −带宽判 FALLING，带内判 FLAT；
     * 5. 拟合分母为 0（样本完全同位）时按平稳处理。
     */
    fun judge(
        samples: List<TrendSample>,
        n: Int,
        slopeThreshold: Double = DEFAULT_SLOPE_THRESHOLD,
    ): TrendResult {
        if (n <= 0) {
            return TrendResult(verdict = null, sparse = false, invalid = true, slope = 0.0, sampleSize = 0)
        }

        val byDay = LinkedHashMap<Long, Long>()
        for (sample in samples) {
            byDay[sample.epochDay] = byDay.getOrDefault(sample.epochDay, 0) + sample.minutes
        }
        val days = byDay.keys.sorted()
        val recent = days.takeLast(n)
        if (recent.size < n) {
            return TrendResult(verdict = null, sparse = true, invalid = false, slope = 0.0, sampleSize = recent.size)
        }

        val y = recent.map { byDay.getValue(it).toDouble() }
        val m = y.size
        val sx = m * (m - 1) / 2.0
        var sy = 0.0
        var sxy = 0.0
        var sxx = 0.0
        for (i in 0 until m) {
            sy += y[i]
            sxy += i * y[i]
            sxx += i.toDouble() * i
        }
        val denom = m * sxx - sx * sx
        val slope = if (denom == 0.0) 0.0 else (m * sxy - sx * sy) / denom

        val verdict = when {
            slope > slopeThreshold -> TrendVerdict.RISING
            slope < -slopeThreshold -> TrendVerdict.FALLING
            else -> TrendVerdict.FLAT
        }
        return TrendResult(verdict = verdict, sparse = false, invalid = false, slope = slope, sampleSize = m)
    }
}
