package io.legado.app.core.host.timeblank

/**
 * 阅读时长空态宿主（纯 JVM，无 IO、无系统时钟、无协程、无随机）。
 *
 * 空态口径：
 * - 速度未知 / 字数未知 / 已读完三种类型各配固定文案键与内置建议；
 *   文案键稳定，视觉层按键取文案，本层不拼展示文案；
 * - detail 非空表示附了临时兜底提示，落 Degraded；detail 超长进 Failed；
 * - 四态：Ready（内置直出）/ Degraded（附兜底提示）/ Empty（未渲染或复位）/ Failed（上下文非法）。
 */
class TimeblankHost {

    /** 当前空态只读快照（不可变，外部只读）。 */
    var state: BlankState = BlankState(
        BlankOutcome(BlankKind.SPEED_UNKNOWN, "", "", ""),
        0L,
        "",
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: BlankStage = BlankStage.Empty
        private set

    /** Failed / Degraded 携带的原因；常规态为空串。 */
    var reason: String = ""
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: BlankMark = BlankMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: TimeblankStats = TimeblankStats.Empty
        private set

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: BlankEvent): BlankState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is BlankEvent.Render -> onRender(event.kind, event.detail, event.nowMs)
            BlankEvent.Reset -> onReset()
        }
    }

    private fun onRender(kind: BlankKind, detail: String, nowMs: Long): BlankState {
        if (detail.length > MAX_DETAIL_LENGTH) {
            stage = BlankStage.Failed
            reason = "附注超长：length=${detail.length}"
            lastMark = BlankMark.INVALID
            stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
            state = BlankState(state.outcome, nowMs, reason)
            return state
        }
        val outcome = BlankOutcome(
            kind = kind,
            copyKey = copyKeyOf(kind),
            suggestionKey = suggestionKeyOf(kind),
            suggest = suggestOf(kind),
        )
        val fallback = detail.isNotEmpty()
        stage = if (fallback) BlankStage.Degraded else BlankStage.Ready
        reason = if (fallback) "附临时兜底提示：$detail" else ""
        lastMark = if (fallback) BlankMark.FALLBACK else BlankMark.PLAIN
        stats = stats.copy(
            shownCount = stats.shownCount + 1,
            fallbackCount = stats.fallbackCount + if (fallback) 1 else 0,
        )
        state = BlankState(outcome, nowMs, reason)
        return state
    }

    /** 各类型固定文案键；键名一经发布不得改，视觉层据此取文案。 */
    private fun copyKeyOf(kind: BlankKind): String = when (kind) {
        BlankKind.SPEED_UNKNOWN -> "blank.speed.unknown"
        BlankKind.WORDS_UNKNOWN -> "blank.words.unknown"
        BlankKind.FINISHED -> "blank.book.finished"
    }

    /** 各类型建议项资源键。 */
    private fun suggestionKeyOf(kind: BlankKind): String = when (kind) {
        BlankKind.SPEED_UNKNOWN -> "suggest.speed.learn"
        BlankKind.WORDS_UNKNOWN -> "suggest.words.wait"
        BlankKind.FINISHED -> "suggest.book.new"
    }

    /** 各类型内置建议文本，供缺文案键时兜底展示。 */
    private fun suggestOf(kind: BlankKind): String = when (kind) {
        BlankKind.SPEED_UNKNOWN -> "读完本章后回填阅读速度"
        BlankKind.WORDS_UNKNOWN -> "等待目录与字数解析完成"
        BlankKind.FINISHED -> "挑选下一本开始阅读"
    }

    private fun onReset(): BlankState {
        stage = BlankStage.Empty
        reason = ""
        lastMark = BlankMark.PLAIN
        state = BlankState(
            BlankOutcome(BlankKind.SPEED_UNKNOWN, "", "", ""),
            0L,
            "",
        )
        return state
    }
}
