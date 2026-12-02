package io.legado.app.ui.association

/**
 * WB22 · 关联条目检索与分面归约器（纯函数，普通 JVM 单测可直接驱动）。
 *
 * 规则口径：
 *  - 分面按值去重：重复同值幂等；同维度异值作为并集组另一取值；跨维度各组取交集；
 *    总数超 [FacetSearchState.MAX_ACTIVE_FACETS] 显式拒绝；
 *  - 关键字 trim 后空白视为无条件，剔除文本过滤口径，不记非法态；
 *  - 分面非法（取值空白）不写入分面集，落 [FacetSearchState.FacetInvalid] 并携带原因码；
 *  - 无结果与分面非法分开：条件合法命中 0 条走无结果态；条件未通过校验走非法态；
 *  - 检索序号不符（迟到 / 重复）的结果上报丢弃旧结果，原样保留当前态；
 *  - 清空全部分面回空闲；非法事件一律 [FacetSearchResult.Rejected]，状态不做静默降级。
 *
 * 本件不联网、不读时钟、不持有可变状态；同一 `(state, event)` 两次调用结论逐字段一致。
 */
object FacetSearchReducer {

    /**
     * 纯函数归约：[state] + [event] → 归约出口；不修改入参状态对象，不抛业务异常。
     *
     * @param state 当前状态快照。
     * @param event 待处理事件。
     * @return 接受 / 拒绝出口；拒绝时携带原因码与拒绝后快照。
     */
    fun reduce(state: FacetSearchState, event: FacetSearchEvent): FacetSearchResult = when (event) {
        is FacetSearchEvent.SubmitQuery -> onSubmit(state, event)
        is FacetSearchEvent.AddFacet -> onAddFacet(state, event)
        is FacetSearchEvent.RemoveFacet -> onRemoveFacet(state, event)
        FacetSearchEvent.ClearFacets -> onClearFacets(state)
        is FacetSearchEvent.ReportResults -> onReportResults(state, event)
        is FacetSearchEvent.ReportNoResult -> onReportNoResult(state, event)
        is FacetSearchEvent.ReportFailed -> onReportFailed(state, event)
        FacetSearchEvent.Reset -> FacetSearchResult.Accepted(FacetSearchState.Initial)
    }

    /**
     * 顺序归约一串事件：被拒绝的事件不改变状态，继续喂后续事件。
     *
     * 空序列原样返回 [initial]，便于宿主回放保存的事件日志与单测空序列边界。
     */
    fun reduceAll(initial: FacetSearchState, events: List<FacetSearchEvent>): FacetSearchState {
        var current = initial
        for (event in events) {
            current = when (val result = reduce(current, event)) {
                is FacetSearchResult.Accepted -> result.state
                is FacetSearchResult.Rejected -> result.state
            }
        }
        return current
    }

    /** 发起检索：关键字归一化（trim），序号 +1；空白关键字视为无条件，仍进入检索中态。 */
    private fun onSubmit(
        state: FacetSearchState,
        event: FacetSearchEvent.SubmitQuery,
    ): FacetSearchResult {
        val keyword = normalizeKeyword(event.keyword)
        val generation = currentGeneration(state) + 1
        return FacetSearchResult.Accepted(
            FacetSearchState.Searching(
                generation = generation,
                keyword = keyword,
                facets = state.facets,
            ),
        )
    }

    /** 叠加分面：先拒空白值，再判幂等与上限，最后写入分面集；改条件后落待检索空闲态。 */
    private fun onAddFacet(
        state: FacetSearchState,
        event: FacetSearchEvent.AddFacet,
    ): FacetSearchResult {
        val facet = event.facet
        val invalidReason = validateFacet(facet)
        if (invalidReason != null) {
            val invalid = FacetSearchState.FacetInvalid(
                reason = invalidReason,
                rejected = facet,
                facets = state.facets,
                keyword = state.keyword,
                generation = state.generation,
            )
            return FacetSearchResult.Rejected(FacetRejectReason.BLANK_FACET_VALUE, invalid)
        }
        if (facet in state.facets) {
            // 幂等：重复同值叠加，状态不改变。
            return FacetSearchResult.Accepted(state)
        }
        if (state.facets.size >= FacetSearchState.MAX_ACTIVE_FACETS) {
            return FacetSearchResult.Rejected(FacetRejectReason.TOO_MANY_FACETS, state)
        }
        val added = state.facets + facet
        return FacetSearchResult.Accepted(await(added, state))
    }

