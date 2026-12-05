package io.legado.app.core.a2.dictbox2

/**
 * 分桶辅助件：首字取桶、桶内排序、键值规整。
 *
 * 为什么按首字分桶：汉语词典首字分布集中，桶内条目规模小，二分查找的比较面压在
 * 同首字条目上；辅助件封闭分桶与排序口径，装载与查找归 [DictBoxLookup2]。
 */
object BucketBuilder2 {

    /** 取桶首字；裁掉首尾空白后取首字符，空串记 NUL 占位。 */
    fun bucketKey(key: String): Char = key.trim().firstOrNull() ?: '\u0000'

    /** 桶内排序：先按键升序，键相同按值升序，保证二分查找键序稳定。 */
    fun sortBucket(entries: List<DictEntry2>): List<DictEntry2> =
        entries.sortedWith(compareBy({ it.key }, { it.value }))

    /** 键值规整：裁首尾空白；返回规整后的键与值。 */
    fun normalize(key: String, value: String): Pair<String, String> = key.trim() to value.trim()
}
