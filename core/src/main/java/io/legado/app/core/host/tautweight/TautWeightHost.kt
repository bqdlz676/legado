package io.legado.app.core.host.tautweight

/**
 * 双权重排序宿主：校验条目、分段打分、排序截断、贡献分解，不读写外部资源。
 * 幂等约定：同一批条目与方案重复排序，名次与占比一致；nowMs 仅留痕，不参与打分。
 */
class TautWeightHost {

    private var lastEvent: TautWeightEvent = TautWeightEvent.Submitted
    private var stats: TautWeightStats = TautWeightStats.Empty

    /** 排序入口：空列表落 Empty，非正 K 落 Failed，越界条目落 Failed，其余打分排序。 */
    fun rank(
        items: List<DrumHitItem>,
        scheme: WeightScheme,
        topK: Int,
        nowMs: Long
    ): TautWeightState {
        if (items.isEmpty()) {
            lastEvent = TautWeightEvent.Rejected(WeightErrorCode.EMPTY_INPUT)
            stats = stats.copy(rejected = stats.rejected + 1)
            return TautWeightState.Empty
        }
        if (topK <= 0) {
            lastEvent = TautWeightEvent.Rejected(WeightErrorCode.BAD_TOP_K)
            stats = stats.copy(rejected = stats.rejected + 1)
            return TautWeightState.Failed(WeightErrorCode.BAD_TOP_K, "TopK 必须为正整数")
        }
        val finiteBad = items.firstOrNull { !it.elasticity.isFinite() || !it.wear.isFinite() }
        if (finiteBad != null) {
            lastEvent = TautWeightEvent.Rejected(WeightErrorCode.NOT_FINITE)
            stats = stats.copy(rejected = stats.rejected + 1)
            return TautWeightState.Failed(WeightErrorCode.NOT_FINITE, "条目含 NaN 或无穷值")
        }
        val rangeBad = items.firstOrNull { !inRange(it.elasticity) || !inRange(it.wear) }
        if (rangeBad != null) {
            lastEvent = TautWeightEvent.Rejected(WeightErrorCode.OUT_OF_RANGE)
            stats = stats.copy(rejected = stats.rejected + 1)
            return TautWeightState.Failed(WeightErrorCode.OUT_OF_RANGE, "弹性或耗皮超出 0–100")
        }
        val ranked = scoreAndSort(items, scheme)
        val average = ranked.map { it.compositeScore }.average()
        stats = recordScheme(stats, scheme)
        stats = stats.copy(
            lists = stats.lists + 1,
            returned = kotlin.math.min(topK, ranked.size),
            lastScheme = scheme.label,
            lastTopK = topK,
            lastAverageComposite = average
        )
        lastEvent = TautWeightEvent.Ranked(ranked.size)
        return if (topK > ranked.size) {
            // 请求 K 多于条目数：不截断，全量返回并标注存疑，避免调用方误以为还有隐藏条目。
            TautWeightState.Degraded(scheme, topK, ranked, "请求 K 大于条目数，返回全部条目")
        } else {
            TautWeightState.Ready(scheme, topK, ranked.take(topK))
        }
    }

    /** 双方案对照：同一批条目分别按两套方案排序，便于比较取向差异，不截断。 */
    fun compareSchemes(items: List<DrumHitItem>, nowMs: Long): Map<WeightScheme, List<RankedEntry>> {
        val balanced = scoreAndSort(items, WeightScheme.BALANCED)
        val saver = scoreAndSort(items, WeightScheme.HIDE_SAVER)
        lastEvent = TautWeightEvent.SchemeSwitched(WeightScheme.BALANCED, WeightScheme.HIDE_SAVER)
        return mapOf(WeightScheme.BALANCED to balanced, WeightScheme.HIDE_SAVER to saver)
    }

    /** 一批条目的复合分中位数：先排序取中间值，偶数条取两中点平均；中位数比均值抗极值扰动，避免单个高分条目带偏代表值。 */
    fun medianScore(items: List<DrumHitItem>, scheme: WeightScheme): Double {
        if (items.isEmpty()) return 0.0
        val scores = items.map { score(it, scheme).compositeScore }.sorted()
        val mid = scores.size / 2
        return if (scores.size % 2 == 1) scores[mid] else (scores[mid - 1] + scores[mid]) / 2.0
    }

    /** 方案榜首条目 id；空列表返回 null，由调用方判空。 */
    fun schemeLeader(items: List<DrumHitItem>, scheme: WeightScheme): String? {
        if (items.isEmpty()) return null
        return scoreAndSort(items, scheme).first().item.id
    }

    /** 条目贡献拆解注记：两段占比直出，供报告展示，不参与排序。 */
    fun explain(entry: RankedEntry): String =
        "弹性占比 ${entry.elasticityShare}，省皮占比 ${entry.wearShare}"

    /** 通用截断：名次表取前 K，K 大于条数时全量返回，与宿主 TopK 口径一致。 */
    fun topKEntries(entries: List<RankedEntry>, k: Int): List<RankedEntry> =
        if (k >= entries.size) entries else entries.take(k)

