package io.legado.app.core.host.brightblank

/**
 * 亮度空态识别状态机（纯 JVM，无渲染、无系统时钟）。
 *
 * 判定优先级：
 * 1. `nowMs < 0` → Failed，探测不采纳。
 * 2. 参数非法（`paramsValid = false`）→ ParamsInvalid，建议默认参数。
 * 3. 环境光未知（`ambientKnown = false`）→ AmbientUnknown，建议默认环境亮度。
 * 4. 时刻缺失（`scheduleKnown = false`）→ ScheduleMissing，建议默认日程。
 * 5. 其余 → None，非空态，Ready。
 * 两个及以上信号同时缺失视为矛盾，计 Degraded，仍按优先级首项给建议。
 */
class BrightblankHost {

    private companion object {
        const val DEFAULT_AMBIENT = 50
        const val DEFAULT_FLOOR_BOOST = 6
        const val DEFAULT_KNEE = 20
        const val DEFAULT_SUNRISE = 360
        const val DEFAULT_SUNSET = 1140
    }

    private var state: BlankState = baseline()
    private var stage: BrightblankStage = BrightblankStage.Empty
    private var stats: BrightblankStats = BrightblankStats.Empty
    private var lastMark: BrightblankMark = BrightblankMark.Ok

    /** 投递一个空态事件，返回识别结果。 */
    fun accept(event: BrightblankEvent): BlankState {
        stats = stats.copy(events = stats.events + 1)
        return when (event) {
            is BrightblankEvent.Probe -> onProbe(event.probe)
            is BrightblankEvent.Reset -> onReset()
        }
    }

    /** 当前识别结果只读快照。 */
    fun snapshot(): BlankState = state

    /** 当前宿主四态。 */
    fun stage(): BrightblankStage = stage

    /** 当前累计统计只读快照。 */
    fun stats(): BrightblankStats = stats

    /** 最近一次事件的处置标记。 */
    fun lastMark(): BrightblankMark = lastMark

    private fun onProbe(probe: BlankProbe): BlankState {
        if (probe.nowMs < 0L) {
            stats = stats.copy(invalid = stats.invalid + 1)
            state = baseline()
            stage = BrightblankStage.Failed
            lastMark = BrightblankMark.Invalid
            return state
        }
        val missing = listOf(!probe.paramsValid, !probe.ambientKnown, !probe.scheduleKnown)
            .count { it }
        val contradictory = missing >= 2

        val kind: BlankKind
        val copyKey: String
        when {
            !probe.paramsValid -> {
                kind = BlankKind.ParamsInvalid
                copyKey = BlankCopyKeys.ParamsInvalid
                stats = stats.copy(paramsInvalid = stats.paramsInvalid + 1)
            }
            !probe.ambientKnown -> {
                kind = BlankKind.AmbientUnknown
                copyKey = BlankCopyKeys.AmbientUnknown
                stats = stats.copy(ambientUnknown = stats.ambientUnknown + 1)
            }
            !probe.scheduleKnown -> {
                kind = BlankKind.ScheduleMissing
                copyKey = BlankCopyKeys.ScheduleMissing
                stats = stats.copy(scheduleMissing = stats.scheduleMissing + 1)
            }
            else -> {
                state = BlankState(
                    kind = BlankKind.None,
                    copyKey = "",
                    suggestedAmbient = 0,
                    suggestedFloorBoost = 0,
                    suggestedKnee = 0,
                    suggestedSunrise = 0,
                    suggestedSunset = 0,
                    blank = false,
                )
                stage = BrightblankStage.Ready
                lastMark = BrightblankMark.Ok
                return state
            }
        }

        state = BlankState(
            kind = kind,
            copyKey = copyKey,
            suggestedAmbient = DEFAULT_AMBIENT,
            suggestedFloorBoost = DEFAULT_FLOOR_BOOST,
            suggestedKnee = DEFAULT_KNEE,
            suggestedSunrise = DEFAULT_SUNRISE,
            suggestedSunset = DEFAULT_SUNSET,
            blank = true,
        )
        stage = BrightblankStage.Empty
        if (contradictory) {
            stats = stats.copy(degraded = stats.degraded + 1)
            lastMark = BrightblankMark.Degraded
        } else {
            lastMark = BrightblankMark.EmptySource
        }
        return state
    }

    private fun onReset(): BlankState {
        state = baseline()
        stage = BrightblankStage.Empty
        lastMark = BrightblankMark.Ok
        return state
    }

    private fun baseline(): BlankState = BlankState(
        kind = BlankKind.None,
        copyKey = "",
        suggestedAmbient = 0,
        suggestedFloorBoost = 0,
        suggestedKnee = 0,
        suggestedSunrise = 0,
        suggestedSunset = 0,
        blank = false,
    )
}
