package io.legado.app.core.host.smotherpileblank

/**
 * 兜底批次统计：汇总各场景命中次数、兜底占比与六场景覆盖情况。
 * 空列表返回全零确定结构，不抛异常。
 */
data class BlankSummary(
    val total: Int,
    val fallbackCount: Int,
    val normalCount: Int,
    val scenarioCounts: Map<String, Int>,
    val coveredAllSix: Boolean,
    val fallbackRate: Double,
)

class BlankStats {

    /** 六种兜底场景清单，覆盖判定以此为准。 */
    private val sixScenarios = listOf(
        BlankScenario.EMPTY_BODY,
        BlankScenario.ZERO_DIAMETER,
        BlankScenario.NEGATIVE_WOOD,
        BlankScenario.ALL_NAN,
        BlankScenario.HUGE,
        BlankScenario.TINY,
    )

    /** 汇总入口：按场景名字典计数，正常入参单列。 */
    fun summarize(results: List<BlankResult>): BlankSummary {
        if (results.isEmpty()) {
            return emptySummary()
        }

        val counts = linkedMapOf<String, Int>()
        var fallback = 0
        var normal = 0

        for (result in results) {
            counts[result.scenario] = (counts[result.scenario] ?: 0) + 1
            if (result.status == BlankCode.FALLBACK) {
                fallback += 1
            } else {
                normal += 1
            }
        }

        val covered = sixScenarios.all { counts.containsKey(it) }
        val rate = if (results.isNotEmpty()) fallback.toDouble() / results.size else 0.0

        return BlankSummary(
            total = results.size,
            fallbackCount = fallback,
            normalCount = normal,
            scenarioCounts = counts,
            coveredAllSix = covered,
            fallbackRate = rate,
        )
    }

    /** 指定场景命中条数；无结果返回 0。 */
    fun countScenario(results: List<BlankResult>, scenario: String): Int {
        return results.count { it.scenario == scenario }
    }

    /** 兜底率：触发兜底的结果占比。 */
    fun fallbackRate(results: List<BlankResult>): Double {
        if (results.isEmpty()) return 0.0
        return summarize(results).fallbackRate
    }

    /** 是否所有结果都经过钳制或补值；用于校验兜底链路是否真正生效。 */
    fun allClamped(results: List<BlankResult>): Boolean {
        return results.isNotEmpty() && results.all { it.clamped }
    }

    /** 未覆盖的兜底场景清单：六类中哪些一次都没命中。 */
    fun missingScenarios(results: List<BlankResult>): List<String> {
        val present = results.map { it.scenario }.toSet()
        return sixScenarios.filter { it !in present }
    }

    /** 本次批次命中过的兜底场景名（去重，按固定顺序）。 */
    fun fallbackScenarioNames(results: List<BlankResult>): List<String> {
        val present = results.map { it.scenario }.toSet()
        return sixScenarios.filter { it in present }
    }

    /** 是否命中指定场景。 */
    fun hasScenario(results: List<BlankResult>, scenario: String): Boolean {
        return results.any { it.scenario == scenario }
    }

    /** 正常入参条数占比；空列表返回 0。 */
    fun normalRate(results: List<BlankResult>): Double {
        if (results.isEmpty()) return 0.0
        val summary = summarize(results)
        return summary.normalCount.toDouble() / summary.total
    }

    /** 经过钳制或补值的结果条数。 */
    fun clampedCount(results: List<BlankResult>): Int {
        return results.count { it.clamped }
    }

    /** 各场景计数转字典：对外只读快照，避免内部 Map 被改写。 */
    fun scenarioSnapshot(results: List<BlankResult>): Map<String, Int> {
        return summarize(results).scenarioCounts.toMap()
    }

    /** 空态兜底：计数为空、覆盖为否、占比为零。 */
    private fun emptySummary(): BlankSummary {
        return BlankSummary(
            total = 0,
            fallbackCount = 0,
            normalCount = 0,
            scenarioCounts = emptyMap(),
            coveredAllSix = false,
            fallbackRate = 0.0,
        )
    }
}
