package io.legado.app.core.host.bracketslide

/**
 * 书档托架 · 滑轨宿主（纯 JVM，可单测）。
 *
 * 收口要点（对应派单主题：滑动位置与阻尼 0–1000 → 位移量、是否卡顿、剩余行程）：
 * - 先拦非法：位置越界、阻尼越界分别落已知问题态；
 * - 位移量按 (1000 - 阻尼) 的千分比折算，位移 <1 判卡顿；剩余行程由总行程减位置；
 * - 全整数运算，常量 1000 非零可直接除；时间戳由事件入参带入，不读系统时钟；
 * - 未识别分类落 [SlideStage.Failed]，已知分类附非空明细时降为 [SlideStage.Degraded]。
 */
class SlideHost {

    private companion object {
        /** 总行程（行程单位），位置与剩余行程的量程上界。 */
        const val STROKE = 1000

        /** 阻尼量程上界（千分比），位移折算分母。 */
        const val DAMPING_MAX = 1000

        const val KEY_POSITION_ILLEGAL = "bracket.slide.position_illegal"
        const val KEY_DAMPING_ILLEGAL = "bracket.slide.damping_illegal"
        const val KEY_OK_SMOOTH = "bracket.slide.ok_smooth"
        const val KEY_OK_STUCK = "bracket.slide.ok_stuck"
        const val KEY_UNKNOWN = "bracket.slide.unknown"

        const val SUGGEST_POSITION_ILLEGAL = "滑动位置超出 0 到 1000 行程，请回到有效区间"
        const val SUGGEST_DAMPING_ILLEGAL = "阻尼需在 0 到 1000 千分比之间，非法值已被拦截"
        const val SUGGEST_SMOOTH = "滑动顺畅，剩余行程可继续推送"
        const val SUGGEST_STUCK = "位移不足一格，阻尼偏大或滑道卡顿，请检查滑轨"
        const val SUGGEST_UNKNOWN = "滑动原因未识别，请检查托架滑轨配置后重试"
    }

    /** 当前滑轨快照（不可变，外部只读）；初始为零哨兵，不做 null 兜底。 */
    var state: SlideState = SlideState(
        position = 0,
        damping = 0,
        displacement = 0,
        stuck = false,
        remaining = 0,
        issue = SlideIssue.UNKNOWN,
        textKey = "",
        suggestion = "",
        detail = "",
    )
        private set

    /** 宿主显式状态。 */
    var stage: SlideStage = SlideStage.Ready
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: SlideVerdict = SlideVerdict.PLAIN
        private set

    /** 最近一次事件带入的时间戳；0 表示尚未收到事件，宿主不自行取钟。 */
    var lastEventMs: Long = 0L
        private set

    /** 只读累计统计，不参与状态判定。 */
    var stats: SlideStats = SlideStats.Empty
        private set

