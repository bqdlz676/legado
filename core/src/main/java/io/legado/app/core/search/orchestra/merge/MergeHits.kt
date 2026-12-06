package io.legado.app.core.search.orchestra.merge

/**
 * 多源命中合并（纯函数，确定性）。
 *
 * 〔去重口径〕去重键 = (bookId, chapterIndex, offset) 三元组；同键视为同一处正文命中。
 * 保留 [HitItem.rawScore] 最高者；分数相同保留先出现者；输出顺序按首次出现位置稳定排列，
 * 不按分数重排（排序归 rank 层）。
 *
 * 〔留痕〕合并结果与 [MergeTrace] 成对返回：去重条数、按书保留分组一并落痕，不静默丢重复。
 *
 * 〔边界〕空输入返回空表与零痕；纯函数同参同果；不读时钟 / IO / 随机，不改写入参。
 */
object MergeHits {

    /** 去重键：同一处正文位置；data class 自带 equals / hashCode，可直接做 Map 键。 */
    private data class HitKey(val bookId: String, val chapterIndex: Int, val offset: Int)

    /**
     * 合并多源命中。
     *
     * @return 去重后条目（按首次出现稳定序）与合并留痕；留痕尚未含裁剪计数。
     */
    fun merge(items: List<HitItem>): Pair<List<HitItem>, MergeTrace> {
        // LinkedHashMap 保留首次出现顺序；值替换不挪动插入位置，保证输出稳定。
        val kept = LinkedHashMap<HitKey, HitItem>()
        for (item in items) {
            val key = HitKey(item.bookId, item.chapterIndex, item.offset)
            val existing = kept[key]
            when {
                existing == null -> kept[key] = item
                item.rawScore > existing.rawScore -> kept[key] = item // 高分覆盖低分
                else -> Unit // 同分或更低分：保留先出现者
            }
        }
        val merged = kept.values.toList()
        val perBook = merged.groupingBy { it.bookId }.eachCount()
        val trace = MergeTrace(
            inputCount = items.size,
            dedupCount = items.size - merged.size,
            perBookKept = perBook,
        )
        return merged to trace
    }
}
