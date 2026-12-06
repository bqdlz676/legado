package io.legado.app.core.cache.budget.hits

/**
 * 命中统计快照（不可变纯数据）：累计总数 + 窗口内分桶。
 *
 * 为什么累计数与分桶并存：累计命中率看长期口径，窗口命中率看近期口径；分桶只服务
 * 滑动窗口剪除，累计数不随桶过期回退。
 *
 * @param totalHits 累计命中次数：≥0
 * @param totalMisses 累计未命中次数：≥0
 * @param buckets 窗口内分桶列表：按桶起点升序，件内复制后操作
 * @param windowMs 滑动窗口长度毫秒：>0；只保留起点落在窗口内的桶
 * @param bucketMs 单桶长度毫秒：>0 且 ≤ windowMs；分桶对齐粒度
 */
data class HitSnapshot(
    val totalHits: Long,
    val totalMisses: Long,
    val buckets: List<HitBucket>,
    val windowMs: Long,
    val bucketMs: Long,
)
