package io.legado.app.core.typescale.fit

/**
 * 版面预算回执（不可变）：屏宽、两侧内边距、每行字数在反解字号前的合法性核算。
 *
 * @property usableWidth 扣减左右内边距后的可用行宽；非法时为 0。
 * @property charsPerLine 核定的每行字数；非法时为 0。
 * @property valid 预算是否可用于反解字号。
 * @property reason 不可用原因；[valid] 为 true 时为空串。
 */
data class FitPlan(
    val usableWidth: Float,
    val charsPerLine: Int,
    val valid: Boolean,
    val reason: String,
) {
    companion object {
        const val REASON_NO_WIDTH: String = "width-non-positive"
        const val REASON_NO_CHARS: String = "chars-non-positive"
        const val REASON_PADDING: String = "padding-exceeds-width"
    }
}

/**
 * 预算核算：先把屏宽扣成可用行宽，再核定每行字数。
 *
 * 〔规则〕
 *  - 内边距为负按 0 计；左右边距之和超过屏宽时判非法，避免可用宽出现负值被误当超大字号。
 *  - 每行字数必须 ≥1；本层不替调用方猜字数，字数缺失走非法回执由上层兜底。
 */
object FitBudget {

    /** 扣减内边距后的可用行宽；屏宽 / 边距非法返回 0。 */
    fun usableWidth(screenWidth: Float, paddingLeft: Float, paddingRight: Float): Float {
        if (screenWidth <= 0f) return 0f
        val left = paddingLeft.coerceAtLeast(0f)
        val right = paddingRight.coerceAtLeast(0f)
        return (screenWidth - left - right).coerceAtLeast(0f)
    }

    /** 字数是否合法：至少一个字。 */
    fun validChars(charsPerLine: Int): Boolean = charsPerLine >= 1

    /** 一站式核算：返回 [FitPlan]，供反解层判空后再算字号。 */
    fun plan(
        screenWidth: Float,
        paddingLeft: Float,
        paddingRight: Float,
        charsPerLine: Int,
    ): FitPlan {
        if (screenWidth <= 0f) return FitPlan(0f, 0, valid = false, FitPlan.REASON_NO_WIDTH)
        val left = paddingLeft.coerceAtLeast(0f)
        val right = paddingRight.coerceAtLeast(0f)
        if (left + right >= screenWidth) {
            return FitPlan(0f, 0, valid = false, FitPlan.REASON_PADDING)
        }
        if (!validChars(charsPerLine)) {
            return FitPlan(screenWidth - left - right, 0, valid = false, FitPlan.REASON_NO_CHARS)
        }
        return FitPlan(screenWidth - left - right, charsPerLine, valid = true, reason = "")
    }
}
