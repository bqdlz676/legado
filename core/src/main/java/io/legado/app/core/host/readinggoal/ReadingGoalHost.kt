package io.legado.app.core.host.readinggoal

import io.legado.app.core.host.readinggoal.GoalState
import io.legado.app.core.host.readinggoal.GoalTarget
import io.legado.app.core.host.readinggoal.ReadingGoalEvent
import io.legado.app.core.host.readinggoal.ReadingGoalMark
import io.legado.app.core.host.readinggoal.ReadingGoalStage
import io.legado.app.core.host.readinggoal.ReadingGoalStats
import io.legado.app.core.host.readinggoal.ReadingGoalStatsRecorder

/** 每日分钟数合法下界。 */
private const val MIN_MINUTES = 1

/** 每日分钟数合法上界。 */
private const val MAX_MINUTES = 600

/** 每月读完本数合法下界。 */
private const val MIN_BOOKS = 0

/** 每月读完本数合法上界。 */
private const val MAX_BOOKS = 100

/**
 * 状态机回执：下一态 + 标记 + 可读原因；被拒时状态保持原样。
 *
 * @param state 迁移后的目标快照
 * @param mark 判定标记；INVALID / REJECTED 时 [reason] 非空
 * @param reason 拦截原因；正常通过为 null
 */
data class ReadingGoalResult(
    val state: GoalState,
    val mark: ReadingGoalMark,
    val reason: String?,
)

/**
 * 阅读目标状态机（纯 JVM，无渲染、无系统时钟）。
 * 为什么这样做：事件进、快照出，目标钳制、当日 / 月度达成与连续天数收口在本类，
 * 接线侧只能投递事件不能就地改快照；适用条件：不依赖系统时钟、不碰平台类型。
 *
 * 迁移口径：
 * - 目标字段双向钳制：minutesPerDay ∈ [1, 600]，booksPerMonth ∈ [0, 100]，越界计 clamped。
 * - AddMinutes 负数按非法输入处理，不进快照；正数累加，达当日目标置 achieved 并计一次。
 * - NewDay 清零当日进度；昨日达标 streakDays +1，否则归 0。
 * - BookFinished 累加本月读完本数；达到月度目标计 monthDone。
 * - Reset 回到初始快照；累计统计不清零。
 */
class ReadingGoalHost {

    private var target: GoalTarget? = null
    private var todayMinutes: Int = 0
    private var monthFinished: Int = 0
    private var streakDays: Int = 0
    private var achieved: Boolean = false
    private var hasClamped: Boolean = false
    private var hasInvalid: Boolean = false
    private val recorder = ReadingGoalStatsRecorder()

    /** 投递一个目标事件，返回迁移回执。 */
    fun accept(event: ReadingGoalEvent): ReadingGoalResult {
        recorder.recordEvent()
        return when (event) {
            is ReadingGoalEvent.SetTarget -> onSetTarget(event.target)
            is ReadingGoalEvent.AddMinutes -> onAddMinutes(event.minutes)
            is ReadingGoalEvent.BookFinished -> onBookFinished()
            is ReadingGoalEvent.NewDay -> onNewDay()
            is ReadingGoalEvent.Reset -> onReset()
        }
    }

    /** 当前累计统计只读快照。 */
    fun stats(): ReadingGoalStats = recorder.snapshot()

    /** 当前目标只读快照。 */
    fun state(): GoalState = GoalState(target, todayMinutes, monthFinished, streakDays, achieved)

    /** 当前宿主显式状态。 */
    fun stage(): ReadingGoalStage = refreshStage()

    private fun onSetTarget(target: GoalTarget): ReadingGoalResult {
        val minutes = target.minutesPerDay.coerceIn(MIN_MINUTES, MAX_MINUTES)
        val books = target.booksPerMonth.coerceIn(MIN_BOOKS, MAX_BOOKS)
        if (minutes != target.minutesPerDay || books != target.booksPerMonth) {
            recorder.recordClamped()
            hasClamped = true
        }
        this.target = GoalTarget(minutes, books)
        return ReadingGoalResult(state(), ReadingGoalMark.OK, null)
    }

    private fun onAddMinutes(minutes: Int): ReadingGoalResult {
        val current = target
        if (current == null) {
            recorder.recordRejected()
            return ReadingGoalResult(state(), ReadingGoalMark.REJECTED, "尚未设定目标，累加分钟被驳回")
        }
        if (minutes < 0) {
            recorder.recordInvalid()
            hasInvalid = true
            return ReadingGoalResult(state(), ReadingGoalMark.INVALID, "分钟数为负，按 0 计")
        }
        todayMinutes += minutes
        if (!achieved && todayMinutes >= current.minutesPerDay) {
            achieved = true
            recorder.recordAchieved()
        }
        return ReadingGoalResult(state(), ReadingGoalMark.OK, null)
    }

    private fun onBookFinished(): ReadingGoalResult {
        val current = target
        if (current == null) {
            recorder.recordRejected()
            return ReadingGoalResult(state(), ReadingGoalMark.REJECTED, "尚未设定目标，读完记录被驳回")
        }
        monthFinished += 1
        if (current.booksPerMonth > 0 && monthFinished == current.booksPerMonth) {
            recorder.recordMonthDone()
        }
        return ReadingGoalResult(state(), ReadingGoalMark.OK, null)
    }

    private fun onNewDay(): ReadingGoalResult {
        streakDays = if (achieved) streakDays + 1 else 0
        todayMinutes = 0
        achieved = false
        return ReadingGoalResult(state(), ReadingGoalMark.OK, null)
    }

    private fun onReset(): ReadingGoalResult {
        target = null
        todayMinutes = 0
        monthFinished = 0
        streakDays = 0
        achieved = false
        hasClamped = false
        hasInvalid = false
        return ReadingGoalResult(state(), ReadingGoalMark.OK, null)
    }

    private fun refreshStage(): ReadingGoalStage = when {
        target == null -> ReadingGoalStage.Empty
        hasClamped || hasInvalid -> ReadingGoalStage.Degraded
        else -> ReadingGoalStage.Ready
    }
}
