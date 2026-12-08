package io.legado.app.core.host.noteanchor2

/**
 * 锚点区间校验迁移器（纯 JVM，可单测）。
 *
 * 迁移要点（对应派单判据）：
 * - ① 起止偏移倒置时交换纠正，corrected 置真，计入 correctedCount；
 * - ② 低于 0 的偏移钳到 0；高于正文长度的偏移钳到 length；clamped 置真，计入 clampedCount；
 * - ③ 归一后 start == end 判空区间，落 Empty；
 * - ④ 正文长度为负属非法入参，落 Failed 并记 invalidCount；
 * - ⑤ 纠正 / 钳位任一发生即 Degraded，均未发生才 Ready；
 * - ⑥ 四态 Ready / Degraded / Empty / Failed 穷尽。
 */
class NoteAnchor2Host {

    /** 当前校验快照（不可变，外部只读）。 */
    var state: Anchor2State = Anchor2State.Empty(REASON_EMPTY)
        private set

    /** 宿主显式四态。 */
    var stage: Anchor2Stage = Anchor2Stage.Empty
        private set

    /** Empty / Failed 携带的原因码；常规态为空串。 */
    var reason: String = ""
        private set

    /** 最近一次事件处置标记。 */
    var lastMark: Anchor2Mark = Anchor2Mark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: NoteAnchor2Stats = NoteAnchor2Stats.Empty
        private set

    /** 最近一次校验注入的时刻毫秒；Host 不读系统钟。 */
    var lastNowMs: Long = 0L
        private set

    private var current: Anchor2Span = Anchor2Span(0, 0)
    private var currentLength: Int = 0
    private var currentCorrected: Boolean = false
    private var currentClamped: Boolean = false

    /**
     * 事件入口。
     * 为什么倒置纠正、越界钳位与空区间判定收口在本入口：归一区间与四态迁移只随本入口推进，
     * 外部不就地改起止偏移，同一区间重复校验结论一致，复位只清当前区间而累计台账不清零。
     */
    fun dispatch(event: Anchor2Event): Anchor2State {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        when (event) {
            is Anchor2Event.Validate -> onValidate(event)
            is Anchor2Event.DataMissing -> onDataMissing(event.reason)
            Anchor2Event.Reset -> onReset()
        }
        return state
    }

    private fun onValidate(event: Anchor2Event.Validate) {
        lastNowMs = event.nowMs
        if (event.length < 0) {
            stage = Anchor2Stage.Failed
            reason = REASON_INVALID_LENGTH
            state = Anchor2State.Failed(REASON_INVALID_LENGTH)
            markInvalid()
            return
        }
        var start = event.start
        var end = event.end
        var corrected = false
        if (start > end) {
            val swapped = start
            start = end
            end = swapped
            corrected = true
        }
        var clamped = false
        if (start < 0) {
            start = 0
            clamped = true
        }
        if (end < 0) {
            end = 0
            clamped = true
        }
        if (start > event.length) {
            start = event.length
            clamped = true
        }
        if (end > event.length) {
            end = event.length
            clamped = true
        }
        current = Anchor2Span(start, end)
        currentLength = event.length
        currentCorrected = corrected
        currentClamped = clamped
        stats = stats.copy(
            correctedCount = stats.correctedCount + if (corrected) 1 else 0,
            clampedCount = stats.clampedCount + if (clamped) 1 else 0,
        )
        if (start == end) {
            stage = Anchor2Stage.Empty
            reason = REASON_EMPTY_SPAN
            state = Anchor2State.Empty(REASON_EMPTY_SPAN)
            lastMark = Anchor2Mark.PLAIN
            return
        }
        if (corrected || clamped) {
            stage = Anchor2Stage.Degraded
            reason = ""
            state = Anchor2State.Degraded(
                span = current,
                length = currentLength,
                corrected = corrected,
                clamped = clamped,
                issue = ISSUE_DEGRADED,
            )
            lastMark = Anchor2Mark.DEGRADED
        } else {
            stage = Anchor2Stage.Ready
            reason = ""
            state = Anchor2State.Ready(current, currentLength)
            lastMark = Anchor2Mark.PLAIN
        }
    }

    private fun onDataMissing(reason: String) {
        current = Anchor2Span(0, 0)
        currentLength = 0
        currentCorrected = false
        currentClamped = false
        stage = Anchor2Stage.Failed
        this.reason = reason
        state = Anchor2State.Failed(reason)
        lastMark = Anchor2Mark.INVALID
    }

    private fun onReset() {
        current = Anchor2Span(0, 0)
        currentLength = 0
        currentCorrected = false
        currentClamped = false
        stage = Anchor2Stage.Empty
        reason = REASON_RESET
        state = Anchor2State.Empty(REASON_RESET)
        lastMark = Anchor2Mark.PLAIN
    }

    private fun markInvalid() {
        stats = stats.copy(invalidCount = stats.invalidCount + 1)
        lastMark = Anchor2Mark.INVALID
    }

    companion object {
        /** 初始空态原因码。 */
        const val REASON_EMPTY: String = "INIT"

        /** 归一后空区间原因码。 */
        const val REASON_EMPTY_SPAN: String = "EMPTY_SPAN"

        /** 复位后的原因码。 */
        const val REASON_RESET: String = "RESET"

        /** 正文长度为负的非法原因码。 */
        const val REASON_INVALID_LENGTH: String = "INVALID_LENGTH"

        /** 有纠正或钳位的损耗说明。 */
        const val ISSUE_DEGRADED: String = "CORRECTED_OR_CLAMPED"
    }
}
