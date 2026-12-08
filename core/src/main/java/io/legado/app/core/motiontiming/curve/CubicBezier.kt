package io.legado.app.core.motiontiming.curve

/**
 * 三次贝塞尔缓动求解：先由牛顿迭代解出 x 对应的参数 u，再回代取 y。
 * 纯数值计算，不依赖 UI、时钟或随机源。
 */
object CubicBezier {

    /** 迭代 6 次：经验上足以收敛到 1e-3 量级，再多迭代收益递减、浪费 CPU。 */
    private const val NEWTON_ROUNDS = 6

    /** 收敛容差：x 误差超过该值判定未收敛，回退线性近似，保证有界输出。 */
    private const val CONVERGE_EPS = 1e-3f

    /**
     * 求曲线在进度 t 处的 y 值。
     * @param t 归一化进度，调用方越界时由本函数夹到 0f..1f
     * @param x1 第一控制点 x，须落在 0f..1f 才能保证参数单调
     * @param y1 第一控制点 y，允许越界以表达回弹
     * @param x2 第二控制点 x，须落在 0f..1f
     * @param y2 第二控制点 y，允许越界
     */
    fun eval(t: Float, x1: Float, y1: Float, x2: Float, y2: Float): Float {
        // t 夹到 0f..1f：越界输入不做外推，避免曲线端点漂移
        val tt = t.coerceIn(0f, 1f)

        var param = tt
        var converged = true
        for (round in 0 until NEWTON_ROUNDS) {
            val dx = derivative(param, x1, x2)
            // 导数为零说明曲线局部非单调，牛顿步不可用，直接走兜底分支
            if (dx <= 0f) {
                converged = false
                break
            }
            val xErr = bezier(param, x1, x2) - tt
            // 牛顿步长更新后夹回参数区间，防止迭代飞出 [0,1]
            param = (param - xErr / dx).coerceIn(0f, 1f)
            if (abs(xErr) < CONVERGE_EPS) break
        }

        // 未收敛回线性近似：非线性解不出时至少给出与 t 一致的单调进度，不崩溃
        if (!converged || abs(bezier(param, x1, x2) - tt) > CONVERGE_EPS) return tt
        val y = bezier(param, y1, y2)
        // NaN 兜底：非法控制点产生非数值时退回线性，保持返回值有界
        return if (y.isNaN()) tt else y
    }

    /** 三次贝塞尔分量：u 为参数，a1/a2 为两端控制点分量。 */
    private fun bezier(u: Float, a1: Float, a2: Float): Float {
        val c = 3f * a1
        val b = 3f * (a2 - a1) - c
        val a = 1f - c - b
        return a * u * u * u + b * u * u + c * u
    }

    /** 三次贝塞尔对参数 u 的导数，供牛顿步长使用。 */
    private fun derivative(u: Float, a1: Float, a2: Float): Float {
        val c = 3f * a1
        val b = 3f * (a2 - a1) - c
        val a = 1f - c - b
        return 3f * a * u * u + 2f * b * u + c
    }

    /** 局部绝对值，避免引入多余数学依赖。 */
    private fun abs(v: Float): Float = if (v < 0f) -v else v
}
