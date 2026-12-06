package io.legado.app.core.graph.settle.stop

import kotlin.math.hypot

/**
 * 单节点单步位移样本（不可变纯数据，纯 JVM）。
 *
 * 为什么只记位移不记速度：收敛判据只关心本帧移动了多少，速度/动量归力迭代层；
 * 样本不可变，累计与判定都不回写原始帧。
 *
 * @param index 节点下标：回源锚点。
 * @param dx 本帧 x 位移；[dy] 同。
 */
data class MotionSample(
    val index: Int,
    val dx: Float,
    val dy: Float,
) {
    /** 位移长度；分量为 NaN 时记 0，不把 NaN 带进总位移。 */
    fun magnitude(): Float {
        if (dx.isNaN() || dy.isNaN()) return 0f
        return hypot(dx, dy)
    }
}
