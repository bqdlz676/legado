package io.legado.app.core.a2.posting2

/**
 * 倒排列表核心件：归一化、求交、求并、压缩率口径。
 *
 * 求交用双指针归并，求并用归并去重；入参次序不保证，内部先排序去重再运算，
 * 排序副本不回写原表。负 id 一律标 INVALID 不入结果集。
 */
object PostingKernel2 {

    /** 归一化：升序去重；空表 ASSUMED，负 id INVALID，次序 / 重复被规整标 CLAMPED。 */
    fun normalize(ids: List<Int>): PostingList2 {
        if (ids.isEmpty()) return PostingList2(emptyList(), PostingMark2.ASSUMED)
        if (ids.any { it < 0 }) return PostingList2(emptyList(), PostingMark2.INVALID)
        val sorted = ids.sorted().distinct()
        val mark = if (sorted != ids) PostingMark2.CLAMPED else PostingMark2.PLAIN
        return PostingList2(sorted, mark)
    }

    /** 求交：两表共有 id，双指针归并，结果有序去重。 */
    fun intersect(a: List<Int>, b: List<Int>): PostingSet2 {
        if (a.isEmpty() || b.isEmpty()) {
            return PostingSet2(emptyList(), true, PostingMark2.ASSUMED)
        }
        if (a.any { it < 0 } || b.any { it < 0 }) {
            return PostingSet2(emptyList(), true, PostingMark2.INVALID)
        }
        val x = a.sorted().distinct()
        val y = b.sorted().distinct()
        var i = 0
        var j = 0
        val out = mutableListOf<Int>()
        while (i < x.size && j < y.size) {
            when {
                x[i] == y[j] -> { out.add(x[i]); i++; j++ }
                x[i] < y[j] -> i++
                else -> j++
            }
        }
        val clamped = x != a || y != b
        val mark = if (clamped) PostingMark2.CLAMPED else PostingMark2.PLAIN
        return PostingSet2(out, out.isEmpty(), mark)
    }

    /** 求并：两表合集，归并去重升序；两表皆空标 ASSUMED。 */
    fun union(a: List<Int>, b: List<Int>): PostingSet2 {
        if (a.isEmpty() && b.isEmpty()) {
            return PostingSet2(emptyList(), true, PostingMark2.ASSUMED)
        }
        if (a.any { it < 0 } || b.any { it < 0 }) {
            return PostingSet2(emptyList(), true, PostingMark2.INVALID)
        }
        val merged = (a + b).sorted().distinct()
        val clamped = merged != (a + b)
        val mark = if (clamped) PostingMark2.CLAMPED else PostingMark2.PLAIN
        return PostingSet2(merged, merged.isEmpty(), mark)
    }

    /**
     * 压缩率 = 编码后计数 / 原始计数（比值 ≤1 为压缩，>1 为膨胀）。
     *
     * rawCount 非正记 0.0，避免除零；计数口径与 delta 编码的槽位数对齐，
     * 不在本件内换算字节位宽，位宽压缩归后续打包件。
     */
    fun compressionRatio(rawCount: Int, encodedCount: Int): Double {
        if (rawCount <= 0) return 0.0
        return encodedCount.toDouble() / rawCount
    }
}