    /** 事件入口：每收到一条事件先计入总量，再分派到对应处置分支。 */
    fun dispatch(event: SlideEvent): SlideState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        when (event) {
            is SlideEvent.Slide -> onSlide(event.position, event.damping, event.nowMs)
            is SlideEvent.Resolve -> onResolve(event.issue, event.detail, event.nowMs)
            SlideEvent.Reset -> onReset()
        }
        return state
    }

    /** 滑动分支：先拦越界，再折算位移与剩余行程。 */
    private fun onSlide(position: Int, damping: Int, nowMs: Long) {
        lastEventMs = nowMs
        when {
            position < 0 || position > STROKE -> onPositionIllegal(position)
            damping < 0 || damping > DAMPING_MAX -> onDampingIllegal(damping)
            else -> onTravel(position, damping)
        }
    }

    /** 位置越界：出拦截建议，非法原值转明细携带。 */
    private fun onPositionIllegal(position: Int) {
        stage = SlideStage.Empty
        lastMark = SlideVerdict.INVALID
        publish(
            issue = SlideIssue.POSITION_ILLEGAL,
            position = position,
            damping = 0,
            displacement = 0,
            stuck = false,
            remaining = 0,
            textKey = KEY_POSITION_ILLEGAL,
            suggestion = SUGGEST_POSITION_ILLEGAL,
            detail = position.toString(),
        )
        stats = stats.copy(
            issueCount = stats.issueCount + 1,
            lastTextKey = KEY_POSITION_ILLEGAL,
        )
    }

    /** 阻尼越界：出拦截建议，非法原值转明细携带。 */
    private fun onDampingIllegal(damping: Int) {
        stage = SlideStage.Empty
        lastMark = SlideVerdict.INVALID
        publish(
            issue = SlideIssue.DAMPING_ILLEGAL,
            position = 0,
            damping = damping,
            displacement = 0,
            stuck = false,
            remaining = 0,
            textKey = KEY_DAMPING_ILLEGAL,
            suggestion = SUGGEST_DAMPING_ILLEGAL,
            detail = damping.toString(),
        )
        stats = stats.copy(
            issueCount = stats.issueCount + 1,
            lastTextKey = KEY_DAMPING_ILLEGAL,
        )
    }

    /** 合法滑行：位移按有效阻尼折算，位移 <1 判卡顿，剩余行程 = 总行程 - 位置。 */
    private fun onTravel(position: Int, damping: Int) {
        val displacement = position * (DAMPING_MAX - damping) / DAMPING_MAX
        val stuck = displacement < 1
        val remaining = STROKE - position
        val textKey = if (stuck) KEY_OK_STUCK else KEY_OK_SMOOTH
        val suggestion = if (stuck) SUGGEST_STUCK else SUGGEST_SMOOTH
        stage = SlideStage.Ready
        lastMark = if (stuck) SlideVerdict.STUCK else SlideVerdict.PLAIN
        publish(
            issue = SlideIssue.UNKNOWN,
            position = position,
            damping = damping,
            displacement = displacement,
            stuck = stuck,
            remaining = remaining,
            textKey = textKey,
            suggestion = suggestion,
            detail = "",
        )
        stats = stats.copy(
            slideCount = stats.slideCount + 1,
            stuckCount = stats.stuckCount + if (stuck) 1 else 0,
            lastDisplacement = displacement,
            lastRemaining = remaining,
            lastTextKey = textKey,
        )
    }

    /** 通用解析：未识别分类落 Failed；已知分类按明细是否为空区分 Empty / Degraded。 */
    private fun onResolve(issue: SlideIssue, detail: String, nowMs: Long) {
        lastEventMs = nowMs
        if (issue == SlideIssue.UNKNOWN) {
            stage = SlideStage.Failed
            lastMark = SlideVerdict.INVALID
            publish(issue, 0, 0, 0, false, 0, KEY_UNKNOWN, SUGGEST_UNKNOWN, detail)
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
            return
        }
        val degraded = detail.isNotEmpty()
        stage = if (degraded) SlideStage.Degraded else SlideStage.Empty
        lastMark = if (degraded) SlideVerdict.DEGRADED else SlideVerdict.PLAIN
        val key = keyFor(issue)
        publish(issue, 0, 0, 0, false, 0, key, suggestionFor(issue), detail)
        stats = stats.copy(
            issueCount = stats.issueCount + 1,
            lastTextKey = key,
        )
    }

    private fun onReset() {
        stage = SlideStage.Ready
        lastMark = SlideVerdict.PLAIN
        publish(SlideIssue.UNKNOWN, 0, 0, 0, false, 0, "", "", "")
    }

    private fun keyFor(issue: SlideIssue): String = when (issue) {
        SlideIssue.POSITION_ILLEGAL -> KEY_POSITION_ILLEGAL
        SlideIssue.DAMPING_ILLEGAL -> KEY_DAMPING_ILLEGAL
        SlideIssue.UNKNOWN -> KEY_UNKNOWN
    }

    private fun suggestionFor(issue: SlideIssue): String = when (issue) {
        SlideIssue.POSITION_ILLEGAL -> SUGGEST_POSITION_ILLEGAL
        SlideIssue.DAMPING_ILLEGAL -> SUGGEST_DAMPING_ILLEGAL
        SlideIssue.UNKNOWN -> SUGGEST_UNKNOWN
    }

    private fun publish(
        issue: SlideIssue,
        position: Int,
        damping: Int,
        displacement: Int,
        stuck: Boolean,
        remaining: Int,
        textKey: String,
        suggestion: String,
        detail: String,
    ) {
        state = SlideState(
            position = position,
            damping = damping,
            displacement = displacement,
            stuck = stuck,
            remaining = remaining,
            issue = issue,
            textKey = textKey,
            suggestion = suggestion,
            detail = detail,
        )
    }
}
