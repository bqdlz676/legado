package io.legado.app.core.compute.root2

import kotlin.math.abs

/**
 * 牛顿迭代结果。
 *
 * @param root 根的近似值；stall 退化后仍无括号可取时为 null
 * @param stalled 是否触发导数过小退化（stall）；退化时只做两步兜底缩步
 * @param iterations 总迭代步数（含兜底两步）
 */
data class NewtonResult(
    val root: Double?,
    val stalled: Boolean,
    val iterations: Int,
)

/**
 * 牛顿迭代求根器：x_{n+1} = x_n - f(x_n)/f'(x_n)。
 *
 * 口径与兜底：
 * - |f'(x)| 小于 [DERIV_EPS] 判 stall：不硬除以小导数，退化为在 x 邻域做两步
 *   二分式缩步；邻域两端仍同号则 root 为 null，绝不抛除零异常。
 * - f(x0) 本身取零直接返回 x0。
 * - tol ≤ 0、maxIter ≤ 0 退回默认值。
 */
object Newton {

    /** 导数绝对值下限：低于此值视为退化，避免除出巨大步长。 */
    const val DERIV_EPS: Double = 1.0e-12

    /** 默认容限。 */
    const val DEFAULT_TOL: Double = 1.0e-9

    /** 默认最大迭代。 */
    const val DEFAULT_ITER: Int = 50

    /**
     * 从 x0 出发用牛顿法求 f 的根；df 为 f 的导函数。
     */
    fun findRoot(
        f: (Double) -> Double,
        df: (Double) -> Double,
        x0: Double,
        tol: Double = DEFAULT_TOL,
        maxIter: Int = DEFAULT_ITER,
    ): NewtonResult {
        val tolFixed = if (tol > 0.0) tol else DEFAULT_TOL
        val iter = if (maxIter > 0) maxIter else DEFAULT_ITER
        var x = x0
        var fx = f(x)
        if (fx == 0.0) return NewtonResult(x, false, 0)
        var step = 0
        while (step < iter) {
            val dfx = df(x)
            if (abs(dfx) < DERIV_EPS) {
                return fallback(f, x, step)
            }
            val next = x - fx / dfx
            step++
            if (fx == 0.0 || abs(next - x) <= tolFixed) {
                return NewtonResult(next, false, step)
            }
            x = next
            fx = f(x)
        }
        return NewtonResult(x, false, step)
    }

    /** stall 兜底：以 x 为中心取单位邻域做两步二分式缩步；同号则返 null。 */
    private fun fallback(f: (Double) -> Double, x: Double, started: Int): NewtonResult {
        var lo = x - 1.0
        var hi = x + 1.0
        var flo = f(lo)
        var fhi = f(hi)
        if (flo * fhi > 0.0) return NewtonResult(null, true, started + 2)
        var step = 0
        while (step < 2) {
            val mid = (lo + hi) / 2.0
            val fm = f(mid)
            step++
            if (flo * fm < 0.0) {
                hi = mid
                fhi = fm
            } else {
                lo = mid
                flo = fm
            }
        }
        return NewtonResult((lo + hi) / 2.0, true, started + step)
    }
}
