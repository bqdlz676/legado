package io.legado.app.ui.highlight

/**
 * 跨章高亮区间检索与命中跳转裁决器：纯函数、零平台依赖，只做匹配、去重、排序、截断与定位。
 *
 * 为什么存在：阅读页在已落档高亮区间里按查询串找命中、上下条跳转，必须把「空查询不检索 /
 * 超长拒绝 / 非法区间拒绝 / 大小写不敏感匹配 / 同起止重叠取高档 / 跨章排序 / 上限截断 /
 * 定位不越界」收敛到一处可单测的纯逻辑；本对象不持有可变状态，同一输入重复调用逐字段一致
 * （幂等），索引加载、线程调度与 UI 提示均由外层接线。
 *
 * 匹配口径：
 *  - 查询串先 `trim` 再 `lowercase`，候选区间内文本同法归一后做包含匹配，大小写不敏感；
 *  - 同章同一起止 [start, end) 的多条候选只留一条，按 [HighlightMark.priority] 取高档；
 *  - 命中按章节下标升序、同章偏移升序排序；
 *  - 命中数超过 [MAX_HITS] 截断为 [HighlightHitState.Capped]，不足则 [HighlightHitState.HitsFound]。
 */
object HighlightHitResolver {

    /**
     * 命中保留条数上限（兜底：任务书指定 200；规格切片未单列检索命中条数，与 WB18
     * [HighlightRuleTransferMachine.MAX_ENTRIES] 的 200 条同量级，避免结果列表被海量命中撑爆）。
     */
    const val MAX_HITS: Int = 200

    /**
     * 查询串长度上限（兜底：规格未单列检索词长度；对齐同应用文本录入口径
     * `app/src/main/java/io/legado/app/ui/dict/DictLookupState.kt:77` 的 60 字，
     * 超长整次检索拒绝，不发匹配）。
     */
    const val MAX_QUERY_LENGTH: Int = 60

    /** 片段摘要左右各留的上下文字符数（兜底：规格未给摘要窗宽；取 12 字，与 core/search 相邻合并阈值同量级）。 */
    private const val SNIPPET_CONTEXT_CHARS: Int = 12

    /** 检索中过渡态工厂；外层异步编排占位用，纯函数检索入口直接出终态。 */
    fun searching(): HighlightHitState.Searching = HighlightHitState.Searching

    /**
     * 按查询串在各章候选区间内检索命中。
     *
     * @param query 原始查询串；空白落空查询态，超长落拒绝态。
     * @param sources 各章正文与候选区间；区间畸形先于匹配整体拒绝。
     * @return [HighlightHitState.EmptyQuery] / [HighlightHitState.Rejected] /
     * [HighlightHitState.NoHits] / [HighlightHitState.HitsFound] / [HighlightHitState.Capped]。
     */
    fun search(query: String, sources: List<HighlightHitSource>): HighlightHitState {
        val normalized = query.trim()
        if (normalized.isEmpty()) {
            return HighlightHitState.EmptyQuery
        }
        if (normalized.length > MAX_QUERY_LENGTH) {
            return HighlightHitState.Rejected(
                HighlightHitRejectReason.QUERY_TOO_LONG,
                "查询长度 ${normalized.length} 超过上限 $MAX_QUERY_LENGTH 字"
            )
        }

        val invalid = firstInvalidRange(sources)
        if (invalid != null) {
            return invalid
        }

        val matched = mutableListOf<HighlightHit>()
        for (source in sources) {
            val normalizedQuery = normalized.lowercase()
            for (candidate in source.spans) {
                val spanText = source.text.substring(candidate.start, candidate.end)
                if (!spanText.lowercase().contains(normalizedQuery)) {
                    continue
                }
                matched.add(
                    HighlightHit(
                        chapterIndex = source.chapterIndex,
                        start = candidate.start,
                        end = candidate.end,
                        mark = candidate.mark,
                        snippet = snippetOf(source.text, candidate.start, candidate.end),
                    )
                )
            }
        }

        val deduped = dedupBySpan(matched)
        if (deduped.isEmpty()) {
            return HighlightHitState.NoHits
        }

        val ordered = deduped.sortedWith(compareBy({ it.chapterIndex }, { it.start }, { it.end }))
        if (ordered.size > MAX_HITS) {
            val kept = ordered.take(MAX_HITS)
            return HighlightHitState.Capped(
                hits = kept,
                limit = MAX_HITS,
                currentIndex = 0,
                acceptedCount = kept.size,
                truncatedCount = ordered.size - kept.size,
            )
        }
        return HighlightHitState.HitsFound(
            hits = ordered,
            totalCount = ordered.size,
            currentIndex = 0,
        )
    }

