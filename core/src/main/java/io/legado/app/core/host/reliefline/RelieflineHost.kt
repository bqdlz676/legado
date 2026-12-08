package io.legado.app.core.host.reliefline

/**
 * 刻线压印判定宿主（纯 JVM，无 IO、无系统时钟、无协程、无随机）。
 *
 * 判定口径（按优先级自上而下，先命中先返回）：
 * - 纸厚小于等于 0：参数非法，进 Failed 态，不臆造截面。
 * - 线宽为负：参数非法，进 Failed 态。
 * - 压深为负：参数非法，进 Failed 态。
 * - 线宽为 0：无线可压，进 Empty 态。
 * - 压深为 0：未压出凹槽，进 Degraded 态。
 * - 压深超过纸厚三分之二：判压穿，进 Degraded 态。
 * - 其余为正常就绪态，文案键与建议均为空串。
 */
class RelieflineHost {

    private val recorder = RelieflineStatsRecorder()

    private var initialized = false
    private var last: LineState = LineState(0, 0, 0, 0L, false, 0, LineKind.None, "", "", "")
    private var lastMark: LineMark = LineMark.OK

    /** 投递一个判定事件，返回刻线只读快照。 */
    fun accept(event: LineEvent): LineState = when (event) {
        is LineEvent.Gauge -> gauge(event.lineWidth, event.pressDepth, event.paperThickness, event.nowMs)
        is LineEvent.Reset -> onReset()
    }

    /** 检查一条刻线，返回凹槽截面、压穿标记与建议深。 */
    fun gauge(lineWidth: Int, pressDepth: Int, paperThickness: Int, nowMs: Long): LineState {
        recorder.recordGauge(nowMs)
        if (paperThickness <= MIN_PAPER) {
            return fail(lineWidth, pressDepth, paperThickness, "paper thickness invalid")
        }
        if (lineWidth < MIN_VALUE) {
            return fail(lineWidth, pressDepth, paperThickness, "line width invalid")
        }
        if (pressDepth < MIN_VALUE) {
            return fail(lineWidth, pressDepth, paperThickness, "press depth invalid")
        }
        val suggestedDepth = paperThickness * SUGGEST_NUM / SUGGEST_DEN
        val pierce = pressDepth * PIERCE_NUM > paperThickness * PIERCE_DEN
        val grooveArea = lineWidth.toLong() * pressDepth.toLong()
        if (lineWidth == ZERO) {
            recorder.recordNoLine()
            initialized = true
            lastMark = LineMark.NO_LINE
            last = LineState(
                lineWidth = lineWidth,
                pressDepth = pressDepth,
                paperThickness = paperThickness,
                grooveArea = grooveArea,
                pierce = pierce,
                suggestedDepth = suggestedDepth,
                kind = LineKind.NoLine,
                copyKey = KEY_NO_LINE,
                suggestion = SUGGEST_NO_LINE,
                reason = "line width zero",
            )
            return last
        }
        if (pressDepth == ZERO) {
            recorder.recordNoPress()
            initialized = true
            lastMark = LineMark.NO_PRESS
            last = LineState(
                lineWidth = lineWidth,
                pressDepth = pressDepth,
                paperThickness = paperThickness,
                grooveArea = grooveArea,
                pierce = pierce,
                suggestedDepth = suggestedDepth,
                kind = LineKind.NoPress,
                copyKey = KEY_NO_PRESS,
                suggestion = SUGGEST_NO_PRESS,
                reason = "press depth zero",
            )
            return last
        }
        if (pierce) {
            recorder.recordPierce()
            initialized = true
            lastMark = LineMark.PIERCE
            last = LineState(
                lineWidth = lineWidth,
                pressDepth = pressDepth,
                paperThickness = paperThickness,
                grooveArea = grooveArea,
                pierce = pierce,
                suggestedDepth = suggestedDepth,
                kind = LineKind.Pierce,
                copyKey = KEY_PIERCE,
                suggestion = SUGGEST_PIERCE,
                reason = "press depth pierces paper",
            )
            return last
        }
        initialized = true
        lastMark = LineMark.OK
        last = LineState(
            lineWidth = lineWidth,
            pressDepth = pressDepth,
            paperThickness = paperThickness,
            grooveArea = grooveArea,
            pierce = pierce,
            suggestedDepth = suggestedDepth,
            kind = LineKind.None,
            copyKey = "",
            suggestion = "",
            reason = "",
        )
        return last
    }

    /** 当前刻线只读快照。 */
    fun state(): LineState = last

    /** 当前宿主显式状态。 */
    fun stage(): LineStage = when {
        !initialized -> LineStage.Empty
        lastMark == LineMark.NO_LINE -> LineStage.Empty
        lastMark == LineMark.INVALID -> LineStage.Failed
        lastMark == LineMark.NO_PRESS -> LineStage.Degraded
        lastMark == LineMark.PIERCE -> LineStage.Degraded
        else -> LineStage.Ready
    }

    /** 当前累计统计只读快照。 */
    fun stats(): RelieflineStats = recorder.snapshot()

    private fun fail(lineWidth: Int, pressDepth: Int, paperThickness: Int, reason: String): LineState {
        recorder.recordInvalid()
        initialized = true
        lastMark = LineMark.INVALID
        last = LineState(
            lineWidth = lineWidth,
            pressDepth = pressDepth,
            paperThickness = paperThickness,
            grooveArea = 0L,
            pierce = false,
            suggestedDepth = 0,
            kind = LineKind.Invalid,
            copyKey = "",
            suggestion = "",
            reason = reason,
        )
        return last
    }

    private fun onReset(): LineState {
        initialized = false
        lastMark = LineMark.OK
        last = LineState(0, 0, 0, 0L, false, 0, LineKind.None, "", "", "")
        return last
    }

    private companion object {
        const val MIN_VALUE: Int = 0
        const val MIN_PAPER: Int = 0
        const val ZERO: Int = 0
        const val SUGGEST_NUM: Int = 2
        const val SUGGEST_DEN: Int = 3
        const val PIERCE_NUM: Int = 3
        const val PIERCE_DEN: Int = 2
        const val KEY_NO_LINE: String = "relief.line.noline"
        const val KEY_NO_PRESS: String = "relief.line.nopress"
        const val KEY_PIERCE: String = "relief.line.pierce"
        const val SUGGEST_NO_LINE: String = "补描轮廓细线后再压凹"
        const val SUGGEST_NO_PRESS: String = "加深压深至建议值后再压印"
        const val SUGGEST_PIERCE: String = "减轻压深，不超过纸厚三分之二"
    }
}
