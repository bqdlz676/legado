package io.legado.app.core.host.goalweek

/**
 * 七日汇总状态机（纯 JVM，无渲染、无系统时钟）。
 *
 * 口径：
 * - 同日序号重复只保留首条，重复计 Degraded；去重后按天汇总读取量。
 * - 周完成率 = 周总量 × 1000 / 周目标，整数千分比，越上界钳到 2000。
 * - 最佳日取读取量最大者，并列时取较小 dayIndex；缺口日为低于日均配额的天。
 * - 周目标为 0 或无源进 Empty；任一字段为负进 Failed；Reset 回到初始空态。
 */
class GoalweekHost {

    private var entries: List<WeekEntry> = emptyList()
    private var weeklyGoal: Int = 0
    private var state: WeekState = zeroState()
    private var stage: WeekStage = WeekStage.Empty
    private val recorder = GoalweekStatsRecorder()

    /** 投递一个周汇总事件，返回回执；入口收口封闭事件，去重与配额折算只此一处改内部条目，壳层不就地改进度。 */
    fun accept(event: WeekEvent): WeekResult {
        recorder.recordEvent()
        return when (event) {
            is WeekEvent.DataReady -> onDataReady(event.entries, event.weeklyGoal)
            is WeekEvent.Compile -> onCompile(event.nowMs)
            is WeekEvent.Reset -> onReset()
        }
    }

    /** 当前周汇总只读快照。 */
    fun snapshot(): WeekState = state

    /** 当前宿主四态。 */
    fun stage(): WeekStage = stage

    /** 当前累计统计只读快照。 */
    fun stats(): GoalweekStats = recorder.snapshot()

    private fun onDataReady(entries: List<WeekEntry>, weeklyGoal: Int): WeekResult {
        this.entries = entries
        this.weeklyGoal = weeklyGoal
        stage = WeekStage.Ready
        return WeekResult(state, WeekMark.Ok, "")
    }

    private fun onCompile(nowMs: Long): WeekResult {
        if (weeklyGoal < 0) {
            recorder.recordInvalid()
            state = zeroState()
            stage = WeekStage.Failed
            return WeekResult(state, WeekMark.Invalid, "周目标为负数，快照已清空")
        }
        if (entries.isEmpty()) {
            state = zeroState()
            stage = WeekStage.Empty
            recorder.recordEmpty()
            return WeekResult(state, WeekMark.EmptySource, "七日条目无源")
        }
        for (entry in entries) {
            if (entry.amount < 0) {
                recorder.recordInvalid()
                state = zeroState()
                stage = WeekStage.Failed
                return WeekResult(state, WeekMark.Invalid, "含负数读取量，快照已清空")
            }
        }
        if (weeklyGoal == 0) {
            state = zeroState()
            stage = WeekStage.Empty
            recorder.recordEmpty()
            return WeekResult(state, WeekMark.EmptySource, "周目标为零")
        }
        val byDay = LinkedHashMap<Int, Int>()
        var duplicates = 0
        for (entry in entries) {
            if (byDay.containsKey(entry.dayIndex)) {
                duplicates += 1
            } else {
                byDay[entry.dayIndex] = entry.amount
            }
        }
        val total = byDay.values.sum()
        val rawRate = total * 1000 / weeklyGoal
        val rateClamped = rawRate > MAX_RATE
        val rate = if (rateClamped) MAX_RATE else rawRate
        val best = pickBest(byDay)
        val quota = ceilDiv(weeklyGoal, WEEK_DAYS)
        val gaps = byDay.filterValues { it < quota }.keys.sorted()
        state = WeekState(
            total,
            weeklyGoal,
            rate,
            best.first,
            best.second,
            gaps,
            byDay.size,
        )
        recorder.settle(state)
        if (duplicates > 0 || rateClamped) {
            stage = WeekStage.Degraded
            recorder.recordDegraded()
            return WeekResult(state, WeekMark.Degraded, "含重复记录或完成率越界钳制")
        }
        stage = WeekStage.Ready
        return WeekResult(state, WeekMark.Ok, "")
    }

    private fun onReset(): WeekResult {
        entries = emptyList()
        weeklyGoal = 0
        state = zeroState()
        stage = WeekStage.Empty
        return WeekResult(state, WeekMark.Ok, "")
    }

    /** 最佳日：读取量最大；并列取较小 dayIndex；空表返回 (-1, 0)。 */
    private fun pickBest(byDay: Map<Int, Int>): Pair<Int, Int> {
        var bestIndex = -1
        var bestAmount = -1
        for ((index, amount) in byDay) {
            if (amount > bestAmount || (amount == bestAmount && index < bestIndex)) {
                bestIndex = index
                bestAmount = amount
            }
        }
        return bestIndex to bestAmount.coerceAtLeast(0)
    }

    private fun ceilDiv(numerator: Int, denominator: Int): Int =
        (numerator + denominator - 1) / denominator

    private fun zeroState(): WeekState = WeekState(0, 0, 0, -1, 0, emptyList(), 0)

    private companion object {

        /** 一周天数。 */
        const val WEEK_DAYS = 7

        /** 完成率上界：允许翻倍展示，超出钳制。 */
        const val MAX_RATE = 2000
    }
}
