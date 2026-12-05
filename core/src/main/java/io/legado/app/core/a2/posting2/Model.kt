package io.legado.app.core.a2.posting2

/**
 * 倒排列表三态标记（包内自声明，不跨包引用）：
 * - PLAIN：id 非负、严格递增，编解码与集合运算无推定、钳制、非法情形。
 * - ASSUMED：空表推定态；列表为空时回执留基线空表，不冒充有效结果。
 * - CLAMPED：归一钳制态；入参未排序或含重复 id，排序去重后再运算，回执为归一结果。
 * - INVALID：非法条目态；负 id、负差分、孤立首元素等不可还原情形，回执占位不写入。
 */
enum class PostingMark2 { PLAIN, ASSUMED, CLAMPED, INVALID }

/** 归一后的递增 id 列表回执。 */
data class PostingList2(val ids: List<Int>, val mark: PostingMark2)

/**
 * delta 编码回执：首元素 + 相邻差分值列。
 *
 * @param first 首元素；空表记 0
 * @param deltas 相邻差分（后项减前项）；空表为空数组
 * @param mark 三态标记
 */
data class DeltaCode2(val first: Int, val deltas: IntArray, val mark: PostingMark2)

/** 集合运算结果快照：结果有序去重；empty 表示结果为空集。 */
data class PostingSet2(val ids: List<Int>, val empty: Boolean, val mark: PostingMark2)
