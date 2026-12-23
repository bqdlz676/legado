package io.legado.app.core.host.earprint

/**
 * 书耳排印 · 迁移器（纯 JVM，可单测；为什么这样做：事件进、整数基线快照出，
 * 首末行 y 与溢出规则收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、
 * 不碰平台类型、全整数运算，除法先判零）。
 *
 * 口径要点：
 * - ① 首行基线 y = 顶留白 + 行距；末行 y = 首行基线 +（行数 − 1）× 行距。
 * - ② 末行 y 严格大于耳高判 overflow；等于耳高仍算贴边不溢出。
 * - ③ 行数 / 行距 / 耳高任一为 0 落 Empty；任一为负进 Failed；空态 / Failed 下动作被拒。
 * - ④ 溢出记降级；单行时末行 y 即首行基线。
 * - ⑤ 连续相同规格幂等，不改状态。
 * - ⑥ 四态 Ready / Degraded / Empty / Failed 封闭，无 null 兜底。
 */
class EarprintHost {

    private companion object {
        /** 幂等比对的哨兵：尚未携入参数时用 −1，避免可空字段。 */
        const val RAW_NONE = -1
    }

    /** 当前排印快照（不可变，外部只读）。 */
    var state: EarprintResult = EarprintResult(
        printLines = 0,
        lineGap = 0,
        topPad = 0,
        earH = 0,
        firstBaselineY = 0,
        lastLineY = 0,
        overflow = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: EarprintStage = EarprintStage.Empty
        private set

    /** Failed 原因；常规态为空串，不用 null 兜底。 */
    var reason: String = ""
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: EarprintMark = EarprintMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: EarprintStats = EarprintStats.Empty
        private set

    /** 当前印刷行数。 */
    private var printLines: Int = 0

    /** 当前行距 px。 */
    private var lineGap: Int = 0

    /** 当前顶留白 px。 */
    private var topPad: Int = 0

    /** 当前耳高 px。 */
    private var earH: Int = 0

    /** 是否已携入规格（判据③ Empty 口径）。 */
    private var printKnown: Boolean = false

    /** 上一条原始行数；幂等比对用，哨兵 −1 表示未携入。 */
    private var lastRawLines: Int = RAW_NONE

    /** 上一条原始行距；幂等比对用，哨兵 −1 表示未携入。 */
    private var lastRawGap: Int = RAW_NONE

    /** 上一条原始顶留白；幂等比对用，哨兵 −1 表示未携入。 */
    private var lastRawPad: Int = RAW_NONE

    /** 上一条原始耳高；幂等比对用，哨兵 −1 表示未携入。 */
    private var lastRawEarH: Int = RAW_NONE

    /** 降级置位：发生过溢出即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: EarprintEvent): EarprintResult {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is EarprintEvent.SetPrint -> onSetPrint(
                event.printLines,
                event.lineGap,
                event.topPad,
                event.earH,
                event.nowMs,
            )
            is EarprintEvent.Reset -> onReset()
        }
    }

    private fun onSetPrint(
        rawLines: Int,
        rawGap: Int,
        rawPad: Int,
        rawEarH: Int,
        nowMs: Long,
    ): EarprintResult {
        if (stage == EarprintStage.Failed) {
            return reject()
        }
        if (rawLines < 0 || rawGap < 0 || rawPad < 0 || rawEarH < 0) {
            fail("排印规格非法：lines=$rawLines gap=$rawGap pad=$rawPad earH=$rawEarH")
            return state
        }
        stats = stats.copy(lastSeenMs = nowMs)

        if (rawLines == lastRawLines && rawGap == lastRawGap && rawPad == lastRawPad && rawEarH == lastRawEarH) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = EarprintMark.IDEMPOTENT
            return publish()
        }
        lastRawLines = rawLines
        lastRawGap = rawGap
        lastRawPad = rawPad
        lastRawEarH = rawEarH
        printKnown = true
        printLines = rawLines
        lineGap = rawGap
        topPad = rawPad
        earH = rawEarH

        if (rawLines == 0 || rawGap == 0 || rawEarH == 0) {
            degraded = false
            stats = stats.copy(emptyCount = stats.emptyCount + 1)
            lastMark = EarprintMark.EMPTY
            refreshStage()
            return publish()
        }

        val firstY = rawPad + rawGap
        val lastY = firstY + (rawLines - 1) * rawGap
        val over = lastY > rawEarH
        degraded = over
        if (over) {
            stats = stats.copy(overflowCount = stats.overflowCount + 1)
            lastMark = EarprintMark.OVERFLOW
        } else {
            lastMark = EarprintMark.PLAIN
            stats = stats.copy(successCount = stats.successCount + 1)
        }
        refreshStage()
        return publish()
    }

    private fun onReset(): EarprintResult {
        printLines = 0
        lineGap = 0
        topPad = 0
        earH = 0
        printKnown = false
        lastRawLines = RAW_NONE
        lastRawGap = RAW_NONE
        lastRawPad = RAW_NONE
        lastRawEarH = RAW_NONE
        degraded = false
        stage = EarprintStage.Empty
        reason = ""
        lastMark = EarprintMark.RESET
        return publish()
    }

    private fun refreshStage() {
        if (stage == EarprintStage.Failed) {
            return
        }
        stage = when {
            !printKnown || printLines == 0 || lineGap == 0 || earH == 0 -> EarprintStage.Empty
            degraded -> EarprintStage.Degraded
            else -> EarprintStage.Ready
        }
    }

    private fun reject(): EarprintResult {
        lastMark = EarprintMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        reason = reasonText
        stage = EarprintStage.Failed
        lastMark = EarprintMark.INVALID
        degraded = false
        stats = stats.copy(failedCount = stats.failedCount + 1)
    }

    private fun publish(): EarprintResult {
        val firstY = topPad + lineGap
        val lastY = if (printLines > 0) firstY + (printLines - 1) * lineGap else 0
        val result = EarprintResult(
            printLines = printLines,
            lineGap = lineGap,
            topPad = topPad,
            earH = earH,
            firstBaselineY = firstY,
            lastLineY = lastY,
            overflow = lastY > earH && earH > 0,
        )
        state = result
        return result
    }
}
