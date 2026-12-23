package io.legado.app.core.motion.curve

/**
 * 三次贝塞尔缓动曲线：CSS 风格，端点 P0=(0,0)、P3=(1,1)，控制点 (x1,y1) 与 (x2,y2)。
 *
 * 〔为什么需要本件〕入场 / 出场 / 强调 / 缓停等手感差异全靠两条控制点决定；把贝塞尔求值与
 * 单调性校验收成纯数值件，上层只取 `evaluate(t)`，不再各自写插值公式。
 *
 * 〔分工边界〕本件只做曲线求值与校验；不做采样缓存（见 [CurveCache]）、不做控制点消毒
 * （见 [CurveGuard]）、不驱动动画。既有对照：`core/render/SilkVeilTransition` 内私有
 * `cubicBezierY` 服务绢帛过渡单段；本件是可复用的通用缓动曲线层。
 *
 * 〔纯度承诺〕无 IO、无 clock、无随机、无可变全局；求值用二分求参，确定性可复算。
 * 不 import `android.*` / `androidx.*` / `io.legado.app.ui.*`。
 *
 * @property x1 第一控制点横坐标（时间轴），合法缓动应在 [0,1]。
 * @property y1 第一控制点纵坐标（进度轴）。
 * @property x2 第二控制点横坐标（时间轴）。
 * @property y2 第二控制点纵坐标（进度轴）。
 */
data class EaseCurve(
    val x1: Double,
    val y1: Double,
    val x2: Double,
    val y2: Double,
) {

    /**
     * 求进度值：t∈[0,1] 映射到 y；t 越界夹回端点，NaN 收敛到 0，不抛异常。
     */
    fun evaluate(t: Double): Double {
        when {
            t.isNaN() -> return 0.0
            t <= 0.0 -> return 0.0
            t >= 1.0 -> return 1.0
        }
        // 线性恒等曲线（控制点即端点）：y=t 直接返回，不走二分求参，避免求解残差。
        if (isLinearIdentity) return t
        val u = solveParameter(t)
        return bezierY(u)
    }

    /** 是否为线性恒等曲线 [LINEAR]：两端点控制点重合，贝塞尔退化为 y=x。 */
    private val isLinearIdentity: Boolean
        get() = x1 == 0.0 && y1 == 0.0 && x2 == 1.0 && y2 == 1.0

    /**
     * 单调性校验：均匀采样若干点，y 非递减即视为单调；采样数入参，禁随机。
     *
     * @param samples 采样点数（≥2）；越界收敛到 2。
     */
    fun isMonotonic(samples: Int = DEFAULT_SAMPLES): Boolean {
        val n = samples.coerceAtLeast(2)
        var prev = bezierY(0.0)
        for (i in 1..n) {
            val y = bezierY(i.toDouble() / n)
            if (y < prev - MONO_EPS) return false
            prev = y
        }
        return true
    }

    /** 贝塞尔 x 坐标：x(u) = 3(1-u)²u·x1 + 3(1-u)u²·x2 + u³。 */
    private fun bezierX(u: Double): Double {
        val iu = 1.0 - u
        return 3.0 * iu * iu * u * x1 + 3.0 * iu * u * u * x2 + u * u * u
    }

    /** 贝塞尔 y 坐标：y(u) = 3(1-u)²u·y1 + 3(1-u)u²·y2 + u³。 */
    private fun bezierY(u: Double): Double {
        val iu = 1.0 - u
        return 3.0 * iu * iu * u * y1 + 3.0 * iu * u * u * y2 + u * u * u
    }

    /** 二分求参：由目标 x(t) 反解参数 u；固定迭代轮数，确定性收敛。 */
    private fun solveParameter(targetX: Double): Double {
        var lo = 0.0
        var hi = 1.0
        repeat(SOLVE_ITERATIONS) {
            val mid = (lo + hi) / 2.0
            if (bezierX(mid) < targetX) lo = mid else hi = mid
        }
        return (lo + hi) / 2.0
    }

    companion object {
        /** 单调性校验默认采样点数。 */
        const val DEFAULT_SAMPLES: Int = 25

        /** 二分固定迭代轮数：24 轮后区间误差 < 1e-7，足够单测精度。 */
        const val SOLVE_ITERATIONS: Int = 24

        /** 单调性容差：数值噪声内的小幅回落不算反转。 */
        const val MONO_EPS: Double = 1e-6

        /** 线性曲线：控制点即端点，evaluate(t)=t。 */
        val LINEAR: EaseCurve = EaseCurve(0.0, 0.0, 1.0, 1.0)
    }
}
