package io.legado.app.core.a2.palette2

/**
 * 取色画像只读快照：量化次数、颜色数分布（最小/最大/平均）、achromatic/clamped/invalid 计数。
 *
 * 为什么用不可变快照：计数在量化与挑选链路里持续累加，直接暴露可变字段会让
 * 上层读到半更新状态；取快照时刻冻结一帧，对账基于同一帧数字。
 *
 * @param quantizeCalls 有效量化调用次数
 * @param achromatic 全灰图标支路次数
 * @param clamped 像素不足被截断次数
 * @param invalid 请求颜色数非法次数
 * @param minColorCount 单次量化产出颜色数最小值；无量化为 0
 * @param maxColorCount 单次量化产出颜色数最大值；无量化为 0
 * @param averageColorCount 单次量化平均颜色数；无量化为 0，不除零
 */
data class PaletteStats(
    val quantizeCalls: Long,
    val achromatic: Long,
    val clamped: Long,
    val invalid: Long,
    val minColorCount: Int,
    val maxColorCount: Int,
    val averageColorCount: Double,
) {

    companion object {
        /** 空基线：七项归零，避免下游对 null 快照拆字段。 */
        val Empty: PaletteStats = PaletteStats(0, 0, 0, 0, 0, 0, 0.0)
    }
}

/**
 * 可变累加器：量化结果与挑选结果就地上报，取 [snapshot] 冻结一帧。
 * 本层只计数与求分布，分箱归 [Quantize]、主色加权归 [Pick]。
 */
class PaletteStatsRecorder {

    private var quantizeCalls = 0L
    private var achromatic = 0L
    private var clamped = 0L
    private var invalid = 0L
    private var countSum = 0L
    private var minCount = 0
    private var maxCount = 0

    /** 上报一次量化：累计调用与支路标记，并把实际颜色数纳入分布。 */
    fun recordQuantize(r: QuantizeResult) {
        quantizeCalls++
        if (r.invalid) invalid++
        if (r.clamped) clamped++
        countSum += r.actualCount
        if (quantizeCalls == 1L) {
            minCount = r.actualCount
            maxCount = r.actualCount
        } else {
            minCount = minOf(minCount, r.actualCount)
            maxCount = maxOf(maxCount, r.actualCount)
        }
    }

    /** 上报一次主色挑选：只统计全灰支路，普通主色不另立计数。 */
    fun recordPick(r: PickResult) {
        if (r.achromatic) achromatic++
    }

    /** 取当前计数只读快照；平均颜色数按量化次数摊，无调用返 0 不除零。 */
    fun snapshot(): PaletteStats {
        val avg = if (quantizeCalls == 0L) 0.0 else countSum.toDouble() / quantizeCalls
        return PaletteStats(
            quantizeCalls = quantizeCalls,
            achromatic = achromatic,
            clamped = clamped,
            invalid = invalid,
            minColorCount = minCount,
            maxColorCount = maxCount,
            averageColorCount = avg,
        )
    }
}
