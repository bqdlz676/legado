package io.legado.app.core.host.scribblecolor

/**
 * 笔色纸色判定宿主（纯 JVM，无渲染、无 IO、无系统时钟、无协程）。
 *
 * 口径：
 * - 亮度近似：luma = (30R + 59G + 11B) / 255，量程 0–1000，整数除法向下取整。
 * - 色调：luma ≥ 600 偏亮；≤ 400 偏暗；其余为中性过渡带。
 * - 对比：笔纸亮度差；低于 [OUTLINE_THRESHOLD] 判定对比不足，需描边。
 * - 描边色：随纸色取反相——亮纸取深描边，暗纸取白描边，中性纸取中灰描边。
 *
 * 状态口径：
 * - nowMs 为负，或笔 / 纸 alpha 为 0：进 Failed，报告归零位。
 * - 对比不足：进 Degraded。
 * - 其余进 Ready。
 */
class ScribblecolorHost {

    private val recorder = ScribblecolorStatsRecorder()
    private var initialized = false
    private var last: ColorOutcome = emptyOutcome()

    /** 投递一个颜色判定事件，返回迁移回执。 */
    fun accept(event: ColorEvent): ColorOutcome = when (event) {
        is ColorEvent.Inspect -> inspect(event.penArgb, event.paperArgb, event.nowMs)
        is ColorEvent.Reset -> onReset()
    }

    /**
     * 按笔色与纸色做一次配色判定；非法输入返回 INVALID 回执，报告归零。
     */
    fun inspect(penArgb: Int, paperArgb: Int, nowMs: Long): ColorOutcome {
        recorder.recordInspect()
        val invalidReason = validate(penArgb, paperArgb, nowMs)
        if (invalidReason.isNotEmpty()) {
            recorder.recordInvalid()
            initialized = true
            last = ColorOutcome(emptyReport(nowMs), ColorMark.INVALID, invalidReason)
            return last
        }
        val penLuma = luma(penArgb)
        val paperLuma = luma(paperArgb)
        val contrast = abs(penLuma - paperLuma)
        val penTone = tone(penLuma)
        val paperTone = tone(paperLuma)
        val needsOutline = contrast < OUTLINE_THRESHOLD
        val outline = outlineColor(paperTone)
        when {
            needsOutline -> recorder.recordDegraded()
            else -> recorder.recordReady()
        }
        if (needsOutline) recorder.recordOutlineNeeded()
        when (penTone) {
            Tone.LIGHT -> recorder.recordPenLight()
            Tone.DARK -> recorder.recordPenDark()
            Tone.NEUTRAL -> Unit
        }
        val report = ColorReport(
            penArgb = penArgb,
            paperArgb = paperArgb,
            penTone = penTone,
            paperTone = paperTone,
            contrastApprox = contrast,
            needsOutline = needsOutline,
            outlineArgb = outline,
            nowMs = nowMs,
        )
        initialized = true
        last = ColorOutcome(
            report = report,
            mark = if (needsOutline) ColorMark.LOW_CONTRAST else ColorMark.OK,
            reason = "",
        )
        return last
    }

    /** 当前颜色只读回执。 */
    fun state(): ColorOutcome = last

    /** 当前宿主显式状态。 */
    fun stage(): ColorStage = when {
        !initialized -> ColorStage.Empty
        last.mark == ColorMark.INVALID -> ColorStage.Failed
        last.mark == ColorMark.LOW_CONTRAST -> ColorStage.Degraded
        else -> ColorStage.Ready
    }

    /** 当前累计统计只读快照。 */
    fun stats(): ScribblecolorStats = recorder.snapshot()

    private fun validate(penArgb: Int, paperArgb: Int, nowMs: Long): String {
        if (nowMs < 0) return "nowMs negative"
        if (alphaOf(penArgb) == 0) return "pen color transparent"
        if (alphaOf(paperArgb) == 0) return "paper color transparent"
        return ""
    }

    private fun alphaOf(argb: Int): Int = (argb ushr 24) and 0xFF

    private fun luma(argb: Int): Int {
        val r = (argb ushr 16) and 0xFF
        val g = (argb ushr 8) and 0xFF
        val b = argb and 0xFF
        return (30 * r + 59 * g + 11 * b) * 10 / 255
    }

    private fun tone(luma: Int): Tone = when {
        luma >= LIGHT_MIN -> Tone.LIGHT
        luma <= DARK_MAX -> Tone.DARK
        else -> Tone.NEUTRAL
    }

    private fun outlineColor(paper: Tone): Int = when (paper) {
        Tone.LIGHT -> pack(0xFF, 0x1A, 0x1A, 0x1A)
        Tone.DARK -> pack(0xFF, 0xFF, 0xFF, 0xFF)
        Tone.NEUTRAL -> pack(0xFF, 0x33, 0x33, 0x33)
    }

    private fun pack(a: Int, r: Int, g: Int, b: Int): Int =
        (a shl 24) or (r shl 16) or (g shl 8) or b

    private fun abs(v: Int): Int = if (v < 0) -v else v

    private fun onReset(): ColorOutcome {
        initialized = false
        last = emptyOutcome()
        return last
    }

    private fun emptyReport(nowMs: Long): ColorReport = ColorReport(
        penArgb = 0,
        paperArgb = 0,
        penTone = Tone.NEUTRAL,
        paperTone = Tone.NEUTRAL,
        contrastApprox = 0,
        needsOutline = false,
        outlineArgb = 0,
        nowMs = nowMs,
    )

    private fun emptyOutcome(): ColorOutcome = ColorOutcome(
        report = emptyReport(0L),
        mark = ColorMark.OK,
        reason = "",
    )

    private companion object {

        /** 对比不足阈值：亮度差低于此值需描边（量程 0–1000）。 */
        const val OUTLINE_THRESHOLD = 240

        /** 偏亮下界：luma ≥ 此值记 LIGHT。 */
        const val LIGHT_MIN = 600

        /** 偏暗上界：luma ≤ 此值记 DARK。 */
        const val DARK_MAX = 400
    }
}
