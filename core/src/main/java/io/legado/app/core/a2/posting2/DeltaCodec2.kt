package io.legado.app.core.a2.posting2

/**
 * delta 编解码辅助件：递增 id 列表与首元素 + 差分序列互转。
 *
 * 为什么差分只存相邻间隔：倒排表 id 天然递增，相邻间隔通常远小于绝对 id，
 * 差分后再做 varint / 位打包才有压缩空间；本件只负责差分与还原，压缩率归 [PostingKernel2]。
 */
object DeltaCodec2 {

    /**
     * 编码：归一为升序去重表后，取首元素，其余存相邻差分。
     *
     * 空表标 ASSUMED；负 id 标 INVALID；入参未排序或含重复，归一后标 CLAMPED。
     */
    fun encode(ids: List<Int>): DeltaCode2 {
        if (ids.isEmpty()) return DeltaCode2(0, IntArray(0), PostingMark2.ASSUMED)
        if (ids.any { it < 0 }) return DeltaCode2(0, IntArray(0), PostingMark2.INVALID)
        val sorted = ids.sorted().distinct()
        val clamped = sorted != ids
        val deltas = IntArray(sorted.size - 1)
        for (i in 1 until sorted.size) {
            deltas[i - 1] = sorted[i] - sorted[i - 1]
        }
        val mark = if (clamped) PostingMark2.CLAMPED else PostingMark2.PLAIN
        return DeltaCode2(sorted.first(), deltas, mark)
    }

    /**
     * 解码：首元素累加差分还原递增表。
     *
     * 差分为空且首元素为 0 标 ASSUMED（空表回执）；差分为空但首元素非 0 属孤立首元素，
     * 标 INVALID；首元素或任一差分为负不可还原，标 INVALID。
     */
    fun decode(first: Int, deltas: IntArray): PostingList2 {
        if (deltas.isEmpty()) {
            return if (first == 0) {
                PostingList2(emptyList(), PostingMark2.ASSUMED)
            } else {
                PostingList2(emptyList(), PostingMark2.INVALID)
            }
        }
        if (first < 0 || deltas.any { it < 0 }) {
            return PostingList2(emptyList(), PostingMark2.INVALID)
        }
        val out = mutableListOf<Int>()
        var cur = first
        out.add(cur)
        for (gap in deltas) {
            cur += gap
            out.add(cur)
        }
        return PostingList2(out, PostingMark2.PLAIN)
    }
}
