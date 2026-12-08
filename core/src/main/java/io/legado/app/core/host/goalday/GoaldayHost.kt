package io.legado.app.core.host.goalday

/**
 * 当日目标状态机（纯 JVM，无渲染、无系统时钟）。
 *
 * 口径：
 * - 字数目标为正：完成率按字数口径；字数目标为 0 但分钟目标为正：退回分钟口径。
 * - 完成率 = 读数 × 1000 / 目标，整数千分比，越上界钳到 2000 并计 Degraded。
 * - 缺口 = max(0, 目标 - 读数)；达标按所选口径读数是否达到目标。
 * - 目标全零进 Empty；任一字段为负进 Failed；Reset 回到初始空态。
 */
class GoaldayHost {

    private var input: DayInput = DayInput(0, 0, 0, 0)
    private var state: DayState = zeroState()
    private var stage: DayStage = DayStage.Empty
    private val recorder = GoaldayStatsRecorder()

    /** 投递一个当日事件，返回回执；入口收口封闭事件，口径切换与缺口折算只此一处改内部快照，壳层不就地读数。 */
    fun accept(event: DayEvent): DayResult {
        recorder.recordEvent()
        return when (event) {
            is DayEvent.DataReady -> onDataReady(event.input)
            is DayEvent.Compile -> onCompile(event.nowMs)
            is DayEvent.Reset -> onReset()
        }
    }

    /** 当前当日只读快照。 */
    fun snapshot(): DayState = state

    /** 当前宿主四态。 */
    fun stage(): DayStage = stage

    /** 当前累计统计只读快照。 */
    fun stats(): GoaldayStats = recorder.snapshot()

    private fun onDataReady(input: DayInput): DayResult {
        this.input = input
        stage = DayStage.Ready
        return DayResult(state, DayMark.Ok, "")
    }

    private fun onCompile(nowMs: Long): DayResult {
        val current = input
        if (current.readWords < 0 || current.readMinutes < 0 ||
            current.goalWords < 0 || current.goalMinutes < 0
        ) {
            recorder.recordInvalid()
            state = zeroState()
            stage = DayStage.Failed
            return DayResult(state, DayMark.Invalid, "当日字段含负数，快照已清空")
        }
        if (current.goalWords == 0 && current.goalMinutes == 0) {
            state = zeroState()
            stage = DayStage.Empty
            recorder.recordEmpty()
            return DayResult(state, DayMark.EmptySource, "当日目标为零")
        }
        val useWords = current.goalWords > 0
        val goal = if (useWords) current.goalWords else current.goalMinutes
        val read = if (useWords) current.readWords else current.readMinutes
        val rawRate = read * 1000 / goal
        val clamped = rawRate > MAX_RATE
        val rate = if (clamped) MAX_RATE else rawRate
        val met = read >= goal
        val remainingWords = (current.goalWords - current.readWords).coerceAtLeast(0)
        val remainingMinutes = (current.goalMinutes - current.readMinutes).coerceAtLeast(0)
        state = DayState(
            current.readWords,
            current.readMinutes,
            current.goalWords,
            current.goalMinutes,
            rate,
            met,
            remainingWords,
            remainingMinutes,
        )
        recorder.settle(state)
        if (clamped) {
            stage = DayStage.Degraded
            recorder.recordDegraded()
            return DayResult(state, DayMark.Degraded, "完成率超 200%，已钳到 2000 千分比")
        }
        stage = DayStage.Ready
        if (met) {
            recorder.recordMet()
        }
        return DayResult(state, DayMark.Ok, "")
    }

    private fun onReset(): DayResult {
        input = DayInput(0, 0, 0, 0)
        state = zeroState()
        stage = DayStage.Empty
        return DayResult(state, DayMark.Ok, "")
    }

    private fun zeroState(): DayState = DayState(0, 0, 0, 0, 0, false, 0, 0)

    private companion object {

        /** 完成率上界：允许翻倍展示，超出钳制。 */
        const val MAX_RATE = 2000
    }
}
