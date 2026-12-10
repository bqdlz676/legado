package io.legado.app.core.host.glossweight

/**
 * 双权重排序统计：批次均分、榜首条目、两段贡献合计与得分分档计数。
 *
 * 口径说明：
 * - 只统计已排序结果中的条目，不在此处重算得分；
 * - 均值分母先判空，空批返回零值摘要；
 * - 贡献合计为各条目占比的算术和，用于观察一批墨次整体偏色泽还是偏省烟。
 */
class GlossWeightStats {

    private val host = GlossWeightHost()

    /**
     * 排序结果摘要。
     * [bestId] 为榜首条目编号；空批为空串，保证字段不为 null。
     * [bands] 为优、中、差三档计数，缺项补零。
     */
    data class WeightSummary(
        /** 入列条目数 */
        val count: Int,
        /** 平均加权得分；空批为 0.0 */
        val averageScore: Double,
        /** 榜首条目编号；空批为空串 */
        val bestId: String,
        /** 生效方案 */
        val scheme: WeightScheme,
        /** 墨色段贡献占比合计 */
        val totalGlossShare: Double,
        /** 省烟段贡献占比合计 */
        val totalSootShare: Double,
        /** 三档得分分布 */
        val bands: Map<ScoreBand, Int>
    )

    /**
     * 由 [RankResult] 生成摘要。
     * 适用条件：结果可为空；空批时计数为 0、均分 0.0、榜首为空串。
     */
    fun summarize(result: RankResult): WeightSummary {
        val entries = result.entries
        if (entries.isEmpty()) {
            return WeightSummary(
                count = 0,
                averageScore = 0.0,
                bestId = "",
                scheme = result.scheme,
                totalGlossShare = 0.0,
                totalSootShare = 0.0,
                bands = emptyBands()
            )
        }
        val average = entries.sumOf { it.score } / entries.size
        val totalGloss = entries.sumOf { it.glossShare }
        val totalSoot = entries.sumOf { it.sootShare }
        val bands = emptyBands().toMutableMap()
        for (item in entries) {
            val band = host.scoreBand(item.score)
            bands[band] = (bands[band] ?: 0) + 1
        }
        return WeightSummary(
            count = entries.size,
            averageScore = average,
            bestId = entries.first().entry.id,
            scheme = result.scheme,
            totalGlossShare = totalGloss,
            totalSootShare = totalSoot,
            bands = bands.toMap()
        )
    }

    /**
     * 一批条目的平均墨色浓度。
     * 适用条件：空列表返回 0.0，不做除零。
     */
    fun averageGloss(entries: List<GlossEntry>): Double {
        if (entries.isEmpty()) {
            return 0.0
        }
        return entries.sumOf { it.gloss } / entries.size
    }

    /**
     * 一批条目的平均耗烟量（g）。
     * 口径与 [averageGloss] 一致：空表零值兜底。
     */
    fun averageSoot(entries: List<GlossEntry>): Double {
        if (entries.isEmpty()) {
            return 0.0
        }
        return entries.sumOf { it.soot } / entries.size
    }

    /**
     * 省烟优先级判断：省烟方案下耗烟权重是否高于墨色权重。
     * 为什么提供布尔判定：上层据此决定是否在注记中标注“省烟优先”。
     */
    fun favorsSoot(scheme: WeightScheme): Boolean = scheme.sootWeight > scheme.glossWeight

    /**
     * 指定得分档的条目数。
     * 缺档返回 0，上层渲染不必再判空键。
     */
    fun bandCount(summary: WeightSummary, band: ScoreBand): Int =
        summary.bands[band] ?: 0

    /** 优档条目数的快捷取法，等价于 [bandCount] 传 EXCELLENT */
    fun excellentCount(summary: WeightSummary): Int =
        bandCount(summary, ScoreBand.EXCELLENT)

    /** 中档条目数的快捷取法 */
    fun fairCount(summary: WeightSummary): Int = bandCount(summary, ScoreBand.FAIR)

    /** 差档条目数的快捷取法 */
    fun poorCount(summary: WeightSummary): Int = bandCount(summary, ScoreBand.POOR)

    /** 结果条目的平均墨色；空结果返回 0.0 */
    fun averageResultGloss(result: RankResult): Double {
        if (result.entries.isEmpty()) {
            return 0.0
        }
        return result.entries.sumOf { it.entry.gloss } / result.entries.size
    }

    /** 结果条目的平均耗烟；空结果返回 0.0 */
    fun averageResultSoot(result: RankResult): Double {
        if (result.entries.isEmpty()) {
            return 0.0
        }
        return result.entries.sumOf { it.entry.soot } / result.entries.size
    }

    /**
     * 榜首得分集中度：首条得分 / 得分合计。
     * 用于观察优势是否集中在单锭；分母为得分合计，合计非正返回 0.0 兜底。
     */
    fun scoreConcentration(result: RankResult): Double {
        if (result.entries.isEmpty()) {
            return 0.0
        }
        val total = result.entries.sumOf { it.score }
        if (total <= 0.0) {
            return 0.0
        }
        return result.entries.first().score / total
    }

    /**
     * 数量最多的得分档；空批返回中档作默认落点。
     * 为什么给默认档：上层注记需要确定一个主档位，不空悬。
     */
    fun dominantBand(summary: WeightSummary): ScoreBand {
        if (summary.count == 0) {
            return ScoreBand.FAIR
        }
        return summary.bands.maxByOrNull { it.value }?.key ?: ScoreBand.FAIR
    }

    /**
     * 一批墨次是否偏色泽：墨色段贡献合计大于省烟段即为偏色泽。
     * 空批返回 false，避免把无批次误判为倾向色泽。
     */
    fun glossDominated(summary: WeightSummary): Boolean =
        summary.count > 0 && summary.totalGlossShare > summary.totalSootShare

    /** 一批墨次是否偏省烟：与 [glossDominated] 互补，空批返回 false */
    fun sootDominated(summary: WeightSummary): Boolean =
        summary.count > 0 && summary.totalSootShare > summary.totalGlossShare

    /** 生效方案中文名直取，供注记文案使用 */
    fun schemeName(summary: WeightSummary): String = summary.scheme.label

    /** 三档计数之和，应等于入列条目数，供自检核对分布无漏计 */
    fun bandCountTotal(summary: WeightSummary): Int = summary.bands.values.sum()

    /** 三档固定补零的分布表，避免上层遇到缺键再判空 */
    private fun emptyBands(): Map<ScoreBand, Int> = ScoreBand.values().associateWith { 0 }
}
