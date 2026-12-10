package io.legado.app.core.host.dictcard

/**
 * 词典卡片估算宿主（纯 JVM，无 IO、无系统时钟、无协程、无正则、无浮点）。
 *
 * 估算口径：
 * - 释义每行排 [SENSES_PER_ROW] 条；释义行数向上取整，卡片高度 = 表头档高 + 行数 × 行档高。
 * - 折叠容量 [COLLAPSED_SENSES] 条；超出才出展开入口，折叠态只显示容量条数。
 * - 词条超长（超过 [TERM_LIMIT] 字）降级展示，不砍掉释义内容。
 * - 释义条数为负、词条为空白进 Failed 态；释义为零进 Empty 态；估算结果只含整数档高。
 * - 调用时刻由事件入参 [nowMs] 带入，宿主自身不读系统时钟。
 */
class DictcardHost {

    private val recorder = DictcardStatsRecorder()

    private var initialized = false
    private var lastNowMs = 0L
    private var last: CardLayout = CardLayout(
        term = "",
        senseCount = 0,
        totalRows = 0,
        height = 0,
        visibleSenses = 0,
        needsExpand = false,
        mark = CardMark.OK,
    )

    /**
     * 投递一个卡片事件，返回布局估算结果。
     * 事件先归入估算或复位两条支路，估算前先累计 measures 计数，统计与行高规则解耦，复位只清轨迹不清累计。
     */
    fun accept(event: CardEvent): CardLayout = when (event) {
        is CardEvent.Measure -> measure(event.term, event.senseCount, event.nowMs)
        is CardEvent.Reset -> onReset()
    }

    /** 估算词条 [term]、释义 [senseCount] 条的卡片布局；[nowMs] 为调用时刻入参。 */
    fun measure(term: String, senseCount: Int, nowMs: Long): CardLayout {
        recorder.recordMeasure()
        lastNowMs = nowMs
        if (senseCount < 0 || term.isBlank()) {
            recorder.recordInvalid()
            initialized = true
            last = CardLayout(term, senseCount, 0, 0, 0, false, CardMark.INVALID)
            return last
        }
        if (senseCount == 0) {
            recorder.recordEmpty()
            initialized = true
            last = CardLayout(term, 0, 0, HEADER_HEIGHT, 0, false, CardMark.EMPTY)
            return last
        }
        val rows = (senseCount + SENSES_PER_ROW - 1) / SENSES_PER_ROW
        val height = HEADER_HEIGHT + rows * ROW_HEIGHT
        val needsExpand = senseCount > COLLAPSED_SENSES
        val visible = if (senseCount > COLLAPSED_SENSES) COLLAPSED_SENSES else senseCount
        val mark = if (term.length > TERM_LIMIT) CardMark.LONG_TERM else CardMark.OK
        if (needsExpand) recorder.recordExpanded()
        if (mark == CardMark.LONG_TERM) recorder.recordDegraded()
        initialized = true
        last = CardLayout(
            term = term,
            senseCount = senseCount,
            totalRows = rows,
            height = height,
            visibleSenses = visible,
            needsExpand = needsExpand,
            mark = mark,
        )
        return last
    }

    /** 当前估算只读结果。 */
    fun state(): CardLayout = last

    /** 当前宿主显式状态。 */
    fun stage(): CardStage = when {
        !initialized -> CardStage.Empty
        last.mark == CardMark.INVALID -> CardStage.Failed
        last.mark == CardMark.EMPTY -> CardStage.Empty
        last.mark == CardMark.LONG_TERM -> CardStage.Degraded
        else -> CardStage.Ready
    }

    /** 最近一次调用时刻入参；未估算时为 0。 */
    fun lastNowMs(): Long = lastNowMs

    /** 当前累计统计只读快照。 */
    fun stats(): DictcardStats = recorder.snapshot()

    private fun onReset(): CardLayout {
        initialized = false
        lastNowMs = 0L
        last = CardLayout("", 0, 0, 0, 0, false, CardMark.OK)
        return last
    }

    private companion object {

        /** 表头档高：词条标题区固定占用。 */
        const val HEADER_HEIGHT = 72

        /** 每个释义行档高。 */
        const val ROW_HEIGHT = 48

        /** 每行排列的释义条数。 */
        const val SENSES_PER_ROW = 2

        /** 折叠态可见释义容量。 */
        const val COLLAPSED_SENSES = 4

        /** 词条超长判定字数上限。 */
        const val TERM_LIMIT = 12
    }
}
