package io.legado.app.core.host.statstreak

/**
 * 连读状态机（纯 JVM，可单测；不读系统钟）。
 * 重复天序号剔除首条之外；活跃天序号排序后求连续整数段最长长度；
 * 当前连读从 nowDay 向前数活跃天；断档日 = 活跃跨度内的非活跃日序号。
 */
class StatstreakHost {

    private var days: List<StreakDay> = emptyList()
    private var snapshot: StreakSnapshot = StreakSnapshot(0, 0, emptyList(), 0)
    private var stage: StreakStage = StreakStage.Empty
    private val recorder = StatstreakStatsRecorder()

    /** 投递事件，返回连读回执。 */
    fun accept(event: StreakEvent): StreakResult {
        recorder.recordEvent()
        return when (event) {
            is StreakEvent.DataReady -> onDataReady(event.days)
            is StreakEvent.Compile -> onCompile(event.nowDay)
            is StreakEvent.Reset -> onReset()
        }
    }

    /** 当前连读只读快照。 */
    fun snapshot(): StreakSnapshot = snapshot

    /** 当前宿主四态。 */
    fun stage(): StreakStage = stage

    /** 当前累计统计只读快照。 */
    fun stats(): StatstreakStats = recorder.snapshot()

    private fun onDataReady(days: List<StreakDay>): StreakResult {
        this.days = days
        stage = if (days.isEmpty()) StreakStage.Empty else StreakStage.Ready
        return StreakResult(snapshot, StreakMark.Ok, "")
    }

    private fun onCompile(nowDay: Int): StreakResult {
        if (days.isEmpty()) {
            stage = StreakStage.Empty
            return StreakResult(snapshot, StreakMark.EmptySource, "无源逐日标记")
        }
        val seen = LinkedHashMap<Int, Boolean>()
        var duplicates = 0
        for (day in days) {
            if (seen.containsKey(day.dayIndex)) {
                duplicates += 1
            } else {
                seen[day.dayIndex] = day.active
            }
        }
        if (duplicates == days.size) {
            snapshot = StreakSnapshot(0, 0, emptyList(), 0)
            stage = StreakStage.Failed
            recorder.recordInvalid()
            return StreakResult(snapshot, StreakMark.Invalid, "记录全为重复天序号")
        }
        snapshot = compute(seen, nowDay)
        recorder.settleSnapshot(snapshot)
        recorder.recordSource(seen.size)
        return when {
            duplicates > 0 -> {
                stage = StreakStage.Degraded
                StreakResult(snapshot, StreakMark.Degraded, "含被跳过的重复记录")
            }
            else -> {
                stage = StreakStage.Ready
                StreakResult(snapshot, StreakMark.Ok, "")
            }
        }
    }

    private fun onReset(): StreakResult {
        days = emptyList()
        snapshot = StreakSnapshot(0, 0, emptyList(), 0)
        stage = StreakStage.Empty
        return StreakResult(snapshot, StreakMark.Ok, "")
    }

    /** 纯函数计算：入参去重后的天序号与活跃标记，出参连读快照。 */
    fun compute(byDay: Map<Int, Boolean>, nowDay: Int): StreakSnapshot {
        val active = byDay.filterValues { it }.keys.sorted()
        val longest = longestRun(active)
        val current = currentRun(active, nowDay)
        val breaks = breakGaps(byDay, active)
        return StreakSnapshot(current, longest, breaks, byDay.size)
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

    /** 当前连读：nowDay 不在活跃集为 0，否则向前数连续活跃天。 */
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

    /** 断档日：活跃首末天之间的非活跃序号；无活跃天为空表。 */
    private fun breakGaps(byDay: Map<Int, Boolean>, active: List<Int>): List<Int> {
        if (active.isEmpty()) {
            return emptyList()
        }
        val first = active.first()
        val last = active.last()
        return byDay.filterKeys { it in first..last }.filterValues { !it }.keys.sorted()
    }
}
