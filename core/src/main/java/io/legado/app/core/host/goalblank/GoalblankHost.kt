package io.legado.app.core.host.goalblank

/**
 * 空态识别状态机（纯 JVM，无渲染、无系统时钟）。
 *
 * 判定优先级：
 * 1. 字段含负数 → Failed，判定不采纳。
 * 2. 无历史记录 → FirstUse，建议默认日目标。
 * 3. 当日目标为 0 → GoalZero，建议默认日目标。
 * 4. 近七日读取量全为 0 → WeekAllZero，建议默认周目标。
 * 5. 其余 → None，非空态，Ready。
 * 无历史记录但近七日出现正读数视为信号矛盾，计 Degraded。
 */
class GoalblankHost {

    private var state: BlankState = baseline()
    private var stage: BlankStage = BlankStage.Empty
    private val recorder = GoalblankStatsRecorder()

    /** 投递一个空态事件，返回回执；入口收口封闭探测，判定口径与建议默认值只在本宿主管，壳层不直改快照。 */
    fun accept(event: BlankEvent): BlankResult {
        recorder.recordEvent()
        return when (event) {
            is BlankEvent.Probe -> onProbe(event.probe)
            is BlankEvent.Reset -> onReset()
        }
    }

    /** 当前识别结果只读快照。 */
    fun snapshot(): BlankState = state

    /** 当前宿主四态。 */
    fun stage(): BlankStage = stage

    /** 当前累计统计只读快照。 */
    fun stats(): GoalblankStats = recorder.snapshot()

    private fun onProbe(probe: BlankProbe): BlankResult {
        if (probe.goalWords < 0 || probe.weekAmounts.any { it < 0 }) {
            recorder.recordInvalid()
            state = baseline()
            stage = BlankStage.Failed
            return BlankResult(state, BlankMark.Invalid, "探测字段含负数，判定未采纳")
        }
        val inconsistent = !probe.hasAnyRecord && probe.weekAmounts.any { it > 0 }
        if (!probe.hasAnyRecord) {
            state = BlankState(BlankKind.FirstUse, BlankCopyKeys.FirstUse, DEFAULT_DAILY_GOAL, true)
            recorder.recordFirstUse()
            return finishBlank(inconsistent)
        }
        if (probe.goalWords == 0) {
            state = BlankState(BlankKind.GoalZero, BlankCopyKeys.GoalZero, DEFAULT_DAILY_GOAL, true)
            recorder.recordGoalZero()
            return finishBlank(inconsistent)
        }
        if (probe.weekAmounts.isNotEmpty() && probe.weekAmounts.all { it == 0 }) {
            state = BlankState(BlankKind.WeekAllZero, BlankCopyKeys.WeekAllZero, DEFAULT_WEEKLY_GOAL, true)
            recorder.recordWeekAllZero()
            return finishBlank(inconsistent)
        }
        state = BlankState(BlankKind.None, "", 0, false)
        stage = BlankStage.Ready
        return BlankResult(state, BlankMark.Ok, "")
    }

    private fun finishBlank(inconsistent: Boolean): BlankResult {
        stage = BlankStage.Empty
        if (inconsistent) {
            recorder.recordDegraded()
            return BlankResult(state, BlankMark.Degraded, "无历史记录但近七日有读数，信号矛盾")
        }
        return BlankResult(state, BlankMark.EmptySource, "")
    }

    private fun onReset(): BlankResult {
        state = baseline()
        stage = BlankStage.Empty
        return BlankResult(state, BlankMark.Ok, "")
    }

    private fun baseline(): BlankState = BlankState(BlankKind.None, "", 0, false)

    private companion object {

        /** 首次使用 / 目标为零时建议的默认日目标字数。 */
        const val DEFAULT_DAILY_GOAL = 5000

        /** 全零周时建议的默认周目标字数。 */
        const val DEFAULT_WEEKLY_GOAL = 35000
    }
}
