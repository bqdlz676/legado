package io.legado.app.core.host.dotstep

/**
 * 点距净距判定宿主（纯 JVM，无 IO、无系统时钟、无协程、无随机）。
 *
 * 判定口径（按优先级自上而下，先命中先返回）：
 * - 点距或点径为负：参数非法，进 Failed 态。
 * - 点距为 0：无间距可比，进 Empty 态。
 * - 点径为 0：未定点径，进 Degraded 态。
 * - 净距小于 1：点与点粘连，进 Degraded 态。
 * - 其余为正常就绪态，文案键与建议均为空串。
 */
class DotstepHost {

    private val recorder = DotstepStatsRecorder()

    private var initialized = false
    private var last: StepState = StepState(0, 0, 0, false, 0, StepKind.None, "", "", "")
    private var lastMark: StepMark = StepMark.OK

    /**
     * 投递一个判定事件，返回间距只读快照。
     * 事件先归入判定或复位两条支路，判定前先累计 gauges 并登记时间戳，统计与净距口径解耦，复位只清轨迹不清累计。
     */
    fun accept(event: StepEvent): StepState = when (event) {
        is StepEvent.Gauge -> gauge(event.pitch, event.diameter, event.nowMs)
        is StepEvent.Reset -> onReset()
    }

    /** 检查一组间距，返回净距、粘连标记与建议点径。 */
    fun gauge(pitch: Int, diameter: Int, nowMs: Long): StepState {
        recorder.recordGauge(nowMs)
        if (pitch < MIN_VALUE || diameter < MIN_VALUE) {
            return fail(pitch, diameter, "step parameter invalid")
        }
        if (pitch == ZERO) {
            recorder.recordEmpty()
            initialized = true
            lastMark = StepMark.EMPTY
            last = StepState(
                pitch = pitch,
                diameter = diameter,
                netGap = ZERO,
                touching = false,
                suggestedDiameter = ZERO,
                kind = StepKind.Empty,
                copyKey = KEY_EMPTY,
                suggestion = SUGGEST_EMPTY,
                reason = "pitch zero",
            )
            return last
        }
        if (diameter == ZERO) {
            recorder.recordNoDot()
            initialized = true
            lastMark = StepMark.NO_DOT
            last = StepState(
                pitch = pitch,
                diameter = diameter,
                netGap = ZERO,
                touching = false,
                suggestedDiameter = suggestDiameter(pitch),
                kind = StepKind.NoDot,
                copyKey = KEY_NO_DOT,
                suggestion = SUGGEST_NO_DOT,
                reason = "diameter zero",
            )
            return last
        }
        val netGap = pitch - diameter
        val touching = netGap < TOUCH_GAP
        val suggestedDiameter = suggestDiameter(pitch)
        if (touching) {
            recorder.recordTouched()
            initialized = true
            lastMark = StepMark.TOUCHED
            last = StepState(
                pitch = pitch,
                diameter = diameter,
                netGap = netGap,
                touching = true,
                suggestedDiameter = suggestedDiameter,
                kind = StepKind.Touched,
                copyKey = KEY_TOUCHED,
                suggestion = SUGGEST_TOUCHED,
                reason = "net gap below one",
            )
            return last
        }
        initialized = true
        lastMark = StepMark.OK
        last = StepState(
            pitch = pitch,
            diameter = diameter,
            netGap = netGap,
            touching = false,
            suggestedDiameter = suggestedDiameter,
            kind = StepKind.None,
            copyKey = "",
            suggestion = "",
            reason = "",
        )
        return last
    }

    /** 当前间距只读快照。 */
    fun state(): StepState = last

    /** 当前宿主显式状态。 */
    fun stage(): StepStage = when {
        !initialized -> StepStage.Empty
        lastMark == StepMark.EMPTY -> StepStage.Empty
        lastMark == StepMark.INVALID -> StepStage.Failed
        lastMark == StepMark.NO_DOT -> StepStage.Degraded
        lastMark == StepMark.TOUCHED -> StepStage.Degraded
        else -> StepStage.Ready
    }

    /** 当前累计统计只读快照。 */
    fun stats(): DotstepStats = recorder.snapshot()

    private fun suggestDiameter(pitch: Int): Int {
        val candidate = pitch - KEEP_GAP
        return if (candidate < ZERO) ZERO else candidate
    }

    private fun fail(pitch: Int, diameter: Int, reason: String): StepState {
        recorder.recordInvalid()
        initialized = true
        lastMark = StepMark.INVALID
        last = StepState(
            pitch = pitch,
            diameter = diameter,
            netGap = ZERO,
            touching = false,
            suggestedDiameter = ZERO,
            kind = StepKind.Invalid,
            copyKey = "",
            suggestion = "",
            reason = reason,
        )
        return last
    }

    private fun onReset(): StepState {
        initialized = false
        lastMark = StepMark.OK
        last = StepState(0, 0, 0, false, 0, StepKind.None, "", "", "")
        return last
    }

    private companion object {
        const val MIN_VALUE: Int = 0
        const val ZERO: Int = 0
        const val TOUCH_GAP: Int = 1
        const val KEEP_GAP: Int = 2
        const val KEY_EMPTY: String = "dotstep.empty.pitch"
        const val KEY_NO_DOT: String = "dotstep.nodot"
        const val KEY_TOUCHED: String = "dotstep.touch"
        const val SUGGEST_EMPTY: String = "补定点距后再排点"
        const val SUGGEST_NO_DOT: String = "补定点径后再判断间距"
        const val SUGGEST_TOUCHED: String = "缩小点径至建议值，保证点间净距不少于 1"
    }
}
