package io.legado.app.core.host.oracleboneweight

/**
 * 双权重排序（weight）执行层：按方案算分项贡献、总分，稳定排序后取 TopK。
 * 为什么并列次序按标识兜底：同分时若不固定次序，两次排序结果可能互换，
 * 统计明细不可复现；标识升序是确定性兜底。
 * 适用条件：条目列表可为空，TopK 可为任意整数；非法入参返回错误码对象，不抛异常。
 */
class OracleboneWeightHost {

    /** 混合方案变数系数，写死在执行层，避免调用方各自配系数造成口径漂移。 */
    private val mixedChangeWeight = 0.6

    /** 混合方案笔画系数，与变数系数之和为一。 */
    private val mixedStrokeWeight = 0.4

    /**
     * 主入口：对条目按指定方案排序并截取前 K。
     * 空条目定格错误码一；K 非正定格错误码二，明细为空但总数仍交代。
     */
    fun rank(entries: List<WeightEntry>, scheme: WeightScheme, topK: Int): WeightOutcome {
        if (entries.isEmpty()) {
            return WeightOutcome(errorCode = 1, scheme = scheme, topK = emptyList(), totalEntries = 0)
        }
        if (topK <= 0) {
            return WeightOutcome(
                errorCode = 2,
                scheme = scheme,
                topK = emptyList(),
                totalEntries = entries.size
            )
        }

        val ranked = entries.map { entry -> scoreEntry(entry, scheme) }
            .sortedWith(compareByDescending<WeightRanked> { it.score }.thenBy { it.entry.hexagramId })
            .mapIndexed { index, item -> item.copy(rank = index + 1) }

        val cutoff = minOf(topK, ranked.size)
        return WeightOutcome(
            errorCode = 0,
            scheme = scheme,
            topK = ranked.take(cutoff),
            totalEntries = entries.size
        )
    }

    /** 方案中文标签：报告与界面直取，标签不含占断含义。 */
    fun schemeLabel(scheme: WeightScheme): String = when (scheme) {
        WeightScheme.CHANGE_ONLY -> "仅变数"
        WeightScheme.STROKE_ONLY -> "仅笔画"
        WeightScheme.MIXED -> "混合双权"
    }

    /** 方案口径说明：写明各方案得分由哪一项构成。 */
    fun schemeDescription(scheme: WeightScheme): String = when (scheme) {
        WeightScheme.CHANGE_ONLY -> "得分全部来自成卦变动爻计数"
        WeightScheme.STROKE_ONLY -> "得分全部来自卦画笔画计数"
        WeightScheme.MIXED -> "变数按零点六、笔画按零点四加权求和"
    }

    /** 榜首与次席分差：前列差距大小，为零说明榜首并列。 */
    fun leaderMargin(topK: List<WeightRanked>): Double {
        if (topK.size < 2) return 0.0
        return topK[0].score - topK[1].score
    }

    /**
     * 条目合法性预检：负计数已在计分处钳零，这里只排查空标识。
     * 空标识会让并列兜底退化为不稳排序，故预检提前定格。
     */
    fun hasBlankId(entries: List<WeightEntry>): Boolean {
        return entries.any { it.hexagramId.isBlank() }
    }

    /**
     * 按方案生成贡献分解行：从排序明细平铺为报告行，字段与名次保持一致。
     */
    fun contributionRows(topK: List<WeightRanked>): List<WeightContributionRow> {
        return topK.map { ranked ->
            WeightContributionRow(
                hexagramId = ranked.entry.hexagramId,
                name = ranked.entry.name,
                score = ranked.score,
                changePart = ranked.changePart,
                strokePart = ranked.strokePart,
                rank = ranked.rank
            )
        }
    }

    /** 得分极差：榜首分减榜尾分，TopK 不足两条时为零。 */
    fun scoreRange(topK: List<WeightRanked>): Double {
        if (topK.isEmpty()) return 0.0
        return topK.first().score - topK.last().score
    }

    /** 名次序列：从一起连续编号，供校验排序结果无跳号。 */
    fun rankSequence(topK: List<WeightRanked>): List<Int> {
        return topK.map { it.rank }
    }

    /** 条目标识序列：与名次一一对应，供明细追溯。 */
    fun entryIds(topK: List<WeightRanked>): List<String> {
        return topK.map { it.entry.hexagramId }
    }

    /** 变数为正的条目数：有变动爻的卦目计数。 */
    fun entriesWithChange(entries: List<WeightEntry>): Int {
        return entries.count { it.changeCount > 0 }
    }

    /** 笔画为正的条目数：有笔画统计的卦目计数。 */
    fun entriesWithStroke(entries: List<WeightEntry>): Int {
        return entries.count { it.strokeCount > 0 }
    }

    /** 变数总和：全量条目变数计数相加，供总量对照。 */
    fun changeTotal(entries: List<WeightEntry>): Int = entries.sumOf { it.changeCount }

    /** 笔画总和：全量条目笔画计数相加，供总量对照。 */
    fun strokeTotal(entries: List<WeightEntry>): Int = entries.sumOf { it.strokeCount }

    /** 混合系数是否凑整：两系数之和应为一，不一致说明口径被改动。 */
    fun mixedWeightsBalanced(): Boolean {
        return Math.abs(mixedChangeWeight + mixedStrokeWeight - 1.0) <= 1e-9
    }

    /** 默认 TopK 排序：调用方未给数目时按常量默认值取前列。 */
    fun rankDefault(entries: List<WeightEntry>, scheme: WeightScheme): WeightOutcome {
        return rank(entries, scheme, WeightConvention.DEFAULT_TOP_K)
    }

    /**
     * 按方案拆分分项贡献：单权重方案另一项置零，混合方案两项加权。
     * 负计数按零计入：统计贡献不允许负值，负录入说明数据失真，截断比带负分稳妥。
     */
    private fun scoreEntry(entry: WeightEntry, scheme: WeightScheme): WeightRanked {
        val change = maxOf(0, entry.changeCount)
        val stroke = maxOf(0, entry.strokeCount)
        return when (scheme) {
            WeightScheme.CHANGE_ONLY -> WeightRanked(
                entry = entry,
                scheme = scheme,
                score = change.toDouble(),
                changePart = change.toDouble(),
                strokePart = 0.0,
                rank = 0
            )
            WeightScheme.STROKE_ONLY -> WeightRanked(
                entry = entry,
                scheme = scheme,
                score = stroke.toDouble(),
                changePart = 0.0,
                strokePart = stroke.toDouble(),
                rank = 0
            )
            WeightScheme.MIXED -> {
                val changePart = change * mixedChangeWeight
                val strokePart = stroke * mixedStrokeWeight
                WeightRanked(
                    entry = entry,
                    scheme = scheme,
                    score = changePart + strokePart,
                    changePart = changePart,
                    strokePart = strokePart,
                    rank = 0
                )
            }
        }
    }
}
