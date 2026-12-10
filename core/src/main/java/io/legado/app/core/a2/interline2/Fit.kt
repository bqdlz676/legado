package io.legado.app.core.a2.interline2

/**
 * 行距与字号联动（纯 JVM 内核，零平台依赖）。
 * 为什么联动件只出几何回执：行高是否超版心是纯几何判断，渲染层拿回执自贴；
 * 本件不读排版状态、不绑平台行高类型。
 */
object Fit {

    /**
     * 联动回执（不可变纯数据）。
     * @param size 字号（px）。
     * @param ratio 请求行距系数。
     * @param lineHeight 请求行高 = 字号 × 系数；invalid 时为 0。
     * @param pageHeight 版心高度（px）。
     * @param maxRatio 行高超页时可落版心的最大可行系数；未超页时等于请求系数。
     * @param tooTall 请求行高 > 版心高度，单行进不了版心。
     * @param invalid 字号 / 系数 / 版心高度任一非有限或 ≤0。
     */
    data class FitResult(
        val size: Float,
        val ratio: Float,
        val lineHeight: Float,
        val pageHeight: Float,
        val maxRatio: Float,
        val tooTall: Boolean,
        val invalid: Boolean,
    )

    /**
     * 收口联动计算。
     * @param size 字号；非有限或 ≤0 判 [FitResult.invalid]。
     * @param ratio 行距系数；非有限或 ≤0 判 [FitResult.invalid]。
     * @param pageHeight 版心高度；非有限或 ≤0 判 [FitResult.invalid]。
     */
    fun fit(size: Float, ratio: Float, pageHeight: Float): FitResult {
        if (!size.isFinite() || size <= 0f || !ratio.isFinite() || ratio <= 0f ||
            !pageHeight.isFinite() || pageHeight <= 0f
        ) {
            return FitResult(
                size = size, ratio = ratio, lineHeight = 0f, pageHeight = pageHeight,
                maxRatio = 0f, tooTall = false, invalid = true,
            )
        }
        val lineHeight = size * ratio
        val tooTall = lineHeight > pageHeight
        // 超页时反解最大可行系数 = 版心高 / 字号；字号大于版心时该值 <1，仍如实带回交上层兜底。
        val maxRatio = if (tooTall) pageHeight / size else ratio
        return FitResult(
            size = size, ratio = ratio, lineHeight = lineHeight, pageHeight = pageHeight,
            maxRatio = maxRatio, tooTall = tooTall, invalid = false,
        )
    }
}
