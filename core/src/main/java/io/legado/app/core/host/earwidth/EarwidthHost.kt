package io.legado.app.core.host.earwidth

/**
 * 书耳容字 · 迁移器（纯 JVM，可单测；为什么这样做：事件进、整数容字快照出，
 * 每行字数与总容字规则收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、
 * 不碰平台类型、全整数运算，除法先判零）。
 *
 * 口径要点：
 * - ① 方块字单字占位宽取字高；每行字数 = 行宽 / 字高，字高为 0 先判零再除。
 * - ② 总容字 = 每行字数 × 可写行数；行宽不足一字时每行字数为 0。
 * - ③ 行数 / 字高 / 行宽任一为 0 落 Empty；任一为负进 Failed；空态 / Failed 下动作被拒。
 * - ④ 单字占位（字高）宽过行宽判 needShrink，记缩字降级。
 * - ⑤ 连续相同规格幂等，不改状态。
 * - ⑥ 四态 Ready / Degraded / Empty / Failed 封闭，无 null 兜底。
 */
class EarwidthHost {

    private companion object {
        /** 幂等比对的哨兵：尚未携入参数时用 −1，避免可空字段。 */
        const val RAW_NONE = -1
    }

    /** 当前容字快照（不可变，外部只读）。 */
    var state: EarwidthResult = EarwidthResult(
        lines = 0,
        charH = 0,
        lineW = 0,
        charsPerLine = 0,
        totalCapacity = 0,
        needShrink = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: EarwidthStage = EarwidthStage.Empty
        private set

    /** Failed 原因；常规态为空串，不用 null 兜底。 */
    var reason: String = ""
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: EarwidthMark = EarwidthMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: EarwidthStats = EarwidthStats.Empty
        private set

    /** 当前可写行数。 */
    private var lines: Int = 0

    /** 当前字高 px。 */
    private var charH: Int = 0

    /** 当前行宽 px。 */
    private var lineW: Int = 0

    /** 是否已携入规格（判据③ Empty 口径）。 */
    private var widthKnown: Boolean = false

    /** 上一条原始行数；幂等比对用，哨兵 −1 表示未携入。 */
    private var lastRawLines: Int = RAW_NONE

    /** 上一条原始字高；幂等比对用，哨兵 −1 表示未携入。 */
    private var lastRawCharH: Int = RAW_NONE

    /** 上一条原始行宽；幂等比对用，哨兵 −1 表示未携入。 */
    private var lastRawLineW: Int = RAW_NONE

    /** 降级置位：发生过缩字即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: EarwidthEvent): EarwidthResult {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is EarwidthEvent.SetWidth -> onSetWidth(event.lines, event.charH, event.lineW, event.nowMs)
            is EarwidthEvent.Reset -> onReset()
        }
    }

    private fun onSetWidth(rawLines: Int, rawCharH: Int, rawLineW: Int, nowMs: Long): EarwidthResult {
        if (stage == EarwidthStage.Failed) {
            return reject()
        }
        if (rawLines < 0 || rawCharH < 0 || rawLineW < 0) {
            fail("容字规格非法：lines=$rawLines charH=$rawCharH lineW=$rawLineW")
            return state
        }
        stats = stats.copy(lastSeenMs = nowMs)

        if (rawLines == lastRawLines && rawCharH == lastRawCharH && rawLineW == lastRawLineW) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = EarwidthMark.IDEMPOTENT
            return publish()
        }
        lastRawLines = rawLines
        lastRawCharH = rawCharH
        lastRawLineW = rawLineW
        widthKnown = true
        lines = rawLines
        charH = rawCharH
        lineW = rawLineW

        if (rawLines == 0 || rawCharH == 0 || rawLineW == 0) {
            degraded = false
            stats = stats.copy(emptyCount = stats.emptyCount + 1)
            lastMark = EarwidthMark.EMPTY
            refreshStage()
            return publish()
        }

        val shrink = rawCharH > rawLineW
        degraded = shrink
        if (shrink) {
            stats = stats.copy(shrunkCount = stats.shrunkCount + 1)
            lastMark = EarwidthMark.SHRINK
        } else {
            lastMark = EarwidthMark.PLAIN
            stats = stats.copy(successCount = stats.successCount + 1)
        }
        refreshStage()
        return publish()
    }

    private fun onReset(): EarwidthResult {
        lines = 0
        charH = 0
        lineW = 0
        widthKnown = false
        lastRawLines = RAW_NONE
        lastRawCharH = RAW_NONE
        lastRawLineW = RAW_NONE
        degraded = false
        stage = EarwidthStage.Empty
        reason = ""
        lastMark = EarwidthMark.RESET
        return publish()
    }

    private fun refreshStage() {
        if (stage == EarwidthStage.Failed) {
            return
        }
        stage = when {
            !widthKnown || lines == 0 || charH == 0 || lineW == 0 -> EarwidthStage.Empty
            degraded -> EarwidthStage.Degraded
            else -> EarwidthStage.Ready
        }
    }

    private fun reject(): EarwidthResult {
        lastMark = EarwidthMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        reason = reasonText
        stage = EarwidthStage.Failed
        lastMark = EarwidthMark.INVALID
        degraded = false
        stats = stats.copy(failedCount = stats.failedCount + 1)
    }

    private fun publish(): EarwidthResult {
        val perLine = if (charH > 0) lineW / charH else 0
        val capacity = perLine * lines
        val result = EarwidthResult(
            lines = lines,
            charH = charH,
            lineW = lineW,
            charsPerLine = perLine,
            totalCapacity = capacity,
            needShrink = charH > lineW && charH > 0 && lineW > 0,
        )
        state = result
        return result
    }
}
