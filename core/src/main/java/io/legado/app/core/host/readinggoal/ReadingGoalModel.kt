package io.legado.app.core.host.readinggoal

/**
 * 阅读目标配置：每日分钟数 + 每月读完本数。
 *
 * @param minutesPerDay 每日目标阅读分钟数；入参越界由 Host 钳到 [1, 600]
 * @param booksPerMonth 每月目标读完本数；入参越界由 Host 钳到 [0, 100]
 */
data class GoalTarget(
    val minutesPerDay: Int,
    val booksPerMonth: Int,
)

/**
 * 阅读目标只读快照：当前目标、当日已读、本月已读完、连续达标天数、当日是否已达成。
 *
 * @param target 当前目标；null 表示尚未设定目标
 * @param todayMinutes 当日累计阅读分钟数
 * @param monthFinished 本月累计读完本数
 * @param streakDays 连续达标天数（昨日达标 +1，未达标归 0）
 * @param achieved 当日目标是否已达成；同一天只计一次达成
 */
data class GoalState(
    val target: GoalTarget?,
    val todayMinutes: Int,
    val monthFinished: Int,
    val streakDays: Int,
    val achieved: Boolean,
)

/**
 * 阅读目标状态机输入事件封闭集合。
 *
 * 视觉层只把阅读行为与配置修改翻译成这些事件；迁移规则全部收口在
 * [ReadingGoalHost]，外部不得就地改快照。
 */
sealed interface ReadingGoalEvent {

    /** 设定 / 修改阅读目标；越界字段由 Host 钳制。 */
    data class SetTarget(
        val target: GoalTarget,
    ) : ReadingGoalEvent

    /** 累计当日阅读分钟数；负数按非法输入处理，不进快照。 */
    data class AddMinutes(
        val minutes: Int,
    ) : ReadingGoalEvent

    /** 读完一本书：本月已读完 +1。 */
    data object BookFinished : ReadingGoalEvent

    /** 跨日推进：清零当日进度，按昨日是否达标更新连续天数。 */
    data object NewDay : ReadingGoalEvent

    /** 复位：回到未设定目标的初始态；累计统计不清零。 */
    data object Reset : ReadingGoalEvent
}

/** 事件回执标记：OK 正常通过；INVALID 非法输入；REJECTED 被规则拦截；CLAMPED 字段被钳制。 */
enum class ReadingGoalMark {

    OK,
    INVALID,
    REJECTED,
    CLAMPED,
}

/** 宿主显式四态：Ready / Degraded / Empty / Failed。 */
enum class ReadingGoalStage {

    Ready,
    Degraded,
    Empty,
    Failed,
}
