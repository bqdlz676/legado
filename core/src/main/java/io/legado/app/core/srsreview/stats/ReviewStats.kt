package io.legado.app.core.srsreview.stats

/**
 * 复习统计快照：本次会话的已复习数、答对数、连续天数与平均强度，纯数据载体。
 * 不持有时钟；连续天数由 StreakCalc 基于时间线单独计算后回填。
 */
data class ReviewStats(
    val reviewed: Int,    // 已复习卡片数：空表为 0
    val correct: Int,     // 答对（grade>=3）数：由调用方按档位统计
    val streakDays: Int, // 连续有记录的天数：断档即停，无记录为 0
    val avgEase: Float    // 平均强度系数；空表回退默认 2.5f，不做除零
)
