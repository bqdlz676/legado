package io.legado.app.core.text.layout.titleblock

/**
 * 章首题规格：题块字号、字距、可排宽、行高与首行缩进。
 *
 * 〔坏配置回落口径〕charSizePx / lineHeightPx ≤0 判 [invalid] 并回落默认值：字号行高
 * 不可信时硬排只会咬乱行距栅格，本层不猜挤一挤，由上层按默认值兜底或另寻落位。
 * 〔字距钳制口径〕charGapPx <0 钳到 0 并标 [clamped]：负字距会让相邻字叠印，
 * 钳回 0 只记一次标记，不叠压 invalid。
 * 〔可排宽口径〕maxWidthPx ≤0 判 [invalid]，可排宽回落为「调用方传入」：题块宽随
 * 版心走，Wrap 调用时必须再校验传入的 availPx >0，本件不替调用方假定版心宽。
 *
 * @property charSizePx 回落裁决后的题字字号（px）。
 * @property charGapPx 钳制后的字距（px）；≥0。
 * @property maxWidthPx 题块可排宽（px）；≤0 表示由调用方传入 availPx。
 * @property lineHeightPx 回落裁决后的题行高（px）。
 * @property indentPx 首行缩进（px）；负值钳 0。
 * @property invalid 字号 / 行高 / 可排宽任一坏配置。
 * @property clamped 原始字距为负、已钳到 0。
 */
data class TitleSpec(
    val charSizePx: Float,
    val charGapPx: Float,
    val maxWidthPx: Float,
    val lineHeightPx: Float,
    val indentPx: Float,
    val invalid: Boolean,
    val clamped: Boolean,
) {

    companion object {

        /** 字号坏配置时的兜底字号（px）。 */
        const val DEFAULT_CHAR_SIZE_PX: Float = 18f

        /** 行高坏配置时的兜底行高（px）。 */
        const val DEFAULT_LINE_HEIGHT_PX: Float = 30f

        /** 可排宽占位：≤0 表示可排宽由调用方传入，不在本件假定版心宽。 */
        const val DEFERRED_WIDTH_PX: Float = 0f

        /**
         * 由原始几何与字号构造规格；坏配置只回落、不抛异常。
         *
         * @param charSizePx 原始题字字号（px），≤0 回落 [DEFAULT_CHAR_SIZE_PX]。
         * @param charGapPx 原始字距（px），<0 钳 0 标 [clamped]。
         * @param maxWidthPx 原始题块可排宽（px），≤0 判 [invalid] 并回落调用方传入。
         * @param lineHeightPx 原始题行高（px），≤0 回落 [DEFAULT_LINE_HEIGHT_PX]。
         * @param indentPx 原始首行缩进（px），<0 钳 0。
         */
        fun of(
            charSizePx: Float,
            charGapPx: Float,
            maxWidthPx: Float,
            lineHeightPx: Float,
            indentPx: Float,
        ): TitleSpec {
            val sizeBad = !charSizePx.isFinite() || charSizePx <= 0f
            val lineBad = !lineHeightPx.isFinite() || lineHeightPx <= 0f
            val widthBad = !maxWidthPx.isFinite() || maxWidthPx <= 0f
            val gapBad = !charGapPx.isFinite() || charGapPx < 0f
            val indentBad = !indentPx.isFinite() || indentPx < 0f

            return TitleSpec(
                charSizePx = if (sizeBad) DEFAULT_CHAR_SIZE_PX else charSizePx,
                charGapPx = if (gapBad) 0f else charGapPx,
                maxWidthPx = if (widthBad) DEFERRED_WIDTH_PX else maxWidthPx,
                lineHeightPx = if (lineBad) DEFAULT_LINE_HEIGHT_PX else lineHeightPx,
                indentPx = if (indentBad) 0f else indentPx,
                invalid = sizeBad || lineBad || widthBad,
                clamped = gapBad,
            )
        }
    }
}
