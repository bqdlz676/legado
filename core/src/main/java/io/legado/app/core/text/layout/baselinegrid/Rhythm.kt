package io.legado.app.core.text.layout.baselinegrid

/**
 * 纵向节律栅格规格：基础行高 [basePx]、行间缝 [gapPx]、首行起点 [startPx]。
 *
 * 〔口径〕basePx ≤ 0 判 [Flag.INVALID] 回落默认基础行高；gapPx < 0 钳 0 标 [Flag.CLAMPED]；
 * startPx < 0 钳 0（负起点会把首行推出版心外）；步长 = 基础行高 + 行间缝，恒 > 0，
 * 原始步长 ≤ 0 时抬到 1 标 [Flag.RAISED]。本件只算栅格落位，不排字、不绑字号主题。
 */
data class Rhythm(
    val basePx: Int,
    val gapPx: Int,
    val startPx: Int,
    val flags: Set<Flag>,
) {

    /** 规格裁决标记：非法回落 / 负缝钳制 / 零步长抬升。 */
    enum class Flag { INVALID, CLAMPED, RAISED }

    /** 节律步长（行高 + 行间缝）；构造期已归一，取值恒 > 0。 */
    val step: Int get() = (basePx + gapPx).coerceAtLeast(1)

    companion object {
        /** 非法回落默认基础行高（px）。 */
        const val DEFAULT_BASE_PX: Int = 24

        /** 非法回落默认行间缝（px）。 */
        const val DEFAULT_GAP_PX: Int = 8

        /** 起点默认贴版心上沿（px）。 */
        const val DEFAULT_START_PX: Int = 0

        /**
         * 归一化构造：逐条钳制并记账标记。
         *
         * @param basePx 基础行高；≤0 回落 [DEFAULT_BASE_PX] 并标 invalid。
         * @param gapPx 行间缝；<0 钳 0 并标 clamped。
         * @param startPx 首行起点；<0 钳 0。
         */
        fun of(basePx: Int, gapPx: Int, startPx: Int): Rhythm {
            val flags = mutableSetOf<Flag>()
            val rawStep = basePx + gapPx

            var base = basePx
            if (base <= 0) {
                flags += Flag.INVALID
                base = DEFAULT_BASE_PX
            }

            var gap = gapPx
            if (gap < 0) {
                flags += Flag.CLAMPED
                gap = 0
            }

            var start = startPx
            if (start < 0) start = 0

            if (rawStep <= 0) flags += Flag.RAISED
            return Rhythm(base, gap, start, flags)
        }
    }
}
