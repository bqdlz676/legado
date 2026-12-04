package io.legado.app.core.compute.integrate2

/**
 * 梯形法分段结果：每段子梯形面积与合成总值。
 *
 * @param parts 各子区间梯形面积，下标与分段顺序一致
 * @param total 合成总值；parts 为空时为 0
 */
data class TrapResult(
    val parts: List<Double>,
    val total: Double,
)

/**
 * 累进梯形积分器：把区间等分成 segments 段，逐段累加梯形面积。
 *
 * 口径与兜底：
 * - segments ≤ 0 视为单段兜底，返回整段梯形值，不抛异常。
 * - 两端相等按空区间处理，各段记 0。
 * - 端点不要求有序，内部交换。
 */
object Trap {

    /**
     * 计算分段梯形积分。
     *
     * @param f 被积函数
     * @param a 区间端点之一
     * @param b 区间另一端点
     * @param segments 分段数；非正按 1 段计
     */
    fun integrate(
        f: (Double) -> Double,
        a: Double,
        b: Double,
        segments: Int,
    ): TrapResult {
        val lo = if (a <= b) a else b
        val hi = if (a <= b) b else a
        val n = if (segments > 0) segments else 1
        if (lo == hi) {
            return TrapResult(List(n) { 0.0 }, 0.0)
        }
        val step = (hi - lo) / n
        val parts = ArrayList<Double>(n)
        var total = 0.0
        var prev = f(lo)
        for (i in 1..n) {
            val x = lo + step * i
            val cur = f(x)
            val part = step * (prev + cur) / 2.0
            parts.add(part)
            total += part
            prev = cur
        }
        return TrapResult(parts, total)
    }
}
