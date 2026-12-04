package io.legado.app.core.compute.integrate2

import kotlin.math.abs

/**
 * 自适应辛普森积分结果快照。
 *
 * @param value 积分近似值
 * @param layers 实际发生自适应对半细化的最大层数；未细化为 0
 * @param unmetCount 触达递归深度上限仍未满足容限的叶段数
 * @param segments 最终参与加权的叶段个数
 */
data class IntegrateResult(
    val value: Double,
    val layers: Int,
    val unmetCount: Int,
    val segments: Int,
)

/**
 * 自适应辛普森积分器：先取整段辛普森值，再与左右两半之和比较，误差超容限则对半递归。
 *
 * 口径与兜底：
 * - 端点不要求有序，内部交换为 [lo, hi]；两端相等按空区间返 0。
 * - tol ≤ 0 或 maxDepth ≤ 0 时退回默认值，避免脏输入把容限压成 0 死循环。
 * - 深度触顶仍未达标不再硬分，记 unmetCount 并以当前精化值返回（宁给粗值不抛异常）。
 * - 辛普森公式：S(a,b) = (b-a)/6·(f(a)+4f(mid)+f(b))。
 */
object SimpsonAdaptive {

    /** 默认容限：宽到可抵消常规排版量纲误差。 */
    const val DEFAULT_TOL: Double = 1.0e-6

    /** 默认递归深度上限：12 层对应至多 4096 叶段，防病态函数撑爆栈。 */
    const val DEFAULT_DEPTH: Int = 12

    private class RunState {
        var layers = 0
        var unmet = 0
        var segments = 0
    }

    /**
     * 计算定积分。
     *
     * @param f 被积函数；定义域由调用方保证，本层不做连续性校验
     * @param a 区间端点之一
     * @param b 区间另一端点
     * @param tol 分段误差容限；非正取 [DEFAULT_TOL]
     * @param maxDepth 递归深度上限；非正取 [DEFAULT_DEPTH]
     */
    fun integrate(
        f: (Double) -> Double,
        a: Double,
        b: Double,
        tol: Double = DEFAULT_TOL,
        maxDepth: Int = DEFAULT_DEPTH,
    ): IntegrateResult {
        val lo = if (a <= b) a else b
        val hi = if (a <= b) b else a
        if (lo == hi) return IntegrateResult(0.0, 0, 0, 1)
        val tolFixed = if (tol > 0.0) tol else DEFAULT_TOL
        val depth = if (maxDepth > 0) maxDepth else DEFAULT_DEPTH
        val state = RunState()
        val value = refine(f, lo, hi, tolFixed, depth, 0, state)
        return IntegrateResult(value, state.layers, state.unmet, state.segments)
    }

    private fun simpson(f: (Double) -> Double, a: Double, b: Double): Double {
        val m = (a + b) / 2.0
        return (b - a) / 6.0 * (f(a) + 4.0 * f(m) + f(b))
    }

    private fun refine(
        f: (Double) -> Double,
        a: Double,
        b: Double,
        tol: Double,
        depth: Int,
        level: Int,
        state: RunState,
    ): Double {
        val m = (a + b) / 2.0
        val whole = simpson(f, a, b)
        val left = simpson(f, a, m)
        val right = simpson(f, m, b)
        val refined = left + right
        if (level >= depth) {
            state.unmet++
            state.segments += 2
            return refined
        }
        if (abs(whole - refined) <= 15.0 * tol) {
            if (level > state.layers) state.layers = level
            state.segments += 2
            return refined
        }
        state.segments++
        val nextTol = tol / 2.0
        return refine(f, a, m, nextTol, depth, level + 1, state) +
            refine(f, m, b, nextTol, depth, level + 1, state)
    }
}
