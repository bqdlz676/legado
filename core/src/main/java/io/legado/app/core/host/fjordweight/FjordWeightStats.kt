package io.legado.app.core.host.fjordweight

// 排序批次统计：汇总分数均值、TopK 贡献占比、两套权重的贡献合计。
// 只读聚合，不改原始排序；空批次返回零值对象。
data class FjordWeightStats(
    val regionCount: Int,
    val averageScore: Double,
    val topKSize: Int,
    val topKScoreSum: Double,
    val areaContributionSum: Double,
    val capacityContributionSum: Double
)

class FjordWeightStatsHost {

    // 汇总成功结果；失败结果不进统计，由调用方另行归集。
    fun summarize(result: FjordWeightResultSealed): FjordWeightStats {
        if (result !is FjordWeightResultSealed.Success) {
            return emptyStats()
        }
        val value = result.value
        if (value.ranked.isEmpty()) {
            return emptyStats()
        }

        val scoreSum = value.ranked.sumOf { it.blendedScore }
        val areaPartSum = value.ranked.sumOf { it.areaContribution }
        val capPartSum = value.ranked.sumOf { it.capacityContribution }
        val topSum = value.topK.sumOf { it.blendedScore }
        val avg = scoreSum / value.ranked.size

        return FjordWeightStats(
            regionCount = value.ranked.size,
            averageScore = avg,
            topKSize = value.topK.size,
            topKScoreSum = topSum,
            areaContributionSum = areaPartSum,
            capacityContributionSum = capPartSum
        )
    }

    // TopK 分数占全批比例：衡量头部集中程度；分母为零时返回 0。
    fun topKConcentration(stats: FjordWeightStats): Double {
        val all = stats.averageScore * stats.regionCount
        if (all <= 0.0) return 0.0
        return stats.topKScoreSum / all
    }

    // 混合方案下两套贡献的比例；纯面积或纯承载力方案另一项为零，比例自然落 0 或 1。
    fun capacityContributionRatio(stats: FjordWeightStats): Double {
        val all = stats.areaContributionSum + stats.capacityContributionSum
        if (all <= 0.0) return 0.0
        return stats.capacityContributionSum / all
    }

    // 取第 rank 名；越界返回 null，调用方判空，不在此抛异常。
    fun atRank(result: FjordWeightResult, rank: Int): FjordRanked? {
        return result.ranked.firstOrNull { it.rank == rank }
    }

    // 方案对照：同一批次分别跑三套方案，返回每方案第一名 id，便于注记层对比权重敏感程度。
    fun compareSchemes(
        host: FjordWeightHost,
        regions: List<FjordRegion>,
        topK: Int
    ): Map<FjordWeightScheme, String?> {
        val out = HashMap<FjordWeightScheme, String?>()
        for (scheme in FjordWeightScheme.values()) {
            val res = host.rank(regions, scheme, topK)
            out[scheme] = if (res is FjordWeightResultSealed.Success) {
                res.value.topK.firstOrNull()?.id
            } else {
                null
            }
        }
        return out.toMap()
    }

    private fun emptyStats(): FjordWeightStats {
        return FjordWeightStats(
            regionCount = 0,
            averageScore = 0.0,
            topKSize = 0,
            topKScoreSum = 0.0,
            areaContributionSum = 0.0,
            capacityContributionSum = 0.0
        )
    }

    // 全批按名次排列的 id 序列；供注记层画排序条，顺序与 rank 字段一致。
    fun orderedIds(result: FjordWeightResult): List<String> {
        return result.ranked.map { it.id }
    }

    // 可切换方案清单；设置页枚举直接来自模型，不另造一份列表。
    fun availableSchemes(): List<FjordWeightScheme> {
        return FjordWeightScheme.values().toList()
    }

    // 平均面积贡献与平均承载力贡献；空批次返回 0，不做除零。
    fun averageAreaContribution(stats: FjordWeightStats): Double {
        if (stats.regionCount == 0) return 0.0
        return stats.areaContributionSum / stats.regionCount
    }

    fun averageCapacityContribution(stats: FjordWeightStats): Double {
        if (stats.regionCount == 0) return 0.0
        return stats.capacityContributionSum / stats.regionCount
    }

    // TopK 是否覆盖了指定分数阈值之上的区域；阈值由注记层按观感给定。
    fun topKCovers(result: FjordWeightResult, threshold: Double): Boolean {
        return result.topK.all { it.blendedScore >= threshold }
    }

    // 区域贡献是否均衡：两套贡献占比都落在 [0.2, 0.8] 视为均衡；纯方案自然落一端。
    fun contributionBalanced(stats: FjordWeightStats): Boolean {
        val capRatio = capacityContributionRatio(stats)
        return capRatio in 0.2..0.8
    }

    // 排行行列表：按名次导出，列表视图直接绑定名次、标识与总分。
    fun rankRows(result: FjordWeightResult): List<FjordRankRow> {
        return result.ranked.map {
            FjordRankRow(rank = it.rank, id = it.id, score = it.blendedScore)
        }
    }

    // 方案概览列表：标明每套方案是否启用面积、是否启用承载力，避免文案散落各处。
    fun schemeOverviews(): List<FjordSchemeOverview> {
        return FjordWeightScheme.values().map { scheme ->
            FjordSchemeOverview(
                code = scheme.code,
                label = scheme.label,
                usesArea = scheme != FjordWeightScheme.CAPACITY_ONLY,
                usesCapacity = scheme != FjordWeightScheme.AREA_ONLY
            )
        }
    }
}
