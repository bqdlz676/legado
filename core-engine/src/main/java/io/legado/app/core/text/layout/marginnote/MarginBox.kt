package io.legado.app.core.text.layout.marginnote

/**
 * 页边注位几何：全部尺寸由上层注入，本层不读全局字号、行距与版心边距。
 *
 * 〔宁可不放也不许压正文〕页边宽是版心外剩下的一条缝；缝宽 ≤0 时硬画批注只会咬到
 * 正文行，故判 invalid 返 [Status.NONE]，由上层决定留空或转脚注，本层不猜挤一挤。
 *
 * @property marginPx 版心外可用页边宽（px）；≤0 判 invalid。
 * @property minReadablePx 可读字号下限（px）；低于此值的字宁可降级也不画上屏。
 * @property charSizePx 批注原始字号（px）；≤0 判 invalid，后续除法不除零。
 * @property vertical 是否竖排；竖排时批注沿页边自上而下排，宽度口径仍取 [marginPx]。
 */
data class MarginBox(
    val marginPx: Float,
    val minReadablePx: Float,
    val charSizePx: Float,
    val vertical: Boolean,
) {

    enum class Status {

        /** 页边不可用（缝宽 ≤0 或字号 ≤0）：不放批注。 */
        NONE,

        /** 边宽低于可注入最小边宽：可能只剩单字列，由 [canHoldSingleColumn] 再判。 */
        NARROW,

        /** 边宽够容批注列加呼吸位。 */
        OK,
    }

    /** 可注入最小边宽：批注一列加一列呼吸位，默认可读字号 ×2。 */
    val minInjectablePx: Float
        get() = minReadablePx.coerceAtLeast(0f) * MIN_INJECTABLE_MULTIPLIER

    val status: Status = when {
        marginPx <= 0f || charSizePx <= 0f -> Status.NONE
        marginPx < minInjectablePx -> Status.NARROW
        else -> Status.OK
    }

    val isValid: Boolean get() = status != Status.NONE

    /**
     * 单字列能否放：边宽至少容下一个可读字；NONE 态一律不放。
     * 为什么单字列只对可读字号量：缩到可读下限以下的单列字看不清，与不放等价。
     */
    val canHoldSingleColumn: Boolean
        get() = isValid && marginPx >= minReadablePx.coerceAtLeast(0f)

    companion object {
        /** 可注入最小边宽相对可读字号的倍数：一列批注 + 一列呼吸位。 */
        const val MIN_INJECTABLE_MULTIPLIER = 2

        fun of(marginPx: Float, minReadablePx: Float, charSizePx: Float, vertical: Boolean): MarginBox =
            MarginBox(marginPx, minReadablePx, charSizePx, vertical)
    }
}
