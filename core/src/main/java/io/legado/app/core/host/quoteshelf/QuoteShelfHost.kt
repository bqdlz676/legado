package io.legado.app.core.host.quoteshelf

import io.legado.app.core.host.quoteshelf.Quote
import io.legado.app.core.host.quoteshelf.QuoteEvent
import io.legado.app.core.host.quoteshelf.QuoteMark
import io.legado.app.core.host.quoteshelf.QuoteStage
import io.legado.app.core.host.quoteshelf.QuoteState
import io.legado.app.core.host.quoteshelf.QuoteShelfStats

/**
 * 书摘架状态机迁移器（纯 JVM，可单测）。
 *
 * 迁移要点（对应派单 §2 判据）：
 * - 去重按 `(bookId, chapterIndex, offset)` 三键，重复添加只保留首条并计 deduped；
 * - 空白文本拒收，记 REJECTED 与 rejectedCount，不进原始列表；
 * - 书籍过滤与标签过滤可叠加（交集），标签命中大小写不敏感，null 表示不过滤；
 * - 排序按 `(bookId, chapterIndex, offset)` 升序，全等时按 id 字典序，确定序；
 * - Remove 不存在 id 记 INVALID，列表不变；筛选生效时删除后仍保持筛选与顺序；
 * - 筛选后零结果进 Empty（原因码 [REASON_NO_MATCH]），原始列表不丢，清筛选即恢复；
 * - 四态：Ready / Degraded（有重复已合并或空文本已拒）/ Empty / Failed。
 */
class QuoteShelfHost {

    /** 当前可见书摘快照（不可变，外部只读）。 */
    var state: QuoteState = QuoteState(emptyList(), null, null)
        private set

    /** 宿主显式状态。 */
    var stage: QuoteStage = QuoteStage.Empty
        private set

    /** Empty / Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: QuoteMark = QuoteMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: QuoteShelfStats = QuoteShelfStats.Empty
        private set

    /** 原始全量书摘（未过筛选），筛选视图由 [publish] 派生，清筛选即恢复。 */
    private var raw: List<Quote> = emptyList()

    /** 书籍过滤键；null 不过滤。 */
    private var filterBook: String? = null

    /** 标签过滤键；null 不过滤。 */
    private var filterTag: String? = null

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: QuoteEvent): QuoteState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        when (event) {
            is QuoteEvent.DataReady -> onDataReady(event.list)
            is QuoteEvent.DataMissing -> onDataMissing(event.reason)
            is QuoteEvent.Add -> onAdd(event.quote)
            is QuoteEvent.Remove -> onRemove(event.id)
            is QuoteEvent.FilterBook -> onFilterBook(event.bookId)
            is QuoteEvent.FilterTag -> onFilterTag(event.tag)
            QuoteEvent.ClearFilter -> onClearFilter()
            QuoteEvent.Reset -> onReset()
        }
        return state
    }

    private fun onDataReady(list: List<Quote>) {
        val seen = mutableSetOf<String>()
        val kept = mutableListOf<Quote>()
        var deduped = 0
        var rejected = 0
        for (q in list) {
            if (q.text.isBlank()) {
                rejected += 1
                continue
            }
            if (!seen.add(threeKey(q))) {
                deduped += 1
                continue
            }
            kept.add(q)
        }
        raw = sortQuotes(kept)
        stats = stats.copy(
            rejectedCount = stats.rejectedCount + rejected,
            dedupedCount = stats.dedupedCount + deduped,
        )
        lastMark = when {
            rejected > 0 -> QuoteMark.REJECTED
            deduped > 0 -> QuoteMark.DEGRADED
            else -> QuoteMark.PLAIN
        }
        stage = QuoteStage.Ready
        reason = null
        publish()
    }

    private fun onAdd(quote: Quote) {
        if (stage == QuoteStage.Failed) {
            markInvalid()
            return
        }
        if (quote.text.isBlank()) {
            stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
            lastMark = QuoteMark.REJECTED
            reason = null
            publish()
            return
        }
        if (raw.any { threeKey(it) == threeKey(quote) }) {
            stats = stats.copy(dedupedCount = stats.dedupedCount + 1)
            lastMark = QuoteMark.DEGRADED
            reason = null
            publish()
            return
        }
        raw = sortQuotes(raw + quote)
        lastMark = QuoteMark.PLAIN
        reason = null
        publish()
    }

    private fun onRemove(id: String) {
        if (stage == QuoteStage.Failed) {
            markInvalid()
            return
        }
        if (raw.none { it.id == id }) {
            markInvalid()
            return
        }
        raw = raw.filterNot { it.id == id }
        lastMark = QuoteMark.PLAIN
        reason = null
        publish()
    }

    private fun onFilterBook(bookId: String?) {
        if (stage == QuoteStage.Failed) {
            markInvalid()
            return
        }
        filterBook = bookId
        lastMark = QuoteMark.PLAIN
        reason = null
        publish()
    }

    private fun onFilterTag(tag: String?) {
        if (stage == QuoteStage.Failed) {
            markInvalid()
            return
        }
        filterTag = tag
        lastMark = QuoteMark.PLAIN
        reason = null
        publish()
    }

    private fun onClearFilter() {
        if (stage == QuoteStage.Failed) {
            markInvalid()
            return
        }
        filterBook = null
        filterTag = null
        lastMark = QuoteMark.PLAIN
        reason = null
        publish()
    }

    private fun onReset() {
        raw = emptyList()
        filterBook = null
        filterTag = null
        stage = QuoteStage.Empty
        reason = null
        lastMark = QuoteMark.PLAIN
        publish()
    }

    private fun onDataMissing(reason: String) {
        raw = emptyList()
        filterBook = null
        filterTag = null
        stage = QuoteStage.Failed
        this.reason = reason
        lastMark = QuoteMark.INVALID
        publish()
    }

    private fun markInvalid() {
        stats = stats.copy(invalidCount = stats.invalidCount + 1)
        lastMark = QuoteMark.INVALID
    }

    private fun matches(quote: Quote): Boolean {
        if (filterBook != null && quote.bookId != filterBook) return false
        if (filterTag != null && !quote.tag.equals(filterTag, ignoreCase = true)) return false
        return true
    }

    private fun publish() {
        val visible = raw.filter { matches(it) }
        state = QuoteState(visible, filterBook, filterTag)
        if (stage == QuoteStage.Failed) return
        when {
            raw.isEmpty() -> {
                stage = QuoteStage.Empty
                reason = null
            }
            visible.isEmpty() -> {
                stage = QuoteStage.Empty
                reason = REASON_NO_MATCH
            }
            stats.dedupedCount > 0 || stats.rejectedCount > 0 -> {
                stage = QuoteStage.Degraded
                reason = null
            }
            else -> {
                stage = QuoteStage.Ready
                reason = null
            }
        }
    }

    private fun threeKey(quote: Quote): String =
        quote.bookId + ":" + quote.chapterIndex + ":" + quote.offset

    private fun sortQuotes(list: List<Quote>): List<Quote> =
        list.sortedWith(compareBy({ it.bookId }, { it.chapterIndex }, { it.offset }, { it.id }))

    companion object {
        /** 筛选后零结果的原因码。 */
        const val REASON_NO_MATCH: String = "NO_MATCH"
    }
}
