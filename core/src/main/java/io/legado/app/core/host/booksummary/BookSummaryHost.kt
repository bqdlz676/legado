package io.legado.app.core.host.booksummary

import io.legado.app.core.host.booksummary.ABSTRACT_ELLIPSIS
import io.legado.app.core.host.booksummary.ABSTRACT_MAX_LEN
import io.legado.app.core.host.booksummary.BookSummaryEvent
import io.legado.app.core.host.booksummary.BookSummaryMark
import io.legado.app.core.host.booksummary.BookSummaryStage
import io.legado.app.core.host.booksummary.BookSummaryStats
import io.legado.app.core.host.booksummary.DEFAULT_STATUS
import io.legado.app.core.host.booksummary.SummaryMeta
import io.legado.app.core.host.booksummary.SummaryState
import io.legado.app.core.host.booksummary.VALID_STATUS

/**
 * 书籍摘要状态机迁移器（纯 JVM，可单测）。
 *
 * 迁移要点（对应派单判据）：
 * - 简介超 [ABSTRACT_MAX_LEN] 字截断并补省略号，计 truncated（判据①）；
 * - 简介为空白落成空串、不渲染占位符，计 blank（判据②）；
 * - 字数 < 0 回落 0，计 invalid（判据③）；
 * - 状态不在白名单内回落 [DEFAULT_STATUS]，计 invalid（判据④）；
 * - meta 为 null 时 [SetAbstract] / [SetCover] 被拒，计 rejected（判据⑤）；
 * - 宿主四态 Ready / Degraded / Empty / Failed（判据⑥）。
 *
 * 边界兜底：无 meta 时后续设置类事件一律驳回不崩；`Clear` / `Reset` 回到初始快照，
 * 累计统计不清零；本包事件集合内无独立失败入口，Failed 分支为契约对称预留。
 */
class BookSummaryHost {

    /** 当前状态快照（不可变，外部只读）。 */
    var state: SummaryState = SummaryState.Empty
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: BookSummaryStage = BookSummaryStage.Empty
        private set

    /** Failed / Degraded 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: BookSummaryMark = BookSummaryMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: BookSummaryStats = BookSummaryStats.Empty
        private set

    private var meta: SummaryMeta? = null
    private var abstractText: String = ""
    private var hasCover: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: BookSummaryEvent): SummaryState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        lastMark = BookSummaryMark.PLAIN
        return when (event) {
            is BookSummaryEvent.Load -> onLoad(event.meta)
            is BookSummaryEvent.SetAbstract -> onSetAbstract(event.text)
            is BookSummaryEvent.SetCover -> onSetCover(event.hasCover)
            BookSummaryEvent.Clear -> onClear()
            BookSummaryEvent.Reset -> onReset()
        }
    }

    /** 载入元信息：先规范化字数与状态，再复位简介 / 封面。 */
    private fun onLoad(raw: SummaryMeta): SummaryState {
        var invalid = false
        var wordCount = raw.wordCount
        if (raw.wordCount < 0L) {
            wordCount = 0L
            invalid = true
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
        }
        var status = raw.status
        if (raw.status !in VALID_STATUS) {
            status = DEFAULT_STATUS
            invalid = true
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
        }
        meta = SummaryMeta(
            title = raw.title,
            author = raw.author,
            wordCount = wordCount,
            status = status,
        )
        abstractText = ""
        hasCover = false
        reason = null
        lastMark = if (invalid) BookSummaryMark.INVALID else BookSummaryMark.PLAIN
        if (!invalid) {
            stats = stats.copy(successCount = stats.successCount + 1)
        }
        stage = deriveStage()
        return snapshot()
    }

    /** 设置简介：无 meta 驳回；空白落空串；超长截断补省略号。 */
    private fun onSetAbstract(text: String): SummaryState {
        if (meta == null) {
            lastMark = BookSummaryMark.REJECTED
            stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
            return snapshot()
        }
        if (text.isBlank()) {
            abstractText = ""
            stats = stats.copy(blankCount = stats.blankCount + 1)
            lastMark = BookSummaryMark.BLANK
            stage = deriveStage()
            return snapshot()
        }
        if (text.length > ABSTRACT_MAX_LEN) {
            abstractText = text.take(ABSTRACT_MAX_LEN) + ABSTRACT_ELLIPSIS
            stats = stats.copy(truncatedCount = stats.truncatedCount + 1)
            lastMark = BookSummaryMark.TRUNCATED
        } else {
            abstractText = text
            stats = stats.copy(successCount = stats.successCount + 1)
        }
        stage = deriveStage()
        return snapshot()
    }

    /** 设置封面标记：无 meta 驳回。 */
    private fun onSetCover(cover: Boolean): SummaryState {
        if (meta == null) {
            lastMark = BookSummaryMark.REJECTED
            stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
            return snapshot()
        }
        hasCover = cover
        stats = stats.copy(successCount = stats.successCount + 1)
        stage = deriveStage()
        return snapshot()
    }

    /** 清空内容，保留累计统计。 */
    private fun onClear(): SummaryState {
        meta = null
        abstractText = ""
        hasCover = false
        reason = null
        stats = stats.copy(successCount = stats.successCount + 1)
        stage = deriveStage()
        return snapshot()
    }

    /** 复位到初始快照，保留累计统计。 */
    private fun onReset(): SummaryState {
        meta = null
        abstractText = ""
        hasCover = false
        reason = null
        stats = stats.copy(successCount = stats.successCount + 1)
        stage = deriveStage()
        return snapshot()
    }

    private fun deriveStage(): BookSummaryStage {
        if (stage == BookSummaryStage.Failed) {
            return BookSummaryStage.Failed
        }
        if (meta == null) {
            return BookSummaryStage.Empty
        }
        if (stats.truncatedCount > 0 || stats.blankCount > 0 || stats.invalidCount > 0) {
            return BookSummaryStage.Degraded
        }
        return BookSummaryStage.Ready
    }

    private fun snapshot(): SummaryState {
        state = SummaryState(
            meta = meta,
            abstractText = abstractText,
            hasCover = hasCover,
        )
        return state
    }
}
