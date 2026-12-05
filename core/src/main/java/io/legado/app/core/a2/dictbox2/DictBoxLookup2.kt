package io.legado.app.core.a2.dictbox2

/**
 * 词典装载核心件：分桶装载、桶内有序、二分查找、缺桶 / 未命中兜底。
 *
 * 装载按首字归桶，桶内按键序排序；查找先定位桶，缺桶直接兜底推定，桶内走二分。
 * 重复键后者覆盖前者；空白键剔除计非法。装载与查找均不读文件，只吃内存列表。
 */
object DictBoxLookup2 {

    /** 由条目列表装载分桶词典；空表 ASSUMED，空白键 INVALID，重复 / 裁空白 CLAMPED。 */
    fun build(entries: List<DictEntry2>): DictBoxBuild2 {
        if (entries.isEmpty()) {
            return DictBoxBuild2(DictBox2(emptyMap()), DictboxMark2.ASSUMED, 0, 0)
        }
        val grouped = LinkedHashMap<Char, MutableList<DictEntry2>>()
        var invalid = 0
        var duplicate = 0
        var trimmedAny = false
        for (raw in entries) {
            val (key, value) = BucketBuilder2.normalize(raw.key, raw.value)
            if (raw.key != raw.key.trim() || raw.value != raw.value.trim()) trimmedAny = true
            if (key.isEmpty()) {
                invalid++
                continue
            }
            val bucket = grouped.getOrPut(BucketBuilder2.bucketKey(key)) { mutableListOf() }
            val existingIndex = bucket.indexOfFirst { it.key == key }
            if (existingIndex >= 0) {
                duplicate++
                bucket[existingIndex] = DictEntry2(key, value)
            } else {
                bucket.add(DictEntry2(key, value))
            }
        }
        val sorted = grouped.mapValues { (_, list) -> BucketBuilder2.sortBucket(list) }
        val mark = when {
            invalid > 0 -> DictboxMark2.INVALID
            duplicate > 0 || trimmedAny -> DictboxMark2.CLAMPED
            else -> DictboxMark2.PLAIN
        }
        return DictBoxBuild2(DictBox2(sorted), mark, invalid, duplicate)
    }

    /** 二分查找；缺桶兜底 ASSUMED，桶内未命中返回插入点，空表 / 非法键分别兜底。 */
    fun lookup(box: DictBox2, key: String): DictLookup2 {
        if (box.size() == 0) {
            return DictLookup2(false, null, null, -1, DictboxMark2.ASSUMED)
        }
        val trimmed = key.trim()
        if (trimmed.isEmpty()) {
            return DictLookup2(false, null, null, -1, DictboxMark2.INVALID)
        }
        val ch = BucketBuilder2.bucketKey(trimmed)
        val bucket = box.buckets[ch]
            ?: return DictLookup2(false, null, ch, -1, DictboxMark2.ASSUMED)
        val idx = binarySearch(bucket, trimmed)
        if (idx >= 0) {
            return DictLookup2(true, bucket[idx], ch, idx, DictboxMark2.PLAIN)
        }
        val insertion = -(idx + 1)
        return DictLookup2(false, null, ch, insertion, DictboxMark2.ASSUMED)
    }

    /** 桶内二分：命中返实下标；未命中返 -(插入点 + 1)，插入点即首个大于键的位置。 */
    private fun binarySearch(list: List<DictEntry2>, key: String): Int {
        var lo = 0
        var hi = list.size - 1
        while (lo <= hi) {
            val mid = (lo + hi) / 2
            val cmp = list[mid].key.compareTo(key)
            when {
                cmp < 0 -> lo = mid + 1
                cmp > 0 -> hi = mid - 1
                else -> return mid
            }
        }
        return -(lo + 1)
    }
}
