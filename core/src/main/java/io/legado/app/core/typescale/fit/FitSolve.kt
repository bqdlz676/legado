package io.legado.app.core.typescale.fit

/**
 * 由屏宽与每行字数反解字号（纯计算，不读字形、不读系统度量）。
 *
 * 〔公式〕字号 = 可用行宽 /（每行字数 × 单字宽系数）。
 *  - [charAdvance]：单字宽占字号的比例；汉字整字口径取 1.0，西文混排可由上层按字宽表折算。
 *  - 可用行宽应由 [FitBudget.plan] 扣减内边距后传入；本层收到非正宽直接返回 0。
 *
 * 浮点容差：反解结果为连续量，后续夹取 / 对齐按档位容差处理；本层不做四舍五入。
 */
object FitSolve {

    /** 汉字整字宽系数：一字宽等于一字号。 */
    const val HAN_ADVANCE: Float = 1.0f

    /**
     * 反解候选字号；参数非法（宽非正、字数 ≤0、系数非正）返回 0，不抛异常。
     */
    fun solve(
        usableWidth: Float,
        charsPerLine: Int,
        charAdvance: Float = HAN_ADVANCE,
    ): Float {
        if (usableWidth <= 0f) return 0f
        if (charsPerLine <= 0) return 0f
        if (charAdvance <= 0f) return 0f
        return usableWidth / (charsPerLine * charAdvance)
    }
}
