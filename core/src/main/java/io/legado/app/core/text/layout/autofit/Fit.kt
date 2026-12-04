package io.legado.app.core.text.layout.autofit

/**
 * 单行字号试落裁决（不可变）。
 *
 * 〔档位口径〕
 *  - [NoNeed]：所需宽已在可用宽之内，原样落位，不降字号。
 *  - [Accepted]：某一档倍率下放得下，落定字号、命中倍率与降档数。
 *  - [Exhausted]：全档仍放不下，回原字号交断字 / 换列；本层不许压到下限以下。
 *  - [Invalid]：可用宽非正，版面模型非法，无法折算。
 */
sealed class FitVerdict {

    /** 放得下，不缩。 */
    data class NoNeed(val size: Double) : FitVerdict()

    /**
     * 缩字号后放得下。
     *
     * @param size 落定字号（基准字号 × 命中倍率）。
     * @param scale 命中倍率。
     * @param rungIndex 命中档在阶梯中的下标，从 0 起。
     * @param stepDown 实际降档数，等于下标 + 1。
     */
    data class Accepted(
        val size: Double,
        val scale: Double,
        val rungIndex: Int,
        val stepDown: Int,
    ) : FitVerdict()

    /**
     * 全档放不下，回原字号。
     *
     * @param size 原字号；绝不返回低于下限倍率的字号。
     * @param attemptedSteps 已试过的档数，供上层判断是否换列。
     */
    data class Exhausted(val size: Double, val attemptedSteps: Int) : FitVerdict()

    /** 可用宽非正，模型非法。 */
    object Invalid : FitVerdict()
}

/**
 * 逐档试落：阶梯由柔到刚，取首个放得下的档；试完仍不行就明确回报失败。
 *
 * 〔为什么不无限缩字〕候选档来自有限阶梯，循环只走一遍下标；下限由阶梯与预算双重兜底，
 * 落定字号不会跌破 `budget.minScale`。降不动即返回 [FitVerdict.Exhausted]，局面交回断字 / 换列层。
 */
object Fit {

    /**
     * 按阶梯试落一行。
     *
     * @param needWidth 未缩前所需宽（px）。
     * @param availWidth 本行可用宽（px）；≤0 判 [FitVerdict.Invalid]。
     * @param baseSize 基准字号。
     * @param ladder 候选倍率阶梯（由柔到刚）。
     * @param budget 生效预算；档数上限与字号下限在此收口。
     */
    fun fit(
        needWidth: Double,
        availWidth: Double,
        baseSize: Double,
        ladder: List<Double>,
        budget: AutoFitBudget,
    ): FitVerdict {
        if (availWidth <= 0.0) return FitVerdict.Invalid
        if (needWidth <= availWidth) return FitVerdict.NoNeed(baseSize)

        val limit = ladder.take(budget.maxStepDown.coerceAtLeast(0))
        var hitIndex = -1
        limit.forEachIndexed { index, scale ->
            if (hitIndex < 0 && scale >= budget.minScale && needWidth * scale <= availWidth) {
                hitIndex = index
            }
        }

        if (hitIndex >= 0) {
            val scale = limit[hitIndex]
            return FitVerdict.Accepted(
                size = baseSize * scale,
                scale = scale,
                rungIndex = hitIndex,
                stepDown = hitIndex + 1,
            )
        }
        return FitVerdict.Exhausted(size = baseSize, attemptedSteps = limit.size)
    }
}
