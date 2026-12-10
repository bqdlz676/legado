package io.legado.app.core.host.frameblank

/**
 * 压印边框空态迁移器（纯 JVM，可单测；为什么这样做：事件进、空态文案快照出，
 * 三种空态的文案键与建议收口在本类，接线侧只能发事件不能就地改状态；适用条件：
 * 不依赖系统时钟、不碰平台类型、全整数判定，不用 null 兜底文案）。
 *
 * 口径要点：
 * - ① 版心宽或高为 0 → PageZero 空态，文案键 frame.blank.pageZero。
 * - ② 内距为负 → InsetIllegal 空态，文案键 frame.blank.insetIllegal。
 * - ③ 框线粗为 0 → StrokeZero 空态，文案键 frame.blank.strokeZero。
 * - ④ 版心宽高为负、线粗为负进 Failed；其余负向不在空态文案里兜底；Failed 下动作被拒。
 * - ⑤ 连续相同规格幂等，不改状态。
 * - ⑥ 四态 Ready / Degraded / Empty / Failed 封闭，无 null 兜底。
 */
class FrameBlankHost {

    private companion object {
        /** 幂等比对的哨兵：尚未携入参数时用 −1，避免可空字段。 */
        const val RAW_NONE = -1

        /** 文案键：参数齐备。 */
        const val KEY_NONE = "frame.blank.none"

        /** 文案键：版心为 0。 */
        const val KEY_PAGE_ZERO = "frame.blank.pageZero"

        /** 文案键：内距非法。 */
        const val KEY_INSET_ILLEGAL = "frame.blank.insetIllegal"

        /** 文案键：线粗为 0。 */
        const val KEY_STROKE_ZERO = "frame.blank.strokeZero"
    }

    /** 当前空态快照（不可变，外部只读）。 */
    var state: BlankResult = BlankResult(
        pageW = 0,
        pageH = 0,
        inset = 0,
        stroke = 0,
        kind = BlankKind.None,
        copyKey = KEY_NONE,
        hint = "",
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: FrameBlankStage = FrameBlankStage.Empty
        private set

    /** Failed 原因；常规态为空串，不用 null 兜底。 */
    var reason: String = ""
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: FrameBlankMark = FrameBlankMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: FrameBlankStats = FrameBlankStats.Empty
        private set

    /** 当前版心宽。 */
    private var pageW: Int = 0

    /** 当前版心高。 */
    private var pageH: Int = 0

    /** 当前内距。 */
    private var inset: Int = 0

    /** 当前框线粗。 */
    private var stroke: Int = 0

    /** 是否已携入规格（判据④ Empty 口径）。 */
    private var specKnown: Boolean = false

    /** 上一条原始版心宽；幂等比对用，哨兵 −1 表示未携入。 */
    private var lastRawW: Int = RAW_NONE

    /** 上一条原始版心高；幂等比对用，哨兵 −1 表示未携入。 */
    private var lastRawH: Int = RAW_NONE

    /** 上一条原始内距；幂等比对用，哨兵 −1 表示未携入。 */
    private var lastRawInset: Int = RAW_NONE

    /** 上一条原始线粗；幂等比对用，哨兵 −1 表示未携入。 */
    private var lastRawStroke: Int = RAW_NONE

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: FrameBlankEvent): BlankResult {
        if (event !is FrameBlankEvent.Reset) {
            stats = stats.copy(eventTotal = stats.eventTotal + 1)
        }
        return when (event) {
            is FrameBlankEvent.SetBlank -> onSetBlank(event.pageW, event.pageH, event.inset, event.stroke, event.nowMs)
            is FrameBlankEvent.Reset -> onReset()
        }
    }

    private fun onSetBlank(rawW: Int, rawH: Int, rawInset: Int, rawStroke: Int, nowMs: Long): BlankResult {
        if (stage == FrameBlankStage.Failed) {
            return reject()
        }
        if (rawW < 0 || rawH < 0 || rawStroke < 0) {
            fail("空态参数非法：pageW=$rawW pageH=$rawH stroke=$rawStroke")
            return state
        }
        stats = stats.copy(lastSeenMs = nowMs)

        if (rawW == lastRawW && rawH == lastRawH && rawInset == lastRawInset && rawStroke == lastRawStroke) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = FrameBlankMark.IDEMPOTENT
            return publish()
        }
        lastRawW = rawW
        lastRawH = rawH
        lastRawInset = rawInset
        lastRawStroke = rawStroke
        specKnown = true
        pageW = rawW
        pageH = rawH
        inset = rawInset
        stroke = rawStroke

        val kind = classify(rawW, rawH, rawInset, rawStroke)
        if (kind == BlankKind.None) {
            stats = stats.copy(successCount = stats.successCount + 1)
            lastMark = FrameBlankMark.PLAIN
            stage = FrameBlankStage.Ready
        } else {
            stats = stats.copy(blankCount = stats.blankCount + 1)
            lastMark = FrameBlankMark.BLANK
            stage = FrameBlankStage.Empty
        }
        return publish()
    }

    private fun onReset(): BlankResult {
        pageW = 0
        pageH = 0
        inset = 0
        stroke = 0
        specKnown = false
        lastRawW = RAW_NONE
        lastRawH = RAW_NONE
        lastRawInset = RAW_NONE
        lastRawStroke = RAW_NONE
        stage = FrameBlankStage.Empty
        reason = ""
        lastMark = FrameBlankMark.RESET
        return publish()
    }

    private fun classify(rawW: Int, rawH: Int, rawInset: Int, rawStroke: Int): BlankKind {
        if (rawW == 0 || rawH == 0) {
            return BlankKind.PageZero
        }
        if (rawInset < 0) {
            return BlankKind.InsetIllegal
        }
        if (rawStroke == 0) {
            return BlankKind.StrokeZero
        }
        return BlankKind.None
    }

    private fun reject(): BlankResult {
        lastMark = FrameBlankMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        reason = reasonText
        stage = FrameBlankStage.Failed
        lastMark = FrameBlankMark.INVALID
        stats = stats.copy(failedCount = stats.failedCount + 1)
    }

    private fun publish(): BlankResult {
        val kind = if (specKnown) classify(pageW, pageH, inset, stroke) else BlankKind.None
        val copyKey = when (kind) {
            BlankKind.PageZero -> KEY_PAGE_ZERO
            BlankKind.InsetIllegal -> KEY_INSET_ILLEGAL
            BlankKind.StrokeZero -> KEY_STROKE_ZERO
            BlankKind.None -> KEY_NONE
        }
        val hint = when (kind) {
            BlankKind.PageZero -> "请先载入版心尺寸"
            BlankKind.InsetIllegal -> "内距需为非负整数"
            BlankKind.StrokeZero -> "请设定非零框线粗"
            BlankKind.None -> ""
        }
        state = BlankResult(
            pageW = pageW,
            pageH = pageH,
            inset = inset,
            stroke = stroke,
            kind = kind,
            copyKey = copyKey,
            hint = hint,
        )
        return state
    }
}
