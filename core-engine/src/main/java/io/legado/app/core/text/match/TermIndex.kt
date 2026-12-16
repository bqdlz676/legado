package io.legado.app.core.text.match

/**
 * 词条索引对外门面：词典装载 → AC 自动机 → 原始命中 / 最长优先裁决 / 预算截断一条链。
 *
 * 为什么归 match 包：上层（正文高亮、人物卡片、地名链）只认本件的 [TermHit] 与
 * [ScanOutcome]，不直接碰 Trie、失败链与合并器；换匹配算法时门面签名不动。
 *
 * 〔边界口径〕空词典、空文本、区间全无命中一律返回空列表，不抛异常；预算截断只打标记，
 * 不补造命中。自动机构造完成后内部表只读，二次扫描结果与首次逐字段一致（不可变性）。
 */
class TermIndex private constructor(
    private val automaton: AhoCorasick,
    private val entries: List<TermDictionary.ResolvedTerm>,
    private val budget: MatchBudget,
    private val statsSnapshot: Stats,
) {

    /** 一趟扫描的封闭结果：[hits] 为本趟保留命中，[suppressed] 为合并裁决压下的命中，
     *  [truncated] 为预算是否触发截断。 */
    data class ScanOutcome(
        val hits: List<HitMerger.TermHit>,
        val suppressed: List<HitMerger.TermHit>,
        val truncated: Boolean,
    )

    /** 索引规模汇报：词条数 / 自动机节点数 / 最长词条折叠后长度。 */
    data class Stats(
        val termCount: Int,
        val nodeCount: Int,
        val maxTermLength: Int,
    )

    /** 原始命中（不做重叠裁决）；预算截断标记走 [scanOutcome]。 */
    fun scan(text: CharSequence): List<HitMerger.TermHit> = scanOutcome(text).hits

    /** 原始命中 + 预算标记的完整结果；空词典 / 空文本返回双空且 truncated=false。 */
    fun scanOutcome(text: CharSequence): ScanOutcome {
        if (entries.isEmpty() || text.isEmpty()) {
            return ScanOutcome(emptyList(), emptyList(), truncated = false)
        }
        val folded = TermDictionary.fold(text.toString())
        val tracker = budget.newTracker()
        val raw = mutableListOf<HitMerger.TermHit>()

        for (hit in automaton.match(folded, 0, folded.length)) {
            if (tracker.shouldStop()) {
                tracker.markTruncated()
                break
            }
            val entry = entries[hit.termId]
            raw.add(
                HitMerger.TermHit(
                    start = hit.start,
                    end = hit.end,
                    termId = entry.termId,
                    term = entry.term,
                    kind = entry.kind,
                ),
            )
            tracker.noteHit()
        }
        return ScanOutcome(raw.toList(), emptyList(), truncated = tracker.truncated)
    }

    /** 最长优先裁决后的互不重叠命中；被抑制条目见 [mergeOutcome] 的 suppressed。 */
    fun scanLongestFirst(text: CharSequence): List<HitMerger.TermHit> =
        mergeOutcome(text).hits

    /** 裁决结果 + 原始预算标记一并返回；抑制清单供调试回看。 */
    fun mergeOutcome(text: CharSequence): ScanOutcome {
        val outcome = scanOutcome(text)
        val merged = HitMerger.resolve(outcome.hits)
        return ScanOutcome(
            hits = merged.winners,
            suppressed = merged.suppressed,
            truncated = outcome.truncated,
        )
    }

    /** 索引规模快照；空词典给零值。 */
    fun stats(): Stats = statsSnapshot

    companion object {

        /**
         * 由已解析词条建索引；[budget] 可覆盖默认命中上限与软时限。
         * 词条顺序即自动机内 termId 顺序，调用方不要在 build 后改传入列表。
         */
        fun build(
            entries: List<TermDictionary.ResolvedTerm>,
            budget: MatchBudget = MatchBudget.Default,
        ): TermIndex {
            val terms = entries.mapIndexed { index, entry ->
                AhoCorasick.Term(id = index, text = entry.folded)
            }
            val automaton = AhoCorasick.build(terms)
            val maxLength = entries.maxOfOrNull { it.folded.length } ?: 0
            val stats = Stats(
                termCount = entries.size,
                nodeCount = automaton.nodeCount,
                maxTermLength = maxLength,
            )
            return TermIndex(automaton, entries.toList(), budget, stats)
        }
    }
}
