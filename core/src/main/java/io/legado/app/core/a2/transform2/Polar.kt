package io.legado.app.core.a2.transform2

import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

/**
 * 极坐标点。
 *
 * 口径：极径非负，极角归一到 [0,360)，x 轴正方向为 0°、逆时针为正。
 *
 * @param radius 极径（负极径翻转后已取绝对值）
 * @param angleDeg 极角，[0,360)
 * @param flipped 输入极径为负，已取绝对值并把角度转 180°
 * @param origin 笛卡尔原点，方向无定义，角度记 0
 * @param invalid 输入判非法（负极径）留下的兜底痕迹
 */
data class PolarPoint(
    val radius: Double,
    val angleDeg: Double,
    val flipped: Boolean,
    val origin: Boolean,
    val invalid: Boolean,
)

/** 笛卡尔直角坐标点（极坐标回转结果）。 */
data class CartesianPoint(
    val x: Double,
    val y: Double,
    val flipped: Boolean,
    val invalid: Boolean,
)

/**
 * 笛卡尔与极坐标互转器。
 *
 * 为什么负极径要翻转角度：(-r, θ) 与 (r, θ+180°) 指向同一点；只取绝对值而不改角度，
 * 回转会落在反方向，故先转 180° 再归一。
 */
object PolarMapper {

    /** 弧度 → 角度换算系数。 */
    private const val TO_DEG: Double = 180.0 / PI

    /** 笛卡尔 → 极坐标；原点处方向无定义，标 origin 并记角度 0。 */
    fun toPolar(x: Double, y: Double): PolarPoint {
        val r = hypot(x, y)
        if (r == 0.0) {
            return PolarPoint(0.0, 0.0, flipped = false, origin = true, invalid = false)
        }
        val rawDeg = atan2(y, x) * TO_DEG
        val deg = ((rawDeg % 360.0) + 360.0) % 360.0
        return PolarPoint(r, deg, flipped = false, origin = false, invalid = false)
    }

    /** 极坐标 → 笛卡尔；负极径标 invalid/flipped，取绝对值并加 180° 后归一。 */
    fun toCartesian(radius: Double, angleDeg: Double): CartesianPoint {
        val invalid = radius < 0.0
        val r = if (invalid) -radius else radius
        val shifted = if (invalid) angleDeg + 180.0 else angleDeg
        val norm = ((shifted % 360.0) + 360.0) % 360.0
        val rad = norm / TO_DEG
        val x = r * cos(rad)
        val y = r * sin(rad)
        return CartesianPoint(x, y, flipped = invalid, invalid = invalid)
    }
}
