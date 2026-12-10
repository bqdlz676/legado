package io.legado.app.core.host.lintelstep

import kotlin.math.floor

/**
 * 楣·材分八等主机：把构件用材需求值切进法式八等材，给出每等断面广厚与落级判定。
 *
 * 纯 JVM；nowMs 由调用方注入，主机不持有可变时钟。
 * 校验口径：非法入参返回 Failed 并附首个违规下标，绝不抛异常、绝不返回 null。
 */
class LintelStepHost {

    private companion object {
        /** 法式材等总数：八等。 */
        const val LEVEL_COUNT = 8

        /** 边界等值判定容差，吸收浮点累积误差。 */
        const val BOUNDARY_EPS = 1e-9

        /** 一等材至八等材的材广（寸），下标 0 对应一等材。 */
        val GRADE_WIDTH = doubleArrayOf(9.0, 8.25, 7.5, 7.2, 6.6, 6.0, 5.25, 4.5)

        /** 一等材至八等材的材厚（寸），与材广同序。 */
        val GRADE_DEPTH = doubleArrayOf(6.0, 5.5, 5.0, 4.8, 4.4, 4.0, 3.5, 3.0)
    }

    /**
     * 由需求值列表落级。
     *
     * @param requirements 各构件用材需求值；空列表记空态，NaN / 负数记失败。
     * @param nowMs 调用方时间戳，原样透传。
     */
    fun grade(requirements: List<Double>, nowMs: Long): StepState {
        if (requirements.isEmpty()) {
            return StepState.Empty(
                reason = "requirement_list_empty",
                suggestion = "用材需求为空：请先量出各构件所需材分，再定斗栱用材等。",
                nowMs = nowMs,
            )
        }

        // 逐条校验：先拦 NaN 与负数，避免 min/max 被污染成无穷值或负区间。
        for ((i, r) in requirements.withIndex()) {
            if (!r.isFinite()) return StepState.Failed("requirement_nan", i, nowMs)
            if (r < 0) return StepState.Failed("requirement_negative", i, nowMs)
        }

        val min = requirements.minOrNull() ?: 0.0
        val max = requirements.maxOrNull() ?: 0.0

        if (max - min <= BOUNDARY_EPS) {
            // 需求全相等：再分八等也只能落单级，降级给出一条覆盖全值域的落条带。
            val grades = listOf(
                StepGrade(
                    band = 0,
                    level = LEVEL_COUNT,
                    width = GRADE_WIDTH[LEVEL_COUNT - 1],
                    depth = GRADE_DEPTH[LEVEL_COUNT - 1],
                    lower = min,
                    upper = max,
                    count = requirements.size,
                ),
            )
            val model = StepModel(
                requirements = requirements,
                minReq = min,
                maxReq = max,
                grades = grades,
                assignments = List(requirements.size) { 0 },
                nowMs = nowMs,
            )
            return StepState.Degraded(model, "uniform_requirement")
        }

        val boundaries = List(LEVEL_COUNT + 1) { min + it * (max - min) / LEVEL_COUNT }
        val assignments = requirements.map { assign(it, boundaries) }
        val grades = buildGrades(boundaries, assignments)
        val model = StepModel(
            requirements = requirements,
            minReq = min,
            maxReq = max,
            grades = grades,
            assignments = assignments,
            nowMs = nowMs,
        )
        return StepState.Ready(model)
    }

    /**
     * 落级判定：先按比例估级，再做边界等值校正。
     * 等值归属：取值恰好等于非顶端边界时归入上一级；取值等于最大值时归入末级。
     * band 0 对应需求最低的八等材，band 7 对应需求最高的一等材。
     */
    private fun assign(d: Double, boundaries: List<Double>): Int {
        val top = LEVEL_COUNT
        if (d >= boundaries[top] - BOUNDARY_EPS) return top - 1
        val raw = (d - boundaries[0]) / (boundaries[top] - boundaries[0])
        var band = floor(raw).toInt()
        if (band < 0) band = 0
        if (band > top - 1) band = top - 1
        // 命中某条中间边界（含上界）则上提一级，保证等值归属规则确定。
        while (band < top - 1 && d >= boundaries[band + 1] - BOUNDARY_EPS) {
            band += 1
        }
        return band
    }

    /** 按落级结果汇总每等断面；band 与等级互逆：level = 8 - band。 */
    private fun buildGrades(boundaries: List<Double>, assignments: List<Int>): List<StepGrade> {
        return List(LEVEL_COUNT) { band ->
            val level = LEVEL_COUNT - band
            StepGrade(
                band = band,
                level = level,
                width = GRADE_WIDTH[level - 1],
                depth = GRADE_DEPTH[level - 1],
                lower = boundaries[band],
                upper = boundaries[band + 1],
                count = assignments.count { it == band },
            )
        }
    }
}
