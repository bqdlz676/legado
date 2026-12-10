package io.legado.app.core.a2.inverted2

/**
 * 倒排集合运算结果快照。
 *
 * @param docIds 结果文档标识；有序输出
 * @param empty 输入为空集（求交时任一表为空 / 求并时全部为空）时置 true
 * @param sorted 结果按标识升序排列时置 true；空结果不标 sorted
 */
data class SetResult(
    val docIds: List<String>,
    val empty: Boolean,
    val sorted: Boolean,
)

/**
 * 多词倒排求交 / 求并：指针归并，结果有序去重。
 *
 * 为什么先在副本上排序再归并：入参次序不保证（上游可能按词频回填），内部排序后
 * 指针归并才能成立；排序副本不回写原表，调用方数据不受影响。
 */
object PostingSet {

    /**
     * 求交：所有倒排表共有的文档。
     *
     * 任一表为空（或无表）即判 empty 返回空集；结果升序去重标 sorted。
     */
    fun intersect(postings: List<List<String>>): SetResult {
        if (postings.isEmpty() || postings.any { it.isEmpty() }) {
            return SetResult(docIds = emptyList(), empty = true, sorted = false)
        }
        val size = postings.size
        val heads = postings.map { it.sorted().distinct() }
        val pointers = IntArray(size)
        val out = mutableListOf<String>()
        while (pointers.indices.all { pointers[it] < heads[it].size }) {
            val current = pointers.indices.map { heads[it][pointers[it]] }
            val min = current.minOrNull() ?: break
            if (current.all { it == min }) {
                out.add(min)
                pointers.forEachIndexed { i, _ -> pointers[i] += 1 }
            } else {
                pointers.forEachIndexed { i, _ -> if (current[i] == min) pointers[i] += 1 }
            }
        }
        return SetResult(docIds = out, empty = out.isEmpty(), sorted = out.isNotEmpty())
    }

    /**
     * 求并：所有倒排表出现过的文档合集。
     *
     * 空表只作跳过；全部为空才判 empty；结果升序去重标 sorted。
     */
    fun union(postings: List<List<String>>): SetResult {
        if (postings.isEmpty() || postings.all { it.isEmpty() }) {
            return SetResult(docIds = emptyList(), empty = true, sorted = false)
        }
        val merged = postings.flatten().distinct().sorted()
        return SetResult(docIds = merged, empty = merged.isEmpty(), sorted = merged.isNotEmpty())
    }
}
