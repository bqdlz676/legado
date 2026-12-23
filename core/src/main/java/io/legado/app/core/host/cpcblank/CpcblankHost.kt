package io.legado.app.core.host.cpcblank

/**
 * 空态与非法态归因状态机迁移器（纯 JVM，可单测；全程整数，不取系统钟、不做 IO）。
 *
 * 归因口径（优先级自上而下）：
 * - 计数为负、段总数为负、年份倒置、段序号越界记 INVALID，落 Failed；非法区间不夹紧，
 *   入参原值由结论快照原样回显；
 * - 段总数为零 → 段表空态；事件条数为零 → 事件空态；起止年相同 → 单年份空态；
 * - 条目少于 [SPARSE_LIMIT] 判过疏，落 Degraded；其余落 Ready。
 */
class CpcblankHost {

    /** 当前归因结论（不可变，外部只读）；初始为全零占位面孔。 */
    var resolution: BlankResolution = emptyResolution()
        private set

    /** 宿主显式四态：Ready / Degraded / Empty / Failed。 */
    var stage: BlankStage = BlankStage.Empty(emptyResolution())
        private set

    /** Failed 原因码；常规态为空串。 */
    var reason: String = ""
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: BlankMark = BlankMark.READY
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: CpcblankStats = CpcblankStats.Empty
        private set

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: CpcblankEvent): BlankResolution {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        when (event) {
            is CpcblankEvent.Inspect -> onInspect(event.query)
            CpcblankEvent.Reset -> onReset()
        }
        return resolution
    }

    private fun onInspect(q: BlankQuery) {
        if (q.eventCount < 0) {
            enterFailed(REASON_COUNT_NEGATIVE, q)
            return
        }
        if (q.segmentCount < 0) {
            enterFailed(REASON_SEG_COUNT_NEGATIVE, q)
            return
        }
        if (q.yearEnd < q.yearStart) {
            enterFailed(REASON_YEAR_INVERTED, q)
            return
        }
        if (q.segIndex < 0 || q.segIndex >= q.segmentCount) {
            enterFailed(REASON_SEG_ILLEGAL, q)
            return
        }
        if (q.segmentCount == 0) {
            settleEmpty(
                q = q,
                messageKey = MSG_SEGMENTS_EMPTY,
                adviceKey = ADVICE_SEGMENTS_RELOAD,
                mark = BlankMark.EMPTY_SEGMENTS,
            )
            return
        }
        if (q.eventCount == 0) {
            settleEmpty(
                q = q,
                messageKey = MSG_EVENTS_EMPTY,
                adviceKey = ADVICE_EVENTS_RELOAD,
                mark = BlankMark.EMPTY_EVENTS,
            )
            return
        }
        if (q.yearStart == q.yearEnd) {
            settleEmpty(
                q = q,
                messageKey = MSG_YEAR_SINGLE,
                adviceKey = ADVICE_YEAR_WIDEN,
                mark = BlankMark.EMPTY_YEAR,
            )
            return
        }
        val sparse = q.eventCount < SPARSE_LIMIT
        resolution = BlankResolution(
            messageKey = if (sparse) MSG_SPARSE else MSG_READY,
            adviceKey = if (sparse) ADVICE_SPARSE_WIDEN else ADVICE_NONE,
            eventCount = q.eventCount,
            yearStart = q.yearStart,
            yearEnd = q.yearEnd,
            segIndex = q.segIndex,
            segmentCount = q.segmentCount,
        )
        reason = ""
        if (sparse) {
            stage = BlankStage.Degraded(resolution)
            lastMark = BlankMark.SPARSE
            stats = stats.copy(sparseCount = stats.sparseCount + 1)
        } else {
            stage = BlankStage.Ready(resolution)
            lastMark = BlankMark.READY
            stats = stats.copy(readyCount = stats.readyCount + 1)
        }
    }

    private fun settleEmpty(q: BlankQuery, messageKey: String, adviceKey: String, mark: BlankMark) {
        resolution = BlankResolution(
            messageKey = messageKey,
            adviceKey = adviceKey,
            eventCount = q.eventCount,
            yearStart = q.yearStart,
            yearEnd = q.yearEnd,
            segIndex = q.segIndex,
            segmentCount = q.segmentCount,
        )
        stage = BlankStage.Empty(resolution)
        reason = ""
        lastMark = mark
        stats = stats.copy(emptyCount = stats.emptyCount + 1)
    }

    private fun enterFailed(reason: String, q: BlankQuery) {
        // 非法入参不夹紧：起讫年、序号等原值由快照原样回显，便于壳层定位脏数据。
        resolution = BlankResolution(
            messageKey = "",
            adviceKey = "",
            eventCount = q.eventCount,
            yearStart = q.yearStart,
            yearEnd = q.yearEnd,
            segIndex = q.segIndex,
            segmentCount = q.segmentCount,
        )
        stage = BlankStage.Failed(reason, q.nowMs)
        this.reason = reason
        lastMark = BlankMark.INVALID
        stats = stats.copy(invalidCount = stats.invalidCount + 1)
    }

    private fun onReset() {
        resolution = emptyResolution()
        stage = BlankStage.Empty(emptyResolution())
        reason = ""
        lastMark = BlankMark.READY
    }

    private fun emptyResolution(): BlankResolution = BlankResolution(
        messageKey = "",
        adviceKey = "",
        eventCount = 0,
        yearStart = 0,
        yearEnd = 0,
        segIndex = 0,
        segmentCount = 0,
    )

    companion object {
        /** 过疏阈值：事件条数少于此值建议放宽筛选。 */
        const val SPARSE_LIMIT: Int = 10

        /** 事件空态文案键 / 建议键。 */
        const val MSG_EVENTS_EMPTY: String = "cpcblank-events-empty"
        const val ADVICE_EVENTS_RELOAD: String = "cpcblank-events-reload"

        /** 段表空态文案键 / 建议键。 */
        const val MSG_SEGMENTS_EMPTY: String = "cpcblank-segments-empty"
        const val ADVICE_SEGMENTS_RELOAD: String = "cpcblank-segments-reload"

        /** 单年份空态文案键 / 建议键。 */
        const val MSG_YEAR_SINGLE: String = "cpcblank-year-single"
        const val ADVICE_YEAR_WIDEN: String = "cpcblank-year-widen"

        /** 过疏降级文案键 / 建议键。 */
        const val MSG_SPARSE: String = "cpcblank-sparse"
        const val ADVICE_SPARSE_WIDEN: String = "cpcblank-sparse-widen"

        /** 就绪文案键 / 空建议键。 */
        const val MSG_READY: String = "cpcblank-ready"
        const val ADVICE_NONE: String = "cpcblank-none"

        /** 事件条数为负原因码。 */
        const val REASON_COUNT_NEGATIVE: String = "cpcblank-count-negative"

        /** 段总数为负原因码。 */
        const val REASON_SEG_COUNT_NEGATIVE: String = "cpcblank-segment-count-negative"

        /** 年份倒置原因码。 */
        const val REASON_YEAR_INVERTED: String = "cpcblank-year-inverted"

        /** 段序号越界原因码。 */
        const val REASON_SEG_ILLEGAL: String = "cpcblank-seg-illegal"
    }
}
