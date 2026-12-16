package io.legado.app.core.text.layout.pagecheck

import kotlin.math.max

/**
 * 成品页体检：行盒。
 *
 * 坐标口径：[leftInset] / [rightInset] 为行左、右沿在版心坐标系中的 x 值（从版心左沿量起）；
 * [y] 为行顶在版心坐标系中的 y 值。越界只与版心比，不与纸面比；几何行由上游分页层折算喂入，
 * 本件不反查字形。
 *
 * @property lineIndex 行在页内序号（从 0 起）。
 * @property y 行顶 y。
 * @property height 行高。
 * @property leftInset 行左沿 x。
 * @property rightInset 行右沿 x。
 */
data class LineBox(
    val lineIndex: Int,
    val y: Float,
    val height: Float,
    val leftInset: Float,
    val rightInset: Float,
) {

    /** y <0 或行高 ≤0：脏行，跳过该行，不计越界也不计孤行。 */
    val invalid: Boolean
        get() = y < 0f || height <= 0f

    /** 左/右沿为负：钳回 0，并留 [clamped] 痕；负坐标是脏输入，但行仍参与其余体检。 */
    val clamped: Boolean
        get() = leftInset < 0f || rightInset < 0f

    /** 钳负后的左沿；负坐标不回贴给上层，只在体检内归零再比。 */
    val left: Float get() = max(0f, leftInset)

    /** 钳负后的右沿。 */
    val right: Float get() = max(0f, rightInset)

    /** 行底 y = 行顶 + 行高。 */
    val bottom: Float get() = y + height

    /** 行底越出版心高的量；未越界或脏行记 0。 */
    fun bottomOverflow(contentH: Float): Float =
        if (invalid) 0f else max(0f, bottom - contentH)

    /** 行右沿越出版心宽的量；未越界或脏行记 0。 */
    fun rightOverflow(contentW: Float): Float =
        if (invalid) 0f else max(0f, right - contentW)

    /** 行底掉到版心外（行掉到纸外，末行会被裁）。 */
    fun overbottom(contentH: Float): Boolean = bottomOverflow(contentH) > 0f

    /** 行右沿掉到版心外（字被裁到页面外）。 */
    fun overside(contentW: Float): Boolean = rightOverflow(contentW) > 0f
}
