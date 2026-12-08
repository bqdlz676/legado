package io.legado.app.core.host.flapwing

/**
 * 勒口排字 · 容量迁移器（纯 JVM，可单测；为什么这样做：事件进、整数容量快照出，
 * 行数与溢出规则收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、
 * 不碰平台类型、全整数运算，除法先判零）。
 *
 * 口径要点：
 * - ① 可容纳行数 = 勒口宽 / 行高（整除）；容字上限 = 行数 × 每行字数。
 * - ② 所需行数 = 书名长按每行字数向上取整；溢出字数 = max(0, 书名长 − 容字上限)。
 * - ③ 溢出大于 0 即判需缩字，转 Degraded；排得下落 Ready。
 * - ④ 勒口宽为 0 落 Empty；宽或书名长为负进 Failed；空态 / Failed 下动作被拒。
 * - ⑤ 连续相同勒口宽与书名长幂等，不改状态。
 * - ⑥ 四态 Ready / Degraded / Empty / Failed 封闭，无 null 兜底。
 */
class FlapwingHost {

    private companion object {
        /** 每行高 px：行数按勒口宽整除行高得到（判据①）。 */
        const val ROW_HEIGHT = 16

        /** 竖排每行字数：容字上限按行数乘此常整数得到（判据①）。 */
        const val CHARS_PER_ROW = 2

        /** 幂等比对的哨兵：尚未携入参数时用 −1，避免可空字段。 */
        const val RAW_NONE = -1
    }

    /** 当前容量快照（不可变，外部只读）。 */
    var state: WingResult = WingResult(
        flapW = 0,
        titleLen = 0,
        capacityRows = 0,
        capacityChars = 0,
        rowsNeeded = 0,
        overflowChars = 0,
        shrinkNeeded = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: FlapwingStage = FlapwingStage.Empty
        private set

    /** Failed 原因；常规态为空串，不用 null 兜底。 */
    var reason: String = ""
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: FlapwingMark = FlapwingMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: FlapwingStats = FlapwingStats.Empty
        private set

    /** 当前勒口宽 px。 */
    private var flapW: Int = 0

    /** 当前书名长。 */
    private var titleLen: Int = 0

    /** 是否已携入勒口规格（判据④ Empty 口径）。 */
    private var flapKnown: Boolean = false

    /** 上一条原始勒口宽；幂等比对用，哨兵 −1 表示未携入。 */
    private var lastRawFlap: Int = RAW_NONE

    /** 上一条原始书名长；幂等比对用，哨兵 −1 表示未携入。 */
    private var lastRawTitle: Int = RAW_NONE

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: FlapwingEvent): WingResult {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is FlapwingEvent.SetFlap -> onSetFlap(event.flapW, event.titleLen, event.nowMs)
            is FlapwingEvent.Reset -> onReset()
        }
    }

    private fun onSetFlap(rawFlap: Int, rawTitle: Int, nowMs: Long): WingResult {
        if (stage == FlapwingStage.Failed) {
            return reject()
        }
        if (rawFlap < 0 || rawTitle < 0) {
            fail("勒口参数非法：flapW=$rawFlap titleLen=$rawTitle")
            return state
        }
        stats = stats.copy(lastSeenMs = nowMs)

        if (rawFlap == lastRawFlap && rawTitle == lastRawTitle) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = FlapwingMark.IDEMPOTENT
            return publish()
        }
        lastRawFlap = rawFlap
        lastRawTitle = rawTitle
        flapKnown = true
        flapW = rawFlap
        titleLen = rawTitle

        if (rawFlap == 0) {
            stats = stats.copy(emptyCount = stats.emptyCount + 1)
            lastMark = FlapwingMark.EMPTY
            refreshStage(false)
            return publish()
        }

        val capacityRows = rawFlap / ROW_HEIGHT
        val capacityChars = capacityRows * CHARS_PER_ROW
        val rowsNeeded = if (CHARS_PER_ROW == 0) {
            rawTitle
        } else {
            (rawTitle + CHARS_PER_ROW - 1) / CHARS_PER_ROW
        }
        val overflow = rawTitle - capacityChars
        val overflowChars = if (overflow > 0) overflow else 0
        val overflowed = overflowChars > 0

        if (overflowed) {
            stats = stats.copy(overflowCount = stats.overflowCount + 1)
            lastMark = FlapwingMark.OVERFLOW
        } else {
            lastMark = FlapwingMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage(overflowed)
        return publish()
    }

    private fun onReset(): WingResult {
        flapW = 0
        titleLen = 0
        flapKnown = false
        lastRawFlap = RAW_NONE
        lastRawTitle = RAW_NONE
        stage = FlapwingStage.Empty
        reason = ""
        lastMark = FlapwingMark.RESET
        return publish()
    }

    private fun refreshStage(overflowed: Boolean) {
        if (stage == FlapwingStage.Failed) {
            return
        }
        stage = when {
            !flapKnown || flapW == 0 -> FlapwingStage.Empty
            overflowed -> FlapwingStage.Degraded
            else -> FlapwingStage.Ready
        }
    }

    private fun reject(): WingResult {
        lastMark = FlapwingMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        reason = reasonText
        stage = FlapwingStage.Failed
        lastMark = FlapwingMark.INVALID
        stats = stats.copy(failedCount = stats.failedCount + 1)
    }

    private fun publish(): WingResult {
        val capacityRows = if (ROW_HEIGHT == 0) 0 else flapW / ROW_HEIGHT
        val capacityChars = capacityRows * CHARS_PER_ROW
        val rowsNeeded = if (CHARS_PER_ROW == 0) {
            titleLen
        } else {
            (titleLen + CHARS_PER_ROW - 1) / CHARS_PER_ROW
        }
        val overflow = titleLen - capacityChars
        val overflowChars = if (overflow > 0) overflow else 0
        state = WingResult(
            flapW = flapW,
            titleLen = titleLen,
            capacityRows = capacityRows,
            capacityChars = capacityChars,
            rowsNeeded = rowsNeeded,
            overflowChars = overflowChars,
            shrinkNeeded = overflowChars > 0,
        )
        return state
    }
}
