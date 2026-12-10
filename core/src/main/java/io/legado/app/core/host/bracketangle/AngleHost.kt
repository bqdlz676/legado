package io.legado.app.core.host.bracketangle

/**
 * 书档托架 · 倾角宿主（纯 JVM，可单测）。
 *
 * 收口要点（对应派单主题：格板深与书高 → 倾角、是否倾倒、需前挡）：
 * - 先拦非法：进深 ≤ 0、书高 ≤ 0 分别落已知问题态；
 * - 高深比乘 100 取整后查整数角度分档表，倾角 > 15 度判倾倒并需前挡；
 * - 全整数运算，比值除法前先判进深 > 0；时间戳由事件入参带入，不读系统时钟；
 * - 未识别分类落 [AngleStage.Failed]，已知分类附非空明细时降为 [AngleStage.Degraded]。
 */
class AngleHost {

    private companion object {
        /** 倾倒阈值（度）：倾角严格大于该值判倾倒。 */
        const val TIP_LIMIT = 15

        const val KEY_DEPTH_ILLEGAL = "bracket.angle.depth_illegal"
        const val KEY_HEIGHT_ZERO = "bracket.angle.height_zero"
        const val KEY_OK_STABLE = "bracket.angle.ok_stable"
        const val KEY_OK_TIPPING = "bracket.angle.ok_tipping"
        const val KEY_UNKNOWN = "bracket.angle.unknown"

        const val SUGGEST_DEPTH_ILLEGAL = "格板深度需为正值，请把托架进深调到有效量程"
        const val SUGGEST_HEIGHT_ZERO = "书高为零，请重新量取书脊高度后再测倾角"
        const val SUGGEST_STABLE = "倾角在安全范围，摆放稳固无需额外阻挡"
        const val SUGGEST_TIPPING = "倾角偏大倾倒风险高，请在前缘加装前挡"
        const val SUGGEST_UNKNOWN = "倾角原因未识别，请检查托架配置后重试"
    }

    /** 当前倾角快照（不可变，外部只读）；初始为零哨兵，不做 null 兜底。 */
    var state: AngleState = AngleState(
        depth = 0,
        bookHeight = 0,
        angleDegrees = 0,
        tipping = false,
        needFrontStop = false,
        issue = AngleIssue.UNKNOWN,
        textKey = "",
        suggestion = "",
        detail = "",
    )
        private set

    /** 宿主显式状态。 */
    var stage: AngleStage = AngleStage.Ready
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: AngleVerdict = AngleVerdict.PLAIN
        private set

    /** 最近一次事件带入的时间戳；0 表示尚未收到事件，宿主不自行取钟。 */
    var lastEventMs: Long = 0L
        private set

    /** 只读累计统计，不参与状态判定。 */
    var stats: AngleStats = AngleStats.Empty
        private set

