package io.legado.app.core.host.goalchain

/**
 * 单日阅读记录：天序号 + 当日是否阅读。
 *
 * 为什么用天序号而不是日期串：纯 JVM 不碰日历与时区，调用方把日期折成
 * 可比较的整数序号传入，连读判定只做整数相邻性比较。
 *
 * @param dayIndex 天序号；必须严格递增，合法区间 [0, 2_000_000_000]
 * @param read 当日是否翻开书阅读
 */
data class ChainDay(
    val dayIndex: Int,
    val read: Boolean,
)

/**
 * 连读链只读快照：当前连读、历史最长、是否断链、已记录天数、最近一天序号。
 *
 * @param currentStreak 截至最近一天向前连续阅读的天数；最近一天未读记 0
 * @param longestStreak 历史上出现过的最长连续阅读段
 * @param broken 链上是否出现过未读日
 * @param loggedDays 已记录的天数
 * @param lastDayIndex 最近记录的天序号；无记录记 -1
 */
data class ChainState(
    val currentStreak: Int,
    val longestStreak: Int,
    val broken: Boolean,
    val loggedDays: Int,
    val lastDayIndex: Int,
)

/**
 * 连读链状态机输入事件封闭集合。
 *
 * 视觉层只把每日打卡翻译成这些事件；连读口径全部收口在
 * [GoalchainHost]，外部不得就地改快照。
 */
sealed interface GoalchainEvent {

    /** 追加一天的阅读记录；序号不递增按非法输入处理。 */
    data class RecordDay(
        val dayIndex: Int,
        val read: Boolean,
    ) : GoalchainEvent

    /** 复位：清空全部记录；累计统计不清零。 */
    data object Reset : GoalchainEvent
}

/** 事件回执标记：OK 正常通过；INVALID 非法输入；REJECTED 被规则拦截；CLAMPED 字段被钳制。 */
enum class GoalchainMark {

    OK,
    INVALID,
    REJECTED,
    CLAMPED,
}

/** 宿主显式四态：Ready / Degraded / Empty / Failed。 */
enum class GoalchainStage {

    Ready,
    Degraded,
    Empty,
    Failed,
}
