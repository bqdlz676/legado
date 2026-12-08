package io.legado.app.core.host.bookloancard

import io.legado.app.core.host.bookloancard.BookLoanCardEvent
import io.legado.app.core.host.bookloancard.BookLoanCardMark
import io.legado.app.core.host.bookloancard.BookLoanCardStage
import io.legado.app.core.host.bookloancard.BookLoanCardStats
import io.legado.app.core.host.bookloancard.BookLoanCardStatsRecorder
import io.legado.app.core.host.bookloancard.LoanRecord
import io.legado.app.core.host.bookloancard.LoanState

/** 借阅人空白兜底文案。 */
private const val FALLBACK_BORROWER = "未登记"

/**
 * 状态机回执：下一态 + 标记 + 可读原因；被拒时状态保持原样。
 *
 * @param state 迁移后的借阅快照
 * @param mark 判定标记；REJECTED 时 [reason] 非空
 * @param reason 拦截原因；正常通过为 null
 */
data class BookLoanCardResult(
    val state: LoanState,
    val mark: BookLoanCardMark,
    val reason: String?,
)

/**
 * 借书卡片状态机（纯 JVM，无渲染、无系统时钟）。
 *
 * 迁移口径（对应派单判据）：
 * - 判据①：dueMs < outMs 的记录视为脏数据丢弃，计 dropped；
 * - 判据②：逾期 = returnedMs 为空且 nowMs > dueMs；逾期列表按
 *   (nowMs - dueMs) 降序，见 [overdueSorted]；
 * - 判据③：MarkReturned 对不存在或已归还的 bookKey 被拒，计 rejected；
 * - 判据④：同一 bookKey 多条记录保留借出时间最新者，计 overwrite；
 * - 判据⑤：borrower 空白兜底为「未登记」，计 filled；
 * - 判据⑥：四态 Ready / Degraded(有 dropped/overwrite/filled) / Empty(无记录) / Failed。
 */
class BookLoanCardHost {

    /** 当前在册记录（Host 内部可变，对外只出不可变快照）。 */
    private var records: MutableList<LoanRecord> = mutableListOf()

    /** 逾期判定参照时刻。 */
    private var nowMs: Long = 0L

    /** 降级标记位：任一为真则进 Degraded。 */
    private var hasDropped: Boolean = false
    private var hasOverwrite: Boolean = false
    private var hasFilled: Boolean = false

    /** Failed 携带原因；契约对称预留，当前事件集合内不可达。 */
    private var reason: String? = null

    private val recorder = BookLoanCardStatsRecorder()

    /** 投递一个借阅事件，返回迁移回执；统一收口分派，外部不直接改内部记录，脏数据与归一口径只此一处。 */
    fun accept(event: BookLoanCardEvent): BookLoanCardResult {
        recorder.recordEvent()
        return when (event) {
            is BookLoanCardEvent.DataReady -> onDataReady(event.list)
            is BookLoanCardEvent.SetNow -> onSetNow(event.ms)
            is BookLoanCardEvent.MarkReturned -> onMarkReturned(event.bookKey, event.atMs)
            is BookLoanCardEvent.Reset -> onReset()
        }
    }

    /** 当前累计统计只读快照。 */
    fun stats(): BookLoanCardStats = recorder.snapshot()

    /** 当前借阅只读快照。 */
    fun state(): LoanState = LoanState(records.toList(), nowMs)

    /** 当前宿主显式状态。 */
    fun stage(): BookLoanCardStage = refreshStage()

    /** 逾期在册记录：未归还且 nowMs > dueMs，按逾期时长降序。 */
    fun overdueSorted(): List<LoanRecord> = records
        .filter { it.returnedMs == null && nowMs > it.dueMs }
        .sortedByDescending { nowMs - it.dueMs }

    private fun onDataReady(list: List<LoanRecord>): BookLoanCardResult {
        val kept = mutableListOf<LoanRecord>()
        var dropped = 0L
        var overwrite = 0L
        var filled = 0L
        for (raw in list) {
            // 判据①：应还早于借出，脏数据直接丢弃。
            if (raw.dueMs < raw.outMs) {
                dropped++
                continue
            }
            // 判据⑤：借阅人空白兜底为「未登记」。
            val borrower = if (raw.borrower.isBlank()) {
                filled++
                FALLBACK_BORROWER
            } else {
                raw.borrower
            }
            val record = raw.copy(borrower = borrower)
            // 判据④：同 bookKey 归一，保留借出时间最新者。
            val idx = kept.indexOfFirst { it.bookKey == record.bookKey }
            if (idx >= 0) {
                overwrite++
                val existing = kept[idx]
                if (record.outMs >= existing.outMs) {
                    kept[idx] = record
                }
            } else {
                kept.add(record)
            }
        }
        records = kept
        if (dropped > 0L) {
            recorder.addDropped(dropped)
            hasDropped = true
        }
        if (overwrite > 0L) {
            recorder.addOverwrite(overwrite)
            hasOverwrite = true
        }
        if (filled > 0L) {
            recorder.addFilled(filled)
            hasFilled = true
        }
        refreshOverdue()
        val mark = when {
            dropped > 0L -> BookLoanCardMark.DROPPED
            overwrite > 0L -> BookLoanCardMark.OVERWRITE
            filled > 0L -> BookLoanCardMark.FILLED
            else -> BookLoanCardMark.OK
        }
        return BookLoanCardResult(state(), mark, null)
    }

    private fun onSetNow(ms: Long): BookLoanCardResult {
        nowMs = ms
        refreshOverdue()
        return BookLoanCardResult(state(), BookLoanCardMark.OK, null)
    }

    private fun onMarkReturned(bookKey: String, atMs: Long): BookLoanCardResult {
        val idx = records.indexOfFirst { it.bookKey == bookKey }
        // 判据③：键不存在，驳回。
        if (idx < 0) {
            recorder.recordRejected()
            return BookLoanCardResult(state(), BookLoanCardMark.REJECTED, "book-key-not-found")
        }
        val existing = records[idx]
        // 判据③：已归还，重复归还驳回。
        if (existing.returnedMs != null) {
            recorder.recordRejected()
            return BookLoanCardResult(state(), BookLoanCardMark.REJECTED, "already-returned")
        }
        records[idx] = existing.copy(returnedMs = atMs)
        refreshOverdue()
        return BookLoanCardResult(state(), BookLoanCardMark.OK, null)
    }

    private fun onReset(): BookLoanCardResult {
        records = mutableListOf()
        nowMs = 0L
        hasDropped = false
        hasOverwrite = false
        hasFilled = false
        reason = null
        refreshOverdue()
        return BookLoanCardResult(state(), BookLoanCardMark.OK, null)
    }

    private fun refreshOverdue() {
        recorder.setOverdue(overdueSorted().size.toLong())
    }

    private fun refreshStage(): BookLoanCardStage = when {
        reason != null -> BookLoanCardStage.Failed
        records.isEmpty() -> BookLoanCardStage.Empty
        hasDropped || hasOverwrite || hasFilled -> BookLoanCardStage.Degraded
        else -> BookLoanCardStage.Ready
    }
}
