package io.legado.app.core.srsreview.stats

import io.legado.app.core.srsreview.item.ReviewItem

/**
 * 统计聚合：从卡片列表与会话答对数汇总统计快照；空表走默认值，不产生除零异常。
 * 纯函数：不读库、不读时钟，同入参必得同结果。
 */
object StatsBuilder {

    private const val DEFAULT_AVG_EASE: Float = 2.5f // 空表平均强度：SM-2 初始系数，中立偏稳

    /**
     * @param items   参与统计的卡片（通常为本次会话已复习卡）
     * @param correct 会话答对数，由调用方按 grade 统计后传入
     */
    fun build(items: List<ReviewItem>, correct: Int): ReviewStats {
        if (items.isEmpty()) {
            // 空表：reviewed=0、avgEase 回默认值；streakDays 由时间线另行计算，此处留 0
            return ReviewStats(reviewed = 0, correct = correct, streakDays = 0, avgEase = DEFAULT_AVG_EASE)
        }
        val avgEase = items.map { it.ease }.average().toFloat() // 非空表求均值：先判空再除，避免空集除零
        return ReviewStats(
            reviewed = items.size,
            correct = correct,
            streakDays = 0, // 连续天数由 StreakCalc 基于时间线计算，本构建器不重复算
            avgEase = avgEase
        )
    }
}
