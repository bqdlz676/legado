package io.legado.app.core.cache.budget.hits

/**
 * 一个时间分桶的命中计数（不可变纯数据）。
 *
 * 为什么分桶：滑动窗口只保留最近 N 桶的统计，按桶剪除过期段比逐条清理历史记录更省；
 * 桶起点由入参 nowMs 对齐算出，本件不读系统钟。
 *
 * @param bucketStartMs 桶起点毫秒戳：nowMs 对齐到 bucketMs 整数倍；≥0
 * @param hits 本桶命中次数：≥0
 * @param misses 本桶未命中次数：≥0
 */
data class HitBucket(
    val bucketStartMs: Long,
    val hits: Long,
    val misses: Long,
)
