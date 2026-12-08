package io.legado.app.core.host.tagstrip

/**
 * 纸条排版 · 规格迁移器（纯 JVM，可单测；为什么这样做：事件进、整数排版快照出，
 * 容量、折行与余量规则收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、
 * 不碰平台类型、全整数运算，除法先判零）。
 *
 * 口径要点：
 * - ① 可容字数 = 条长 / 字高；字高为除数，取参前先判零。
 * - ② 余量像素 = 条长 − 可容字数 × 字高，恒为非负。
 * - ③ 一行可容字数少于最少行字数即建议折行，转 Degraded。
 * - ④ 条长为负、字高为 0 或为负进 Failed；条长为 0 落 Empty；Failed 下动作被拒。
 * - ⑤ 连续相同规格幂等，不改状态。
 * - ⑥ 四态 Ready / Degraded / Empty / Failed 封闭，无 null 兜底。
 */
class TagstripHost {

    private companion object {
        /** 最少行字数：一行可容字数低于该值即建议折行（判据③）。 */
        const val MIN_LINE_CHARS = 4

        /** 幂等比对的哨兵：尚未携入参数时用 −1，避免可空字段。 */
        const val RAW_NONE = -1
    }

    /** 当前排版快照（不可变，外部只读）。 */
    var state: StripResult = StripResult(
        stripLength = 0,
        charHeight = 0,
        capacityChars = 0,
        needsWrap = false,
        sparePx = 0,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: StripStage = StripStage.Empty
        private set

    /** Failed 原因；常规态为空串，不用 null 兜底。 */
    var reason: String = ""
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: StripMark = StripMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: TagstripStats = TagstripStats.Empty
        private set

    /** 当前条长。 */
    private var stripLength: Int = 0

    /** 当前字高。 */
    private var charHeight: Int = 0

    /** 是否已携入规格（判据④ Empty 口径）。 */
    private var specKnown: Boolean = false

    /** 上一条原始条长；幂等比对用，哨兵 −1 表示未携入。 */
    private var lastRawLength: Int = RAW_NONE

    /** 上一条原始字高；幂等比对用，哨兵 −1 表示未携入。 */
    private var lastRawHeight: Int = RAW_NONE

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: StripEvent): StripResult {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is StripEvent.SetStrip -> onSetStrip(event.stripLength, event.charHeight, event.nowMs)
            is StripEvent.Reset -> onReset()
        }
    }

    private fun onSetStrip(rawLength: Int, rawHeight: Int, nowMs: Long): StripResult {
        if (stage == StripStage.Failed) {
            return reject()
        }
        if (rawLength < 0 || rawHeight <= 0) {
            fail("纸条参数非法：stripLength=$rawLength charHeight=$rawHeight")
            return state
        }
        stats = stats.copy(lastSeenMs = nowMs)

        if (rawLength == lastRawLength && rawHeight == lastRawHeight) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = StripMark.IDEMPOTENT
            return publish()
        }
        lastRawLength = rawLength
        lastRawHeight = rawHeight
        specKnown = true
        stripLength = rawLength
        charHeight = rawHeight

        val capacity = rawLength / rawHeight
        val spare = rawLength - capacity * rawHeight
        val needsWrap = capacity < MIN_LINE_CHARS

        if (needsWrap) {
            stats = stats.copy(wrapCount = stats.wrapCount + 1)
            lastMark = StripMark.WRAP
        } else {
            lastMark = StripMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage(needsWrap)
        return publish()
    }

    private fun onReset(): StripResult {
        stripLength = 0
        charHeight = 0
        specKnown = false
        lastRawLength = RAW_NONE
        lastRawHeight = RAW_NONE
        stage = StripStage.Empty
        reason = ""
        lastMark = StripMark.RESET
        return publish()
    }

    private fun refreshStage(needsWrap: Boolean) {
        if (stage == StripStage.Failed) {
            return
        }
        stage = when {
            !specKnown || stripLength == 0 -> StripStage.Empty
            needsWrap -> StripStage.Degraded
            else -> StripStage.Ready
        }
    }

    private fun reject(): StripResult {
        lastMark = StripMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        reason = reasonText
        stage = StripStage.Failed
        lastMark = StripMark.INVALID
        stats = stats.copy(failedCount = stats.failedCount + 1)
    }

    private fun publish(): StripResult {
        val capacity = if (charHeight == 0) 0 else stripLength / charHeight
        val spare = stripLength - capacity * charHeight
        val needsWrap = capacity < MIN_LINE_CHARS
        state = StripResult(
            stripLength = stripLength,
            charHeight = charHeight,
            capacityChars = capacity,
            needsWrap = needsWrap,
            sparePx = spare,
        )
        return state
    }
}
