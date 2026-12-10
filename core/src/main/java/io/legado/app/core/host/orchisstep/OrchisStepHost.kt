package io.legado.app.core.host.orchisstep

import kotlin.math.floor

/**
 * 兰纹分级主机：把连续密度切成 N 级，给出每级边界与落级判定。
 *
 * 纯 JVM；nowMs 由调用方注入，主机不持有可变时钟。
 * 校验口径：非法入参返回 Failed 并附首个违规下标，绝不抛异常、绝不返回 null。
 */
class OrchisStepHost {

    private companion object {
        /** 分级数下限：少于两级无从比较高低。 */
        const val MIN_LEVELS = 2

        /** 分级数上限：级数过密会让相邻级差小于描样误差，失去区分意义。 */
        const val MAX_LEVELS = 12

        /** 边界等值判定容差，吸收浮点累积误差。 */
        const val BOUNDARY_EPS = 1e-9
    }

    /**
     * 由密度列表切级。
     *
     * @param densities 密度序列；空列表记空态，NaN / 负数记失败。
     * @param levelCount 目标级数；小于 2 或大于 12 记失败。
     * @param nowMs 调用方时间戳，原样透传。
     */
    fun grade(densities: List<Double>, levelCount: Int, nowMs: Long): StepState {
        if (densities.isEmpty()) {
            return StepState.Empty(
                reason = "density_list_empty",
                suggestion = "密度序列为空：请先量出各纹密度，再分兰纹等级。",
                nowMs = nowMs,
            )
        }
        if (levelCount < MIN_LEVELS) {
            return StepState.Failed("level_count_too_small", -1, nowMs)
        }
        if (levelCount > MAX_LEVELS) {
            return StepState.Failed("level_count_overflow", -1, nowMs)
        }

        // 逐条校验：先拦 NaN 与负数，避免 min/max 被污染成无穷值。
        for ((i, d) in densities.withIndex()) {
            if (!d.isFinite()) return StepState.Failed("density_nan", i, nowMs)
            if (d < 0) return StepState.Failed("density_negative", i, nowMs)
        }

        val min = densities.minOrNull() ?: 0.0
        val max = densities.maxOrNull() ?: 0.0
        if (max - min <= BOUNDARY_EPS) {
            // 密度全相等：再多级也只能落单级，降级给出一条覆盖全值域的带。
            val bands = listOf(StepBand(level = 0, lower = min, upper = max, count = densities.size))
            val model = StepModel(
                levelCount = 1,
                minDensity = min,
                maxDensity = max,
                bands = bands,
                assignments = List(densities.size) { 0 },
                nowMs = nowMs,
            )
            return StepState.Degraded(model, "uniform_density")
        }

        val step = (max - min) / levelCount
        val boundaries = List(levelCount + 1) { min + it * step }
        val assignments = densities.map { assign(it, boundaries, levelCount) }
        val bands = buildBands(boundaries, assignments, levelCount)
        val model = StepModel(
            levelCount = levelCount,
            minDensity = min,
            maxDensity = max,
            bands = bands,
            assignments = assignments,
            nowMs = nowMs,
        )
        return StepState.Ready(model)
    }

    /**
     * 落级判定：先按比例估级，再做边界等值校正。
     * 等值归属：取值恰好等于非顶端边界时归入上一级；取值等于最大值时归入末级。
     */
    private fun assign(d: Double, boundaries: List<Double>, levelCount: Int): Int {
        if (d >= boundaries[levelCount] - BOUNDARY_EPS) return levelCount - 1
        val raw = (d - boundaries[0]) / (boundaries[levelCount] - boundaries[0])
        var level = floor(raw).toInt()
        if (level < 0) level = 0
        if (level > levelCount - 1) level = levelCount - 1
        // 命中某条中间边界（含上界）则上提一级，保证等值归属规则确定。
        while (level < levelCount - 1 && d >= boundaries[level + 1] - BOUNDARY_EPS) {
            level += 1
        }
        return level
    }

    /** 按落级结果汇总每级条数；边界数值原样保留在带区间上。 */
    private fun buildBands(boundaries: List<Double>, assignments: List<Int>, levelCount: Int): List<StepBand> {
        return List(levelCount) { level ->
            val count = assignments.count { it == level }
            StepBand(
                level = level,
                lower = boundaries[level],
                upper = boundaries[level + 1],
                count = count,
            )
        }
    }
}
