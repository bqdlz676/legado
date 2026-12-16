package io.legado.app.core.text.layout.columnsweep

import kotlin.math.floor

/**
 * 列定位回执。
 *
 * @property col 落点列号（0 起）；invalid 时记 0。
 * @property offsetPx 落点相对列左沿的像素偏移；inGap 时为到最近列沿的距离。
 * @property flag 裁决标记。
 */
data class ColumnIndexResult(
    val col: Int,
    val offsetPx: Int,
    val flag: Flag,
) {
    /** 定位裁决：列内 / 非法几何 / 越界钳制 / 落缝。 */
    enum class Flag { VALID, INVALID, CLAMPED, IN_GAP }
}

/**
 * 视口列几何：列宽 [colW]、列间缝 [gapCol]、列数 [count]。
 *
 * 〔口径〕colW ≤ 0 或 count ≤ 0 判 [Flag.INVALID] 返空几何；gapCol < 0 钳 0 标 [Flag.CLAMPED]。
 * 列 i 占据半开区间 [i·step, i·step + colW)，step = colW + gapCol；缝在列尾与下一列首之间。
 * 本件只算 x 落在哪一列，不平移视口、不排字、不绑字号主题。
 */
data class Column(
    val colW: Int,
    val gapCol: Int,
    val count: Int,
    val flags: Set<Flag>,
) {
    /** 规格裁决：非法回落 / 负缝钳制。 */
    enum class Flag { INVALID, CLAMPED }

    val isValid: Boolean get() = !flags.contains(Flag.INVALID)

    /** 列节拍（列宽 + 列间缝）；非法几何记 0，避免后续平移除到零。 */
    val step: Int get() = if (isValid) colW + gapCol else 0

    companion object {
        /**
         * 归一化构造：逐条钳制并记账标记。
         *
         * @param colW 单列宽；≤0 判 invalid 返空几何。
         * @param gapCol 列间缝；<0 钳 0 并标 clamped。
         * @param count 列数；≤0 判 invalid 返空几何。
         */
        fun of(colW: Int, gapCol: Int, count: Int): Column {
            val flags = mutableSetOf<Flag>()
            if (colW <= 0 || count <= 0) {
                flags += Flag.INVALID
                return Column(0, 0, 0, flags)
            }
            var gap = gapCol
            if (gap < 0) {
                flags += Flag.CLAMPED
                gap = 0
            }
            return Column(colW, gap, count, flags)
        }
    }

    /**
     * 给 x 定位列号。
     *
     * 〔越界〕x < 0 钳回首列、x ≥ pageW 钳到末列，标 [ColumnIndexResult.Flag.CLAMPED]；
     * 〔落缝〕x 落在列间缝内标 [ColumnIndexResult.Flag.IN_GAP]，返最近列与到最近列沿的距离；
     * 缝内等距归左列（规则写死，不随触摸方向摇摆）。
     */
    fun colIndex(x: Int, pageW: Int): ColumnIndexResult {
        if (!isValid) return ColumnIndexResult(0, 0, ColumnIndexResult.Flag.INVALID)

        when {
            x < 0 -> return ColumnIndexResult(0, 0, ColumnIndexResult.Flag.CLAMPED)
            x >= pageW -> return ColumnIndexResult(count - 1, 0, ColumnIndexResult.Flag.CLAMPED)
        }

        val raw = floor(x.toDouble() / step).toInt()
        val col = raw.coerceIn(0, count - 1)
        val local = x - col * step

        if (local < colW) {
            return ColumnIndexResult(col, local, ColumnIndexResult.Flag.VALID)
        }

        val toLeft = local - colW
        val right = col + 1
        if (right >= count) {
            // 末列之后是版心尾缝，右侧无列可归，落回末列。
            return ColumnIndexResult(col, toLeft, ColumnIndexResult.Flag.IN_GAP)
        }
        val toRight = step - local
        return if (toLeft <= toRight) {
            ColumnIndexResult(col, toLeft, ColumnIndexResult.Flag.IN_GAP)
        } else {
            ColumnIndexResult(right, toRight, ColumnIndexResult.Flag.IN_GAP)
        }
    }
}
