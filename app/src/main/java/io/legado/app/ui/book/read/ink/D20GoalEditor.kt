package io.legado.app.ui.book.read.ink

/**
 * D20 阅读目标 · 编辑纯逻辑（交付 6 接线）。
 *
 * 面板里的目标输入先落成文本草稿 [GoalDraft]，提交前在纯层做校验与夹取；
 * 非法 / 空白草稿返回 `null`，面板不写偏好。进度快照由 [ReadingProgressUi] 从
 * [D20ReadingTimer] 映射，供展示层只读消费。
 */
data class GoalDraft(
    val dailyMinutesText: String,
    val weeklyDaysText: String,
) {
    /**
     * 校验并夹取目标；任一非数字 / 负数记为非法，返回 `null`。
     * 上限：每日 24×60 分钟、每周 7 天，越界夹到上限而非报错。
     */
    fun validate(): ReadingGoals? {
        val daily = dailyMinutesText.trim().toIntOrNull() ?: return null
        val weekly = weeklyDaysText.trim().toIntOrNull() ?: return null
        if (daily < 0 || weekly < 0) return null
        return ReadingGoals(
            dailyMinutes = daily.coerceIn(0, MAX_DAILY_MINUTES),
            weeklyDays = weekly.coerceIn(0, MAX_WEEKLY_DAYS),
        )
    }

    companion object {
        /** 每日上限 24 小时，单位分钟；理由：一天物理时长，超出无意义。 */
        const val MAX_DAILY_MINUTES: Int = 24 * 60
        /** 每周上限 7 天；理由：自然周天数。 */
        const val MAX_WEEKLY_DAYS: Int = 7
    }
}

/**
 * 阅读进度展示快照：分钟 / 天数 / 完成度与目标是否已设，全部从计时器只读映射。
 */
data class ReadingProgressUi(
    val todayMinutes: Long,
    val weekMinutes: Long,
    val weekDays: Int,
    val dailyProgress: Float,
    val weeklyProgress: Float,
    val dailyGoalSet: Boolean,
    val weeklyGoalSet: Boolean,
) {
    companion object {
        fun from(timer: D20ReadingTimer): ReadingProgressUi {
            val goals = timer.goals()
            return ReadingProgressUi(
                todayMinutes = timer.todayMinutes(),
                weekMinutes = timer.weekMinutes(),
                weekDays = timer.weekDays(),
                dailyProgress = timer.dailyProgress(),
                weeklyProgress = timer.weeklyProgress(),
                dailyGoalSet = goals.dailySet,
                weeklyGoalSet = goals.weeklySet,
            )
        }
    }
}
