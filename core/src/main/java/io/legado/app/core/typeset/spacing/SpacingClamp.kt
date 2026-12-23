package io.legado.app.core.typeset.spacing

/**
 * 间距保护：小字号不加间距；间距上限夹到四分一字，避免宽档在小版心上被拉得过开。
 *
 * 口径：[fontSize] 与间距同单位；阈值为字号绝对值口径，调用方按自身单位传入。
 * 所有越界输入静默夹回合法区间，不抛异常。
 */
object SpacingClamp {

    /** 小字号下限：字号低于此值一律不加间距（单位与调用方字号一致）。 */
    const val MIN_FONT_SIZE: Float = 10f

    /** 单段间距占字号的上限比例（四分一字）。 */
    const val MAX_RATIO: Float = 0.25f

    /** 字号是否过小：过小返回 true，间距应归零。 */
    fun isFontTooSmall(fontSize: Float, minFontSize: Float = MIN_FONT_SIZE): Boolean =
        fontSize <= minFontSize

    /**
     * 夹取一段间距：字号过小返回 0；负值归零；上限按 [MAX_RATIO] 夹。
     */
    fun apply(
        raw: Float,
        fontSize: Float,
        minFontSize: Float = MIN_FONT_SIZE,
        maxRatio: Float = MAX_RATIO,
    ): Float {
        if (isFontTooSmall(fontSize, minFontSize)) return 0f
        if (raw <= 0f) return 0f
        val cap = fontSize * maxRatio.coerceIn(0f, 1f)
        return raw.coerceAtMost(cap)
    }
}
