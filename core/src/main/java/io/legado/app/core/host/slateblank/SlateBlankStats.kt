package io.legado.app.core.host.slateblank

/**
 * 空态批次统计宿主。
 *
 * 按类别归集退化简；兜底使用次数等于退化简数，
 * 成形简单列，便于看一批素材里坏料占比。
 */
class SlateBlankStats {

    /** 批次汇总：总数、成形数、退化数、各类计数、兜底使用次数。 */
    data class BlankBatchStats(
        val total: Int,
        val validCount: Int,
        val degenerateCount: Int,
        val byCategory: Map<BlankCategory, Int>,
        val fallbackUsage: Int,
        val fallbackPlaceholderTotal: Int
    )

    /**
     * 汇总一批兜底报告。
     *
     * 适用条件：列表可为空；空批各类计数为零，兜底次数为零，不抛异常。
     */
    fun summarize(reports: List<BlankReport>): BlankBatchStats {
        val byCategory = linkedMapOf<BlankCategory, Int>()
        BlankCategory.values().forEach { byCategory[it] = 0 }
        var valid = 0
        var placeholderTotal = 0
        reports.forEach { report ->
            byCategory[report.category] = (byCategory[report.category] ?: 0) + 1
            if (report.isValid) {
                valid++
            } else {
                placeholderTotal += report.fallbackTotal
            }
        }
        val degenerate = reports.size - valid
        return BlankBatchStats(
            total = reports.size,
            validCount = valid,
            degenerateCount = degenerate,
            byCategory = byCategory,
            fallbackUsage = degenerate,
            fallbackPlaceholderTotal = placeholderTotal
        )
    }

    /** 退化率：成形为零时记 0，避免除零。 */
    fun degenerateRatio(reports: List<BlankReport>): Double {
        if (reports.isEmpty()) return 0.0
        val degenerate = reports.count { !it.isValid }
        return degenerate.toDouble() / reports.size
    }

    /** 各类别计数：只返回出现过的类别，空批返回空表。 */
    fun nonEmptyCategories(reports: List<BlankReport>): Map<BlankCategory, Int> {
        return reports.groupBy { it.category }
            .mapValues { entry -> entry.value.size }
    }

    /** 各类别占比全表：空批各类记 0。 */
    fun categoryRatio(reports: List<BlankReport>): Map<BlankCategory, Double> {
        if (reports.isEmpty()) return BlankCategory.values().associateWith { 0.0 }
        return BlankCategory.values().associateWith { category ->
            reports.count { it.category == category }.toDouble() / reports.size
        }
    }

    /** 最常见退化类别：无退化返回 null。 */
    fun dominantDegenerate(reports: List<BlankReport>): BlankCategory? {
        return reports.filter { !it.isValid }
            .groupBy { it.category }
            .mapValues { entry -> entry.value.size }
            .maxByOrNull { it.value }?.key
    }

    /** 成形报告清单：供上层进入正式排版流程。 */
    fun validReports(reports: List<BlankReport>): List<BlankReport> {
        return reports.filter { it.isValid }
    }

    /** 退化报告清单：供坏料回查与补录。 */
    fun degenerateReports(reports: List<BlankReport>): List<BlankReport> {
        return reports.filter { !it.isValid }
    }

    /** 成形估算载字总和：只计成形；空批记 0。 */
    fun validCapacitySum(reports: List<BlankReport>): Int {
        return reports.filter { it.isValid }.sumOf { it.fallbackTotal }
    }

    /** 退化占位行数总和：兜底按固定四行累计，供坏料篇幅估算。 */
    fun fallbackRowsTotal(reports: List<BlankReport>): Int {
        return reports.filter { !it.isValid }.sumOf { it.fallbackRows }
    }

    /** 出现过的类别清单：按批次首次出现顺序，空批为空。 */
    fun distinctCategories(reports: List<BlankReport>): List<BlankCategory> {
        return reports.map { it.category }.distinct()
    }

    /** 退化率最高的类别：无退化返回 null。 */
    fun worstCategory(reports: List<BlankReport>): BlankCategory? {
        return dominantDegenerate(reports)
    }

    /** 退化占位每行字数总和：与行数、总载字互相对账。 */
    fun fallbackPerRowTotal(reports: List<BlankReport>): Int {
        return reports.filter { !it.isValid }.sumOf { it.fallbackCharsPerRow }
    }

    /** 成形简占比：空批记 0，与退化率互补。 */
    fun validRatio(reports: List<BlankReport>): Double {
        if (reports.isEmpty()) return 0.0
        return reports.count { it.isValid }.toDouble() / reports.size
    }
}
