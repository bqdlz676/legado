package io.legado.app.core.cache.budget.evict

/**
 * 一条待淘汰候选（不可变纯数据）。
 *
 * 为什么访问序用序号而非时间戳：LRU 只需要「谁更久没被访问」的相对次序，由接线层
 * 注入单调递增序号即可；本件不读系统钟，序号相等即视为同刻，再按 key 字典序兜底。
 *
 * @param key 缓存键：非空非空白；同刻 / 同命中率时的字典序确定性兜底键
 * @param bytes 占用字节数：≥0；淘汰后腾位字节按此累加留痕
 * @param lastAccessSeq 最近访问序号：越大越近；LRU 排序键；≥0
 * @param hits 累计命中次数：≥0；命中率分子
 * @param misses 累计未命中次数：≥0；命中率分母组成部分
 */
data class EvictCandidate(
    val key: String,
    val bytes: Long,
    val lastAccessSeq: Long,
    val hits: Long,
    val misses: Long,
) {
    /** 累计访问总数：命中 + 未命中；为 0 时命中率按 0.0 口径，不做除零。 */
    val total: Long get() = hits + misses

    /** 命中率：总数为 0 返 0.0；否则 hits / total。纯计算，不读时钟。 */
    val hitRate: Double
        get() = if (total == 0L) 0.0 else hits.toDouble() / total.toDouble()
}
