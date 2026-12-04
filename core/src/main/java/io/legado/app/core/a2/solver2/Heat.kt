package io.legado.app.core.a2.solver2

import kotlin.math.abs

/**
 * 一维热扩散结果。
 *
 * @param temperatures 扩散后的温度序列；invalid 时回送初始序列副本
 * @param steps 实际推进的时间步数；invalid 时为 0
 * @param effectiveDt 稳定化后实际使用的时间步长；原始 dt 已稳定时等于 dt
 * @param unstable 原始显式格式不满足稳定条件、已自动缩 dt 时为 true
 * @param invalid dx/dt/alpha 非正、序列为空或步数非法时为 true
 */
data class HeatResult(
    val temperatures: List<Double>,
    val steps: Int,
    val effectiveDt: Double,
    val unstable: Boolean,
    val invalid: Boolean,
)

/** 显式格式稳定上限：r = α·dt/dx² ≤ 0.5，超过会振荡发散。 */
private const val STABLE_R_MAX = 0.5

/**
 * 一维显式热扩散求解器。
 *
 * 为什么自动缩 dt 而不是直接判失败：显式格式越界只是步长选大了，物理过程
 * 本身可解；把 dt 压到稳定上限即可继续，缩步事件由 unstable 标记上交上层。
 */
object HeatDiffusion {

    /**
     * 按 [steps] 步推进 [initial] 的热扩散，两端点保持固定。
     *
     * @param alpha 扩散系数，必须 >0
     * @param dx 空间步长，必须 >0
     * @param dt 时间步长；不满足稳定条件时被自动压到稳定上限
     */
    fun diffuse(
        initial: List<Double>,
        alpha: Double,
        dx: Double,
        dt: Double,
        steps: Int,
    ): HeatResult {
        if (initial.isEmpty() || alpha <= 0.0 || dx <= 0.0 || dt <= 0.0 || steps < 1) {
            return HeatResult(initial.toList(), 0, dt, unstable = false, invalid = true)
        }

        var r = alpha * dt / (dx * dx)
        var unstable = false
        var effectiveDt = dt
        if (r > STABLE_R_MAX) {
            unstable = true
            effectiveDt = STABLE_R_MAX * dx * dx / alpha
            r = STABLE_R_MAX
        }

        var current = initial.toDoubleArray()
        repeat(steps) {
            val next = current.copyOf()
            for (i in 1 until current.size - 1) {
                next[i] = current[i] + r * (current[i - 1] - 2.0 * current[i] + current[i + 1])
            }
            current = next
        }

        return HeatResult(
            temperatures = current.toList(),
            steps = steps,
            effectiveDt = effectiveDt,
            unstable = unstable,
            invalid = false,
        )
    }

    /** 供统计件复用：末次最大单点变化量；短序列（≤2 点）无可扩散内部点，记 0。 */
    internal fun maxChange(before: List<Double>, after: List<Double>): Double {
        if (before.size != after.size || before.size <= 2) return 0.0
        var max = 0.0
        for (i in before.indices) {
            val change = abs(after[i] - before[i])
            if (change > max) max = change
        }
        return max
    }
}
