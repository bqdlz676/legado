package io.legado.app.core.host.rubbingweight

/**
 * 双权重排序门面：批内归一化年代，按选定方案加权打分，输出 TopK 与贡献分解。
 *
 * 年代为什么批内归一化：跨朝代年份跨度差异极大，直接用公元纪年做分量会压垮可读率；
 * 批内 min-max 归一到 [0,1]，年代越古分数越高，分量尺度才与可读率对齐。
 */
class RubbingWeightHost {

    /** 内置方案索引：按 key 切换，未知名回落可读性优先，避免调用方拿到 null。 */
    private val schemes: Map<String, RubbingScheme> =
        RubbingScheme.BUILT_IN.associateBy { it.key }

    /** 可取方案表：对外只读暴露，供界面列出两套权重。 */
    fun schemes(): List<RubbingScheme> = RubbingScheme.BUILT_IN

    /** 取方案：key 未命中时回落可读性优先，保证打分始终有确定权重可用。 */
    fun schemeOf(key: String): RubbingScheme {
        return schemes[key] ?: RubbingScheme.READABILITY_FIRST
    }

    /**
     * 年代归一化：返回 id 到年代分的映射。
     *
     * 同年份批次：年代分一律取中性 0.5，不把年代维度压成零贡献；
     * 若全取 0，年代优先方案会退化成只按可读率排序。
     */
    fun eraScores(entries: List<RubbingWeightEntry>): Map<String, Double> {
        if (entries.isEmpty()) {
            return emptyMap()
        }
        val minYear = entries.minByOrNull { it.year }?.year ?: 0
        val maxYear = entries.maxByOrNull { it.year }?.year ?: 0
        if (minYear == maxYear) {
            return entries.associate { it.id to 0.5 }
        }
        val span = (maxYear - minYear).toDouble()
        return entries.associate { entry ->
            val score = (maxYear - entry.year).toDouble() / span
            entry.id to score.coerceIn(0.0, 1.0)
        }
    }

    /**
     * 全量打分排序：返回带名次的完整榜单。
     *
     * 次序规则写死：总分降序；总分并列时按 id 升序兜底，保证同批次多次排序结果稳定。
     */
    fun scoreBatch(
        entries: List<RubbingWeightEntry>,
        schemeKey: String
    ): List<RubbingRanked> {
        if (entries.isEmpty()) {
            return emptyList()
        }
        val scheme = schemeOf(schemeKey)
        val eraMap = eraScores(entries)

        val scored = entries.map { entry ->
            val eraScore = eraMap[entry.id] ?: 0.5
            scoreOne(entry, scheme, eraScore)
        }

        val ordered = scored.sortedWith(
            compareByDescending<RubbingRanked> { it.totalScore }.thenBy { it.id }
        )
        return ordered.mapIndexed { index, item -> item.copy(rank = index + 1) }
    }

    /**
     * 批量取 TopK。
     *
     * k 非法（≤0）返回空榜；k 大于条目数返回全部，不截断报错。
     */
    fun rank(
        entries: List<RubbingWeightEntry>,
        schemeKey: String,
        k: Int
    ): List<RubbingRanked> {
        if (entries.isEmpty() || k <= 0) {
            return emptyList()
        }
        val ordered = scoreBatch(entries, schemeKey)
        return if (k >= ordered.size) ordered else ordered.take(k)
    }

    /** 两套方案 TopK 的共同条目：交集按可读性方案名次排列，供稳健榜首参考。 */
    fun intersectionTopK(
        entries: List<RubbingWeightEntry>,
        k: Int
    ): List<String> {
        if (entries.isEmpty() || k <= 0) {
            return emptyList()
        }
        val first = rank(entries, RubbingScheme.READABILITY_FIRST.key, k)
        val second = rank(entries, RubbingScheme.ERA_FIRST.key, k)
        val secondIds = second.map { it.id }.toSet()
        return first.map { it.id }.filter { it in secondIds }
    }

    /** 可读率收敛：NaN 按零可读处理，越界钳到 [0,1]，对外暴露供录入清洗复用。 */
    fun normalizeLegibility(rate: Double): Double {
        if (rate.isNaN()) {
            return 0.0
        }
        return rate.coerceIn(0.0, 1.0)
    }

    /** 榜单中位数：偶数条取中间两项均值；空榜返回零。 */
    fun medianScore(ranked: List<RubbingRanked>): Double {
        if (ranked.isEmpty()) {
            return 0.0
        }
        val sorted = ranked.map { it.totalScore }.sorted()
        val mid = sorted.size / 2
        return if (sorted.size % 2 == 1) sorted[mid] else (sorted[mid - 1] + sorted[mid]) / 2.0
    }

    /** 弱榜条目：总分低于阈值的入榜条目，按原榜单次序返回，供待考篇目筛选。 */
    fun weakEntries(
        entries: List<RubbingWeightEntry>,
        schemeKey: String,
        threshold: Double
    ): List<RubbingRanked> {
        return scoreBatch(entries, schemeKey).filter { it.totalScore < threshold }
    }

    /** 年代先后序：年份越小（越古）越靠前；同年份按 id 升序兜底，次序稳定。 */
    fun eraOrder(entries: List<RubbingWeightEntry>): List<RubbingWeightEntry> {
        return entries.sortedWith(
            compareBy<RubbingWeightEntry> { it.year }.thenBy { it.id }
        )
    }

    /** 并列条数：总分相同的条目组数计数，供判断榜单区分度。 */
    fun tieGroupCount(ranked: List<RubbingRanked>): Int {
        if (ranked.isEmpty()) {
            return 0
        }
        val groups = ranked.groupBy { it.totalScore }
        return groups.count { it.value.size > 1 }
    }

    /** 单条分解文案：把两项贡献拼成可读说明，供详情页直接展示。 */
    fun breakdownText(entry: RubbingWeightEntry, schemeKey: String): String {
        val scheme = schemeOf(schemeKey)
        val eraScore = 0.5
        val legScore = normalizeLegibility(entry.legibility)
        val legPart = scheme.wLegibility * legScore
        val eraPart = scheme.wEra * eraScore
        return "${entry.name}：可读贡献 $legPart，年代贡献 $eraPart"
    }

    /** 单条打分：可读率先收敛到 [0,1]，NaN 按零可读处理。 */
    private fun scoreOne(
        entry: RubbingWeightEntry,
        scheme: RubbingScheme,
        eraScore: Double
    ): RubbingRanked {
        val legScore = normalizeLegibility(entry.legibility)
        val legPart = scheme.wLegibility * legScore
        val eraPart = scheme.wEra * eraScore
        val total = legPart + eraPart
        val legShare = if (total > 0.0) legPart / total else 0.0

        return RubbingRanked(
            id = entry.id,
            name = entry.name,
            rank = 0,
            totalScore = total,
            legPart = legPart,
            eraPart = eraPart,
            legShare = legShare,
            schemeKey = scheme.key,
            note = "可读性贡献占比 $legShare"
        )
    }
}
