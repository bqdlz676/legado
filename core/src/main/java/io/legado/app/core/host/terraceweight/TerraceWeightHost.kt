package io.legado.app.core.host.terraceweight

import kotlin.math.isNaN

/**
 * 廊庑排序宿主：纯函数打分，同一批条目与同一方案多次排序结果一致。
 * 适用条件：通长按批次最大值归一化，层级按序数上限归一化；非法数值兜底为零，不抛异常。
 */
class TerraceWeightHost {

    /**
     * 主入口：按指定方案对条目打分排序并切出 TopK。
     * @param entries 待排序条目
     * @param scheme 权重方案
     * @param k 取前几名；非正取值回退默认条数，超过条目数时取全量
     */
    fun rank(entries: List<WeightEntry>, scheme: WeightScheme, k: Int = DEFAULT_TOP_K): WeightResult {
        // 批次最大通长作为归一化基准；全批为空或通长全非正时，归一化值统一兜底为零
        val maxLength = entries.maxOfOrNull { safeLength(it.totalLength) } ?: 0.0
        // 逐条打分：两段贡献分开记录，总分等于两段之和
        val scored = entries.map { entry ->
            scoreOne(entry, scheme, maxLength)
        }
        // 排序：总分降序，并列时按标识升序兜底，保证同批结果次序稳定可复现
        val sorted = scored.sortedWith(compareByDescending<WeightScored> { it.score }.thenBy { it.id })
        // 名次回填：从 1 起排，与排序后的位置一一对应
        val ranked = sorted.mapIndexed { index, item -> item.copy(rank = index + 1) }
        // TopK 切片：条数先夹持到合法范围，空批返回空切片
        val topK = topKOf(ranked, k)
        return WeightResult(
            items = ranked,
            topK = topK,
            scheme = scheme,
            sourceCount = entries.size
        )
    }

    /** 两套方案并行排序：同一批条目分别出结果，供方案对照与批次切换使用 */
    fun rankBoth(entries: List<WeightEntry>): Map<WeightScheme, WeightResult> =
        mapOf(
            WeightScheme.REGULAR to rank(entries, WeightScheme.REGULAR),
            WeightScheme.LOFTY to rank(entries, WeightScheme.LOFTY)
        )

    /** 单条打分：通长段与台基段分别归一化后乘各自权重 */
    internal fun scoreOne(entry: WeightEntry, scheme: WeightScheme, maxLength: Double): WeightScored {
        // 通长归一化：负长与 NaN 视为零；最大长为零时也取零，避免除零
        val lengthNorm = normalizeLength(entry.totalLength, maxLength)
        // 层级归一化：序数夹持到 0–4 后除以序数上限
        val tierNorm = clampOrdinal(entry.tierOrdinal).toDouble() / TIER_ORDINAL_MAX
        val lengthSegment = scheme.lengthWeight * lengthNorm
        val tierSegment = scheme.tierWeight * tierNorm
        val score = lengthSegment + tierSegment
        return WeightScored(
            id = entry.id,
            lengthSegment = lengthSegment,
            tierSegment = tierSegment,
            score = score,
            rank = 0
        )
    }

    /** 通长清洗：NaN 兜底零，负值兜底零，保留正值原值 */
    internal fun safeLength(length: Double): Double = when {
        length.isNaN() -> 0.0
        length < 0.0 -> 0.0
        else -> length
    }

    /** 通长归一化：以批次最大长为基准；基准非正时返回零 */
    internal fun normalizeLength(length: Double, maxLength: Double): Double {
        val clean = safeLength(length)
        if (maxLength <= 0.0) return 0.0
        return if (clean > maxLength) 1.0 else clean / maxLength
    }

    /** 层级序数夹持：低于零取零，高于上限取上限，防止越档放大台基段 */
    internal fun clampOrdinal(ordinal: Int): Int = when {
        ordinal < 0 -> 0
        ordinal > TIER_ORDINAL_MAX -> TIER_ORDINAL_MAX
        else -> ordinal
    }

    /** 层级标签：序数夹持后返回对应档中文名，供注记展示 */
    fun tierLabel(ordinal: Int): String {
        val labels = listOf("素土", "单阶", "双阶", "三阶", "须弥座")
        return labels[clampOrdinal(ordinal)]
    }

    /**
     * 两段占比：把单条总分拆成通长段与台基段份额。
     * 适用条件：总分为零时两段份额均记零，避免除零。
     */
    fun segmentShare(scored: WeightScored): SegmentShare {
        if (scored.score <= 0.0) return SegmentShare(scored.id, 0.0, 0.0)
        return SegmentShare(
            id = scored.id,
            lengthShare = scored.lengthSegment / scored.score,
            tierShare = scored.tierSegment / scored.score
        )
    }

    /** 分值分档：高分、中分、低分三档；负分兜底归入低分 */
    fun scoreBand(score: Double): ScoreBand = when {
        score >= SCORE_HIGH -> ScoreBand.HIGH
        score < SCORE_LOW -> ScoreBand.LOW
        else -> ScoreBand.MID
    }

    /**
     * 条目诊断：列出通长与层级字段的清洗原因；无问题返回空列表。
     * 适用条件：诊断只描述清洗动作，不改变打分结果。
     */
    fun diagnose(entry: WeightEntry): List<EntryDiagnosis> {
        val issues = mutableListOf<EntryDiagnosis>()
        when {
            entry.totalLength.isNaN() ->
                issues.add(EntryDiagnosis(entry.id, "通长为 NaN，兜底为零"))
            entry.totalLength < 0.0 ->
                issues.add(EntryDiagnosis(entry.id, "通长为负，兜底为零"))
        }
        if (entry.tierOrdinal < 0 || entry.tierOrdinal > TIER_ORDINAL_MAX) {
            issues.add(EntryDiagnosis(entry.id, "层级序数越界，夹持到 0–$TIER_ORDINAL_MAX"))
        }
        return issues
    }

