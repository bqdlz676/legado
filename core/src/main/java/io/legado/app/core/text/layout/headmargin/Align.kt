package io.legado.app.core.text.layout.headmargin

import kotlin.math.ceil
import kotlin.math.max

/**
 * 书眉文字与正文列对齐结果：起列、占几列、越版心留痕。本件只算列位，不画坐标。
 *
 * 〔对齐口径〕
 *  - 横排（[vertical] = false）：文字从版心左起，起列为第 1 列。
 *  - 竖排（[vertical] = true）：列自右向左排，文字从版心右起，起列为最右一列。
 *  - 占列数 = 文字估算宽 ÷ 列距，向上取整：半列也要占整列，不许把字切在列缝里。
 *  - 占列数超过 [columnCount]：标 [overflow]，占列截到 [columnCount]——书眉压不进正文列，
 *    越界部分归上层缩字号 / 减题名，本件不把版心撑宽。
 *  - [columnCount] ≤0：判 [invalid]，返不对齐（起列 0、占列 0），不猜列数。
 *
 * 〔宽度口径〕字宽本层按全宽一字一列估算；真实比例宽由上层测量器回灌后再算一遍。
 */
data class Align(
    /** 竖排标记：true 右起，false 左起。 */
    val vertical: Boolean,
    /** 版心列数（钳前原值回传，非法时为 ≤0 原值）。 */
    val columnCount: Int,
    /** 起列（1 基）；非法时为 0。 */
    val startColumn: Int,
    /** 钳后占列数：越版心截到列数上限。 */
    val occupiedColumns: Int,
    /** 未截断前的原始占列数：仅供统计回源。 */
    val wantedColumns: Int,
    /** 原始占列超过版心列数，已截断。 */
    val overflow: Boolean,
    /** 列数或列距非法，对齐结果不可信。 */
    val invalid: Boolean,
) {

    companion object {

        /**
         * 按书写方向把书眉文字落到正文列上。
         *
         * @param band 书眉带（取方位与文字，本件不改写带内容）。
         * @param columnCount 版心列数；≤0 判 [invalid] 返不对齐。
         * @param colPitchPx 列距（px）；≤0 或非有限判 [invalid]。
         * @param textLen 题名字数；<0 按 0 计。
         * @param vertical 书写方向：true 竖排右起，false 横排左起。
         * @param charSizePx 字宽估算（px）；缺省按一列宽计，即一字一列。
         */
        fun align(
            band: Band,
            columnCount: Int,
            colPitchPx: Float,
            textLen: Int,
            vertical: Boolean,
            charSizePx: Float = colPitchPx,
        ): Align {
            val countInvalid = columnCount <= 0
            val pitchInvalid = !colPitchPx.isFinite() || colPitchPx <= 0f
            val sizeInvalid = !charSizePx.isFinite() || charSizePx <= 0f
            if (countInvalid || pitchInvalid || sizeInvalid) {
                return Align(
                    vertical = vertical,
                    columnCount = columnCount,
                    startColumn = 0,
                    occupiedColumns = 0,
                    wantedColumns = 0,
                    overflow = false,
                    invalid = true,
                )
            }

            val safeLen = max(0, textLen)
            val wanted = ceil(safeLen * charSizePx / colPitchPx).toInt()
            val overflow = wanted > columnCount
            val occupied = if (overflow) columnCount else wanted
            // 竖排列自右向左：第一列在最右；横排第一列在最左。
            val startColumn = if (vertical) columnCount else 1

            return Align(
                vertical = vertical,
                columnCount = columnCount,
                startColumn = startColumn,
                occupiedColumns = occupied,
                wantedColumns = wanted,
                overflow = overflow,
                invalid = false,
            )
        }
    }
}
