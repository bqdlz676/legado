package io.legado.app.core.host.recycle2

/**
 * 分桶回执：落桶序号、是否超出尺寸上限。
 *
 * @param index 桶序号；非法配置或负尺寸时为 -1
 * @param overflow 尺寸 ≥ 上限归末桶标 true
 */
data class BucketSlot(val index: Int, val overflow: Boolean)

/**
 * 按尺寸等分入桶：[0, maxSize) 均分为 bucketCount 只桶；≥ maxSize 归末桶标 overflow。
 *
 * 口径与兜底：
 * - 桶数 ≤0 或上限 ≤0 判 invalid：任何尺寸返 -1 槽位，不落桶。
 * - 负尺寸同样判非法，不入桶，避免脏尺寸把桶序压成负数。
 * - 边界整除余数并入邻桶；末桶兜底钳制，越界不归空槽。
 */
class Bucket2(private val bucketCount: Int, private val maxSize: Int) {

    /** 配置是否失效：桶数或上限非正。 */
    val invalid: Boolean = bucketCount <= 0 || maxSize <= 0

    /**
     * 尺寸落桶。
     *
     * @param size 对象尺寸；非法配置与负尺寸返 -1 槽位
     */
    fun slot(size: Int): BucketSlot {
        if (invalid || size < 0) return BucketSlot(index = -1, overflow = false)
        if (size >= maxSize) return BucketSlot(index = bucketCount - 1, overflow = true)
        val band = maxSize / bucketCount
        val raw = size / band
        val index = if (raw >= bucketCount) bucketCount - 1 else raw
        return BucketSlot(index = index, overflow = false)
    }
}
