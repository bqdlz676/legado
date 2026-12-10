package io.legado.app.core.host.rackcarvestep

/**
 * 开凹阶·汇总：把多条落阶结果聚合成工序分布报告。
 * 适用条件：只计数不回改单条结果；各档数量可由报告字段逐项回源。
 */

/** 分阶汇总报告：总量、成功/未定阶数、各档件数、边界命中件数、宽度极值与均值。 */
data class RackcarvestepStatsReport(
    val total: Int,
    val success: Int,
    val unresolved: Int,
    val stageCounts: Map<Int, Int>,
    val boundaryHits: Int,
    val minWidth: Double,
    val maxWidth: Double,
    val avgWidth: Double,
    val resolvedRate: Double,
)

/** 汇总器：record 追加，summarize 出报告，reset 清空。 */
class RackcarvestepStats {

    // 已记录条目：宽度与结果成对保存，供宽度极值与均值汇总；只追加不修改。
    private val records = mutableListOf<Pair<Double, RackcarvestepResult>>()

    /** 追加一条落阶结果（不带宽度）：宽度记 NaN，不参与宽度统计。 */
    fun record(result: RackcarvestepResult) {
        records.add(Double.NaN to result)
    }

    /** 追加一条落阶结果并留存宽度：供宽度分布汇总使用。 */
    fun record(width: Double, result: RackcarvestepResult) {
        records.add(width to result)
    }

    /** 批量追加：口径与单条一致。 */
    fun recordAll(items: List<RackcarvestepResult>) {
        items.forEach { record(it) }
    }

    /** 清空记录：供新一轮工序汇总前复位。 */
    fun reset() {
        records.clear()
    }

    /** 当前已记录条数。 */
    fun size(): Int {
        return records.size
    }

    /** 成功落阶条目子集：失败条不计入任何工序档与宽度均值。 */
    private fun successRecords(): List<Pair<Double, RackcarvestepResult>> {
        return records.filter { it.second.code == RackcarvestepCode.OK }
    }

    /**
     * 生成汇总报告。
     * 宽度均值防除零：无有效宽度记录时回退 0.0；极值空集兜底 0.0。
     */
    fun summarize(): RackcarvestepStatsReport {
        val total = records.size
        // 成功条目：状态码为 OK。
        val success = successRecords().size
        // 未定阶条目：总量减成功量。
        val unresolved = total - success
        // 各档件数：按阶号分组。
        val stageCounts = successRecords()
            .groupingBy { it.second.stage }
            .eachCount()
        // 边界命中件数：临界件汇总，供排产优先复核。
        val boundaryHits = records.count { it.second.boundaryHit }
        // 有效宽度：排除 NaN 留存条目，避免极值被 NaN 污染。
        val validWidths = successRecords().map { it.first }.filter { !it.isNaN() }
        // 宽度极小值：空集回退 0.0。
        val minWidth = validWidths.minOrNull() ?: 0.0
        // 宽度极大值：空集回退 0.0。
        val maxWidth = validWidths.maxOrNull() ?: 0.0
        // 宽度均值防除零：有效宽度为 0 条时回退 0.0。
        val avgWidth = if (validWidths.isNotEmpty()) validWidths.sum() / validWidths.size else 0.0
        // 流转合格率：成功条数 / 总条数，总量为 0 时回退 0.0。
        val resolvedRate = if (total > 0) success.toDouble() / total else 0.0
        return RackcarvestepStatsReport(
            total = total,
            success = success,
            unresolved = unresolved,
            stageCounts = stageCounts,
            boundaryHits = boundaryHits,
            minWidth = minWidth,
            maxWidth = maxWidth,
            avgWidth = avgWidth,
            resolvedRate = resolvedRate,
        )
    }

    /**
     * 取指定工序档的件数：档号非法或无记录时回退 0。
     * 适用条件：上层看板按档取数，不必自己查 map。
     */
    fun countOfStage(stage: Int): Int {
        return records.count { it.second.code == RackcarvestepCode.OK && it.second.stage == stage }
    }

    /** 指定档是否有在制条目：供看板点亮工序节点。 */
    fun hasStage(stage: Int): Boolean {
        return countOfStage(stage) > 0
    }
}
