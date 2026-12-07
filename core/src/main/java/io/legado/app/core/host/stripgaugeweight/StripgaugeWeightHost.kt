package io.legado.app.core.host.stripgaugeweight

import kotlin.math.isNaN

/**
 * 双权重排序入口（Host 层）。
 *
 * 打分口径：批次内 min-max 归一化。面积越高占比越高；工时越低占比越高。
 * 两套权重方案可切换：均衡各半，面积优先 0.7/0.3。
 * 非法条目（NaN 或非正）剔除后单独计数，不参与归一化，避免污染极值。
 */
class StripgaugeWeightHost {

    /**
     * 对一批席品打分排序。
     *
     * @param k 取前 K 名；k ≤ 0 视为取全部，k 超过有效条数截断到全部。
     */
    fun rank(entries: List<GaugeEntry>, scheme: WeightScheme, k: Int): GaugeResult {
        if (entries.isEmpty()) {
            return GaugeResult(
                code = StripgaugeWeightConst.CODE_EMPTY,
                message = "批次为空，无可比席品",
                scheme = scheme,
                entries = emptyList(),
                topK = emptyList(),
                validCount = 0,
                invalidCount = 0
            )
        }

        val valid = ArrayList<GaugeEntry>()
        var invalid = 0
        for (e in entries) {
            if (isValid(e)) {
                valid.add(e)
            } else {
                invalid += 1
            }
        }

        if (valid.isEmpty()) {
            return GaugeResult(
                code = StripgaugeWeightConst.CODE_ALL_INVALID,
                message = "条目全部非法，未产生排序",
                scheme = scheme,
                entries = emptyList(),
                topK = emptyList(),
                validCount = 0,
                invalidCount = invalid
            )
        }

        val minArea = valid.minOf { it.areaCm2 }
        val maxArea = valid.maxOf { it.areaCm2 }
        val minTime = valid.minOf { it.workMinutes }
        val maxTime = valid.maxOf { it.workMinutes }

        val scored = valid.map { e ->
            val areaShare = normalizeHighBetter(e.areaCm2, minArea, maxArea)
            val timeShare = normalizeLowBetter(e.workMinutes, minTime, maxTime)
            val areaContrib = scheme.areaWeight * areaShare
            val timeContrib = scheme.timeWeight * timeShare
            RankEntry(
                rank = 0,
                id = e.id,
                name = e.name,
                areaShare = areaShare,
                timeShare = timeShare,
                areaContrib = areaContrib,
                timeContrib = timeContrib,
                totalScore = areaContrib + timeContrib
            )
        }

        // 排序主键总分降序；同分时按 id 升序，保证结果确定、可复现。
        val sorted = scored.sortedWith(
            compareByDescending<RankEntry> { it.totalScore }.thenBy { it.id }
        )
        val ranked = sorted.mapIndexed { index, entry -> entry.copy(rank = index + 1) }

        val kSafe = when {
            k <= 0 -> ranked.size
            k > ranked.size -> ranked.size
            else -> k
        }
        val topK = ranked.subList(0, kSafe)

        return GaugeResult(
            code = StripgaugeWeightConst.CODE_OK,
            message = "按${scheme.label}方案排序完成",
            scheme = scheme,
            entries = ranked,
            topK = topK,
            validCount = ranked.size,
            invalidCount = invalid
        )
    }

    /** 条目合法性：面积与工时都必须为有限正数。 */
    private fun isValid(e: GaugeEntry): Boolean {
        if (e.areaCm2.isNaN() || e.workMinutes.isNaN()) return false
        if (e.areaCm2 <= 0.0 || e.workMinutes <= 0.0) return false
        if (e.id.isBlank()) return false
        return true
    }

    /** 越高越好的归一化：(x - min)/(max - min)；同值样本取中性 0.5，禁除零。 */
    private fun normalizeHighBetter(x: Double, min: Double, max: Double): Double {
        val range = max - min
        if (range <= 0.0) return StripgaugeWeightConst.NEUTRAL_SHARE
        return (x - min) / range
    }

    /** 越低越好的归一化：(max - x)/(max - min)；同值样本取中性 0.5，禁除零。 */
    private fun normalizeLowBetter(x: Double, min: Double, max: Double): Double {
        val range = max - min
        if (range <= 0.0) return StripgaugeWeightConst.NEUTRAL_SHARE
        return (max - x) / range
    }

    /** 单条贡献分解：从排序条目拆出占比与加权贡献，成对保留便于复核。 */
    fun splitOf(entry: RankEntry): ContributionSplit = ContributionSplit(
        areaShare = entry.areaShare,
        timeShare = entry.timeShare,
        areaContrib = entry.areaContrib,
        timeContrib = entry.timeContrib
    )

    /** 条目档位：按总分落金、银、铜。 */
    fun tierOf(entry: RankEntry): RankTier = RankTier.tierOf(entry.totalScore)

    /** 档位计数：金、银、铜各几条；未出现的档位不进表。 */
    fun tierTally(entries: List<RankEntry>): Map<RankTier, Int> {
        val counts = HashMap<RankTier, Int>()
        for (e in entries) {
            val tier = tierOf(e)
            counts[tier] = (counts[tier] ?: 0) + 1
        }
        return counts
    }

    /** 两套方案各自头名：便于并排比选；无有效条目时对应位置记 null。 */
    fun bestByScheme(entries: List<GaugeEntry>): Map<WeightScheme, RankEntry?> {
        val balanced = rank(entries, WeightScheme.BALANCED, 1).topK.firstOrNull()
        val areaFirst = rank(entries, WeightScheme.AREA_FIRST, 1).topK.firstOrNull()
        return mapOf(
            WeightScheme.BALANCED to balanced,
            WeightScheme.AREA_FIRST to areaFirst
        )
    }
}
