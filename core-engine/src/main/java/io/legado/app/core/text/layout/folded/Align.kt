package io.legado.app.core.text.layout.folded

import kotlin.math.abs
import kotlin.math.max

/**
 * 左右对位校验结果。
 *
 * @property aligned 顶边、底边、行线起点三项差都在容差内
 * @property misaligned 任一项差超容差；[maxDiff] 为三项差的最大者
 * @property oneSide 左右任一侧为空，无法对读
 * @property topDiff 顶边纵坐标差
 * @property bottomDiff 底边纵坐标差
 * @property leadDiff 行线起点横坐标差
 * @property maxDiff 三项差的最大者
 * @property tolerance 生效容差（px）；输入 ≤0 时回落默认值
 */
data class AlignResult(
    val aligned: Boolean,
    val misaligned: Boolean,
    val oneSide: Boolean,
    val topDiff: Double,
    val bottomDiff: Double,
    val leadDiff: Double,
    val maxDiff: Double,
    val tolerance: Double,
)

/**
 * 左右页对位：对读时两页天头、地脚、行线起点必须齐平；三项差任一超容差即判错位。
 *
 * 〔容差口径〕tolerance ≤0 判非法，回落 [DEFAULT_TOLERANCE_PX]，不沿用 0 容差去咬浮点噪声。
 *
 * 〔坐标口径〕两侧矩形须先归一到各自页槽局部坐标，x 为版心距页沿的行线起点缩进；
 * 跨槽绝对横坐标不可直接相减，否则中缝宽度会被误判成错位。
 *
 * 〔单侧口径〕任一侧版心为空（null）时不比对，标 [oneSide]；错位偏差留 0，不计入最大偏差。
 */
object Align {

    /** 容差非法时的回落值：半像素内的错位视为排版抖动，不算错版。 */
    const val DEFAULT_TOLERANCE_PX = 0.5

    fun align(left: PageRect?, right: PageRect?, tolerance: Double): AlignResult {
        val tol = if (tolerance <= 0.0) DEFAULT_TOLERANCE_PX else tolerance

        if (left == null || right == null) {
            return AlignResult(
                aligned = false,
                misaligned = false,
                oneSide = true,
                topDiff = 0.0,
                bottomDiff = 0.0,
                leadDiff = 0.0,
                maxDiff = 0.0,
                tolerance = tol,
            )
        }

        val topDiff = abs(left.y - right.y)
        val bottomDiff = abs(left.bottom - right.bottom)
        val leadDiff = abs(left.x - right.x)
        val maxDiff = max(max(topDiff, bottomDiff), leadDiff)
        val aligned = maxDiff <= tol

        return AlignResult(
            aligned = aligned,
            misaligned = !aligned,
            oneSide = false,
            topDiff = topDiff,
            bottomDiff = bottomDiff,
            leadDiff = leadDiff,
            maxDiff = maxDiff,
            tolerance = tol,
        )
    }
}
