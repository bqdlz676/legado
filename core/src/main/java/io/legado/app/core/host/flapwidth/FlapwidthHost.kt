package io.legado.app.core.host.flapwidth

/**
 * 折口加宽 · 厚度迁移器（纯 JVM，可单测；为什么这样做：事件进、整数建议快照出，
 * 最小宽与加宽规则收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、
 * 不碰平台类型、全整数运算，除法先判零）。
 *
 * 口径要点：
 * - ① 折算纸张数 = 书脊厚 / 纸厚；纸厚为除数，取参前先判零。
 * - ② 最小宽建议 = 书脊厚整除 2 + 纸厚 × 常系数。
 * - ③ 书脊厚达脊宽阈值，或最小宽达折口阈值，即触发加宽；触发转 Degraded。
 * - ④ 书脊厚为负、纸厚为 0 或为负进 Failed；尚无厚度时落 Empty；Failed 下动作被拒。
 * - ⑤ 连续相同厚度幂等，不改状态。
 * - ⑥ 四态 Ready / Degraded / Empty / Failed 封闭，无 null 兜底。
 */
class FlapwidthHost {

    private companion object {
        /** 书脊加宽阈值：厚达到该值即按书脊触发加宽（判据③）。 */
        const val SPINE_WIDEN_AT = 60

        /** 折口加宽阈值：最小宽达到该值即按折口触发加宽（判据③）。 */
        const val WIDEN_MIN_FLAP = 40

        /** 纸厚折算系数：最小宽 = 书脊厚 / 2 + 纸厚 × 该系数（判据②）。 */
        const val PAPER_FACTOR = 8

        /** 书脊厚折半的除数。 */
        const val DIV_HALF = 2

        /** 幂等比对的哨兵：尚未携入参数时用 −1，避免可空字段。 */
        const val RAW_NONE = -1
    }

    /** 当前建议快照（不可变，外部只读）。 */
    var state: WidthResult = WidthResult(
        spineT = 0,
        paperT = 0,
        sheets = 0,
        minFlapW = 0,
        widen = false,
        bySpine = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: FlapwidthStage = FlapwidthStage.Empty
        private set

    /** Failed 原因；常规态为空串，不用 null 兜底。 */
    var reason: String = ""
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: FlapwidthMark = FlapwidthMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: FlapwidthStats = FlapwidthStats.Empty
        private set

    /** 当前书脊厚。 */
    private var spineT: Int = 0

    /** 当前纸厚。 */
    private var paperT: Int = 0

    /** 是否已携入厚度规格（判据④ Empty 口径）。 */
    private var thicknessKnown: Boolean = false

    /** 上一条原始书脊厚；幂等比对用，哨兵 −1 表示未携入。 */
    private var lastRawSpine: Int = RAW_NONE

    /** 上一条原始纸厚；幂等比对用，哨兵 −1 表示未携入。 */
    private var lastRawPaper: Int = RAW_NONE

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: FlapwidthEvent): WidthResult {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is FlapwidthEvent.SetThickness -> onSetThickness(event.spineT, event.paperT, event.nowMs)
            is FlapwidthEvent.Reset -> onReset()
        }
    }

    private fun onSetThickness(rawSpine: Int, rawPaper: Int, nowMs: Long): WidthResult {
        if (stage == FlapwidthStage.Failed) {
            return reject()
        }
        if (rawSpine < 0 || rawPaper <= 0) {
            fail("厚度参数非法：spineT=$rawSpine paperT=$rawPaper")
            return state
        }
        stats = stats.copy(lastSeenMs = nowMs)

        if (rawSpine == lastRawSpine && rawPaper == lastRawPaper) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = FlapwidthMark.IDEMPOTENT
            return publish()
        }
        lastRawSpine = rawSpine
        lastRawPaper = rawPaper
        thicknessKnown = true
        spineT = rawSpine
        paperT = rawPaper

        val sheets = rawSpine / rawPaper
        val minFlapW = rawSpine / DIV_HALF + rawPaper * PAPER_FACTOR
        val bySpine = rawSpine >= SPINE_WIDEN_AT
        val widen = bySpine || minFlapW >= WIDEN_MIN_FLAP

        if (widen) {
            stats = stats.copy(widenCount = stats.widenCount + 1)
            lastMark = FlapwidthMark.WIDEN
        } else {
            lastMark = FlapwidthMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage(widen)
        return publish()
    }

    private fun onReset(): WidthResult {
        spineT = 0
        paperT = 0
        thicknessKnown = false
        lastRawSpine = RAW_NONE
        lastRawPaper = RAW_NONE
        stage = FlapwidthStage.Empty
        reason = ""
        lastMark = FlapwidthMark.RESET
        return publish()
    }

    private fun refreshStage(widen: Boolean) {
        if (stage == FlapwidthStage.Failed) {
            return
        }
        stage = when {
            !thicknessKnown -> FlapwidthStage.Empty
            widen -> FlapwidthStage.Degraded
            else -> FlapwidthStage.Ready
        }
    }

    private fun reject(): WidthResult {
        lastMark = FlapwidthMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        reason = reasonText
        stage = FlapwidthStage.Failed
        lastMark = FlapwidthMark.INVALID
        stats = stats.copy(failedCount = stats.failedCount + 1)
    }

    private fun publish(): WidthResult {
        val sheets = if (paperT == 0) 0 else spineT / paperT
        val minFlapW = spineT / DIV_HALF + paperT * PAPER_FACTOR
        val bySpine = spineT >= SPINE_WIDEN_AT
        val widen = bySpine || minFlapW >= WIDEN_MIN_FLAP
        state = WidthResult(
            spineT = spineT,
            paperT = paperT,
            sheets = sheets,
            minFlapW = minFlapW,
            widen = widen,
            bySpine = bySpine,
        )
        return state
    }
}
