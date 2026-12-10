package io.legado.app.core.a2.bearing2

import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

/**
 * 画布上的箭头分量。
 *
 * 坐标口径：正北向上、屏幕 y 轴向下；分量为单位向量（零长兜底时仍指向上方）。
 *
 * @param x 水平分量，右为正
 * @param y 垂直分量，下为正（向上为负）
 * @param zeroLen 输入为零长度，无法定向，兜底取向上
 */
data class ArrowVector(
    val x: Double,
    val y: Double,
    val zeroLen: Boolean,
)

/**
 * 箭头指向与画布坐标换算器。
 *
 * 为什么 y 取负余弦：罗盘角顺时针计量，画布 y 向下计量，两套方向相反；若直接用
 * cos 作 y，南北会镜像翻转，指北针会画成指南。故 y = -cos(θ)，x = sin(θ)。
 */
object ArrowMapper {

    /** 兜底向上向量；外露常量供对账层比对。 */
    val UP: ArrowVector = ArrowVector(x = 0.0, y = -1.0, zeroLen = true)

    /** 角度转弧度的换算系数。 */
    private const val TO_RAD: Double = Math.PI / 180.0

    /** 把角度包回 [0,360)，与罗经同一口径。 */
    private fun wrap360(deg: Double): Double = ((deg % 360.0) + 360.0) % 360.0

    /**
     * 由方位角 [angleDeg] 求单位箭头分量。
     *
     * 正北 0° → (0,-1)；正东 90° → (1,0)；正南 180° → (0,1)；正西 270° → (-1,0)。
     */
    fun fromBearing(angleDeg: Double): ArrowVector {
        val rad = wrap360(angleDeg) * TO_RAD
        return ArrowVector(x = sin(rad), y = -cos(rad), zeroLen = false)
    }

    /**
     * 由原始分量 (dx, dy) 归一为单位箭头。
     *
     * 零长度向量无法定向，标 zeroLen 并兜底取向上；不归零除，不产生 NaN。
     */
    fun fromVector(dx: Double, dy: Double): ArrowVector {
        val len = hypot(dx, dy)
        if (len == 0.0) return UP
        return ArrowVector(x = dx / len, y = dy / len, zeroLen = false)
    }
}
