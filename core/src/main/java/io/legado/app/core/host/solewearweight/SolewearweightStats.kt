package io.legado.app.core.host.solewearweight

/**
 * 双权重排序统计：对一批排序结果做均值、榜首与方案对照。
 * 为什么统计独立成类：Host 负责排序本身，批次复核口径（空结果兜底、占比均值）在此集中约束。
 * 适用条件：入参结果可为空；空结果返回零值统计，禁止除零。
 */
class SolewearweightStats {

    /** 榜首信息记录：无榜首时 id 与标签兜底空串。 */
    data class TopSummary(
        val entryCount: Int,
        val averageComposite: Double,
        val topId: String,
        val topLabel: String,
        val averageDurabilityShare: Double,
        val averageWorkShare: Double
    )

    /**
     * 汇总排序结果：综合分均值、两段占比均值与榜首。
     * 为什么占比按条目平均：复核要看整批排序靠耐穿还是靠工时，不是看榜首一条。
     */
    fun summarize(result: RankResult): TopSummary {
        val entries = result.entries
        val count = entries.size
        if (count == 0) {
            return TopSummary(0, 0.0, "", "", 0.0, 0.0)
        }
        val averageComposite = entries.sumOf { it.composite } / count
        val averageDurShare = entries.sumOf { it.durabilityShare } / count
        val averageWorkShare = entries.sumOf { it.workShare } / count
        val top = entries.first()
        return TopSummary(
            entryCount = count,
            averageComposite = averageComposite,
            topId = top.item.id,
            topLabel = top.item.label,
            averageDurabilityShare = averageDurShare,
            averageWorkShare = averageWorkShare
        )
    }

    /**
     * 两套方案榜首是否换位：均衡与耐穿优先各排一次，比较榜首 id。
     * 为什么在 Stats 层对照：方案选型要看榜首稳定性，属批次复核动作，不进单条排序。
     * 适用条件：清单为空时返回 false。
     */
    fun topChangesUnderSchemes(items: List<SolewearweightItem>, host: SolewearweightHost): Boolean {
        if (items.isEmpty()) {
            return false
        }
        val balanced = host.rank(items, WeightScheme.BALANCED, 1).entries.firstOrNull()
        val durable = host.rank(items, WeightScheme.DURABILITY_FIRST, 1).entries.firstOrNull()
        return balanced?.item?.id != durable?.item?.id
    }

    /**
     * 方案权重自检：两套方案权重和都应为 1。
     * 为什么提供自检：权重口径是排序根基，CI 之外的人工复核可直接调用。
     */
    fun weightsValid(scheme: WeightScheme): Boolean {
        val sum = scheme.wDurability + scheme.wWork
        return kotlin.math.abs(sum - 1.0) <= 1e-9
    }

    /**
     * 高于平均综合分的条目数：供识别第一梯队鞋款。
     * 为什么在统计层数：均值基线在批次内定义，Host 单条排序不持有基线。
     */
    fun aboveAverageCount(result: RankResult): Int {
        val entries = result.entries
        if (entries.isEmpty()) {
            return 0
        }
        val average = entries.sumOf { it.composite } / entries.size
        return entries.count { it.composite > average }
    }

    /**
     * 贡献均衡指数：两段占比差的平均绝对值，越小说明得分越均衡。
     * 为什么取差值绝对值：占比一强一弱是结构问题，均值会互相抵消看不出。
     */
    fun balanceIndex(result: RankResult): Double {
        val entries = result.entries
        if (entries.isEmpty()) {
            return 0.0
        }
        val total = entries.sumOf { kotlin.math.abs(it.durabilityShare - it.workShare) }
        return total / entries.size
    }

    /**
     * 指定方案榜首 id：空批次返回空串，供方案对照留痕。
     */
    fun topIdUnderScheme(items: List<SolewearweightItem>, host: SolewearweightHost, scheme: WeightScheme): String {
        val result = host.rank(items, scheme, 1)
        return result.entries.firstOrNull()?.item?.id ?: ""
    }

    /**
     * 低工时条目数：工时低于批次中位工时的条数，供排产看省力款占比。
     * 为什么用中位数：极值工时会拉偏均值，中位工时更稳。
     */
    fun lowWorkHourCount(items: List<SolewearweightItem>): Int {
        if (items.isEmpty()) {
            return 0
        }
        val hours = items.map { it.workHours }.filter { it.isFinite() && it >= 0.0 }.sorted()
        if (hours.isEmpty()) {
            return 0
        }
        val median = hours[hours.size / 2]
        return items.count { it.workHours < median }
    }

    /**
     * 生成复核报告：把榜首、均分、均衡指数、梯队条数打包成一条记录。
     * 为什么在统计层装配：报告字段都是批次复核口径，不进单条排序结果。
     */
    fun reportOf(result: RankResult): WeightBalanceReport {
        val summary = summarize(result)
        return WeightBalanceReport(
            schemeLabel = result.scheme.label,
            topId = summary.topId,
            averageComposite = summary.averageComposite,
            balanceIndex = balanceIndex(result),
            aboveAverageCount = aboveAverageCount(result)
        )
    }

    /**
     * TopK 标签清单：按名次返回鞋品标签，供榜单界面直接渲染。
     */
    fun topLabels(result: RankResult): List<String> =
        result.entries.map { it.item.label }

    /**
     * 工时占比均值：整批工时段贡献平均占比，看排序偏省力还是偏耐穿。
     */
    fun averageWorkShare(result: RankResult): Double {
        val entries = result.entries
        if (entries.isEmpty()) {
            return 0.0
        }
        return entries.sumOf { it.workShare } / entries.size
    }

    /**
     * 两套方案次序换位条数：同一批清单在两方案下排名不同的条目数。
     * 为什么统计换位条数：只看榜首换位不够，中段换位多说明方案敏感。
     */
    fun rankSwitchesBetweenSchemes(items: List<SolewearweightItem>, host: SolewearweightHost): Int {
        if (items.isEmpty()) {
            return 0
        }
        val balanced = host.rank(items, WeightScheme.BALANCED, items.size).entries.map { it.item.id }
        val durable = host.rank(items, WeightScheme.DURABILITY_FIRST, items.size).entries.map { it.item.id }
        return balanced.zip(durable).count { (a, b) -> a != b }
    }
}
