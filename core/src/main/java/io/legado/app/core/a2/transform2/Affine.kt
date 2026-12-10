package io.legado.app.core.a2.transform2

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/**
 * 2D 仿射变换结果。
 *
 * 映射口径：x' = a·x + b·y + e；y' = c·x + d·y + f。齐次坐标第三行恒为 (0,0,1)。
 *
 * @param a 第一行 x 系数
 * @param b 第一行 y 系数
 * @param c 第二行 x 系数
 * @param d 第二行 y 系数
 * @param e 水平平移量
 * @param f 垂直平移量
 * @param singular 行列式为 0、退化不可逆；逆变换已兜底为单位阵
 * @param wrapped 合成链中出现角度越界、已归一到 [0,360)
 */
data class AffineTransform(
    val a: Double,
    val b: Double,
    val c: Double,
    val d: Double,
    val e: Double,
    val f: Double,
    val singular: Boolean,
    val wrapped: Boolean,
) {
    /** 行列式；零表示平面被压成线或点，不可逆。 */
    val determinant: Double get() = a * d - b * c

    /** 顺向映射一个点，返回 (x', y')。 */
    fun map(x: Double, y: Double): Pair<Double, Double> =
        a * x + b * y + e to c * x + d * y + f

    companion object {
        /** 单位阵；无变换基线与奇异兜底共用。 */
        val Identity: AffineTransform =
            AffineTransform(1.0, 0.0, 0.0, 1.0, 0.0, 0.0, false, false)

        /** 角度 → 弧度换算系数。 */
        private const val TO_RAD: Double = PI / 180.0

        /** 行列式判零阈值：浮点合成后行列式不会恰好为 0，留小余量避免误判退化。 */
        private const val DET_EPS: Double = 1e-12

        /** 纯平移矩阵。 */
        fun translation(tx: Double, ty: Double): AffineTransform =
            AffineTransform(1.0, 0.0, 0.0, 1.0, tx, ty, false, false)

        /** 旋转矩阵；角度越界归一到 [0,360) 并标 wrapped。 */
        fun rotation(deg: Double): AffineTransform {
            val wrapped = deg < 0.0 || deg >= 360.0
            val norm = ((deg % 360.0) + 360.0) % 360.0
            val rad = norm * TO_RAD
            val c = cos(rad)
            val s = sin(rad)
            return AffineTransform(c, -s, s, c, 0.0, 0.0, false, wrapped)
        }

        /** 缩放矩阵；任一轴向为 0 时行列式为 0，标 singular。 */
        fun scale(sx: Double, sy: Double): AffineTransform {
            val singular = sx == 0.0 || sy == 0.0
            return AffineTransform(sx, 0.0, 0.0, sy, 0.0, 0.0, singular, false)
        }

        /** 错切矩阵：x 随 y 斜移、y 随 x 斜移。 */
        fun shear(shearX: Double, shearY: Double): AffineTransform =
            AffineTransform(1.0, shearX, shearY, 1.0, 0.0, 0.0, false, false)

        /**
         * 矩阵合成：先应用 [right]、再应用 [left]（M = L · R）。
         *
         * 为什么乘法顺序取 L·R：点列向量先被 R 变换再被 L 变换，合成矩阵自然左乘；
         * 顺序反了平移与旋转的耦合方向会整体颠倒。
         */
        fun compose(left: AffineTransform, right: AffineTransform): AffineTransform {
            val a = left.a * right.a + left.b * right.c
            val b = left.a * right.b + left.b * right.d
            val c = left.c * right.a + left.d * right.c
            val d = left.c * right.b + left.d * right.d
            val e = left.a * right.e + left.b * right.f + left.e
            val f = left.c * right.e + left.d * right.f + left.f
            val det = a * d - b * c
            return AffineTransform(
                a = a,
                b = b,
                c = c,
                d = d,
                e = e,
                f = f,
                singular = left.singular || right.singular || abs(det) < DET_EPS,
                wrapped = left.wrapped || right.wrapped,
            )
        }

        /**
         * 逆变换；行列式为 0 时不求逆，返回单位阵并标 singular。
         *
         * 为什么退化时回单位阵而不是抛错：上层链式变换不能因一条退化矩阵中断，
         * 单位阵是「不再改变点位置」的安全兜底，退化痕迹由 singular 外露供画像统计。
         */
        fun inverse(t: AffineTransform): AffineTransform {
            val det = t.determinant
            if (t.singular || abs(det) < DET_EPS) {
                return Identity.copy(singular = true)
            }
            val inv = 1.0 / det
            return AffineTransform(
                a = t.d * inv,
                b = -t.b * inv,
                c = -t.c * inv,
                d = t.a * inv,
                e = (t.b * t.f - t.e * t.d) * inv,
                f = (t.e * t.c - t.a * t.f) * inv,
                singular = false,
                wrapped = t.wrapped,
            )
        }
    }
}
