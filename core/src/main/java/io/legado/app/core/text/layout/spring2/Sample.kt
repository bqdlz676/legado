package io.legado.app.core.text.layout.spring2

import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.sin
import kotlin.math.sqrt

/** 单采样点：归一进度 0..1；欠阻尼过冲时进度可暂超 1。 */
data class SamplePoint(val time: Double, val progress: Double)

/** 采样结果：点列 + invalid / clamped 留痕；invalid 时点列为空。 */
data class SampleResult(
    val points: List<SamplePoint>,
    val invalid: Boolean,
    val clamped: Boolean,
)

/**
 * 解析解采样器：按阻尼类型取解析解，输出 0..1 归一进度。
 *
 * 纯函数口径：不持有状态、不读资产、不绑平台；同输入两次点列逐点一致。
 * 步长 ≤0 判 invalid 返空；时刻超最大时长钳到上限，防止动画永不结束。
 */
class SpringSampler {

    /** 单时刻求值；time 超最大时长钳到上限，返回点的 time 为钳后值。 */
    fun progressAt(spring: Spring, time: Double, maxDuration: Double = DEFAULT_MAX_DURATION): SamplePoint {
        val clampedTime = if (time > maxDuration) maxDuration else time
        return SamplePoint(clampedTime, evaluate(spring, clampedTime))
    }

    /**
     * 等步长采样整条轨迹。
     *
     * @param step 采样间隔秒；≤0 判 invalid，点列返空。
     * @param maxDuration 兜底时长；超过该时长的时刻钳回上限并标 clamped。
     */
    fun sample(spring: Spring, step: Double, maxDuration: Double = DEFAULT_MAX_DURATION): SampleResult {
        if (step <= 0.0) {
            return SampleResult(emptyList(), invalid = true, clamped = false)
        }
        val points = mutableListOf<SamplePoint>()
        var t = 0.0
        while (t <= maxDuration) {
            points += SamplePoint(t, evaluate(spring, t))
            t += step
        }
        // 末点对齐最大时长，避免末段轨迹留空。
        if (points.last().time < maxDuration) {
            points += SamplePoint(maxDuration, evaluate(spring, maxDuration))
        }
        return SampleResult(points, invalid = false, clamped = t > maxDuration)
    }

    /** 解析解：欠阻尼出衰减正弦，临界 / 过阻尼出指数式，统一归一到 0..1。 */
    private fun evaluate(spring: Spring, t: Double): Double {
        val zeta = spring.dampingRatio
        val w0 = spring.omega0
        return when (spring.regime) {
            SpringRegime.UNDERDAMPED -> {
                // 阻尼固有频率 ω_d = ω₀√(1−ζ²)；包络按 e^(−ζω₀t) 衰减。
                val wd = w0 * sqrt(1.0 - zeta * zeta)
                val decay = exp(-zeta * w0 * t)
                1.0 - decay * (cos(wd * t) + (zeta * w0 / wd) * sin(wd * t))
            }
            SpringRegime.CRITICAL -> 1.0 - exp(-w0 * t) * (1.0 + w0 * t)
            SpringRegime.OVERDAMPED -> {
                // 双曲项由 e^(±ω_r t) 展开，避免再引 sinh/cosh 两个标准库入口。
                val wr = w0 * sqrt(zeta * zeta - 1.0)
                val a = zeta * w0
                val ebt = exp(wr * t)
                val embt = exp(-wr * t)
                val cosh = (ebt + embt) / 2.0
                val sinh = (ebt - embt) / 2.0
                1.0 - exp(-a * t) * (cosh + (a / wr) * sinh)
            }
        }
    }

    companion object {
        /** 兜底时长 2s：翻页 / 面板弹出慢过两秒即被感知为卡顿，采样层不再往后延。 */
        const val DEFAULT_MAX_DURATION: Double = 2.0
    }
}
