package io.legado.app.core.text.layout.colophon

/**
 * 卷末落款规格（不可变纯数据）：字身、行距、上部留白比例、印章边长。
 *
 * 〔钳制口径〕坏配置不抛异常，按最小有效档落版——卷末收束页是装饰性收尾，坏规格不该
 * 拖垮上层链路；被钳过的原始参数在 [clamped] 留痕，回执可回源，钳后值不回写用户偏好。
 *  - [charSizePx] ≤0 钳到 [DEFAULT_CHAR_SIZE]；
 *  - [topWhitespaceRatio] 越 [RATIO_MIN, RATIO_MAX] 钳到最近边界，非有限值一并回落；
 *  - [sealSizePx] ≤0 钳到两字宽（钳定后字身 ×2）；
 *  - [lineGapPx] 为负钳到 0：负行距会把柱高公式算成负高，先在规格层兜住。
 */
data class ColophonSpec(
    val charSizePx: Int,
    val lineGapPx: Int,
    val topWhitespaceRatio: Double,
    val sealSizePx: Int,
    val clamped: Boolean,
) {

    companion object {

        /** 字身缺省档（px）：坏字号回落到此档，保证落款仍可排字。 */
        const val DEFAULT_CHAR_SIZE: Int = 16

        /** 上部留白比例上下界：下限 0 不留白；上限 0.8，再大落款区被挤出屏。 */
        const val RATIO_MIN: Double = 0.0
        const val RATIO_MAX: Double = 0.8

        /**
         * 由申请值拼规格：先钳字身 / 行距 / 比例 / 印宽，再留痕 [clamped]。
         *
         * @param charSizePx 字身边长（px）；≤0 钳到 [DEFAULT_CHAR_SIZE]。
         * @param lineGapPx 柱内行距气口（px）；负值钳到 0。
         * @param topWhitespaceRatio 上部留白占页高比例；越界钳到最近边界，NaN / 无穷回落下限。
         * @param sealSizePx 印章边长（px）；≤0 钳到钳定字身 ×2。
         */
        fun of(
            charSizePx: Int,
            lineGapPx: Int,
            topWhitespaceRatio: Double,
            sealSizePx: Int,
        ): ColophonSpec {
            val charClamped = charSizePx <= 0
            val safeChar = if (charClamped) DEFAULT_CHAR_SIZE else charSizePx

            val gapClamped = lineGapPx < 0
            val safeGap = if (gapClamped) 0 else lineGapPx

            val ratioValid = topWhitespaceRatio.isFinite() &&
                topWhitespaceRatio >= RATIO_MIN && topWhitespaceRatio <= RATIO_MAX
            val ratioClamped = !ratioValid
            val safeRatio = when {
                !topWhitespaceRatio.isFinite() -> RATIO_MIN
                topWhitespaceRatio < RATIO_MIN -> RATIO_MIN
                topWhitespaceRatio > RATIO_MAX -> RATIO_MAX
                else -> topWhitespaceRatio
            }

            val sealClamped = sealSizePx <= 0
            val safeSeal = if (sealClamped) safeChar * 2 else sealSizePx

            return ColophonSpec(
                charSizePx = safeChar,
                lineGapPx = safeGap,
                topWhitespaceRatio = safeRatio,
                sealSizePx = safeSeal,
                clamped = charClamped || gapClamped || ratioClamped || sealClamped,
            )
        }
    }
}
