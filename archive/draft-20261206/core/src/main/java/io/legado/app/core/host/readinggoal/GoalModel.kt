package io.legado.app.core.host.readinggoal

/** 每日目标阅读分钟数合法下界。 */
private const val MIN_MINUTES = 5

/** 每日目标阅读分钟数合法上界。 */
private const val MAX_MINUTES = 720

/** 每日目标阅读页数合法下界。 */
private const val MIN_PAGES = 1

/** 每日目标阅读页数合法上界。 */
private const val MAX_PAGES = 500

/** 每周目标坚持天数合法下界。 */
private const val MIN_DAYS = 1

/** 每周目标坚持天数合法上界。 */
private const val MAX_DAYS = 7

/**
 * 阅读目标配置（不可变纯数据，不持有任何 UI / 平台类型）。
 *
 * @property minutesPerDay 每日目标阅读分钟数。
 * @property pagesPerDay 每日目标阅读页数。
 * @property daysPerWeek 每周目标坚持天数。
 */
data class ReadingGoal(
    val minutesPerDay: Int,
    val pagesPerDay: Int,
    val daysPerWeek: Int,
) {

    /**
     * 三向钳制：分钟 [5, 720]、页 [1, 500]、周天数 [1, 7]；越界拉回最近边界。
     * 构造与 [ReadingGoalHost.setGoal] 各钳一次，保证宿主内目标始终合法。
     */
    fun clamped(): ReadingGoal = ReadingGoal(
        minutesPerDay = minutesPerDay.coerceIn(MIN_MINUTES, MAX_MINUTES),
        pagesPerDay = pagesPerDay.coerceIn(MIN_PAGES, MAX_PAGES),
        daysPerWeek = daysPerWeek.coerceIn(MIN_DAYS, MAX_DAYS),
    )
}

/**
 * 单日阅读进度记录。
 *
 * @property dayIndex 日序下标（与宿主内记录对齐，纯序号，不含时钟）。
 * @property minutes 当日累计阅读分钟数。
 * @property pages 当日累计阅读页数。
 */
data class DayProgress(
    val dayIndex: Int,
    val minutes: Int,
    val pages: Int,
)

/**
 * 单日判定回执（只读）。
 *
 * @property met 当日是否达标：分钟、页数两项任一达到目标即 true。
 * @property minuteRatio 分钟完成比例，夹在 0..1。
 * @property pageRatio 页数完成比例，夹在 0..1。
 * @property streakDays 判定时刻从当日往前的连续达标天数。
 */
data class GoalVerdict(
    val met: Boolean,
    val minuteRatio: Float,
    val pageRatio: Float,
    val streakDays: Int,
)