    /** 单方案完整名次表：不截断、不写计数，供对照与预览复用。 */
    fun schemeEntries(items: List<DrumHitItem>, scheme: WeightScheme): List<RankedEntry> =
        scoreAndSort(items, scheme)

    /** 条目逐项校验：返回首个不通过的错误码，全通过记 OK；逐条落码便于把问题定位到具体条目供剔除清单核对。 */
    fun validateDetail(item: DrumHitItem): WeightErrorCode {
        if (!item.elasticity.isFinite() || !item.wear.isFinite()) return WeightErrorCode.NOT_FINITE
        if (!item.inRange()) return WeightErrorCode.OUT_OF_RANGE
        return WeightErrorCode.OK
    }

    /** 批量拆解注记：逐条生成占比说明，顺序与名次表一致；注记跟随名次表，报告展示不串行。 */
    fun explainAll(entries: List<RankedEntry>): List<String> = entries.map { explain(it) }

    /** 条目省皮当量直取模型口径，宿主不重复写 100 减耗皮。 */
    fun saveWearOf(item: DrumHitItem): Double = item.saveWear()

    /** 双方案对照表：两套名次表成对返回，供取向差异比较。 */
    fun schemePair(items: List<DrumHitItem>): SchemePair =
        SchemePair(
            scoreAndSort(items, WeightScheme.BALANCED),
            scoreAndSort(items, WeightScheme.HIDE_SAVER)
        )

    /** 双方案榜首 id 成对取出；空表对应位置记 null。 */
    fun leaders(items: List<DrumHitItem>): Pair<String?, String?> = schemePair(items).leaders()

    /** 单方案名次表条数；空列表记零。 */
    fun rankCount(items: List<DrumHitItem>, scheme: WeightScheme): Int =
        scoreAndSort(items, scheme).size

    /** 方案中文名直取枚举注记，宿主不自造文案。 */
    fun schemeLabel(scheme: WeightScheme): String = scheme.label

    /** 名次表榜首条目；空表返回 null，由调用方判空。 */
    fun topEntry(entries: List<RankedEntry>): RankedEntry? = entries.firstOrNull()

    /** 均衡方案榜首 id；空列表返回 null。 */
    fun balancedLeader(items: List<DrumHitItem>): String? =
        schemeLeader(items, WeightScheme.BALANCED)

    /** 省皮方案榜首 id；空列表返回 null。 */
    fun saverLeader(items: List<DrumHitItem>): String? =
        schemeLeader(items, WeightScheme.HIDE_SAVER)

    /** 可用方案总数：枚举条目数，供面板核对方案是否齐全。 */
    fun schemeCount(): Int = WeightScheme.values().size

    /** 方案中文名一览，顺序与枚举一致；面板整表渲染与枚举对齐，避免自定义排序漂移。 */
    fun schemeLabels(): List<String> = WeightScheme.values().map { it.label }

    /** 方案对侧直取枚举口径，便于双方案对照时互换。 */
    fun oppositeScheme(scheme: WeightScheme): WeightScheme = scheme.opposite()

    /** 最近一次事件留痕；初始为 Submitted，不暴露 null。 */
    fun lastEvent(): TautWeightEvent = lastEvent

    /** 当前统计快照；外部只读。 */
    fun snapshot(): TautWeightStats = stats

    /** 分段打分并排序：复合分降序，同分按 id 升序，并列结果确定可复现。 */
    private fun scoreAndSort(items: List<DrumHitItem>, scheme: WeightScheme): List<RankedEntry> {
        val scored = items.map { score(it, scheme) }
        val sorted = scored.sortedWith(
            compareByDescending<RankedEntry> { it.compositeScore }.thenBy { it.item.id }
        )
        return sorted.mapIndexed { index, entry -> entry.copy(rank = index + 1) }
    }

    /** 分段打分：弹性段取弹性原值，省皮段取 100 减耗皮，两段各乘方案权重。 */
    private fun score(item: DrumHitItem, scheme: WeightScheme): RankedEntry {
        val elasticPart = scheme.elasticityWeight * item.elasticity
        val wearPart = scheme.wearSavingWeight * (100.0 - item.wear)
        val composite = elasticPart + wearPart
        // 除零保护：复合分为零（两段都为零）时占比记零，不再做除法。
        val elasticShare = if (composite > 0.0) elasticPart / composite else 0.0
        val wearShare = if (composite > 0.0) wearPart / composite else 0.0
        return RankedEntry(item, 0, composite, elasticPart, wearPart, elasticShare, wearShare)
    }

    /** 区间判定：分数须落在 0–100 闭区间内。 */
    private fun inRange(value: Double): Boolean =
        value >= ScoreRange.MIN && value <= ScoreRange.MAX

    /** 按方案累加调用桶；两套方案互斥，每次排序只进一桶。 */
    private fun recordScheme(current: TautWeightStats, scheme: WeightScheme): TautWeightStats =
        when (scheme) {
            WeightScheme.BALANCED -> current.copy(balancedCalls = current.balancedCalls + 1)
            WeightScheme.HIDE_SAVER -> current.copy(saverCalls = current.saverCalls + 1)
        }
}
