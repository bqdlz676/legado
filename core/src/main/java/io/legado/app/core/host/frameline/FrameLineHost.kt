package io.legado.app.core.host.frameline

/**
 * 版心压线位迁移器（纯 JVM，可单测；为什么这样做：事件进、整数线位快照出，
 * 内框宽高与缩版心规则收口在本类，接线侧只能发事件不能就地改状态；适用条件：
 * 不依赖系统时钟、不碰平台类型、全整数运算，内距为除数口径之外不做浮点）。
 *
 * 口径要点：
 * - ① 内框宽 = 版心宽 − 2×内距；内框高 = 版心高 − 2×内距。
 * - ② 左右边距、上下边距均取内距值。
 * - ③ 内距小于阈值即判定需缩版心，转 Degraded。
 * - ④ 版心宽高为负、内距为负，或内框宽高非正进 Failed；尚无版心时落 Empty；Failed 下动作被拒。
 * - ⑤ 连续相同尺寸幂等，不改状态。
 * - ⑥ 四态 Ready / Degraded / Empty / Failed 封闭，无 null 兜底。
 */
class FrameLineHost {

    private companion object {
        /** 缩版心阈值：内距小于该值即建议缩版心（判据③）。 */
        const val MIN_MARGIN = 12

        /** 内距在左右各占一份，宽高各减两份（判据①）。 */
        const val SIDE_TIMES = 2

        /** 幂等比对的哨兵：尚未携入参数时用 −1，避免可空字段。 */
        const val RAW_NONE = -1
    }

    /** 当前线位快照（不可变，外部只读）。 */
    var state: LineResult = LineResult(
        pageW = 0,
        pageH = 0,
        inset = 0,
        innerW = 0,
        innerH = 0,
        marginSide = 0,
        marginTop = 0,
        shrink = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: FrameLineStage = FrameLineStage.Empty
        private set

    /** Failed 原因；常规态为空串，不用 null 兜底。 */
    var reason: String = ""
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: FrameLineMark = FrameLineMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: FrameLineStats = FrameLineStats.Empty
        private set

    /** 当前版心宽。 */
    private var pageW: Int = 0

    /** 当前版心高。 */
    private var pageH: Int = 0

    /** 当前框内距。 */
    private var inset: Int = 0

    /** 是否已携入版心规格（判据④ Empty 口径）。 */
    private var pageKnown: Boolean = false

    /** 上一条原始版心宽；幂等比对用，哨兵 −1 表示未携入。 */
    private var lastRawW: Int = RAW_NONE

    /** 上一条原始版心高；幂等比对用，哨兵 −1 表示未携入。 */
    private var lastRawH: Int = RAW_NONE

    /** 上一条原始内距；幂等比对用，哨兵 −1 表示未携入。 */
    private var lastRawInset: Int = RAW_NONE

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: FrameLineEvent): LineResult {
        if (event !is FrameLineEvent.Reset) {
            stats = stats.copy(eventTotal = stats.eventTotal + 1)
        }
        return when (event) {
            is FrameLineEvent.SetPage -> onSetPage(event.pageW, event.pageH, event.inset, event.nowMs)
            is FrameLineEvent.Reset -> onReset()
        }
    }

    private fun onSetPage(rawW: Int, rawH: Int, rawInset: Int, nowMs: Long): LineResult {
        if (stage == FrameLineStage.Failed) {
            return reject()
        }
        if (rawW < 0 || rawH < 0 || rawInset < 0) {
            fail("版心参数非法：pageW=$rawW pageH=$rawH inset=$rawInset")
            return state
        }
        val candidateInnerW = rawW - SIDE_TIMES * rawInset
        val candidateInnerH = rawH - SIDE_TIMES * rawInset
        if (candidateInnerW <= 0 || candidateInnerH <= 0) {
            fail("内框放不下：innerW=$candidateInnerW innerH=$candidateInnerH")
            return state
        }
        stats = stats.copy(lastSeenMs = nowMs)

        if (rawW == lastRawW && rawH == lastRawH && rawInset == lastRawInset) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = FrameLineMark.IDEMPOTENT
            return publish()
        }
        lastRawW = rawW
        lastRawH = rawH
        lastRawInset = rawInset
        pageKnown = true
        pageW = rawW
        pageH = rawH
        inset = rawInset

        val shrink = rawInset < MIN_MARGIN
        if (shrink) {
            stats = stats.copy(shrinkCount = stats.shrinkCount + 1)
            lastMark = FrameLineMark.SHRINK
        } else {
            lastMark = FrameLineMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage(shrink)
        return publish()
    }

    private fun onReset(): LineResult {
        pageW = 0
        pageH = 0
        inset = 0
        pageKnown = false
        lastRawW = RAW_NONE
        lastRawH = RAW_NONE
        lastRawInset = RAW_NONE
        stage = FrameLineStage.Empty
        reason = ""
        lastMark = FrameLineMark.RESET
        return publish()
    }

    private fun refreshStage(shrink: Boolean) {
        if (stage == FrameLineStage.Failed) {
            return
        }
        stage = when {
            !pageKnown -> FrameLineStage.Empty
            shrink -> FrameLineStage.Degraded
            else -> FrameLineStage.Ready
        }
    }

    private fun reject(): LineResult {
        lastMark = FrameLineMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        reason = reasonText
        stage = FrameLineStage.Failed
        lastMark = FrameLineMark.INVALID
        stats = stats.copy(failedCount = stats.failedCount + 1)
    }

    private fun publish(): LineResult {
        val innerW = pageW - SIDE_TIMES * inset
        val innerH = pageH - SIDE_TIMES * inset
        val shrink = inset < MIN_MARGIN
        state = LineResult(
            pageW = pageW,
            pageH = pageH,
            inset = inset,
            innerW = innerW,
            innerH = innerH,
            marginSide = inset,
            marginTop = inset,
            shrink = shrink,
        )
        return state
    }
}
