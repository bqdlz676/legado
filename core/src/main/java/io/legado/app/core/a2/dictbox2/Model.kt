package io.legado.app.core.a2.dictbox2

/**
 * 词典装载三态标记（包内自声明，不跨包引用）：
 * - PLAIN：分桶、排序、二分查找均在规范口径内，无推定、钳制、非法情形。
 * - ASSUMED：空表 / 缺桶 / 未命中推定态；回执留空槽位，不冒充有效命中。
 * - CLAMPED：规整钳制态；键名首尾空白被裁、重复键取后者，归一后装载成功。
 * - INVALID：非法条目态；空白键被判非法剔除，回执留痕不写入桶。
 */
enum class DictboxMark2 { PLAIN, ASSUMED, CLAMPED, INVALID }

/** 词典条目：键 + 值。 */
data class DictEntry2(val key: String, val value: String)

/**
 * 一次查找回执。
 *
 * @param found 是否命中
 * @param entry 命中条目；未命中为 null
 * @param bucket 命中 / 推定桶首字；空表或非法键为 null
 * @param probeIndex 二分落点下标；命中为实下标，缺桶记 -1，桶内未命中记插入点
 * @param mark 三态标记
 */
data class DictLookup2(
    val found: Boolean,
    val entry: DictEntry2?,
    val bucket: Char?,
    val probeIndex: Int,
    val mark: DictboxMark2,
)

/** 分桶词典：首字 → 桶内有序条目列表。 */
data class DictBox2(val buckets: Map<Char, List<DictEntry2>>) {

    /** 全表条目数。 */
    fun size(): Int = buckets.values.sumOf { it.size }

    /** 已有桶首字集合。 */
    fun bucketKeys(): Set<Char> = buckets.keys
}

/**
 * 装载结果快照。
 *
 * @param box 分桶词典
 * @param mark 三态标记
 * @param invalidCount 空白键被剔除条数
 * @param duplicateCount 重复键被后者覆盖条数
 */
data class DictBoxBuild2(
    val box: DictBox2,
    val mark: DictboxMark2,
    val invalidCount: Int,
    val duplicateCount: Int,
)
