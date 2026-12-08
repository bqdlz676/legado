package io.legado.app.core.host.waterdropblank

// 空态批次统计主机：只汇总兜底出口；空批次各量记零值与空表，不返 null。
object WaterdropblankStats {

    // 汇总结果：按类别计数，稳定键单列便于核对幂等。
    data class BlankSummary(
        val total: Int,
        val flaggedCount: Int,
        val countByCode: Map<Int, Int>,
        val mostFrequentCode: Int,
        val keys: List<String>,
        val uniqueKeyCount: Int,
        val coveredKinds: Int
    )

    // 汇总入口：统计条数、标红条数、类别台账与稳定键清单。
    fun summarize(outcomes: List<BlankOutcome>): BlankSummary {
        if (outcomes.isEmpty()) {
            return BlankSummary(0, 0, emptyMap(), 0, emptyList(), 0, 0)
        }
        val counts = outcomes.groupingBy { it.kind.code }.eachCount()
        val mostFrequent = counts.maxByOrNull { it.value }?.key ?: 0
        val keys = outcomes.map { it.determinismKey }
        val flagged = outcomes.count { it.measure.flagged }
        return BlankSummary(
            outcomes.size,
            flagged,
            counts,
            mostFrequent,
            keys,
            keys.distinct().size,
            counts.size
        )
    }

    // 单类别计数：按 code 查；未出现记 0。
    fun countOf(outcomes: List<BlankOutcome>, kind: BlankKind): Int {
        return summarize(outcomes).countByCode[kind.code] ?: 0
    }

    // 稳定键是否齐全：每条出口键非空；供验收核对兜底对象可复现。
    fun keysAreNonEmpty(outcomes: List<BlankOutcome>): Boolean {
        return outcomes.all { it.determinismKey.isNotEmpty() }
    }

    // 全部注记恒零：每条兜底 measure 都不携带估算值。
    fun allMeasuresZero(outcomes: List<BlankOutcome>): Boolean {
        return outcomes.all { WaterdropblankHost.measureIsZero(it) }
    }

    // 类别覆盖率：六种空态中出现了几种；供核对测试是否六类都走到。
    fun coverage(outcomes: List<BlankOutcome>): Int {
        return summarize(outcomes).coveredKinds
    }

    // 空态占比：兜底条目占批次比例；空批次记 0。
    fun blankRatio(totalOutcomes: Int, blankOutcomes: Int): Double {
        if (totalOutcomes <= 0) return 0.0
        return blankOutcomes.toDouble() / totalOutcomes
    }

    // 各类别占比：code 到比例；空批次返空表。
    fun ratioByKind(outcomes: List<BlankOutcome>): Map<Int, Double> {
        val summary = summarize(outcomes)
        if (summary.total == 0) return emptyMap()
        return summary.countByCode.mapValues { it.value.toDouble() / summary.total }
    }

    // 是否出现指定类别：供验收核对六类空态是否都被走到。
    fun hasKind(outcomes: List<BlankOutcome>, kind: BlankKind): Boolean {
        return summarize(outcomes).countByCode.containsKey(kind.code)
    }

    // 按类别取稳定键清单：供核对同类出口键一致；未出现返空表。
    fun keysOfKind(outcomes: List<BlankOutcome>, kind: BlankKind): List<String> {
        return outcomes.filter { it.kind == kind }.map { it.determinismKey }
    }

    // 类别覆盖率文案：出现几种 / 六种，供清单行内展示。
    fun coverageText(outcomes: List<BlankOutcome>): String {
        return "${coverage(outcomes)} / ${BlankKind.entries.size}"
    }

    // 是否全部标红：每条兜底注记 flagged 为真；空批次记真。
    fun allFlagged(outcomes: List<BlankOutcome>): Boolean {
        return outcomes.all { it.measure.flagged }
    }

    // 类别中文标签：按 code 取；未知名归空墨锭，与枚举兜底一致。
    fun labelOf(kind: BlankKind): String = kind.label
}
