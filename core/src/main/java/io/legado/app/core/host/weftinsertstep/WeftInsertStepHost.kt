package io.legado.app.core.host.weftinsertstep

/**
 * 落阶结果外壳：code != [StepCode.OK] 时 result 回落 [STEP_EMPTY_RESULT]。
 */
data class StepOutcome(
    val code: Int,
    val message: String,
    val result: StepResult
)

/**
 * 纬密落阶入口。
 *
 * 边界归属（写死，不随调用方偏好改变）：左闭右开。
 * - 恰在 5.0：归开口档（KAIKOU），不归上机档；
 * - 恰在 15.0：归投纬档（TOUWEI）；
 * - 恰在 30.0：归打纬档（DAWEL）；
 * - 恰在 50.0：归卷取档（JUANQU）。
 *
 * 理由：达到某档下限即按该档工艺负荷排产，左闭右开与车间排产习惯一致；
 * 边界值只计一档，不会被相邻两档重复统计。判定顺序按密度升序短路，
 * 先挡脏值与负值，再走分档。
 */
class WeftInsertStepHost {

    /** 四档边界表，供上层画分阶标尺；顺序即工艺顺序 */
    fun boundaries(): List<Double> = listOf(BOUNDARY_1, BOUNDARY_2, BOUNDARY_3, BOUNDARY_4)

    /**
     * 按纬密落阶。
     * @param density 纬密（根/cm）
     */
    fun classify(density: Double): StepOutcome {
        if (density.isNaN() || density.isInfinite()) {
            return fail(StepCode.ERR_NAN, "纬密为 NaN 或无穷", density)
        }
        if (density < 0.0) {
            return fail(StepCode.ERR_NEGATIVE, "纬密为负", density)
        }
        if (density > STEP_MAX_DENSITY) {
            return fail(StepCode.ERR_OVERFLOW, "纬密超上限", density)
        }

        val stage: StepStage
        val lower: Double
        val upper: Double
        val hit: Double
        when {
            density < BOUNDARY_1 -> {
                stage = StepStage.SHANGJI
                lower = 0.0
                upper = BOUNDARY_1
                hit = 0.0
            }
            density < BOUNDARY_2 -> {
                stage = StepStage.KAIKOU
                lower = BOUNDARY_1
                upper = BOUNDARY_2
                hit = if (density == BOUNDARY_1) BOUNDARY_1 else 0.0
            }
            density < BOUNDARY_3 -> {
                stage = StepStage.TOUWEI
                lower = BOUNDARY_2
                upper = BOUNDARY_3
                hit = if (density == BOUNDARY_2) BOUNDARY_2 else 0.0
            }
            density < BOUNDARY_4 -> {
                stage = StepStage.DAWEL
                lower = BOUNDARY_3
                upper = BOUNDARY_4
                hit = if (density == BOUNDARY_3) BOUNDARY_3 else 0.0
            }
            else -> {
                stage = StepStage.JUANQU
                lower = BOUNDARY_4
                upper = STEP_MAX_DENSITY
                hit = if (density == BOUNDARY_4) BOUNDARY_4 else 0.0
            }
        }

        val result = StepResult(
            density = density,
            stage = stage,
            lower = lower,
            upper = upper,
            boundaryHit = hit
        )
        return StepOutcome(StepCode.OK, stage.label, result)
    }

    /** 批量落阶：逐条独立判码，返回与入参等长的外壳列表 */
    fun classifyBatch(densities: List<Double>): List<StepOutcome> =
        densities.map { classify(it) }

    /** 相邻两档之间的跨度（根/cm）；档序非法返回 0 */
    fun bandSpan(from: StepStage, to: StepStage): Double {
        if (to.index != from.index + 1) return 0.0
        return when (from) {
            StepStage.SHANGJI -> BOUNDARY_1
            StepStage.KAIKOU -> BOUNDARY_2 - BOUNDARY_1
            StepStage.TOUWEI -> BOUNDARY_3 - BOUNDARY_2
            StepStage.DAWEL -> BOUNDARY_4 - BOUNDARY_3
            StepStage.JUANQU -> 0.0
        }
    }

    /** 某一档的密度区间（下限含，上限不含）；卷取档上限记模块上限 */
    fun bandOf(stage: StepStage): Pair<Double, Double> = when (stage) {
        StepStage.SHANGJI -> 0.0 to BOUNDARY_1
        StepStage.KAIKOU -> BOUNDARY_1 to BOUNDARY_2
        StepStage.TOUWEI -> BOUNDARY_2 to BOUNDARY_3
        StepStage.DAWEL -> BOUNDARY_3 to BOUNDARY_4
        StepStage.JUANQU -> BOUNDARY_4 to STEP_MAX_DENSITY
    }

    /** 两阶在工艺流程上是否相邻；跨档不相邻 */
    fun areAdjacent(a: StepStage, b: StepStage): Boolean =
        kotlin.math.abs(a.index - b.index) == 1

    /** 批量落阶中判定通过的条数；失败条目不计入 */
    fun validBatchCount(outcomes: List<StepOutcome>): Int =
        outcomes.count { it.code == StepCode.OK }

    /** 批量合法条目的纬密极差；无合法条目记 0 */
    fun validDensityRange(outcomes: List<StepOutcome>): Double {
        val valid = outcomes.filter { it.code == StepCode.OK }.map { it.result.density }
        if (valid.isEmpty()) return 0.0
        val max = valid.maxOrNull() ?: 0.0
        val min = valid.minOrNull() ?: 0.0
        return max - min
    }

    /** 距给定密度最近的边界值；边界表固定非空，回落 0 仅作兜底 */
    fun nearestBoundary(density: Double): Double {
        if (density.isNaN() || density.isInfinite()) return 0.0
        return boundaries().minByOrNull { kotlin.math.abs(it - density) } ?: 0.0
    }

    /** 批量各阶计数表；失败条目不进表 */
    fun batchStageCounts(outcomes: List<StepOutcome>): Map<StepStage, Int> {
        val map = mutableMapOf<StepStage, Int>()
        for (outcome in outcomes) {
            if (outcome.code == StepCode.OK) {
                val stage = outcome.result.stage
                map[stage] = (map[stage] ?: 0) + 1
            }
        }
        return map.toMap()
    }

    private fun fail(code: Int, message: String, density: Double): StepOutcome =
        StepOutcome(code, message, STEP_EMPTY_RESULT.copy(density = density))
}
