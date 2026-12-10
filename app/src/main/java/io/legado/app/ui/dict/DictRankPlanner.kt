package io.legado.app.ui.dict

/**
 * 词典候选去重与排序判定纯函数（[DictRankState] 二态 × 单入口 [plan]）。
 *
 * 为什么存在：把「校验 → 同词条去重留最高权重 → 命中层级定级 → 排序 → 超上限截断
 * 留痕」的规则从 ViewModel / 词典源回包层抽成无状态纯函数：同一 `(query, candidates,
 * limit)` 两次调用结论逐字段一致；不联网、不读时钟、不持有可变状态，可在单测里逐
 * 分支推演。非法输入一律显式拒绝（带原因码与触发词面），不抛异常、不静默兜底。
 *
 * 〔排序口径〕
 * - 去重：同词面分组，保留权重最高者；权重并列时保留首现条目，次序确定；
 * - 层级：完全命中 > 前缀命中 > 其余；层级优先于权重；
 * - 同级并列：权重降序 → 词面升序 → 首现序号升序，三级 tie-break 保证确定序；
 * - 截断：去重后总数超上限时保留前段，原始总数与丢弃条数随结论留痕，不静默丢候选。
 *
 * 〔分工〕本件只算候选计划，不采样输入、不查词典、不碰视图；词面归一归上游归一器。
 */
object DictRankPlanner {

    /**
     * 排定入口：纯函数，返回排序结论；不修改入参候选列表。
     *
     * @param query 已归一的查询串
     * @param candidates 上游回包的候选快照列表
     * @param limit 展示段条数上限，须为正整数
     * @return [DictRankState.Planned] 已排定计划，或 [DictRankState.Rejected] 拒绝态
     */
    fun plan(query: String, candidates: List<DictRankCandidate>, limit: Int): DictRankState {
        if (query.isEmpty()) {
            return reject(query, DictRankReasonCode.EMPTY_QUERY, "查询串为空，不产出候选计划", "")
        }
        if (query.isBlank()) {
            return reject(query, DictRankReasonCode.BLANK_QUERY, "查询串为纯空白，不产出候选计划", "")
        }
        if (limit <= 0) {
            return reject(
                query,
                DictRankReasonCode.LIMIT_NON_POSITIVE,
                "展示上限 $limit 非正，无法产出计划",
                "",
            )
        }
        for (candidate in candidates) {
            if (candidate.headword.isBlank()) {
                return reject(
                    query,
                    DictRankReasonCode.BLANK_HEADWORD,
                    "候选词面为空白，整条计划拒绝",
                    candidate.headword,
                )
            }
            if (candidate.weight < 0) {
                return reject(
                    query,
                    DictRankReasonCode.NEGATIVE_WEIGHT,
                    "候选权重 ${candidate.weight} 为负，权重域约定非负",
                    candidate.headword,
                )
            }
        }

        val bestByHeadword = LinkedHashMap<String, RankEntry>()
        candidates.forEachIndexed { index, candidate ->
            val existing = bestByHeadword[candidate.headword]
            if (existing == null || candidate.weight > existing.weight) {
                bestByHeadword[candidate.headword] = RankEntry(
                    headword = candidate.headword,
                    weight = candidate.weight,
                    tier = tierOf(candidate.headword, query),
                    firstSeen = index,
                )
            }
        }

        val comparator = compareBy<RankEntry> { it.tier.ordinal }
            .thenByDescending { it.weight }
            .thenBy { it.headword }
            .thenBy { it.firstSeen }
        val ranked = bestByHeadword.values.sortedWith(comparator)

        val totalCount = ranked.size
        val capped = totalCount > limit
        val display = if (capped) {
            ranked.take(limit)
        } else {
            ranked
        }
        return DictRankState.Planned(
            query = query,
            candidates = display.map { entry ->
                DictRankedCandidate(entry.headword, entry.weight, entry.tier)
            },
            totalCount = totalCount,
            capped = capped,
            droppedCount = if (capped) totalCount - limit else 0,
        )
    }

    /** 命中层级定级：逐字相等为完全命中，否则以查询词开头为前缀命中，其余归 OTHER。 */
    private fun tierOf(headword: String, query: String): DictRankMatchTier = when {
        headword == query -> DictRankMatchTier.EXACT
        headword.startsWith(query) -> DictRankMatchTier.PREFIX
        else -> DictRankMatchTier.OTHER
    }

    /** 构造拒绝态：原因码与说明随查询 / 触发词面回带，供留痕与复算。 */
    private fun reject(
        query: String,
        reasonCode: DictRankReasonCode,
        reason: String,
        offending: String,
    ): DictRankState.Rejected = DictRankState.Rejected(
        query = query,
        reasonCode = reasonCode,
        reason = reason,
        offending = offending,
    )

    /** 排序内部条目：只在本文件内可见，不对外暴露。 */
    private data class RankEntry(
        val headword: String,
        val weight: Int,
        val tier: DictRankMatchTier,
        val firstSeen: Int,
    )
}
