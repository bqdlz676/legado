package io.legado.app.core.text.layout.plate

import kotlin.math.floor

/**
 * 天头地脚比例（不可变纯数据）：古籍书页天头与地脚的高度比，默认「天三地二」(3:2)。
 * 本件只按比例反算上下留白像素，不持有绘制对象、不量真实字高。
 *
 * 〔非法口径〕任一比例 ≤0，或两数之和不为正（含 NaN / 负和）即判 [invalid]：
 * 坏比例不能进除法（除零 / 负比会把天头地脚算成负值），故回落默认 3:2 并留痕，
 * 回落值不回写用户偏好。
 *
 * @property headRatio 钳定后天头比例分量（>0）。
 * @property footRatio 钳定后地脚比例分量（>0）。
 * @property invalid 申请比例非法、已回落默认。
 */
data class MarginRatio(
    val headRatio: Double,
    val footRatio: Double,
    val invalid: Boolean,
) {

    /**
     * 按页高与基准行高反算上下留白。
     *
     * 〔分配口径〕页高先预留一行行高 [lineHeightPx] 作为版心基准占位，剩余可用高
     * 按 head:foot 比例分配；天头、地脚各自整数向下取整，两笔取整丢掉的零头汇总到
     * [PlateMargins.remainderPx]，不摊进任一边——余量必须可回源，否则多页逐页取整
     * 会累积错位（见报告 §二阶影响）。上层已知多行版心高时，应先扣版心高再调本件。
     *
     * 〔兜底口径〕页高 ≤0 或行高 ≥ 页高导致可用高非正时，上下留白与余量落 0，
     * 不吐负留白、不除零。
     */
    fun margins(pageH: Int, lineHeightPx: Int): PlateMargins {
        val freeH = pageH - lineHeightPx
        if (pageH <= 0 || freeH <= 0) {
            return PlateMargins(headPx = 0, footPx = 0, remainderPx = 0)
        }
        val sum = headRatio + footRatio
        val headRaw = freeH.toDouble() * headRatio / sum
        val footRaw = freeH.toDouble() * footRatio / sum
        val headPx = floor(headRaw).toInt()
        val footPx = floor(footRaw).toInt()
        val remainderPx = freeH - headPx - footPx
        return PlateMargins(
            headPx = headPx,
            footPx = footPx,
            remainderPx = remainderPx,
        )
    }

    companion object {

        /** 古籍通行默认比例：天头三、地脚二。 */
        const val DEFAULT_HEAD: Double = 3.0
        const val DEFAULT_FOOT: Double = 2.0

        /** 由申请比例拼规格：非法回落默认并标 [invalid]。 */
        fun of(headRatio: Double, footRatio: Double): MarginRatio {
            val valid = headRatio > 0.0 && footRatio > 0.0 && (headRatio + footRatio) > 0.0
            return if (valid) {
                MarginRatio(headRatio, footRatio, invalid = false)
            } else {
                MarginRatio(DEFAULT_HEAD, DEFAULT_FOOT, invalid = true)
            }
        }
    }
}

/**
 * 上下留白回执：天头、地脚像素（整数）与取整余量。
 *
 * @property headPx 天头留白（px，向下取整）。
 * @property footPx 地脚留白（px，向下取整）。
 * @property remainderPx 两笔取整零头（px，0..2），供上层按页序轮补，不参与本件分配。
 */
data class PlateMargins(
    val headPx: Int,
    val footPx: Int,
    val remainderPx: Int,
)
