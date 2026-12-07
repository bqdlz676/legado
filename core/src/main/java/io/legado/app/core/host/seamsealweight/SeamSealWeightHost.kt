package io.legado.app.core.host.seamsealweight

/**
 * 用板量—双权重排序 Host。
 * 职责：按有效容积与耗板量双权重打分排序，输出 TopK 与逐条贡献分解；
 * 两套方案可切，总量为零或条目无效时走保底口径，不抛异常、不出现除零。
 */
object SeamSealWeightHost {

    /**
     * 排序主入口。
     * @param items 箱品条目；无效条目不进排名，只在汇总计数。
     * @param scheme 权重方案：均衡或省板优先。
     * @param topK 取前 K 名；小于等于 0 返回空列表，大于条目数返回全部。
     */
    fun rank(
        items: List<SeamSealWeightItem>,
        scheme: SeamSealWeightScheme,
        topK: Int
    ): List<SeamSealWeightEntry> {
        val valid = items.filter { it.isValid() }
        val totalVolume = valid.sumOf { it.volume }
        val totalBoard = valid.sumOf { it.boardUsage }

        val entries = valid.map { item ->
            // 容积段占比：总量为 0 时记 0，避免空分母；此时容积不参与区分。
            val volumeShare = if (totalVolume > 0.0) item.volume / totalVolume else 0.0
            // 耗板段占比：总量为 0 时记 0；省板得分取 1 − 耗板占比，耗板越低得分越高。
            val boardShare = if (totalBoard > 0.0) item.boardUsage / totalBoard else 0.0
            val savingShare = 1.0 - boardShare
            val volumeContribution = scheme.volumeWeight * volumeShare
            val boardContribution = scheme.boardWeight * savingShare
            val score = volumeContribution + boardContribution
            SeamSealWeightEntry(
                rank = 0,
                name = item.name,
                volume = item.volume,
                boardUsage = item.boardUsage,
                volumeShare = volumeShare,
                boardShare = boardShare,
                savingShare = savingShare,
                volumeContribution = volumeContribution,
                boardContribution = boardContribution,
                score = score
            )
        }

        // 排序：得分降序；同分时按名称升序，保证同批条目每次排名稳定可复现。
        val sorted = entries.sortedWith(
            compareByDescending<SeamSealWeightEntry> { it.score }
                .thenBy { it.name }
        )
        val ranked = sorted.mapIndexed { index, entry -> entry.copy(rank = index + 1) }

        val safeK = when {
            topK <= 0 -> 0
            topK > ranked.size -> ranked.size
            else -> topK
        }
        return ranked.take(safeK)
    }

    /** 两套方案同时排名：用于对比换权重后名次变化，两边各自独立取 TopK。 */
    fun rankBoth(
        items: List<SeamSealWeightItem>,
        topK: Int
    ): Map<SeamSealWeightScheme, List<SeamSealWeightEntry>> = mapOf(
        SeamSealWeightScheme.BALANCED to rank(items, SeamSealWeightScheme.BALANCED, topK),
        SeamSealWeightScheme.BOARD_SAVING to rank(items, SeamSealWeightScheme.BOARD_SAVING, topK)
    )

    /** 方案权重对：供报表展示当前口径；权重和应为 1。 */
    fun weightPair(scheme: SeamSealWeightScheme): Pair<Double, Double> =
        scheme.volumeWeight to scheme.boardWeight

    /** 单条目得分复算：用已分解的占比反推，校验贡献分解与总分一致。 */
    fun recomputeScore(entry: SeamSealWeightEntry, scheme: SeamSealWeightScheme): Double =
        scheme.volumeWeight * entry.volumeShare + scheme.boardWeight * entry.savingShare

    /** 省板倾向判断：耗板权重高于容积权重即视为省板优先方案。 */
    fun prefersSaving(scheme: SeamSealWeightScheme): Boolean =
        scheme.boardWeight > scheme.volumeWeight

    /** TopK 是否截断：排名结果条数少于有效条目数即被 K 截断。 */
    fun isTruncated(
        items: List<SeamSealWeightItem>,
        entries: List<SeamSealWeightEntry>
    ): Boolean = entries.size < items.count { it.isValid() }

    /** 最佳条目名：取排名第一；空排名返回空串。 */
    fun bestName(entries: List<SeamSealWeightEntry>): String =
        entries.firstOrNull()?.name ?: ""

    /** 贡献分解视图：从排名条目拆出占比与加权贡献两组数，供逐项展开。 */
    fun breakdownOf(entry: SeamSealWeightEntry): SeamSealWeightBreakdown =
        SeamSealWeightBreakdown(
            volumeShare = entry.volumeShare,
            boardShare = entry.boardShare,
            savingShare = entry.savingShare,
            volumeContribution = entry.volumeContribution,
            boardContribution = entry.boardContribution
        )

    /** 得分档位：按三段划分优选/可选/待汰换；空得分归入待汰换。 */
    fun scoreBand(score: Double): String = when {
        score >= 0.66 -> "优选"
        score >= 0.33 -> "可选"
        else -> "待汰换"
    }

    /** 名次表：条目名到名次的映射，对比两套方案时按名查名次。 */
    fun rankMap(entries: List<SeamSealWeightEntry>): Map<String, Int> =
        entries.associate { it.name to it.rank }

    /** 两套方案领头条目是否易主：第一名称不同即视为换权重改变了首选。 */
    fun leaderChanged(
        balanced: List<SeamSealWeightEntry>,
        saving: List<SeamSealWeightEntry>
    ): Boolean = bestName(balanced) != bestName(saving)

    /** 不合格原因分布：按原因计数，定位批次性字段问题；全合格返回空表。 */
    fun invalidReasons(items: List<SeamSealWeightItem>): Map<SeamSealInvalidReason, Int> =
        items.map { it.invalidReason() }
            .filter { it != SeamSealInvalidReason.VALID }
            .groupingBy { it }
            .eachCount()

    /** 名次变动量：同名条目在两套方案间的名次差；未上榜按末位之后处理。 */
    fun rankDelta(
        before: List<SeamSealWeightEntry>,
        after: List<SeamSealWeightEntry>
    ): Map<String, Int> {
        val beforeMap = rankMap(before)
        val afterMap = rankMap(after)
        val names = beforeMap.keys + afterMap.keys
        return names.associateWith { name ->
            val from = beforeMap[name] ?: before.size + 1
            val to = afterMap[name] ?: after.size + 1
            to - from
        }
    }

    /** 是否榜首：名次为 1 即当前方案首选；空名次返回 false。 */
    fun isLeader(entry: SeamSealWeightEntry): Boolean = entry.rank == 1

    /** 两套方案标签清单：供权重切换控件取值，顺序与枚举声明一致。 */
    fun schemeLabels(): List<String> = SeamSealWeightScheme.entries.map { it.label }

    /** 条目名清单：按当前排名顺序列出，供报表直出名单。 */
    fun namesOf(entries: List<SeamSealWeightEntry>): List<String> =
        entries.map { it.name }

    /** 方案权重和：容积权重加省板权重，正常口径恒为 1，供自检对账。 */
    fun weightSum(scheme: SeamSealWeightScheme): Double =
        scheme.volumeWeight + scheme.boardWeight

    /** 取榜首条目：排名第一；空排名返回 null 由调用方兜底。 */
    fun leader(entries: List<SeamSealWeightEntry>): SeamSealWeightEntry? =
        entries.firstOrNull()

    /** 方案总数：固定两套，供自检与切换控件对账。 */
    fun schemeCount(): Int = SeamSealWeightScheme.entries.size
}
