package io.legado.app.core.text.layout.dither

import kotlin.math.abs

/**
 * 矩阵周期接缝校验：检查左右、上下边界首尾相接处是否连续。
 *
 * 〔为什么查接缝〕抖动矩阵按坐标周期平铺；若末列与首列、末行与首行不衔接，
 * 平铺边界会露出一条可见网格，比色带更扎眼。
 * 〔判据口径〕水平缝逐行比首列与末列，垂直缝逐列比首行与末行；
 * 最大跳变记 [SeamResult.maxJump]，跳变为 0 标 [SeamStatus.SEAMLESS]，否则标 [SeamStatus.SEAM]。
 * 空矩阵不参与平铺，直接记 seam。
 * 本件只做边界比对，不生成或改写矩阵。
 */
object SeamCheck {

    /**
     * 校验一个矩阵的周期接缝。
     *
     * @param matrix 逐行矩阵；行列均可为任意边长，按实际尺寸比对。
     */
    fun seam(matrix: List<List<Int>>): SeamResult {
        val rows = matrix.size
        val cols = matrix.firstOrNull()?.size ?: 0
        if (rows == 0 || cols == 0) {
            return SeamResult(size = 0, maxJump = 0, horizontalJump = 0, verticalJump = 0, status = SeamStatus.SEAM)
        }

        var horizontalJump = 0
        for (y in 0 until rows) {
            val row = matrix[y]
            val edge = abs(row.first() - row.last())
            if (edge > horizontalJump) horizontalJump = edge
        }

        var verticalJump = 0
        for (x in 0 until cols) {
            val edge = abs(matrix.first()[x] - matrix.last()[x])
            if (edge > verticalJump) verticalJump = edge
        }

        val maxJump = maxOf(horizontalJump, verticalJump)
        val status = if (maxJump == 0) SeamStatus.SEAMLESS else SeamStatus.SEAM
        return SeamResult(
            size = rows,
            maxJump = maxJump,
            horizontalJump = horizontalJump,
            verticalJump = verticalJump,
            status = status,
        )
    }
}

/** 接缝状态：周期连续 / 边界存在跳变。 */
enum class SeamStatus {
    /** 首尾行列相接无跳变，可周期平铺。 */
    SEAMLESS,

    /** 边界存在跳变，平铺会露网格。 */
    SEAM,
}

/**
 * 一次接缝校验结果。
 *
 * @property size 矩阵行数；空矩阵为 0。
 * @property maxJump 水平 / 垂直缝中的最大跳变。
 * @property horizontalJump 左右边界逐行跳变的最大值。
 * @property verticalJump 上下边界逐列跳变的最大值。
 * @property status 连续或不连续。
 */
data class SeamResult(
    val size: Int,
    val maxJump: Int,
    val horizontalJump: Int,
    val verticalJump: Int,
    val status: SeamStatus,
)
