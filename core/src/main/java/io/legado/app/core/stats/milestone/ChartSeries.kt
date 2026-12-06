package io.legado.app.core.stats.milestone

import io.legado.app.core.stats.model.DailyBucket

/**
 * 图表指标口径：分钟数或字数。仅标注取哪一列，不决定图表样式。
 */
enum class Metric {
    Minutes,
    Chars,
}

/**
 * 图表单点（不可变）。
 *
 * @param dayIndex 日序数；序列内相邻点日序差恒为 1（缺日补零），保证横轴等距。
 * @param value 该日指标值；缺日补 0，浮点仅为图表渲染留位，内部汇总仍用整数。
 */
data class ChartPoint(
    val dayIndex: Int,
    val value: Float,
)

/**
 * 日桶列表 → 等距图表序列。
 *
 * 缺日补零：从最早有阅读的日序到最晚日序逐日取点，中间没有日桶的日子补 0；不把缺日
 * 跳过，否则折线横轴不等距、连续段也会被误判。空表返回空序列，不伪造零点。
 */
object ChartSeries {

    /**
     * 组装序列。
     *
     * @param buckets 日桶列表；顺序不限。
     * @param metric 取分钟列还是字数列。
     */
    fun toSeries(buckets: List<DailyBucket>, metric: Metric): List<ChartPoint> {
        if (buckets.isEmpty()) return emptyList()
        val sorted = buckets.sortedBy { it.dayIndex }
        val byDay = sorted.associateBy { it.dayIndex }
        val first = sorted.first().dayIndex
        val last = sorted.last().dayIndex
        return (first..last).map { day ->
            val bucket = byDay[day]
            val value = when (metric) {
                Metric.Minutes -> bucket?.minutes ?: 0
                Metric.Chars -> bucket?.chars ?: 0
            }
            ChartPoint(day, value.toFloat())
        }
    }
}