    /**
     * 状态机归约：事件驱动状态迁移。查询事件重新检索；定位事件在可导航态内移动下标；清空回空查询态。
     *
     * @param event 归一后的输入事件。
     * @param current 当前状态；定位事件只读取其中的命中列表。
     * @param sources 检索输入；仅 [HighlightHitEvent.QueryEntered] 需要，其余事件传空表即可。
     */
    fun reduce(
        event: HighlightHitEvent,
        current: HighlightHitState,
        sources: List<HighlightHitSource>,
    ): HighlightHitState = when (event) {
        is HighlightHitEvent.QueryEntered -> search(event.query, sources)
        HighlightHitEvent.MoveNext -> next(current)
        HighlightHitEvent.MovePrevious -> previous(current)
        HighlightHitEvent.Cleared -> HighlightHitState.EmptyQuery
    }

    /** 下一条：末条停留末条不越界；非可导航态原样返回。 */
    fun next(state: HighlightHitState): HighlightHitState = when (state) {
        is HighlightHitState.HitsFound -> state.copy(
            currentIndex = (state.currentIndex + 1).coerceAtMost(state.hits.lastIndex)
        )

        is HighlightHitState.Capped -> state.copy(
            currentIndex = (state.currentIndex + 1).coerceAtMost(state.hits.lastIndex)
        )

        else -> state
    }

    /** 上一条：首条停留首条不越界；非可导航态原样返回。 */
    fun previous(state: HighlightHitState): HighlightHitState = when (state) {
        is HighlightHitState.HitsFound -> state.copy(
            currentIndex = (state.currentIndex - 1).coerceAtLeast(0)
        )

        is HighlightHitState.Capped -> state.copy(
            currentIndex = (state.currentIndex - 1).coerceAtLeast(0)
        )

        else -> state
    }

    /** 逐章逐区间做前置合法性校验；首条畸形区间整体拒绝，返回拒绝态，否则 null。 */
    private fun firstInvalidRange(sources: List<HighlightHitSource>): HighlightHitState.Rejected? {
        for (source in sources) {
            for (span in source.spans) {
                val reason = when {
                    span.start < 0 || span.end < 0 -> HighlightHitRejectReason.INVALID_RANGE to
                        "章节 ${source.chapterIndex} 区间 [${span.start},${span.end}) 含负偏移"

                    span.start >= span.end -> HighlightHitRejectReason.INVALID_RANGE to
                        "章节 ${source.chapterIndex} 区间 [${span.start},${span.end}) 起 ${span.start} ≥ 止 ${span.end}"

                    span.end > source.text.length -> HighlightHitRejectReason.INVALID_RANGE to
                        "章节 ${source.chapterIndex} 区间上界 ${span.end} 超出正文长度 ${source.text.length}"

                    else -> null
                }
                if (reason != null) {
                    return HighlightHitState.Rejected(reason.first, reason.second)
                }
            }
        }
        return null
    }

    /** 同章同起止去重：重复条目只留优先级最高的一档；不同起止互不吞并。 */
    private fun dedupBySpan(hits: List<HighlightHit>): List<HighlightHit> {
        val kept = linkedMapOf<Triple<Int, Int, Int>, HighlightHit>()
        for (hit in hits) {
            val key = Triple(hit.chapterIndex, hit.start, hit.end)
            val existing = kept[key]
            if (existing == null || hit.mark.dominates(existing.mark)) {
                kept[key] = hit
            }
        }
        return kept.values.toList()
    }

    /** 切取命中周边摘要：左右各留上下文字符，贴正文边界时向内收，不越界。 */
    private fun snippetOf(text: String, start: Int, end: Int): String {
        val lo = (start - SNIPPET_CONTEXT_CHARS).coerceAtLeast(0)
        val hi = (end + SNIPPET_CONTEXT_CHARS).coerceAtMost(text.length)
        return text.substring(lo, hi)
    }
}
