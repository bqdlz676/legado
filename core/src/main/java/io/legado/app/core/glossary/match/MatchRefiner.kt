package io.legado.app.core.glossary.match

/**
 * 命中精简：按 start 升序后截断保留前 N 条。
 * 适用条件：maxCount <= 0 视为不限条数；不做打分重排，截断口径稳定可预期。
 */
object MatchRefiner {

    fun refine(ranges: List<MatchRange>, maxCount: Int): List<MatchRange> {
        // 先按 start 升序，保证截断保留的是靠前命中，而不是任意顺序的前几条。
        val sorted = ranges.sortedBy { it.start }
        return if (maxCount <= 0) sorted else sorted.take(maxCount)
    }
}
