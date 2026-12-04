package io.legado.app.core.a2.fontuse2

/**
 * 字体画像只读快照：回退次数、noFont/invalid 计数、平均字宽。
 *
 * @param fallbackCount 命中链上非首选（跳过过字体）的条数
 * @param noFont 整条链全部不可用、回落系统默认的条数
 * @param invalid 字宽/行高估算判 invalid 的条数
 * @param widthSamples 有效字宽估算条数（invalid 不计入分母）
 * @param averageWidth 有效估算的平均字宽；无样本为 0，不除零
 */
data class FontUseStats(
    val fallbackCount: Long,
    val noFont: Long,
    val invalid: Long,
    val widthSamples: Long,
    val averageWidth: Double,
) {

    companion object {
        /** 空基线：各项归零，避免下游对 null 快照拆字段。 */
        val Empty: FontUseStats = FontUseStats(0, 0, 0, 0, 0.0)
    }

    /** 命中链内字体的条数 = 样本中未回落系统默认的部分；noFont 不占命中分母。 */
    val resolvedCount: Long get() = widthSamples
}

/**
 * 可变累加器：回退选择与字宽估算结果就地上报，取 [snapshot] 冻结一帧。
 * 本层只计数与求均值，回退判定归 [Fallback]、比例判定归 [Metrics]。
 */
class FontUseStatsRecorder {

    private var fallback = 0L
    private var noFont = 0L
    private var invalid = 0L
    private var samples = 0L
    private var widthSum = 0.0

    /** 上报一次回退选择：首选命中不计回退；跳过过才算 fallback；全链缺失进 noFont。 */
    fun recordChoice(choice: FontChoice) {
        if (choice.noFont) {
            noFont++
            return
        }
        if (choice.skipped > 0) fallback++
    }

    /** 上报一次字宽估算；invalid 样本不进平均字宽分母——脏数据不进画像。 */
    fun recordWidth(width: WidthEstimate) {
        if (width.invalid) {
            invalid++
            return
        }
        samples++
        widthSum += width.widthPx
    }

    /** 上报一次行高估算：只记 invalid 支路，行高不进平均字宽。 */
    fun recordLineHeight(height: LineHeightEstimate) {
        if (height.invalid) invalid++
    }

    /** 取当前计数只读快照；平均字宽按有效样本摊，无样本返 0 不除零。 */
    fun snapshot(): FontUseStats {
        val avg = if (samples == 0L) 0.0 else widthSum / samples
        return FontUseStats(
            fallbackCount = fallback,
            noFont = noFont,
            invalid = invalid,
            widthSamples = samples,
            averageWidth = avg,
        )
    }
}