    /** 单项移除：目标分面缺失幂等放行；摘掉后按剩余分面派生待检索态。 */
    private fun onRemoveFacet(
        state: FacetSearchState,
        event: FacetSearchEvent.RemoveFacet,
    ): FacetSearchResult {
        val exists = state.facets.any {
            it.dimension == event.dimension && it.value == event.value
        }
        if (!exists) {
            return FacetSearchResult.Accepted(state)
        }
        val remaining = state.facets.filterNot {
            it.dimension == event.dimension && it.value == event.value
        }.toSet()
        return FacetSearchResult.Accepted(await(remaining, state))
    }

    /** 清空全部分面：本就空集幂等放行；否则回空闲态，关键字保留、序号复位。 */
    private fun onClearFacets(state: FacetSearchState): FacetSearchResult {
        if (state.facets.isEmpty()) {
            return FacetSearchResult.Accepted(state)
        }
        return FacetSearchResult.Accepted(
            FacetSearchState.Idle(facets = emptySet(), keyword = state.keyword, generation = 0L),
        )
    }

    /**
     * 结果上报：序号不符丢弃旧结果，原样保留当前态；序号匹配时按条数分流——> 0 落有结果，
     * ≤ 0 落无结果。空清单与 0 条同口径。
     */
    private fun onReportResults(
        state: FacetSearchState,
        event: FacetSearchEvent.ReportResults,
    ): FacetSearchResult {
        if (state.generation != event.generation) {
            return FacetSearchResult.Accepted(state)
        }
        if (event.resultCount <= 0) {
            return FacetSearchResult.Accepted(
                FacetSearchState.NoResult(
                    generation = state.generation,
                    keyword = state.keyword,
                    facets = state.facets,
                ),
            )
        }
        return FacetSearchResult.Accepted(
            FacetSearchState.Results(
                generation = state.generation,
                keyword = state.keyword,
                facets = state.facets,
                resultCount = event.resultCount,
                entries = event.entries,
            ),
        )
    }

    /** 无结果上报：序号不符丢弃；匹配则落无结果态，分面与关键字原样保留。 */
    private fun onReportNoResult(
        state: FacetSearchState,
        event: FacetSearchEvent.ReportNoResult,
    ): FacetSearchResult {
        if (state.generation != event.generation) {
            return FacetSearchResult.Accepted(state)
        }
        return FacetSearchResult.Accepted(
            FacetSearchState.NoResult(
                generation = state.generation,
                keyword = state.keyword,
                facets = state.facets,
            ),
        )
    }

    /** 失败上报：原因空白显式拒绝；非空落失败态，分面、关键字与序号原样保留，可重试。 */
    private fun onReportFailed(
        state: FacetSearchState,
        event: FacetSearchEvent.ReportFailed,
    ): FacetSearchResult {
        if (event.reason.isBlank()) {
            return FacetSearchResult.Rejected(FacetRejectReason.FAILED_REASON_BLANK, state)
        }
        return FacetSearchResult.Accepted(
            FacetSearchState.Failed(
                reason = event.reason,
                keyword = state.keyword,
                facets = state.facets,
                generation = state.generation,
            ),
        )
    }

    /**
     * 分面改动后的待检索态：分面集与关键字沿用，序号复位——旧结果对新分面已陈旧，
     * 须重新发起检索才承接新一轮结果上报。
     */
    private fun await(
        facets: Set<Facet>,
        state: FacetSearchState,
    ): FacetSearchState =
        FacetSearchState.Idle(facets = facets, keyword = state.keyword, generation = 0L)

    /** 取当前检索序号：在途 / 结果 / 无结果 / 非法 / 失败态回带序号，空闲态按 0 起算。 */
    private fun currentGeneration(state: FacetSearchState): Long = state.generation

    /** 关键字归一化：去首尾空白；归一后空白即无条件，不按非法条件拒绝。 */
    private fun normalizeKeyword(raw: String): String = raw.trim()

    /**
     * 分面合法性校验：取值空白返回 [FacetInvalidReason.BLANK_VALUE]；枚举维度编译期已排除
     * 未在册维度，合法时返回 null。
     */
    private fun validateFacet(facet: Facet): FacetInvalidReason? =
        if (facet.value.isBlank()) FacetInvalidReason.BLANK_VALUE else null
}
