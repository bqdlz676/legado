package io.legado.app.core.host.reliefblank

/**
 * 空态判定宿主（纯 JVM，无 IO、无系统时钟、无协程、无随机）。
 *
 * 判定口径（按优先级自上而下，先命中先返回）：
 * - 线宽或点径为负：参数非法，进 Failed 态，不臆造空态文案。
 * - 压深为负：压深非法，进 Failed 态，出非法文案键与建议。
 * - 线宽为 0：无线可压，进 Empty 态。
 * - 点径为 0：无点可排，进 Empty 态。
 * - 其余为正常就绪态，文案键与建议均为空串。
 */
class ReliefblankHost {

    private val recorder = ReliefblankStatsRecorder()

    private var initialized = false
    private var last: BlankState = BlankState(0, 0, 0, BlankKind.None, "", "", "")
    private var lastMark: BlankMark = BlankMark.OK

    /** 投递一个判定事件，返回空态只读快照。 */
    fun accept(event: BlankEvent): BlankState = when (event) {
        is BlankEvent.Inspect -> inspect(event.lineWidth, event.pressDepth, event.dotDiameter, event.nowMs)
        is BlankEvent.Reset -> onReset()
    }

    /** 检查一组压印要素，返回命中的空态文案键与建议。 */
    fun inspect(lineWidth: Int, pressDepth: Int, dotDiameter: Int, nowMs: Long): BlankState {
        recorder.recordInspect(nowMs)
        if (lineWidth < MIN_VALUE || dotDiameter < MIN_VALUE) {
            return fail(lineWidth, pressDepth, dotDiameter, "parameter invalid")
        }
        if (pressDepth < MIN_VALUE) {
            recorder.recordDepthInvalid()
            initialized = true
            lastMark = BlankMark.DEPTH_INVALID
            last = BlankState(
                lineWidth = lineWidth,
                pressDepth = pressDepth,
                dotDiameter = dotDiameter,
                kind = BlankKind.DepthInvalid,
                copyKey = KEY_DEPTH,
                suggestion = SUGGEST_DEPTH,
                reason = "press depth invalid",
            )
            return last
        }
        if (lineWidth == ZERO) {
            recorder.recordLineZero()
            initialized = true
            lastMark = BlankMark.LINE_ZERO
            last = BlankState(
                lineWidth = lineWidth,
                pressDepth = pressDepth,
                dotDiameter = dotDiameter,
                kind = BlankKind.LineZero,
                copyKey = KEY_LINE,
                suggestion = SUGGEST_LINE,
                reason = "line width zero",
            )
            return last
        }
        if (dotDiameter == ZERO) {
            recorder.recordDotZero()
            initialized = true
            lastMark = BlankMark.DOT_ZERO
            last = BlankState(
                lineWidth = lineWidth,
                pressDepth = pressDepth,
                dotDiameter = dotDiameter,
                kind = BlankKind.DotZero,
                copyKey = KEY_DOT,
                suggestion = SUGGEST_DOT,
                reason = "dot diameter zero",
            )
            return last
        }
        initialized = true
        lastMark = BlankMark.OK
        last = BlankState(
            lineWidth = lineWidth,
            pressDepth = pressDepth,
            dotDiameter = dotDiameter,
            kind = BlankKind.None,
            copyKey = "",
            suggestion = "",
            reason = "",
        )
        return last
    }

    /** 当前空态只读快照。 */
    fun state(): BlankState = last

    /** 当前宿主显式状态。 */
    fun stage(): BlankStage = when {
        !initialized -> BlankStage.Empty
        lastMark == BlankMark.DEPTH_INVALID -> BlankStage.Failed
        lastMark == BlankMark.INVALID -> BlankStage.Failed
        lastMark == BlankMark.LINE_ZERO -> BlankStage.Empty
        lastMark == BlankMark.DOT_ZERO -> BlankStage.Empty
        else -> BlankStage.Ready
    }

    /** 当前累计统计只读快照。 */
    fun stats(): ReliefblankStats = recorder.snapshot()

    private fun fail(lineWidth: Int, pressDepth: Int, dotDiameter: Int, reason: String): BlankState {
        recorder.recordInvalid()
        initialized = true
        lastMark = BlankMark.INVALID
        last = BlankState(
            lineWidth = lineWidth,
            pressDepth = pressDepth,
            dotDiameter = dotDiameter,
            kind = BlankKind.Invalid,
            copyKey = "",
            suggestion = "",
            reason = reason,
        )
        return last
    }

    private fun onReset(): BlankState {
        initialized = false
        lastMark = BlankMark.OK
        last = BlankState(0, 0, 0, BlankKind.None, "", "", "")
        return last
    }

    private companion object {
        const val MIN_VALUE: Int = 0
        const val ZERO: Int = 0
        const val KEY_LINE: String = "relief.blank.linezero"
        const val KEY_DEPTH: String = "relief.blank.depthinvalid"
        const val KEY_DOT: String = "relief.blank.dotzero"
        const val SUGGEST_LINE: String = "补描轮廓线后再压印"
        const val SUGGEST_DEPTH: String = "压深须取非负整数"
        const val SUGGEST_DOT: String = "补定点径后再排点阵"
    }
}
