package io.legado.app.core.host.goalstreak

/**
 * 连续打卡状态机（纯 JVM，可单测；不读系统钟）。
 *
 * 口径：
 * - 同日序号重复只保留首条，重复计 Degraded；同日重复不重复计数。
 * - 活跃天序号排序后求连续整数段最长长度；当前连击从 nowDay 向前数活跃天。
 * - 断档日 = 活跃首末日之间的非活跃序号；无源进 Empty，全重复进 Failed。
 */
class GoalstreakHost {

    private var entries: List<StreakEntry> = emptyList()
    private var state: StreakState = zeroState()
    private var stage: StreakStage = StreakStage.Empty
    private val recorder = GoalstreakStatsRecorder()

    /** 投递一个连击事件，返回回执；入口收口封闭事件，去重与连续段折算只此一处改内部条目，壳层不就地增删记录。 */
    fun accept(event: StreakEvent): StreakResult {
        recorder.recordEvent()
        return when (event) {
            is StreakEvent.DataReady -> onDataReady(event.entries)
            is StreakEvent.Compile -> onCompile(event.nowDay, event.nowMs)
            is StreakEvent.Reset -> onReset()
        }
    }

    /** 当前连击只读快照。 */
    fun snapshot(): StreakState = state

    /** 当前宿主四态。 */
    fun stage(): StreakStage = stage

    /** 当前累计统计只读快照。 */
    fun stats(): GoalstreakStats = recorder.snapshot()

    private fun onDataReady(entries: List<StreakEntry>): StreakResult {
        this.entries = entries
        stage = StreakStage.Ready
        return StreakResult(state, StreakMark.Ok, "")
    }

    private fun onCompile(nowDay: Int, nowMs: Long): StreakResult {
        if (entries.isEmpty()) {
            state = zeroState()
            stage = StreakStage.Empty
            recorder.recordEmpty()
            return StreakResult(state, StreakMark.EmptySource, "无源逐日标记")
        }
        val byDay = LinkedHashMap<Int, Boolean>()
        var duplicates = 0
        for (entry in entries) {
            if (byDay.containsKey(entry.dayIndex)) {
                duplicates += 1
            } else {
                byDay[entry.dayIndex] = entry.active
            }
        }
        if (byDay.isEmpty()) {
            state = zeroState()
            stage = StreakStage.Failed
            recorder.recordInvalid()
            return StreakResult(state, StreakMark.Invalid, "记录全为重复天序号")
        }
        state = compute(byDay, nowDay)
        recorder.settle(state)
        if (duplicates > 0) {
            stage = StreakStage.Degraded
            recorder.recordDegraded()
            return StreakResult(state, StreakMark.Degraded, "含被跳过的重复记录")
        }
        stage = StreakStage.Ready
        return StreakResult(state, StreakMark.Ok, "")
    }

    private fun onReset(): StreakResult {
        entries = emptyList()
        state = zeroState()
        stage = StreakStage.Empty
        return StreakResult(state, StreakMark.Ok, "")
    }

    /** 纯函数计算：去重后的天序号与活跃标记，出参连击快照。 */
    private fun compute(byDay: Map<Int, Boolean>, nowDay: Int): StreakState {
        val active = byDay.filterValues { it }.keys.sorted()
        val longest = longestRun(active)
        val current = currentRun(active, nowDay)
        val breaks = breakGaps(byDay, active)
        return StreakState(current, longest, breaks, byDay.size)
    }

    /** 最长连续活跃段：递增序号连续整数段最大长度；空表为 0。 */
    private fun longestRun(active: List<Int>): Int {
        var best = 0
        var run = 0
        var previous = 0
        for (day in active) {
            run = if (run == 0 || day == previous + 1) run + 1 else 1
            if (run > best) {
                best = run
            }
            previous = day
        }
        return best
    }

    /** 当前连击：nowDay 不在活跃集为 0，否则向前数连续活跃天。 */
    private fun currentRun(active: List<Int>, nowDay: Int): Int {
        val set = active.toSet()
        if (!set.contains(nowDay)) {
            return 0
        }
        var count = 0
        var cursor = nowDay
        while (set.contains(cursor)) {
            count += 1
            cursor -= 1
        }
        return count
    }

    /** 断档日：活跃首末日之间的非活跃序号；无活跃天为空表。 */
    private fun breakGaps(byDay: Map<Int, Boolean>, active: List<Int>): List<Int> {
        if (active.isEmpty()) {
            return emptyList()
        }
        val first = active.first()
        val last = active.last()
        return byDay.filterKeys { it in first..last }.filterValues { !it }.keys.sorted()
    }

    private fun zeroState(): StreakState = StreakState(0, 0, emptyList(), 0)
}
