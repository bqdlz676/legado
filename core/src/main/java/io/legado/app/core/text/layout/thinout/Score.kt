package io.legado.app.core.text.layout.thinout

/**
 * 保留分：重要度 × 局部密度倒数。桶内要素越多，每条的局部保留分越低——密集区靠密度
 * 倒数让位，稀疏区单点自然上浮；同桶内重要度高者分数必更高（单调不减，重要度相等时
 * 分数相等）。本件只算分，不做淘汰决策。
 */
object Score {

    /**
     * @param feature 待打分要素。
     * @param bucket 要素所在桶；桶内要素数 ≤0 判非法返 0（不做除零）。
     * @return 保留分 = priority / 桶内要素数；非法桶返 0.0。
     */
    fun score(feature: Feature, bucket: BucketCell): Double {
        val size = bucket.features.size
        if (size <= 0) return 0.0
        return feature.priority / size
    }
}
