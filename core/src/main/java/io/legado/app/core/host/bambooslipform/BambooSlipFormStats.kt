package io.legado.app.core.host.bambooslipform

/**
 * 简形载字批次统计宿主。
 *
 * 只汇总成形简的载字量；越界简单独计数，不混入均值与极值，
 * 避免一枚坏简把平均载字量拉偏。
 */
class BambooSlipFormStats {

    /** 批次汇总结果：成形数、越界数、总载字、单简均值、最大与最小载字。 */
    data class SlipFormBatchStats(
        val validCount: Int,
        val invalidCount: Int,
        val totalCapacity: Long,
        val averagePerSlip: Double,
        val maxCapacity: Int,
        val minCapacity: Int,
        val averageRows: Double,
        val averageCharsPerRow: Double,
        val totalRows: Int
    )

    /**
     * 对一批单简结果做汇总。
     *
     * 适用条件：results 可为空；空批返回全零均值对象，不抛异常。
     * 均值只按成形简计；没有成形简时均值记 0，避免除零。
     */
    fun summarize(results: List<SlipFormResult>): SlipFormBatchStats {
        val valid = results.filter { it.isValid }
        val invalid = results.size - valid.size
        val capacities = valid.map { it.totalChars }
        val rows = valid.map { it.rowsPerSlip }
        val perRows = valid.map { it.charsPerRow }
        val total = capacities.sum().toLong()
        val average = if (capacities.isEmpty()) 0.0 else total.toDouble() / capacities.size
        val averageRows = if (rows.isEmpty()) 0.0 else rows.average()
        val averagePerRow = if (perRows.isEmpty()) 0.0 else perRows.average()
        val maxCap = if (capacities.isEmpty()) 0 else capacities.max()
        val minCap = if (capacities.isEmpty()) 0 else capacities.min()
        return SlipFormBatchStats(
            validCount = valid.size,
            invalidCount = invalid,
            totalCapacity = total,
            averagePerSlip = average,
            maxCapacity = maxCap,
            minCapacity = minCap,
            averageRows = averageRows,
            averageCharsPerRow = averagePerRow,
            totalRows = rows.sum()
        )
    }

    /**
     * 按载字量分档计数，便于看一批简的厚薄分布。
     *
     * 档界写死为 0、10、30、60、120 字；落档用左闭右开，末档及以上归入顶档。
     */
    fun capacityTiers(results: List<SlipFormResult>): Map<String, Int> {
        val tiers = linkedMapOf(
            "微简(0-9)" to 0,
            "短简(10-29)" to 0,
            "中简(30-59)" to 0,
            "长简(60-119)" to 0,
            "巨简(120+)" to 0
        )
        results.filter { it.isValid }.forEach { r ->
            val bucket = when {
                r.totalChars < 10 -> "微简(0-9)"
                r.totalChars < 30 -> "短简(10-29)"
                r.totalChars < 60 -> "中简(30-59)"
                r.totalChars < 120 -> "长简(60-119)"
                else -> "巨简(120+)"
            }
            tiers[bucket] = (tiers[bucket] ?: 0) + 1
        }
        return tiers
    }

    /** 越界简按错误码归集，方便定位是尺寸问题还是量级问题。 */
    fun groupByError(results: List<SlipFormResult>): Map<Int, Int> {
        val grouped = linkedMapOf<Int, Int>()
        results.filter { !it.isValid }.forEach { r ->
            grouped[r.errorCode] = grouped.getOrDefault(r.errorCode, 0) + 1
        }
        return grouped
    }

    /** 成形简载字量中位数：偶数枚取中间两值均值；空批记 0。 */
    fun medianCapacity(results: List<SlipFormResult>): Double {
        val valid = results.filter { it.isValid }.map { it.totalChars }.sorted()
        if (valid.isEmpty()) return 0.0
        val mid = valid.size / 2
        return if (valid.size % 2 == 1) valid[mid].toDouble()
        else (valid[mid - 1] + valid[mid]) / 2.0
    }

    /** 最常见错误码：归集后取计数最多者；无越界返回 null。 */
    fun dominantError(results: List<SlipFormResult>): Int? {
        val grouped = groupByError(results)
        return grouped.maxByOrNull { it.value }?.key
    }

    /** 成形简载字量清单：只出成形值，供上层排序或落表。 */
    fun validCapacities(results: List<SlipFormResult>): List<Int> {
        return results.filter { it.isValid }.map { it.totalChars }
    }

    /** 载字量极差：最大减最小；空批或单件记 0。 */
    fun capacityRange(results: List<SlipFormResult>): Int {
        val capacities = validCapacities(results)
        if (capacities.size < 2) return 0
        return capacities.max() - capacities.min()
    }

    /** 成形简行数总和：供整批简的总版面估算。 */
    fun totalValidRows(results: List<SlipFormResult>): Int {
        return results.filter { it.isValid }.sumOf { it.rowsPerSlip }
    }
}
