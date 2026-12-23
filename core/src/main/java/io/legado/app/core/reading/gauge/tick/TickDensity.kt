package io.legado.app.core.reading.gauge.tick

/**
 * 刻度密度规划：按内段总长与期望条数算步长，带条数上限保护；极短条退化为首尾两点。
 *
 * 〔口径〕
 * - 期望条数 < 1 按 2 处理；条数先钳进 [2, maxCount]，maxCount < 2 兜底为 2（首尾必须留）。
 * - 内段长度 ≤ 0 或短于 [MIN_GAP_PX]：退化首尾两点，[Plan.degraded] = true，不硬塞密刻度。
 * - 正常档：步长 = 内段长 / (条数 − 1)，首点对齐左端、末点对齐右端，避免浮点累计偏差把末点顶出界。
 */
object TickDensity {

    /** 默认条数上限：超出即降密，防止窄条上刻度糊成一条线。 */
    const val MAX_TICKS_DEFAULT: Int = 64

    /** 内段短于该像素值即退化为首尾两点。 */
    const val MIN_GAP_PX: Double = 8.0

    /** 一次密度规划的回执：刻度像素表、实际条数、步长、是否退化。 */
    data class Plan(
        val ticks: List<Double>,
        val count: Int,
        val stepPx: Double,
        val degraded: Boolean,
    )

    fun plan(range: TickRange, desired: Int, maxCount: Int = MAX_TICKS_DEFAULT): Plan {
        val inner = range.innerLengthPx
        if (inner <= 0.0) {
            return Plan(listOf(range.leftPx, range.leftPx), 2, 0.0, true)
        }
        if (inner < MIN_GAP_PX) {
            return Plan(listOf(range.leftPx, range.rightPx), 2, inner, true)
        }
        val cap = if (maxCount >= 2) maxCount else 2
        val want = if (desired >= 1) desired else 2
        val count = want.coerceIn(2, cap)
        val step = inner / (count - 1)
        val ticks = ArrayList<Double>(count)
        for (i in 0 until count) ticks.add(range.leftPx + i * step)
        ticks[count - 1] = range.rightPx
        return Plan(ticks, count, step, false)
    }
}
