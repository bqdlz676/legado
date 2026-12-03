package io.legado.app.core.text.layout.bookear

/**
 * 书耳规格：版心外侧贴书口的竖窄栏几何、栏内字号与镜像开关。
 *
 * 〔宁可不画也不压正文〕widthPx / heightPx ≤0 判 invalid 且 drawNone=true：
 * 栏缝不存在时硬画只会咬进正文列，本层不猜挤一挤，由上层留空或另寻落位。
 * 〔字号回落口径〕charSizePx ≤0 回落 minCharPx；minCharPx ≤0 钳默认下限；
 * 低于下限的字看不清，与不放等价。
 * 〔过紧口径〕栏宽不足一个字宽标 tooTight；singleColumn 表示缩到下限字号后
 * 是否还容得下单字列。
 *
 * @property widthPx 栏宽（px）；≤0 时 drawNone。
 * @property heightPx 栏高（px）；≤0 时 drawNone。
 * @property topPx 栏顶距版心顶偏移（px），由上层注入。
 * @property mirror 对开对读时是否按奇偶页内外互换。
 * @property charSizePx 回落裁决后的栏内字号（px）。
 * @property minCharPx 可读字号下限（px），钳后 >0。
 * @property invalid 几何或原始字号坏配置（宽度 / 高度 / 原始字号 ≤0）。
 * @property drawNone 几何不可用：上层不应画书耳。
 * @property tooTight 栏宽不足一个原始字宽。
 * @property singleColumn 缩到下限字号后仍容得下单字列。
 */
data class EarSpec(
    val widthPx: Float,
    val heightPx: Float,
    val topPx: Float,
    val mirror: Boolean,
    val charSizePx: Float,
    val minCharPx: Float,
    val invalid: Boolean,
    val drawNone: Boolean,
    val tooTight: Boolean,
    val singleColumn: Boolean,
) {

    companion object {

        /** 可读字号默认下限（px）：minCharPx ≤0 时钳到此值。 */
        const val DEFAULT_MIN_CHAR_PX: Float = 10f

        /** 原始字号与下限同时坏配置时的兜底字号（px）。 */
        const val DEFAULT_CHAR_SIZE_PX: Float = 14f

        /**
         * 由原始几何与字号构造规格；坏配置只回落、不抛异常。
         *
         * @param widthPx 栏宽（px），≤0 判 invalid 返 none。
         * @param heightPx 栏高（px），≤0 判 invalid 返 none。
         * @param topPx 栏顶偏移（px）。
         * @param mirror 是否按奇偶页内外互换。
         * @param charSizePx 原始栏内字号（px），≤0 回落 minCharPx。
         * @param minCharPx 可读下限字号（px），≤0 钳 [DEFAULT_MIN_CHAR_PX]。
         */
        fun of(
            widthPx: Float,
            heightPx: Float,
            topPx: Float,
            mirror: Boolean,
            charSizePx: Float,
            minCharPx: Float,
        ): EarSpec {
            val geomInvalid = widthPx <= 0f || heightPx <= 0f
            val safeMin = if (!minCharPx.isFinite() || minCharPx <= 0f) {
                DEFAULT_MIN_CHAR_PX
            } else {
                minCharPx
            }
            val charBad = !charSizePx.isFinite() || charSizePx <= 0f
            val safeChar = when {
                !charBad -> charSizePx
                safeMin > 0f -> safeMin
                else -> DEFAULT_CHAR_SIZE_PX
            }
            val tooTight = !geomInvalid && widthPx < safeChar
            val singleColumn = !geomInvalid && safeMin <= widthPx
            return EarSpec(
                widthPx = widthPx.coerceAtLeast(0f),
                heightPx = heightPx.coerceAtLeast(0f),
                topPx = topPx,
                mirror = mirror,
                charSizePx = safeChar,
                minCharPx = safeMin,
                invalid = geomInvalid || charBad,
                drawNone = geomInvalid,
                tooTight = tooTight,
                singleColumn = singleColumn,
            )
        }
    }
}
