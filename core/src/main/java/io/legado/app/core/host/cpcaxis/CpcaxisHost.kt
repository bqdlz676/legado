package io.legado.app.core.host.cpcaxis

/**
 * 百年双线时间轴状态机迁移器（纯 JVM，可单测；全程整数，除法前先判零，不取系统钟、不做 IO）。
 *
 * 排布口径：
 * - 年份倒置、宽非正、条数为负记 INVALID，落 Failed；不做夹紧，入参原值回显在快照里；
 * - 条数为零落 Empty；跨度为零时年像素宽取整屏宽（先判 span == 0 再除）；
 * - 刻度间隔从十进制候选步长中选取，使刻度总数 ≤ [MAX_TICKS]（12）；
 * - 事件密度高于每 [FOLD_PX_PER_EVENT] 像素 1 条时折叠，落 Degraded；
 * - 槽位横坐标按序号均分可视宽，夹紧在 0..widthPx；坐标全部整数，禁浮点。
 */
class CpcaxisHost {

    /** 当前排布快照（不可变，外部只读）；初始为全零占位面孔。 */
    var result: AxisResult = emptyResult()
        private set

    /** 宿主显式四态：Ready / Degraded / Empty / Failed。 */
    var stage: AxisStage = AxisStage.Empty
        private set

    /** Failed 原因码；常规态为空串。 */
    var reason: String = ""
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: AxisMark = AxisMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: CpcaxisStats = CpcaxisStats.Empty
        private set

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: CpcaxisEvent): AxisResult {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        when (event) {
            is CpcaxisEvent.Layout -> onLayout(event.query)
            CpcaxisEvent.Reset -> onReset()
        }
        return result
    }

    private fun onLayout(q: AxisQuery) {
        if (q.endYear < q.startYear) {
            enterFailed(REASON_INVERTED, q.nowMs)
            return
        }
        if (q.widthPx <= 0) {
            enterFailed(REASON_WIDTH, q.nowMs)
            return
        }
        if (q.eventCount < 0) {
            enterFailed(REASON_COUNT, q.nowMs)
            return
        }
        if (q.eventCount == 0) {
            result = AxisResult(
                startYear = q.startYear,
                endYear = q.endYear,
                eventCount = 0,
                widthPx = q.widthPx,
                spanYears = q.endYear - q.startYear,
                yearPxWidth = 0,
                tickStep = 1,
                tickCount = 0,
                folded = false,
                slots = emptyList(),
            )
            stage = AxisStage.Empty
            reason = ""
            lastMark = AxisMark.EMPTY
            stats = stats.copy(emptyCount = stats.emptyCount + 1)
            return
        }
        val span = q.endYear - q.startYear
        val yearPxWidth = if (span == 0) q.widthPx else q.widthPx / span
        val tickStep = chooseStep(span)
        val tickCount = if (span == 0) 1 else span / tickStep + 1
        val folded = q.eventCount.toLong() * FOLD_PX_PER_EVENT > q.widthPx.toLong()
        val slots = mutableListOf<AxisSlot>()
        var clamped = 0
        for (i in 0 until q.eventCount) {
            val rawX = if (q.eventCount == 0) 0 else i * q.widthPx / q.eventCount
            val x = rawX.coerceIn(0, q.widthPx)
            if (x != rawX) {
                clamped += 1
            }
            slots.add(AxisSlot(index = i, xPx = x))
        }
        result = AxisResult(
            startYear = q.startYear,
            endYear = q.endYear,
            eventCount = q.eventCount,
            widthPx = q.widthPx,
            spanYears = span,
            yearPxWidth = yearPxWidth,
            tickStep = tickStep,
            tickCount = tickCount,
            folded = folded,
            slots = slots,
        )
        stats = stats.copy(
            foldedCount = stats.foldedCount + (if (folded) 1 else 0),
            clampedCount = stats.clampedCount + clamped,
            slotTotal = stats.slotTotal + slots.size,
            tickTotal = stats.tickTotal + tickCount,
        )
        reason = ""
        if (folded) {
            stage = AxisStage.Degraded(result)
            lastMark = AxisMark.FOLDED
        } else {
            stage = AxisStage.Ready(result)
            lastMark = AxisMark.PLAIN
        }
    }

    private fun enterFailed(reason: String, nowMs: Long) {
        result = emptyResult()
        stage = AxisStage.Failed(reason, nowMs)
        this.reason = reason
        lastMark = AxisMark.INVALID
        stats = stats.copy(invalidCount = stats.invalidCount + 1)
    }

    private fun onReset() {
        result = emptyResult()
        stage = AxisStage.Empty
        reason = ""
        lastMark = AxisMark.PLAIN
    }

    /** 选取刻度步长：候选步长按十进制进位排列，先到先得使刻度数 ≤ [MAX_TICKS]。 */
    private fun chooseStep(span: Int): Int {
        for (step in STEPS) {
            val ticks = if (span == 0) 1 else span / step + 1
            if (ticks <= MAX_TICKS) {
                return step
            }
        }
        return STEPS.last()
    }

    private fun emptyResult(): AxisResult = AxisResult(
        startYear = 0,
        endYear = 0,
        eventCount = 0,
        widthPx = 0,
        spanYears = 0,
        yearPxWidth = 0,
        tickStep = 1,
        tickCount = 0,
        folded = false,
        slots = emptyList(),
    )

    companion object {
        /** 刻度数上限：可视宽度内常驻刻度不超过 12 条。 */
        const val MAX_TICKS: Int = 12

        /** 折叠密度阈值：每 [FOLD_PX_PER_EVENT] 像素超过 1 条事件即折叠。 */
        const val FOLD_PX_PER_EVENT: Int = 8

        /** 候选刻度步长（年）：1 / 2 / 5 十进制进位。 */
        private val STEPS: List<Int> = listOf(1, 2, 5, 10, 20, 25, 50, 100, 200, 250, 500, 1000)

        /** 年份倒置原因码。 */
        const val REASON_INVERTED: String = "cpcaxis-year-inverted"

        /** 可视宽非正原因码。 */
        const val REASON_WIDTH: String = "cpcaxis-width-nonpositive"

        /** 事件条数为负原因码。 */
        const val REASON_COUNT: String = "cpcaxis-count-negative"
    }
}
