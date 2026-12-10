package io.legado.app.core.a2.lexindex

/**
 * 索引只读统计快照：装载后任何检索都不改这份数值；后续查询产生的新计数，在下次读快照时才并入。
 *
 * @param entryCount 已装载有效词条数
 * @param bucketCount 分桶表桶数（建表口径常量）
 * @param exactHits 精确支路累计命中词条数
 * @param prefixHits 前缀支路累计命中词条数
 * @param initialHits 拼音首字母支路累计命中词条数
 * @param noPinyin 缺拼音词条数
 * @param noAnchor 缺书证锚点词条数
 * @param merged 跨路合并命中条数
 * @param noHit 返回全空结论的查询次数
 * @param avgBucketLength 平均桶长 = 词条数 / 桶数；空集为 0，不做除零
 */
data class LexStats(
    val entryCount: Int,
    val bucketCount: Int,
    val exactHits: Int,
    val prefixHits: Int,
    val initialHits: Int,
    val noPinyin: Int,
    val noAnchor: Int,
    val merged: Int,
    val noHit: Int,
    val avgBucketLength: Double,
) {

    companion object {

        /** 空索引归零快照：所有计数为 0，平均桶长为 0；为什么显式造一份而不是留空引用，避免上层到处判空。 */
        val Empty: LexStats = LexStats(
            entryCount = 0,
            bucketCount = 0,
            exactHits = 0,
            prefixHits = 0,
            initialHits = 0,
            noPinyin = 0,
            noAnchor = 0,
            merged = 0,
            noHit = 0,
            avgBucketLength = 0.0,
        )

        /** 由索引累加器装快照；桶长均值在桶数为零时交归零口径，堵住除零异常。 */
        fun snapshot(
            entryCount: Int,
            bucketCount: Int,
            exactHits: Int,
            prefixHits: Int,
            initialHits: Int,
            noPinyin: Int,
            noAnchor: Int,
            merged: Int,
            noHit: Int,
        ): LexStats {
            val avg = if (bucketCount > 0) entryCount.toDouble() / bucketCount else 0.0
            return LexStats(
                entryCount = entryCount,
                bucketCount = bucketCount,
                exactHits = exactHits,
                prefixHits = prefixHits,
                initialHits = initialHits,
                noPinyin = noPinyin,
                noAnchor = noAnchor,
                merged = merged,
                noHit = noHit,
                avgBucketLength = avg,
            )
        }
    }
}
