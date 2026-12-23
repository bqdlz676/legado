package io.legado.app.core.host.ringblank2

/**
 * 同心环压印 · 空态文案状态机迁移器（纯 JVM，可单测）。
 *
 * 迁移要点（主题：环数为 0 / 外径非法 / 线宽为 0 三种空态 → 文案键 + 建议）：
 * - 排查顺序：先越界非法（负数）落 Failed；再环数为 0；再外径为 0；再线宽为 0；齐备落 Ready；
 * - 每种空态绑定稳定文案键与一句处置建议；四态：Ready / Degraded / Empty / Failed；Reset 清空结果。
 */
class BlankHost {

    /** 当前空态快照（不可变，外部只读）。 */
    var state: BlankSnapshot = BlankSnapshot(0, 0, 0, "", "", BlankCause.NONE)
        private set

    /** 宿主显式状态。 */
    var stage: BlankStage = BlankStage.Empty
        private set

    /** Failed 携带的原因；常规态为空字符串哨兵，不做 null 兜底。 */
    var reason: String = ""
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: BlankMark = BlankMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: BlankStats = BlankStats.Empty
        private set

    /** 事件入口。 */
    fun dispatch(event: BlankEvent): BlankSnapshot {
        stats = stats.copy(eventTotal = stats.eventTotal + 1, lastMs = stampOf(event))
        when (event) {
            is BlankEvent.Survey -> onSurvey(event.rings, event.outerDiameter, event.lineWidth, event.nowMs)
            is BlankEvent.Invalid -> onInvalid(event.reason, event.nowMs)
            BlankEvent.Reset -> onReset()
        }
        return state
    }

    private fun stampOf(event: BlankEvent): Long = when (event) {
        is BlankEvent.Survey -> event.nowMs
        is BlankEvent.Invalid -> event.nowMs
        BlankEvent.Reset -> 0L
    }

    private fun onSurvey(rings: Int, outerDiameter: Int, lineWidth: Int, nowMs: Long) {
        if (rings < 0 || outerDiameter < 0 || lineWidth < 0) {
            stage = BlankStage.Failed
            reason = "rings / outerDiameter / lineWidth 不可为负"
            lastMark = BlankMark.INVALID
            publish(rings, outerDiameter, lineWidth, "ring.blank.invalid", "参数须为非负整数后再落版", BlankCause.INVALID)
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
            return
        }
        when {
            rings == 0 -> {
                stage = BlankStage.Empty
                reason = ""
                lastMark = BlankMark.RINGS_ZERO
                publish(rings, outerDiameter, lineWidth, "ring.blank.rings.zero", "请先设定同心环的环数", BlankCause.RINGS_ZERO)
                stats = stats.copy(blankCount = stats.blankCount + 1)
            }
            outerDiameter == 0 -> {
                stage = BlankStage.Empty
                reason = ""
                lastMark = BlankMark.DIAMETER_ILLEGAL
                publish(rings, outerDiameter, lineWidth, "ring.blank.diameter.illegal", "外径须为正整数后再压印", BlankCause.DIAMETER_ILLEGAL)
                stats = stats.copy(blankCount = stats.blankCount + 1)
            }
            lineWidth == 0 -> {
                stage = BlankStage.Empty
                reason = ""
                lastMark = BlankMark.LINE_ZERO
                publish(rings, outerDiameter, lineWidth, "ring.blank.line.zero", "线宽不可为零，请先描线", BlankCause.LINE_ZERO)
                stats = stats.copy(blankCount = stats.blankCount + 1)
            }
            else -> {
                stage = BlankStage.Ready
                reason = ""
                lastMark = BlankMark.PLAIN
                publish(rings, outerDiameter, lineWidth, "ring.blank.ready", "压印参数齐备，可落版", BlankCause.NONE)
                stats = stats.copy(readyCount = stats.readyCount + 1)
            }
        }
        stats = stats.copy(surveyCount = stats.surveyCount + 1)
    }

    private fun onInvalid(reason: String, nowMs: Long) {
        stage = BlankStage.Failed
        this.reason = reason
        lastMark = BlankMark.INVALID
        publish(0, 0, 0, "ring.blank.invalid", "参数须为非负整数后再落版", BlankCause.INVALID)
        stats = stats.copy(invalidCount = stats.invalidCount + 1)
    }

    private fun onReset() {
        stage = BlankStage.Empty
        reason = ""
        lastMark = BlankMark.PLAIN
        publish(0, 0, 0, "ring.blank.reset", "已复位，等待重新排查", BlankCause.NONE)
    }

    private fun publish(
        rings: Int,
        outerDiameter: Int,
        lineWidth: Int,
        textKey: String,
        suggestion: String,
        cause: BlankCause,
    ) {
        state = BlankSnapshot(
            rings = rings,
            outerDiameter = outerDiameter,
            lineWidth = lineWidth,
            textKey = textKey,
            suggestion = suggestion,
            cause = cause,
        )
    }
}
