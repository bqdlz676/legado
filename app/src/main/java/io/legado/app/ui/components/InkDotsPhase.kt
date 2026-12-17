package io.legado.app.ui.components

/**
 * 三竖排加载小点 · 纯 JVM 相位 / 包络收口（切片-15 逐字：
 * 「加载指示器—三个竖排云灰小点依次亮灭 600ms 循环，不放菊花」）。
 *
 * 为什么单独拆纯函数：相位偏移与亮灭包络是可机判的数值规则，必须脱离 Compose / Android
 * 环境跑 JVM 单测（600ms 周期、三枚相位差 1/3 周期 = 120°、包络非空）；
 * Composable 件只负责把时钟进度喂给本件并绘制圆点，不在组合层里算相位。
 *
 * 本件不引任何 Android / Compose 依赖，可直接进纯 JVM 测试集。
 */
object InkDotsPhase {

    /** 一个完整亮灭循环周期（ms），切片-15 写死 600ms。 */
    const val PERIOD_MS: Int = 600

    /** 点枚数：三枚竖排。 */
    const val DOT_COUNT: Int = 3

    /** 相邻两枚的相位步长：1/3 周期，即 360° / 3 = 120°。 */
    const val PHASE_STEP: Float = 1f / DOT_COUNT

    /** 熄灭底亮度（包络下限 alpha）。 */
    const val IDLE_ALPHA: Float = 0.25f

    /** 最亮峰值亮度（包络上限 alpha）。 */
    const val ACTIVE_ALPHA: Float = 1f

    /**
     * 第 [index] 枚点在 [tMs] 时刻的归一相位，落回 [0, 1)。
     *
     * 枚序超出 [0, DOT_COUNT) 时夹到端点；负时间按周期取正模，相位不倒退成负值。
     */
    fun phase(index: Int, tMs: Long): Float {
        val clampedIndex = index.coerceIn(0, DOT_COUNT - 1)
        val raw = tMs.toFloat() / PERIOD_MS + clampedIndex * PHASE_STEP
        return ((raw % 1f) + 1f) % 1f
    }

    /**
     * 亮灭三角包络：相位 0 → 0.5 升到最亮，0.5 → 1 回落到底亮度。
     * 入参落回 [0, 1)；返回值落在 [IDLE_ALPHA, ACTIVE_ALPHA]，保证包络非空（不会全透明）。
     */
    fun envelope(phase: Float): Float {
        val p = ((phase % 1f) + 1f) % 1f
        val triangle = 1f - kotlin.math.abs(p - 0.5f) * 2f
        return IDLE_ALPHA + (ACTIVE_ALPHA - IDLE_ALPHA) * triangle
    }

    /** 第 [index] 枚点在 [tMs] 时刻的绘制 alpha（相位 → 包络一步到位）。 */
    fun alpha(index: Int, tMs: Long): Float = envelope(phase(index, tMs))
}
