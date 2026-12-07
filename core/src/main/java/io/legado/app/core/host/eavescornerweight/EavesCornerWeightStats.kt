package io.legado.app.core.host.eavescornerweight

/**
 * 权重榜单汇总：统计合法/非法条数、均分、分段均值、榜首与前三榜单，供榜单页概览。
 * 适用条件：空榜单返回全零确定汇总，不抛异常、不返回 null。
 */
class EavesCornerWeightStats {

    /** 汇总结果数据类：榜首为空时 topEntry 置 null 占位；均值分母为零时取 0。 */
    data class Summary(
        val total: Int,                   // 全量条目数
        val valid: Int,                   // 合法条目数
        val invalid: Int,                 // 非法条目数
        val meanTotal: Double,            // 合法条目总分均值
        val meanBaySegment: Double,      // 合法条目开间段加权均值
        val meanDecorSegment: Double,     // 合法条目雕饰段加权均值
        val meanBayShare: Double,         // 合法条目开间段占比均值
        val meanDecorShare: Double,       // 合法条目雕饰段占比均值
        val topEntry: WeightEntry?,       // 合法条目总分最高者
        val top3: List<WeightEntry>,      // 合法条目前三，不足三条按实际条数
        val top3Ids: List<String>,        // 前三榜单 id 列表，便于轻量展示
        val validRatio: Double,           // 合法条目占全量比例
        val invalidRatio: Double,         // 非法条目占全量比例
        val topEntryId: String,            // 榜首 id；无合法条目为占位串
        val invalidReasons: Map<String, Int> // 非法原因分桶
    )

    /**
     * 汇总入口：遍历全量条目分桶，合法条目参与均值、分段与榜首计算。
     * 榜首取总分最高；并列保留先出现的条目，保证结果确定。
     */
    fun summarize(all: List<WeightEntry>): Summary {
        var valid = 0
        var invalid = 0
        var sumTotal = 0.0
        var sumBaySegment = 0.0
        var sumDecorSegment = 0.0
        var sumBayShare = 0.0
        var sumDecorShare = 0.0
        var topEntry: WeightEntry? = null
        val invalidReasons = mutableMapOf<String, Int>()

        // 合法条目先收集，便于统一排序取前三，避免在遍历中反复维护有序列表。
        val validEntries = mutableListOf<WeightEntry>()

        for (entry in all) {
            if (!entry.isValid) {
                invalid += 1
                // 非法原因分桶：reason 为空串时归为未知原因，避免漏计。
                val key = entry.reason.ifBlank { "UNKNOWN" }
                invalidReasons[key] = (invalidReasons[key] ?: 0) + 1
                continue
            }
            valid += 1
            val breakdown = entry.breakdown
            sumTotal += entry.totalScore
            sumBaySegment += breakdown.baySegment
            sumDecorSegment += breakdown.decorSegment
            sumBayShare += entry.bayShare
            sumDecorShare += entry.decorShare
            validEntries.add(entry)
            if (topEntry == null || entry.totalScore > topEntry.totalScore) {
                topEntry = entry
            }
        }

        // 前三榜单：总分降序、id 升序，与 Host 排序口径保持一致。
        val top3 = validEntries
            .sortedWith(
                compareByDescending<WeightEntry> { it.totalScore }
                    .thenBy { it.id }
            )
            .take(3)

        // 合法条目为零时均值置 0，不做除法；否则取算术平均。
        val meanTotal = if (valid == 0) 0.0 else sumTotal / valid
        val meanBaySegment = if (valid == 0) 0.0 else sumBaySegment / valid
        val meanDecorSegment = if (valid == 0) 0.0 else sumDecorSegment / valid
        val meanBayShare = if (valid == 0) 0.0 else sumBayShare / valid
        val meanDecorShare = if (valid == 0) 0.0 else sumDecorShare / valid
        // 合法占比以全量为分母；全量为空时置 0，避免除零。
        val validRatio = if (all.isEmpty()) 0.0 else valid.toDouble() / all.size
        // 非法占比与合法占比互补，两者之和为 1（全量非空时）。
        val invalidRatio = if (all.isEmpty()) 0.0 else invalid.toDouble() / all.size
        val top3Ids = top3.map { it.id }
        val topEntryId = topEntry?.id ?: "无"

        return Summary(
            total = all.size,
            valid = valid,
            invalid = invalid,
            meanTotal = meanTotal,
            meanBaySegment = meanBaySegment,
            meanDecorSegment = meanDecorSegment,
            meanBayShare = meanBayShare,
            meanDecorShare = meanDecorShare,
            topEntry = topEntry,
            top3 = top3,
            top3Ids = top3Ids,
            validRatio = validRatio,
            invalidRatio = invalidRatio,
            topEntryId = topEntryId,
            invalidReasons = invalidReasons
        )
    }
}
