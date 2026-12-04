package io.legado.app.core.a2.simhash2

/**
 * 相似判定结果快照。
 *
 * @param distance 汉明距离：两指纹对应位不同的位数，取值 0..64
 * @param similar 距离不超过阈值判为相似
 * @param boundary 距离正好等于阈值。为什么单独标 boundary：阈值附近的样本最容易
 *  随语料漂移误判 / 漏判，单独计数后上层可以观察临界带分布，而不是把它们混进
 *  「相似」或「不相似」里平均掉。
 */
data class SimilarityResult(
    val distance: Int,
    val similar: Boolean,
    val boundary: Boolean,
)

/**
 * 指纹相似判定：汉明距离比对，阈值常量集中在本件，不散落调用方。
 */
object Similar {

    /**
     * 相似阈值：汉明距离 ≤ 3 判相似。
     *
     * 取值理由：64 位 simhash 在近重复检测的公开实践中，同源改写（换词、调序、
     * 个别字差异）的距离通常落在 0–3；放宽到 5 会把题材相近但不同的文本误并，
     * 收紧到 1 又会漏掉轻度改写。3 是召回与误并之间的常用切点；若上层语料
     * 偏向长文，可在装配侧另调，但本内核不隐式改这个默认值。
     */
    const val HAMMING_THRESHOLD: Int = 3

    /** 两指纹汉明距离：异或后数置位个数。 */
    fun distance(a: Long, b: Long): Int = popcount(a xor b)

    /**
     * 比对两指纹。
     *
     * 空输入指纹（0L）之间同样按距离算；空集口径已在 [FingerprintResult.emptyInput]
     * 留标，本件不重复判空，避免两套空集口径漂移。
     */
    fun compare(a: Long, b: Long): SimilarityResult {
        val d = distance(a, b)
        val boundary = d == HAMMING_THRESHOLD
        return SimilarityResult(
            distance = d,
            similar = d <= HAMMING_THRESHOLD,
            boundary = boundary,
        )
    }

    /** 逐位消最低置位计数；不依赖 stdlib 位计数扩展，避免 Kotlin 版本差异。 */
    private fun popcount(value: Long): Int {
        var v = value
        var count = 0
        while (v != 0L) {
            v = v and (v - 1L)
            count += 1
        }
        return count
    }
}
