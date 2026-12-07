package io.legado.app.core.sourcescore.rank

/**
 * 剔除原因枚举（纯标签，不散字符串）。
 *
 * 为什么分因留痕：上层要按原因分组处置——无名条目是录入脏数据，低分条目是质量不达标，
 * 非法分值是计算链路异常，三类处置策略不同；用枚举固化分组口径，避免靠中文字符串猜分组。
 */
enum class RankReason {

    /** 源名去空白后为空：录入脏数据，不进榜单。 */
    EMPTY_NAME,

    /** 总分低于达标阈值：质量不达标，剔除并回报阈值口径。 */
    BELOW_THRESHOLD,

    /** 总分非有限（NaN / 无穷）：计算链路异常，剔除防止污染排序。 */
    INVALID_SCORE,
}

/**
 * 被剔除条目留痕。
 *
 * @param sourceName 源名（空白条目留原始串，便于上层定位录入位置）
 * @param total 剔除时的总分快照
 * @param reason 剔除原因
 */
data class DroppedEntry(
    val sourceName: String,
    val total: Double,
    val reason: RankReason,
)
