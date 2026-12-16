package io.legado.app.core.text.layout.motion

import kotlin.math.abs

/**
 * 滚动停驻结果：吸到整行后的落点偏移与残余。
 *
 * @property snappedOffset 应落的整行偏移（px，纸带坐标，不低于 0）。
 * @property residual 残余 = 当前偏移 − 落点偏移；吸回为正、进位为负，绝对值不超过半行。
 */
data class SnapResult(
    val snappedOffset: Int,
    val residual: Int,
) {
    companion object {
        /**
         * 按整行吸附当前偏移。
         *
         * 口径：与上一行的距离 ≤ 半行吸回上一行，> 半行进位下一行；恰好半行按吸回收口。
         * 残余速度只定方向偏好：向前余速带 frac>0 即进位，向后余速吸回当前行；零余速走
         * 半行就近规则。为什么速度只偏向不改阈值：阈值过大吞小甩动、过小又在行间来回跳，
         * 半行就近是防抖动的中性口径，方向偏交给速度符号表达。
         *
         * @param offset 当前滚动偏移（px）。
         * @param rowHeight 行高（px）；非正按 1 收口，防除零。
         * @param velocity 甩动余速（px/步），正负定方向，0 表示已停。
         */
        fun snap(offset: Int, rowHeight: Int, velocity: Int = 0): SnapResult {
            val height = rowHeight.takeIf { it > 0 } ?: 1
            val floor = offset.floorDiv(height)
            val frac = offset - floor * height

            val targetRow = when {
                velocity > 0 -> if (frac > 0) floor + 1 else floor
                velocity < 0 -> floor
                frac * 2 <= height -> floor
                else -> floor + 1
            }
            val snapped = (targetRow * height).coerceAtLeast(0)
            return SnapResult(snappedOffset = snapped, residual = offset - snapped)
        }

        /** 残余绝对值：供统计平均残余，避免正负残余互相抵消。 */
        fun residualMagnitude(result: SnapResult): Int = abs(result.residual)
    }
}
