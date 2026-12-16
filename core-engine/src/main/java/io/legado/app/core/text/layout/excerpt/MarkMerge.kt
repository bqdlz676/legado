package io.legado.app.core.text.layout.excerpt

/**
 * 划线归并结果：合并后的有效摘录、发生合并的组数、被剔出的非法区间数、阈值是否被钳制。
 *
 * @property marks 合并后的有效划线（非法区间不在内）。
 * @property mergeGroupCount 发生合并的组数：一组吸收 ≥2 条原始划线记 1 组，逐条保留的不计。
 * @property invalidCount 非法区间条数（`end ≤ start`），只记账不进合并结果。
 * @property clamped 入参 `maxGapChars < 0` 时钳到 0 并置真；为什么留标记：负阈值是调用方口径
 *   写错，静默按 0 处理会掩盖配置错误，回执必须能看出被钳过。
 */
data class MarkMergeResult(
    val marks: List<Mark>,
    val mergeGroupCount: Int,
    val invalidCount: Int,
    val clamped: Boolean,
)

/**
 * 相邻 / 重叠划线合并：同章内首尾相距 `≤ maxGapChars` 的两段并成一条。
 *
 * 〔为什么按章分组再扫掠〕跨章的两段即使字位序号相邻也不是同一段话，合并会把两章内容粘成一条；
 * 章内先按起点升序，再单遍扫掠，相邻判定只看「下一段起点 - 当前段终点」。
 * 〔合并口径〕区间取并集 `[minStart, maxEnd)`；批注按扫掠顺序用「；」拼接，全空则 `null`；
 * 时刻取组内最早。重复批注原样保留，跨段批注去重不在本层职责内。
 * 〔边界〕非法区间不参与合并，计入 [MarkMergeResult.invalidCount]；空输入直返空结果。
 */
object MarkMerge {

    /** 批注拼接分隔符：集中一处，导出层换分隔符只改这里。 */
    const val NOTE_SEPARATOR = "；"

    /**
     * @param marks 原始划线列表，顺序不保证；本层内部重排，不改入参。
     * @param maxGapChars 允许相连的最大间隔字数；`<0` 钳到 0 并在结果标 [MarkMergeResult.clamped]。
     */
    fun merge(marks: List<Mark>, maxGapChars: Int): MarkMergeResult {
        val clamped = maxGapChars < 0
        val gap = if (clamped) 0 else maxGapChars

        val valid = marks.filterNot { it.invalid }
        val invalidCount = marks.size - valid.size

        val out = mutableListOf<Mark>()
        var mergeGroupCount = 0

        valid.groupBy { it.chapterIndex }.forEach { (_, chapterMarks) ->
            val ordered = chapterMarks.sortedWith(
                compareBy(
                    { minOf(it.charStart, it.charEnd) },
                    { maxOf(it.charStart, it.charEnd) },
                ),
            )

            var bucket = mutableListOf<Mark>()
            var bucketLo = 0
            var bucketHi = 0

            fun flush() {
                if (bucket.isEmpty()) return
                if (bucket.size >= 2) mergeGroupCount += 1
                out.add(bucket.toMergedMark(bucketLo, bucketHi))
                bucket = mutableListOf()
            }

            for (mark in ordered) {
                val lo = minOf(mark.charStart, mark.charEnd)
                val hi = maxOf(mark.charStart, mark.charEnd)
                if (bucket.isEmpty()) {
                    bucket.add(mark)
                    bucketLo = lo
                    bucketHi = hi
                } else if (lo - bucketHi <= gap) {
                    bucket.add(mark)
                    bucketHi = maxOf(bucketHi, hi)
                } else {
                    flush()
                    bucket.add(mark)
                    bucketLo = lo
                    bucketHi = hi
                }
            }
            flush()
        }

        return MarkMergeResult(
            marks = out,
            mergeGroupCount = mergeGroupCount,
            invalidCount = invalidCount,
            clamped = clamped,
        )
    }

    /** 桶内划线并成一条：区间取并集，批注顺序拼接，时刻取最早。 */
    private fun List<Mark>.toMergedMark(lo: Int, hi: Int): Mark {
        val notes = mapNotNull { it.note?.takeIf(String::isNotBlank) }
        val mergedNote = if (notes.isEmpty()) null else notes.joinToString(NOTE_SEPARATOR)
        return Mark(
            chapterIndex = first().chapterIndex,
            charStart = lo,
            charEnd = hi,
            note = mergedNote,
            createdAt = minByOrNull { it.createdAt }!!.createdAt,
        )
    }
}
