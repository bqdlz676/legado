package io.legado.app.core.host.peaktierweight

/**
 * 架笔量·排序 Host：编排"归一化 → 加权 → 排名 → 截 TopK"，对外返确定报告。
 */
class PeaktierweightHost {

    /**
     * 主入口：按指定方案排序并取前 K 条。
     * @param items 待排序架品；空列表返空报告，不抛异常。
     * @param scheme 权重方案：均衡 / 笔位优先。
     * @param topK 取前几条；负值按 0 处理，超过条数按全量处理。
     */
    fun rank(
        items: List<PeaktierweightItem>,
        scheme: PeaktierweightScheme,
        topK: Int,
    ): PeaktierweightReport {
        // 空列表兜底：直接返空报告，权重仍记录所用方案，便于上层识别空态。
        if (items.isEmpty()) {
            return PeaktierweightReport(
                scheme = scheme,
                schemeLabel = scheme.label(),
                capacityWeight = scheme.capacityWeight,
                hourWeight = scheme.hourWeight,
                topK = 0,
                entries = emptyList(),
            )
        }
        // 归一化基准：最大笔数与最大工时；脏值在 calc 内部已兜底。
        val maxCapacity = items.maxOf { if (it.capacity >= 0) it.capacity else 0 }
        val maxHours = items.maxOf { if (it.hours >= 0.0 && it.hours.isFinite()) it.hours else 0.0 }
        // 逐条加权得分。
        val composed = items.map { PeaktierweightCalc.compose(it, scheme, maxCapacity, maxHours) }
        // 排序：总分降序，同分按编号升序。
        val sorted = composed.sortedWith(Comparator { a, b -> PeaktierweightCalc.compare(a, b) })
        // 名次赋值：从 1 起，名次与排序位置一致。
        val ranked = sorted.mapIndexed { index, entry -> entry.copy(rank = index + 1) }
        // TopK 截断：先把 K 钳到 0 与条数之间，防止越界取子列表。
        val k = when {
            topK < 0 -> 0
            topK > ranked.size -> ranked.size
            else -> topK
        }
        val top = if (k == 0) emptyList() else ranked.subList(0, k)
        return PeaktierweightReport(
            scheme = scheme,
            schemeLabel = scheme.label(),
            capacityWeight = scheme.capacityWeight,
            hourWeight = scheme.hourWeight,
            topK = k,
            entries = top,
        )
    }

    /** 便捷重载：默认取全量（K = 条目数），只切方案。 */
    fun rankAll(items: List<PeaktierweightItem>, scheme: PeaktierweightScheme): PeaktierweightReport {
        return rank(items, scheme, items.size)
    }

    /**
     * 方案切换复核：同一份条目在两套方案下都出报告，供对比笔位优先与均衡的次序差异。
     * 返回 Map：方案 → 报告，键为方案枚举。
     */
    fun rankBoth(items: List<PeaktierweightItem>, topK: Int): Map<PeaktierweightScheme, PeaktierweightReport> {
        return mapOf(
            PeaktierweightScheme.BALANCED to rank(items, PeaktierweightScheme.BALANCED, topK),
            PeaktierweightScheme.CAPACITY_FIRST to rank(items, PeaktierweightScheme.CAPACITY_FIRST, topK),
        )
    }

    /**
     * 条目注记描述：把单条排序结果拼成一行中文说明，含两段贡献分解。
     * 供榜单卡片直接展示，避免前端再拼口径。
     */
    fun describe(entry: PeaktierweightEntry): String {
        return "#${entry.rank} ${entry.id} 总分${"%.3f".format(entry.score)}" +
            "（笔位段${PeaktierweightCalc.shareText(entry.capacityShare)}" +
            " / 工时段${PeaktierweightCalc.shareText(entry.hourShare)}）"
    }

    /** 筛出总分不低于阈值的条目：供挑入围架品，阈值为负时全量保留。 */
    fun filterAboveScore(report: PeaktierweightReport, threshold: Double): List<PeaktierweightEntry> {
        return report.entries.filter { it.score >= threshold }
    }

    /** 按名次取条目：名次从 1 起；越界回退 null 由调用方判空，本层不抛异常。 */
    fun entryAtRank(report: PeaktierweightReport, rank: Int): PeaktierweightEntry? {
        return report.entries.firstOrNull { it.rank == rank }
    }

    /** 可切换方案清单：供上层渲染方案开关，枚举顺序即展示顺序。 */
    fun schemeList(): List<PeaktierweightScheme> {
        return PeaktierweightScheme.values().toList()
    }

    /** 榜首条目：报告首条即总分最高；空报告回退 null，调用方判空。 */
    fun topEntry(report: PeaktierweightReport): PeaktierweightEntry? {
        return report.entries.firstOrNull()
    }

    /** 方案权重说明文字：供榜单头部标注所用权重口径。 */
    fun schemeWeightText(scheme: PeaktierweightScheme): String {
        return "${scheme.label()}方案（${PeaktierweightCalc.weightText(scheme)}）"
    }

    /**
     * 幂等复核：同一条目、同一方案连排两次，首条编号与总分应一致。
     * 纯计算无随机量，复算必然等值。
     */
    fun isIdempotent(items: List<PeaktierweightItem>, scheme: PeaktierweightScheme, topK: Int): Boolean {
        val first = rank(items, scheme, topK)
        val second = rank(items, scheme, topK)
        if (first.entries.size != second.entries.size) {
            return false
        }
        return first.entries.zip(second.entries).all { (a, b) ->
            a.id == b.id && a.score == b.score && a.rank == b.rank
        }
    }
}
