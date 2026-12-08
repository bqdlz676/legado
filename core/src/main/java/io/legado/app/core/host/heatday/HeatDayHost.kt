package io.legado.app.core.host.heatday

/**
 * 连续日序阅读分析入口（纯 JVM 整数运算，不碰时钟、不碰平台类型）。
 * 连续口径：相邻条目 dayIndex 相差 1；阅读日口径：words > 0。
 */
class HeatDayHost {

    /** 最长连续阅读天数：字数 > 0 的最长一段。 */
    fun longestRun(words: List<Int>): Int {
        var best = 0
        var cur = 0
        for (w in words) {
            cur = if (w > 0) cur + 1 else 0
            if (cur > best) best = cur
        }
        return best
    }

    /** 当前连续阅读天数：从末条向前数，遇到字数为 0 即止。 */
    fun currentRun(words: List<Int>): Int {
        var cur = 0
        for (i in words.indices.reversed()) {
            if (words[i] > 0) cur++ else break
        }
        return cur
    }

    /** 最热日：字数最多；并列取先出现者；空序列返回占位条目 (-1, 0)。 */
    fun hottest(entries: List<HeatDayEntry>): HeatDayEntry {
        if (entries.isEmpty()) return HeatDayEntry(-1, 0)
        var top = entries[0]
        for (e in entries) {
            if (e.words > top.words) top = e
        }
        return top
    }

    /** 校验日序是否严格递增且相邻相差 1。 */
    private fun isContinuous(entries: List<HeatDayEntry>): Boolean {
        for (i in 1 until entries.size) {
            if (entries[i].dayIndex - entries[i - 1].dayIndex != 1) return false
        }
        return true
    }

    private fun failed(entries: List<HeatDayEntry>) = HeatDayModel(
        entries = entries,
        longestStreak = 0,
        currentStreak = 0,
        hottestDayIndex = -1,
        hottestWords = 0,
        readingDayCount = 0,
        zeroDayCount = 0,
        totalWords = 0,
        state = HeatDayState.Failed,
    )

    /**
     * 分析一段日序。
     * nowMs 为负 → Failed；空序列 → Empty；负序号/负字数/重复/逆序 → Failed；
     * 日序有缺口 → Degraded；其余 → Ready。
     * 先验字段合法性与日序单调性，再算连续段与最热日；缺口只降级不丢弃，统计仍按实际条目归集。
     */
    fun analyze(entries: List<HeatDayEntry>, nowMs: Long): HeatDayModel {
        if (nowMs < 0) return failed(entries)
        if (entries.isEmpty()) {
            return HeatDayModel(emptyList(), 0, 0, -1, 0, 0, 0, 0, HeatDayState.Empty)
        }
        for (e in entries) {
            if (e.dayIndex < 0 || e.words < 0) return failed(entries)
        }
        for (i in 1 until entries.size) {
            if (entries[i].dayIndex <= entries[i - 1].dayIndex) return failed(entries)
        }
        val words = entries.map { it.words }
        val longest = longestRun(words)
        val current = currentRun(words)
        val top = hottest(entries)
        val reading = words.count { it > 0 }
        val zero = words.count { it == 0 }
        val total = words.sum()
        val state = if (isContinuous(entries)) HeatDayState.Ready else HeatDayState.Degraded
        return HeatDayModel(
            entries = entries,
            longestStreak = longest,
            currentStreak = current,
            hottestDayIndex = top.dayIndex,
            hottestWords = top.words,
            readingDayCount = reading,
            zeroDayCount = zero,
            totalWords = total,
            state = state,
        )
    }
}
