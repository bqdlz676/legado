package io.legado.app.core.compute.root2

import kotlin.math.abs

/**
 * 二分求根结果；root 为 null 表示区间未形成异号括号（noBracket），调用方不得拆空。
 *
 * @param root 根的近似值；无括号时为 null
 * @param iterations 实际迭代步数
 */
data class BisectResult(
    val root: Double?,
    val iterations: Int,
)

/**
 * 二分法求根器：利用中点逐次缩半区间。
 *
 * 口径与兜底：
 * - f(a)、f(b) 同号（乘积 > 0）判 noBracket，返回 null 不抛异常；
 * - 端点本身取零直接返回端点；
 * - tol ≤ 0、maxIter ≤ 0 退回默认值；区间两端相等时仅当端点取零才返回。
 */
object Bisect {

    /** 默认容限：区间宽度低于此值即收敛。 */
    const val DEFAULT_TOL: Double = 1.0e-9

    /** 默认最大迭代：50 步二分已缩到 1e-15 量级，足够收尾。 */
    const val DEFAULT_ITER: Int = 50

    /**
     * 在 [a, b] 上求 f 的根。
     *
     * @param f 目标函数
     * @param a 区间端点之一
     * @param b 区间另一端点
     * @param tol 区间宽度容限；非正取 [DEFAULT_TOL]
     * @param maxIter 迭代步数上限；非正取 [DEFAULT_ITER]
     */
    fun findRoot(
        f: (Double) -> Double,
        a: Double,
        b: Double,
        tol: Double = DEFAULT_TOL,
        maxIter: Int = DEFAULT_ITER,
    ): BisectResult {
        val tolFixed = if (tol > 0.0) tol else DEFAULT_TOL
        val iter = if (maxIter > 0) maxIter else DEFAULT_ITER
        var lo = a
        var hi = b
        var flo = f(lo)
        var fhi = f(hi)
        if (flo == 0.0) return BisectResult(lo, 0)
        if (fhi == 0.0) return BisectResult(hi, 0)
        if (lo == hi || flo * fhi > 0.0) return BisectResult(null, 0)
        var step = 0
        while (step < iter && abs(hi - lo) > tolFixed) {
            val mid = (lo + hi) / 2.0
            val fm = f(mid)
            step++
            if (fm == 0.0) return BisectResult(mid, step)
            if (flo * fm < 0.0) {
                hi = mid
                fhi = fm
            } else {
                lo = mid
                flo = fm
            }
        }
        return BisectResult((lo + hi) / 2.0, step)
    }
}
