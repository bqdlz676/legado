package io.legado.app.core.host.scribbleblank

/**
 * 涂鸦画布空态宿主（纯 JVM，无渲染、无 IO、无系统时钟、无协程）。
 *
 * 归类口径（优先级从高到低）：
 * - 计数或尺寸为负、nowMs 为负：进 Failed，报告归零位。
 * - 无笔画且无触点：NO_STROKE。
 * - 无笔画却挂着触点：计数不自洽，进 Degraded，kind 记 NONE。
 * - 有笔画但触点为空：EMPTY_POINTS。
 * - 画布宽或高为零：ZERO_CANVAS。
 * - 其余为 NONE，进 Ready。
 */
class ScribbleblankHost {

    private val recorder = ScribbleblankStatsRecorder()
    private var initialized = false
    private var last: BlankOutcome = emptyOutcome()

    /** 投递一个空态判定事件，返回迁移回执。 */
    fun accept(event: BlankEvent): BlankOutcome = when (event) {
        is BlankEvent.Inspect -> inspect(
            event.strokeCount,
            event.pointCount,
            event.canvasW,
            event.canvasH,
            event.nowMs,
        )
        is BlankEvent.Reset -> onReset()
    }

    /**
     * 按画布现场判定空态；非法输入返回 INVALID 回执，报告归零。
     */
    fun inspect(
        strokeCount: Int,
        pointCount: Int,
        canvasW: Int,
        canvasH: Int,
        nowMs: Long,
    ): BlankOutcome {
        recorder.recordInspect()
        val invalidReason = validate(strokeCount, pointCount, canvasW, canvasH, nowMs)
        if (invalidReason.isNotEmpty()) {
            recorder.recordInvalid()
            initialized = true
            last = BlankOutcome(emptyReport(nowMs), BlankMark.INVALID, invalidReason)
            return last
        }
        val inconsistent = strokeCount == 0 && pointCount > 0
        val kind: BlankKind
        val mark: BlankMark
        val copyKey: String
        val suggestion: String
        when {
            strokeCount == 0 && pointCount == 0 -> {
                kind = BlankKind.NO_STROKE
                mark = BlankMark.NO_STROKE
                copyKey = KEY_NO_STROKE
                suggestion = SUGGEST_NO_STROKE
                recorder.recordNoStroke()
            }
            inconsistent -> {
                kind = BlankKind.NONE
                mark = BlankMark.OK
                copyKey = ""
                suggestion = ""
                recorder.recordDegraded()
            }
            strokeCount > 0 && pointCount == 0 -> {
                kind = BlankKind.EMPTY_POINTS
                mark = BlankMark.EMPTY_POINTS
                copyKey = KEY_EMPTY_POINTS
                suggestion = SUGGEST_EMPTY_POINTS
                recorder.recordEmptyPoints()
            }
            canvasW == 0 || canvasH == 0 -> {
                kind = BlankKind.ZERO_CANVAS
                mark = BlankMark.ZERO_CANVAS
                copyKey = KEY_ZERO_CANVAS
                suggestion = SUGGEST_ZERO_CANVAS
                recorder.recordZeroCanvas()
            }
            else -> {
                kind = BlankKind.NONE
                mark = BlankMark.OK
                copyKey = ""
                suggestion = ""
                recorder.recordReady()
            }
        }
        val report = BlankReport(
            strokeCount = strokeCount,
            pointCount = pointCount,
            canvasW = canvasW,
            canvasH = canvasH,
            kind = kind,
            copyKey = copyKey,
            suggestion = suggestion,
            nowMs = nowMs,
        )
        initialized = true
        last = BlankOutcome(report = report, mark = mark, reason = "")
        return last
    }

    /** 当前空态只读回执。 */
    fun state(): BlankOutcome = last

    /** 当前宿主显式状态。 */
    fun stage(): BlankStage = when {
        !initialized -> BlankStage.Empty
        last.mark == BlankMark.INVALID -> BlankStage.Failed
        last.report.kind == BlankKind.NONE && last.report.pointCount > 0 &&
            last.report.strokeCount == 0 -> BlankStage.Degraded
        last.report.kind == BlankKind.NONE -> BlankStage.Ready
        else -> BlankStage.Empty
    }

    /** 当前累计统计只读快照。 */
    fun stats(): ScribbleblankStats = recorder.snapshot()

    private fun validate(
        strokeCount: Int,
        pointCount: Int,
        canvasW: Int,
        canvasH: Int,
        nowMs: Long,
    ): String {
        if (nowMs < 0) return "nowMs negative"
        if (strokeCount < 0) return "stroke count negative"
        if (pointCount < 0) return "point count negative"
        if (canvasW < 0) return "canvas width negative"
        if (canvasH < 0) return "canvas height negative"
        return ""
    }

    private fun onReset(): BlankOutcome {
        initialized = false
        last = emptyOutcome()
        return last
    }

    private fun emptyReport(nowMs: Long): BlankReport = BlankReport(
        strokeCount = 0,
        pointCount = 0,
        canvasW = 0,
        canvasH = 0,
        kind = BlankKind.NONE,
        copyKey = "",
        suggestion = "",
        nowMs = nowMs,
    )

    private fun emptyOutcome(): BlankOutcome = BlankOutcome(
        report = emptyReport(0L),
        mark = BlankMark.OK,
        reason = "",
    )

    private companion object {

        /** 无笔画空态文案键。 */
        const val KEY_NO_STROKE = "scribble.blank.no_stroke"

        /** 触点为空空态文案键。 */
        const val KEY_EMPTY_POINTS = "scribble.blank.empty_points"

        /** 画布为零空态文案键。 */
        const val KEY_ZERO_CANVAS = "scribble.blank.zero_canvas"

        /** 无笔画建议。 */
        const val SUGGEST_NO_STROKE = "画布上还没有笔迹，按住笔刷开始书写"

        /** 触点为空建议。 */
        const val SUGGEST_EMPTY_POINTS = "笔画尚未采集到触点，缓慢落笔再试一次"

        /** 画布为零建议。 */
        const val SUGGEST_ZERO_CANVAS = "画布尺寸为零，请先选择纸张比例"
    }
}
