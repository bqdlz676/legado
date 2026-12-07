package io.legado.app.core.host.heatday

/**
 * 日序分析结果的二次汇总（纯整数；均值整除，空集归零，不用 null）。
 */
data class HeatDayStats(
    val entryCount: Int,
    val readingDayCount: Int,
    val zeroDayCount: Int,
    val totalWords: Int,
    val avgWords: Int,
    val avgReadingWords: Int,
    val runCount: Int,
    val longestRun: Int,
    val currentRun: Int,
) {

    companion object {

        /** 各段连续阅读天数：字数 > 0 即入段，遇 0 断段。 */
        fun runsOf(entries: List<HeatDayEntry>): List<Int> {
            val runs = mutableListOf<Int>()
            var cur = 0
            for (e in entries) {
                if (e.words > 0) {
                    cur++
                } else if (cur > 0) {
                    runs.add(cur)
                    cur = 0
                }
            }
            if (cur > 0) runs.add(cur)
            return runs
        }

        /** 把 [HeatDayModel] 拆成连续阅读段并汇总均值、段数。 */
        fun summarize(model: HeatDayModel): HeatDayStats {
            val entryCount = model.entries.size
            val avgWords = if (entryCount == 0) 0 else model.totalWords / entryCount
            val avgReading = if (model.readingDayCount == 0) 0 else model.totalWords / model.readingDayCount
            val runs = runsOf(model.entries)
            return HeatDayStats(
                entryCount = entryCount,
                readingDayCount = model.readingDayCount,
                zeroDayCount = model.zeroDayCount,
                totalWords = model.totalWords,
                avgWords = avgWords,
                avgReadingWords = avgReading,
                runCount = runs.size,
                longestRun = model.longestStreak,
                currentRun = model.currentStreak,
            )
        }
    }
}
