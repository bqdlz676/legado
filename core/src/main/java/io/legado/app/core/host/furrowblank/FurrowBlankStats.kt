package io.legado.app.core.host.furrowblank

/**
 * 兜底案例统计：各案例命中条数、正常/回落计数、回落占比与字段回落分布。
 *
 * 聚合只吃 Host 产出的 BlankOutcome；空集合返回确定性初值，不抛异常。
 */
data class BlankStats(
    val total: Int,
    val resolvedCount: Int,
    val fallbackCount: Int,
    val fallbackRatio: Double,
    val resolvedRatio: Double,
    val countsByCase: Map<Int, Int>,
    val countsByLabel: Map<String, Int>,
    val fallbackFieldCounts: Map<String, Int>
)

/** 流式聚合器：按案例码与回落字段累计命中条数。 */
class BlankStatsAggregator {

    private var total = 0
    private var resolved = 0
    private val counts = mutableMapOf<Int, Int>()
    private val labelCounts = mutableMapOf<String, Int>()
    private val fieldCounts = mutableMapOf<String, Int>()

    /** 并入一条兜底结果。 */
    fun add(outcome: BlankOutcome) {
        total += 1
        if (outcome.resolved) {
            resolved += 1
        }
        counts[outcome.case.code] = (counts[outcome.case.code] ?: 0) + 1
        labelCounts[outcome.case.label] = (labelCounts[outcome.case.label] ?: 0) + 1
        outcome.fallbackFields.forEach { field ->
            fieldCounts[field.label] = (fieldCounts[field.label] ?: 0) + 1
        }
    }

    /** 批量并入，等价于逐条 add。 */
    fun addAll(outcomes: List<BlankOutcome>) {
        outcomes.forEach { add(it) }
    }

    /** 汇总；回落数 = 总数 − 正常数，占比在总数为 0 时记 0。 */
    fun summarize(): BlankStats {
        val fallback = total - resolved
        val ratio = if (total == 0) 0.0 else fallback.toDouble() / total
        val resolvedRatio = if (total == 0) 0.0 else resolved.toDouble() / total
        return BlankStats(
            total = total,
            resolvedCount = resolved,
            fallbackCount = fallback,
            fallbackRatio = ratio,
            resolvedRatio = resolvedRatio,
            countsByCase = counts.toMap(),
            countsByLabel = labelCounts.toMap(),
            fallbackFieldCounts = fieldCounts.toMap()
        )
    }

    /** 指定案例命中条数；未命中返回 0。 */
    fun countOf(case: BlankCase): Int = counts[case.code] ?: 0

    /** 指定字段被回落的次数；未命中返回 0。 */
    fun countOfField(field: BlankField): Int =
        fieldCounts[field.label] ?: 0

    /** 按案例码升序返回命中条数，便于逐类对照兜底清单。 */
    fun orderedCounts(): List<Pair<Int, Int>> =
        counts.toSortedMap().map { it.key to it.value }

    /** 命中的案例标签清单，按首次出现顺序保留。 */
    fun hitLabels(): List<String> =
        labelCounts.keys.toList()

    /** 是否存在任一兜底案例；全正常返回 false。 */
    fun hasFallback(): Boolean = fallbackCount > 0

    /** 回落字段总次数：跨条目累计，反映字段级兜底压力。 */
    fun fallbackFieldTotal(): Int = fieldCounts.values.sum()
}
