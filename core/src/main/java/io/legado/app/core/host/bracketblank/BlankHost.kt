package io.legado.app.core.host.bracketblank

/**
 * 书档托架 · 空态宿主（纯 JVM，可单测）。
 *
 * 收口要点（对应派单主题：书厚为 0 / 档距非法 / 书高为 0 三种空态 → 文案键 + 建议）：
 * - 三种已知空态落 [BlankStage.Empty]，各配稳定文案键与处置建议；
 * - 已知空态附带非空明细时降为 [BlankStage.Degraded]；未识别分类落 [BlankStage.Failed]；
 * - 文案键只做标识，展示文案由资源层解析；明细原样携带，不做 null 兜底；
 * - 全整数 / 字符串处理，不取系统时钟，时间戳由事件入参带入。
 */
class BlankHost {

    private companion object {
        const val KEY_THICKNESS_ZERO = "bracket.blank.thickness_zero"
        const val KEY_GAP_ILLEGAL = "bracket.blank.gap_illegal"
        const val KEY_HEIGHT_ZERO = "bracket.blank.height_zero"
        const val KEY_UNKNOWN = "bracket.blank.unknown"

        const val SUGGEST_THICKNESS_ZERO = "书厚为零，请重新量取书脊厚度后再配档"
        const val SUGGEST_GAP_ILLEGAL = "档距需为正值，请把格板间距调到有效量程"
        const val SUGGEST_HEIGHT_ZERO = "书高为零，请重新量取书脊高度后再测倾角"
        const val SUGGEST_UNKNOWN = "空态原因未识别，请检查托架配置后重试"
    }

    /** 当前空态快照（不可变，外部只读）；初始为零哨兵，不做 null 兜底。 */
    var state: BlankState = BlankState(BlankKind.UNKNOWN, textKey = "", suggestion = "", detail = "")
        private set

    /** 宿主显式状态。 */
    var stage: BlankStage = BlankStage.Ready
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: BlankVerdict = BlankVerdict.PLAIN
        private set

    /** 最近一次事件带入的时间戳；0 表示尚未收到事件，宿主不自行取钟。 */
    var lastEventMs: Long = 0L
        private set

    /** 只读累计统计，不参与状态判定。 */
    var stats: BlankStats = BlankStats.Empty
        private set

    /** 事件入口：每收到一条事件先计入总量，再分派到对应处置分支。 */
    fun dispatch(event: BlankEvent): BlankState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        when (event) {
            is BlankEvent.ThicknessZero -> onThicknessZero(event.nowMs)
            is BlankEvent.GapIllegal -> onGapIllegal(event.gap, event.nowMs)
            is BlankEvent.HeightZero -> onHeightZero(event.nowMs)
            is BlankEvent.Resolve -> onResolve(event.kind, event.detail, event.nowMs)
            BlankEvent.Reset -> onReset()
        }
        return state
    }

    /** 书厚为零：出对应文案键与重新量厚建议。 */
    private fun onThicknessZero(nowMs: Long) {
        lastEventMs = nowMs
        stage = BlankStage.Empty
        lastMark = BlankVerdict.PLAIN
        publish(BlankKind.THICKNESS_ZERO, KEY_THICKNESS_ZERO, SUGGEST_THICKNESS_ZERO, detail = "")
        stats = stats.copy(
            thicknessZeroCount = stats.thicknessZeroCount + 1,
            lastTextKey = KEY_THICKNESS_ZERO,
        )
    }

    /** 档距非法：把非法取值转成明细字符串携带，出拦截建议。 */
    private fun onGapIllegal(gap: Int, nowMs: Long) {
        lastEventMs = nowMs
        stage = BlankStage.Empty
        lastMark = BlankVerdict.INVALID
        publish(BlankKind.GAP_ILLEGAL, KEY_GAP_ILLEGAL, SUGGEST_GAP_ILLEGAL, detail = gap.toString())
        stats = stats.copy(
            gapIllegalCount = stats.gapIllegalCount + 1,
            lastTextKey = KEY_GAP_ILLEGAL,
        )
    }

    /** 书高为零：出对应文案键与重新量高建议。 */
    private fun onHeightZero(nowMs: Long) {
        lastEventMs = nowMs
        stage = BlankStage.Empty
        lastMark = BlankVerdict.PLAIN
        publish(BlankKind.HEIGHT_ZERO, KEY_HEIGHT_ZERO, SUGGEST_HEIGHT_ZERO, detail = "")
        stats = stats.copy(
            heightZeroCount = stats.heightZeroCount + 1,
            lastTextKey = KEY_HEIGHT_ZERO,
        )
    }

    /** 通用解析：未识别分类落 Failed；已知分类按明细是否为空区分 Empty / Degraded。 */
    private fun onResolve(kind: BlankKind, detail: String, nowMs: Long) {
        lastEventMs = nowMs
        if (kind == BlankKind.UNKNOWN) {
            stage = BlankStage.Failed
            lastMark = BlankVerdict.INVALID
            publish(kind, KEY_UNKNOWN, SUGGEST_UNKNOWN, detail)
            stats = stats.copy(failedCount = stats.failedCount + 1)
            return
        }
        val degraded = detail.isNotEmpty()
        stage = if (degraded) BlankStage.Degraded else BlankStage.Empty
        lastMark = if (degraded) BlankVerdict.DEGRADED else BlankVerdict.PLAIN
        publish(kind, keyFor(kind), suggestionFor(kind), detail)
        stats = stats.copy(
            degradedCount = stats.degradedCount + if (degraded) 1 else 0,
            lastTextKey = keyFor(kind),
        )
    }

    private fun onReset() {
        stage = BlankStage.Ready
        lastMark = BlankVerdict.PLAIN
        publish(BlankKind.UNKNOWN, textKey = "", suggestion = "", detail = "")
    }

    private fun keyFor(kind: BlankKind): String = when (kind) {
        BlankKind.THICKNESS_ZERO -> KEY_THICKNESS_ZERO
        BlankKind.GAP_ILLEGAL -> KEY_GAP_ILLEGAL
        BlankKind.HEIGHT_ZERO -> KEY_HEIGHT_ZERO
        BlankKind.UNKNOWN -> KEY_UNKNOWN
    }

    private fun suggestionFor(kind: BlankKind): String = when (kind) {
        BlankKind.THICKNESS_ZERO -> SUGGEST_THICKNESS_ZERO
        BlankKind.GAP_ILLEGAL -> SUGGEST_GAP_ILLEGAL
        BlankKind.HEIGHT_ZERO -> SUGGEST_HEIGHT_ZERO
        BlankKind.UNKNOWN -> SUGGEST_UNKNOWN
    }

    private fun publish(kind: BlankKind, textKey: String, suggestion: String, detail: String) {
        state = BlankState(kind = kind, textKey = textKey, suggestion = suggestion, detail = detail)
    }
}