    /** 事件入口：每收到一条事件先计入总量，再分派到对应处置分支。 */
    fun dispatch(event: AngleEvent): AngleState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        when (event) {
            is AngleEvent.Measure -> onMeasure(event.depth, event.bookHeight, event.nowMs)
            is AngleEvent.Resolve -> onResolve(event.issue, event.detail, event.nowMs)
            AngleEvent.Reset -> onReset()
        }
        return state
    }

    /** 实测分支：先拦非法，再按高深比折角。 */
    private fun onMeasure(depth: Int, bookHeight: Int, nowMs: Long) {
        lastEventMs = nowMs
        when {
            depth <= 0 -> onDepthIllegal(depth)
            bookHeight <= 0 -> onHeightZero(bookHeight)
            else -> onTilt(depth, bookHeight)
        }
    }

    /** 进深非法（≤0）：出拦截建议，非法原值转明细携带。 */
    private fun onDepthIllegal(depth: Int) {
        stage = AngleStage.Empty
        lastMark = AngleVerdict.INVALID
        publish(
            issue = AngleIssue.DEPTH_ILLEGAL,
            depth = depth,
            bookHeight = 0,
            angleDegrees = 0,
            tipping = false,
            needFrontStop = false,
            textKey = KEY_DEPTH_ILLEGAL,
            suggestion = SUGGEST_DEPTH_ILLEGAL,
            detail = depth.toString(),
        )
        stats = stats.copy(
            issueCount = stats.issueCount + 1,
            lastTextKey = KEY_DEPTH_ILLEGAL,
        )
    }

    /** 书高为零：出对应文案键与重新量高建议，不进入比值除法。 */
    private fun onHeightZero(bookHeight: Int) {
        stage = AngleStage.Empty
        lastMark = AngleVerdict.INVALID
        publish(
            issue = AngleIssue.HEIGHT_ZERO,
            depth = 0,
            bookHeight = bookHeight,
            angleDegrees = 0,
            tipping = false,
            needFrontStop = false,
            textKey = KEY_HEIGHT_ZERO,
            suggestion = SUGGEST_HEIGHT_ZERO,
            detail = bookHeight.toString(),
        )
        stats = stats.copy(
            issueCount = stats.issueCount + 1,
            lastTextKey = KEY_HEIGHT_ZERO,
        )
    }

    /** 合法折角：高深比乘 100 查表得整数度，超阈值判倾倒并要求前挡。 */
    private fun onTilt(depth: Int, bookHeight: Int) {
        val ratio100 = bookHeight * 100 / depth
        val angleDegrees = angleFor(ratio100)
        val tipping = angleDegrees > TIP_LIMIT
        val needFrontStop = tipping
        val textKey = if (tipping) KEY_OK_TIPPING else KEY_OK_STABLE
        val suggestion = if (tipping) SUGGEST_TIPPING else SUGGEST_STABLE
        stage = AngleStage.Ready
        lastMark = if (tipping) AngleVerdict.TIPPING else AngleVerdict.PLAIN
        publish(
            issue = AngleIssue.UNKNOWN,
            depth = depth,
            bookHeight = bookHeight,
            angleDegrees = angleDegrees,
            tipping = tipping,
            needFrontStop = needFrontStop,
            textKey = textKey,
            suggestion = suggestion,
            detail = "",
        )
        stats = stats.copy(
            stableCount = stats.stableCount + if (tipping) 0 else 1,
            tippingCount = stats.tippingCount + if (tipping) 1 else 0,
            lastAngle = angleDegrees,
            lastTextKey = textKey,
        )
    }

    /** 整数角度分档表：比例为书高/进深乘 100 的整数，按正切阈值归到最近整数度档。 */
    private fun angleFor(ratio100: Int): Int = when {
        ratio100 <= 17 -> 10
        ratio100 <= 36 -> 20
        ratio100 <= 57 -> 30
        ratio100 <= 83 -> 40
        ratio100 <= 119 -> 50
        ratio100 <= 173 -> 60
        ratio100 <= 274 -> 70
        ratio100 <= 567 -> 80
        else -> 89
    }

    /** 通用解析：未识别分类落 Failed；已知分类按明细是否为空区分 Empty / Degraded。 */
    private fun onResolve(issue: AngleIssue, detail: String, nowMs: Long) {
        lastEventMs = nowMs
        if (issue == AngleIssue.UNKNOWN) {
            stage = AngleStage.Failed
            lastMark = AngleVerdict.INVALID
            publish(issue, 0, 0, 0, false, false, KEY_UNKNOWN, SUGGEST_UNKNOWN, detail)
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
            return
        }
        val degraded = detail.isNotEmpty()
        stage = if (degraded) AngleStage.Degraded else AngleStage.Empty
        lastMark = if (degraded) AngleVerdict.DEGRADED else AngleVerdict.PLAIN
        val key = keyFor(issue)
        publish(issue, 0, 0, 0, false, false, key, suggestionFor(issue), detail)
        stats = stats.copy(
            issueCount = stats.issueCount + 1,
            lastTextKey = key,
        )
    }

    private fun onReset() {
        stage = AngleStage.Ready
        lastMark = AngleVerdict.PLAIN
        publish(AngleIssue.UNKNOWN, 0, 0, 0, false, false, "", "", "")
    }

    private fun keyFor(issue: AngleIssue): String = when (issue) {
        AngleIssue.DEPTH_ILLEGAL -> KEY_DEPTH_ILLEGAL
        AngleIssue.HEIGHT_ZERO -> KEY_HEIGHT_ZERO
        AngleIssue.UNKNOWN -> KEY_UNKNOWN
    }

    private fun suggestionFor(issue: AngleIssue): String = when (issue) {
        AngleIssue.DEPTH_ILLEGAL -> SUGGEST_DEPTH_ILLEGAL
        AngleIssue.HEIGHT_ZERO -> SUGGEST_HEIGHT_ZERO
        AngleIssue.UNKNOWN -> SUGGEST_UNKNOWN
    }

    private fun publish(
        issue: AngleIssue,
        depth: Int,
        bookHeight: Int,
        angleDegrees: Int,
        tipping: Boolean,
        needFrontStop: Boolean,
        textKey: String,
        suggestion: String,
        detail: String,
    ) {
        state = AngleState(
            depth = depth,
            bookHeight = bookHeight,
            angleDegrees = angleDegrees,
            tipping = tipping,
            needFrontStop = needFrontStop,
            issue = issue,
            textKey = textKey,
            suggestion = suggestion,
            detail = detail,
        )
    }
}
