package io.legado.app.core.goal.progress.streak

/**
 * 连续达成纯计算内核：跨日连续计数、断档清零并留断点；跨月 / 跨年按日历日推进。
 *
 * 不读系统钟：所有日期由 `nowMs + offsetSeconds` 经 [StreakCalendar] 换算；纯函数、确定性。
 * 与 `core.habit.ReadingStreakTracker`（按阅读时长区间算周连续）口径不同：本件按「目标达成日」算日连续，
 * 二者 FQN 隔离、互不引用。
 */
object StreakCounter {

    /**
     * 记入一日达成情况，产出新状态。
     *
     * 为什么不断改旧状态：纯计算内核返回新实例，调用侧可回溯每一步状态，便于重放与验收。
     *
     * @param prev 上一状态；首次传入 [StreakState.empty]。
     * @param achieved 当日是否达成。
     * @param nowMs 当前时刻（epoch 毫秒，入参注入）。
     * @param offsetSeconds 本地时区偏移秒（如 +08:00 = 28800）。
     */
    fun record(prev: StreakState, achieved: Boolean, nowMs: Long, offsetSeconds: Int): StreakState {
        val dayKey = StreakCalendar.localDayKey(nowMs, offsetSeconds)
        val days = prev.days.toMutableMap().apply { put(dayKey, achieved) }

        if (!achieved) {
            // 断档：当前连续清零，断点留到当日；最长连续与最近达成日保持不变。
            return prev.copy(
                current = 0,
                brokenDayKey = dayKey,
                days = days,
            )
        }

        val last = prev.lastAchievedDayKey
        val nextCurrent = when {
            last == null -> 1
            isConsecutive(last, nowMs, offsetSeconds) -> prev.current + 1
            // 中间有断档或未记录日：从当日重新起算，不接上一段连续。
            else -> 1
        }
        val nextLongest = if (nextCurrent > prev.longest) nextCurrent else prev.longest
        return StreakState(
            current = nextCurrent,
            longest = nextLongest,
            lastAchievedDayKey = dayKey,
            brokenDayKey = prev.brokenDayKey,
            days = days,
        )
    }

    /**
     * 相邻判定：两达成日在日序号上相差 1 即相接。
     *
     * 跨月 / 跨年边界由日序号差判定，不比较月份年份；日键本身需经 [StreakCalendar.dayIndexOfKey] 反推。
     */
    private fun isConsecutive(
        prevKey: Long,
        nowMs: Long,
        offsetSeconds: Int,
    ): Boolean {
        val todayIndex = StreakCalendar.localDayIndex(nowMs, offsetSeconds)
        val prevIndex = StreakCalendar.dayIndexOfKey(prevKey)
        return StreakCalendar.dayDiff(prevIndex, todayIndex) == 1L
    }
}
