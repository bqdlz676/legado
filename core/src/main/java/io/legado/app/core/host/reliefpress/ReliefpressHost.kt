package io.legado.app.core.host.reliefpress

/**
 * 压力压印判定宿主（纯 JVM，无 IO、无系统时钟、无协程、无随机）。
 *
 * 判定口径（按优先级自上而下，先命中先返回）：
 * - 压力越出 0–1000：参数非法，进 Failed 态。
 * - 纸性不在 0–2：参数非法，进 Failed 态。
 * - 压力为 0：未施压，进 Empty 态。
 * - 压力超过 880：判过压，进 Degraded 态。
 * - 其余为正常就绪态，文案键与建议均为空串。
 */
class ReliefpressHost {

    private val recorder = ReliefpressStatsRecorder()

    private var initialized = false
    private var last: PressState = PressState(0, 0, 0, false, 0, PressKind.None, "", "", "")
    private var lastMark: PressMark = PressMark.OK

    /** 投递一个判定事件，返回压力只读快照。 */
    fun accept(event: PressEvent): PressState = when (event) {
        is PressEvent.Gauge -> gauge(event.pressure, event.paperKind, event.nowMs)
        is PressEvent.Reset -> onReset()
    }

    /** 检查一次施压，返回成型度、过压标记与建议压力。 */
    fun gauge(pressure: Int, paperKind: Int, nowMs: Long): PressState {
        recorder.recordGauge(nowMs)
        if (pressure < MIN_PRESSURE || pressure > MAX_PRESSURE) {
            return fail(pressure, paperKind, "pressure out of range")
        }
        if (paperKind < KIND_SOFT || paperKind > KIND_HARD) {
            return fail(pressure, paperKind, "paper kind invalid")
        }
        val formability = clamp(formabilityOf(pressure, paperKind))
        val overPressure = pressure > OVER_LIMIT
        val suggestedPressure = clamp(suggestedOf(paperKind))
        if (pressure == ZERO) {
            recorder.recordNoPressure()
            initialized = true
            lastMark = PressMark.NO_PRESSURE
            last = PressState(
                pressure = pressure,
                paperKind = paperKind,
                formability = formability,
                overPressure = overPressure,
                suggestedPressure = suggestedPressure,
                kind = PressKind.NoPressure,
                copyKey = KEY_NO_PRESSURE,
                suggestion = SUGGEST_NO_PRESSURE,
                reason = "pressure zero",
            )
            return last
        }
        if (overPressure) {
            recorder.recordOver()
            initialized = true
            lastMark = PressMark.OVER
            last = PressState(
                pressure = pressure,
                paperKind = paperKind,
                formability = formability,
                overPressure = overPressure,
                suggestedPressure = suggestedPressure,
                kind = PressKind.Over,
                copyKey = KEY_OVER,
                suggestion = SUGGEST_OVER,
                reason = "pressure exceeds safe limit",
            )
            return last
        }
        initialized = true
        lastMark = PressMark.OK
        last = PressState(
            pressure = pressure,
            paperKind = paperKind,
            formability = formability,
            overPressure = overPressure,
            suggestedPressure = suggestedPressure,
            kind = PressKind.None,
            copyKey = "",
            suggestion = "",
            reason = "",
        )
        return last
    }

    /** 当前压力只读快照。 */
    fun state(): PressState = last

    /** 当前宿主显式状态。 */
    fun stage(): PressStage = when {
        !initialized -> PressStage.Empty
        lastMark == PressMark.NO_PRESSURE -> PressStage.Empty
        lastMark == PressMark.INVALID -> PressStage.Failed
        lastMark == PressMark.OVER -> PressStage.Degraded
        else -> PressStage.Ready
    }

    /** 当前累计统计只读快照。 */
    fun stats(): ReliefpressStats = recorder.snapshot()

    private fun formabilityOf(pressure: Int, paperKind: Int): Int = when (paperKind) {
        KIND_SOFT -> pressure * SOFT_NUM / SOFT_DEN
        KIND_HARD -> pressure * HARD_NUM / HARD_DEN
        else -> pressure
    }

    private fun suggestedOf(paperKind: Int): Int = when (paperKind) {
        KIND_SOFT -> TARGET * SUG_SOFT_NUM / SUG_SOFT_DEN
        KIND_HARD -> TARGET * SUG_HARD_NUM / SUG_HARD_DEN
        else -> TARGET
    }

    private fun clamp(value: Int): Int = when {
        value < MIN_PRESSURE -> MIN_PRESSURE
        value > MAX_PRESSURE -> MAX_PRESSURE
        else -> value
    }

    private fun fail(pressure: Int, paperKind: Int, reason: String): PressState {
        recorder.recordInvalid()
        initialized = true
        lastMark = PressMark.INVALID
        last = PressState(
            pressure = pressure,
            paperKind = paperKind,
            formability = 0,
            overPressure = false,
            suggestedPressure = 0,
            kind = PressKind.Invalid,
            copyKey = "",
            suggestion = "",
            reason = reason,
        )
        return last
    }

    private fun onReset(): PressState {
        initialized = false
        lastMark = PressMark.OK
        last = PressState(0, 0, 0, false, 0, PressKind.None, "", "", "")
        return last
    }

    private companion object {
        const val MIN_PRESSURE: Int = 0
        const val MAX_PRESSURE: Int = 1000
        const val ZERO: Int = 0
        const val OVER_LIMIT: Int = 880
        const val TARGET: Int = 720
        const val KIND_SOFT: Int = 0
        const val KIND_HARD: Int = 2
        const val SOFT_NUM: Int = 8
        const val SOFT_DEN: Int = 10
        const val HARD_NUM: Int = 11
        const val HARD_DEN: Int = 10
        const val SUG_SOFT_NUM: Int = 10
        const val SUG_SOFT_DEN: Int = 8
        const val SUG_HARD_NUM: Int = 10
        const val SUG_HARD_DEN: Int = 11
        const val KEY_NO_PRESSURE: String = "relief.press.nopressure"
        const val KEY_OVER: String = "relief.press.over"
        const val SUGGEST_NO_PRESSURE: String = "按纸性逐步加压至建议区间"
        const val SUGGEST_OVER: String = "回落压力至建议值，避免压溃纸纤维"
    }
}