    /** 条目均分：空批返回零，避免除零 */
    fun averageScore(items: List<WeightScored>): Double =
        if (items.isEmpty()) 0.0 else items.sumOf { it.score } / items.size

    /** 全部可用方案：按声明顺序返回，供方案切换控件遍历 */
    fun schemes(): List<WeightScheme> = WeightScheme.values().toList()

    /** 名次标识序列：按排序后的名次顺序返回条目标识 */
    fun idsOf(result: WeightResult): List<String> = result.items.map { it.id }

    /** 批次分差：最高、最低分与极差；空批三项均记零 */
    fun scoreSpread(items: List<WeightScored>): ScoreSpread {
        val max = items.maxOfOrNull { it.score } ?: 0.0
        val min = items.minOfOrNull { it.score } ?: 0.0
        return ScoreSpread(max, min, max - min)
    }

    /** 名次标签序列：逐条附分值档，供榜单直接渲染 */
    fun slipsOf(result: WeightResult): List<RankSlip> = result.items.map {
        RankSlip(it.id, it.rank, it.score, scoreBand(it.score))
    }

    /** 榜首条目：空批返回 null，调用方自行判空 */
    fun topEntry(result: WeightResult): WeightScored? = result.topK.firstOrNull()

    /** 按分值档筛选：返回落入指定档位的打分条目 */
    fun filterByBand(items: List<WeightScored>, band: ScoreBand): List<WeightScored> =
        items.filter { scoreBand(it.score) == band }

    /** 批量诊断：汇总一批条目的字段清洗原因，无问题返回空列表 */
    fun diagnoseAll(entries: List<WeightEntry>): List<EntryDiagnosis> =
        entries.flatMap { diagnose(it) }

    /** 方案权重拆分：返回通长权重与台基权重，供权重对照展示 */
    fun schemeWeights(scheme: WeightScheme): Pair<Double, Double> =
        scheme.lengthWeight to scheme.tierWeight

    /** 名次标识序列：与 idsOf 同义，按榜单顺序返回 */
    fun rankedIds(result: WeightResult): List<String> = result.items.map { it.id }

    /** 条目总数：便捷取排序结果规模 */
    fun sizeOf(result: WeightResult): Int = result.sourceCount

    /** 空批判读：排序结果无条目时返回真 */
    fun isEmpty(result: WeightResult): Boolean = result.items.isEmpty()

    /** 取结果所用方案：供批次对照时回查权重口径 */
    fun schemeOf(result: WeightResult): WeightScheme = result.scheme

    /** 按名次取条目：名次越界返回 null，调用方自行判空 */
    fun atRank(rank: Int, result: WeightResult): WeightScored? =
        result.items.firstOrNull { it.rank == rank }

    /** 条目规模：便捷取待排序清单长度 */
    fun entryCount(entries: List<WeightEntry>): Int = entries.size

    /** 分值档人读标签：供榜单与统计列表统一展示 */
    fun bandLabel(band: ScoreBand): String = band.label

    /** 榜首总分：空批返回零，避免除空取值 */
    fun topScore(result: WeightResult): Double = result.topK.firstOrNull()?.score ?: 0.0

    /** 方案标签：返回方案中文名，供结果回查展示 */
    fun schemeLabel(scheme: WeightScheme): String = scheme.label

    /** 打分数值清单：按榜单顺序返回总分，供折线与分布统计使用 */
    fun scoreList(result: WeightResult): List<Double> = result.items.map { it.score }

    /** 按标识查条目：标识不存在返回 null，供详情页回查使用 */
    fun findById(id: String, result: WeightResult): WeightScored? =
        result.items.firstOrNull { it.id == id }

    /** 条目标识集合：去重后返回，供重复标识核对使用 */
    fun idSet(entries: List<WeightEntry>): Set<String> = entries.map { it.id }.toSet()

    /** 台基段均分：空批返回零，供两段贡献对照使用 */
    fun meanTierSegment(items: List<WeightScored>): Double =
        if (items.isEmpty()) 0.0 else items.sumOf { it.tierSegment } / items.size

    /** 待排序标识序列：按入参顺序返回，供与结果榜单对照 */
    fun entryIds(entries: List<WeightEntry>): List<String> = entries.map { it.id }

    /** TopK 切片：条数夹持到 1–条目数之间；空批返回空列表 */
    private fun topKOf(ranked: List<WeightScored>, k: Int): List<WeightScored> {
        if (ranked.isEmpty()) return emptyList()
        val safeK = when {
            k <= 0 -> DEFAULT_TOP_K
            else -> k
        }.coerceAtMost(ranked.size)
        return ranked.take(safeK)
    }

    /** 方案对照：同一批条目分别跑两套方案，比较榜首归属与总分差 */
    fun compareSchemes(entries: List<WeightEntry>): SchemeCompare {
        val regular = rank(entries, WeightScheme.REGULAR, 1)
        val lofty = rank(entries, WeightScheme.LOFTY, 1)
        val regularTop = regular.topK.firstOrNull()
        val loftyTop = lofty.topK.firstOrNull()
        return SchemeCompare(
            regularTopId = regularTop?.id ?: "",
            loftyTopId = loftyTop?.id ?: "",
            regularTopScore = regularTop?.score ?: 0.0,
            loftyTopScore = loftyTop?.score ?: 0.0,
            scoreGap = (regularTop?.score ?: 0.0) - (loftyTop?.score ?: 0.0)
        )
    }
}
