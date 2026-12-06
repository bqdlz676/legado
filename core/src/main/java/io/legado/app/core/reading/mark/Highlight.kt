package io.legado.app.core.reading.mark

/**
 * 高亮标注：挂在某章字符区间 `[startOffset, endOffset)` 上的一段标记。
 *
 * 区间口径与章表一致：含左端点、不含右端点；跨章高亮拆成多条，不在本结构内跨章合并。
 *
 * @param id 高亮唯一标识
 * @param chapterIndex 所在章号
 * @param startOffset 区间起点（含）
 * @param endOffset 区间终点（不含）
 * @param colorSlot 配色槽位 id；色值绑定归主题层
 * @param note 批注原文，允许空串
 */
data class Highlight(
    val id: String,
    val chapterIndex: Int,
    val startOffset: Int,
    val endOffset: Int,
    val colorSlot: String,
    val note: String,
) {

    /**
     * 是否与 [other] 相交：同章且半开区间有公共字符。
     *
     * 相邻不相交（一条终点恰为另一条起点）不算重叠；跨章一律不相交。
     */
    fun overlaps(other: Highlight): Boolean =
        chapterIndex == other.chapterIndex &&
            startOffset < other.endOffset &&
            other.startOffset < endOffset

    companion object {

        /**
         * 把新高亮 [b] 并入既有列表 [a]：与 [b] 相交的既有条目逐条折进合并区间，
         * 不相交条目原样保留；末尾追加合并结果。
         *
         * 〔合并规则〕
         * - 区间：取相交各组起点最小值、终点最大值；
         * - 颜色：取前者（[a] 中先标注的既有高亮）色槽。已有高亮是用户先圈定的，
         *   视觉归属优先保留先标注者；新并入段只继承区间与批注，不覆盖原配色，
         *   避免合并后整条高亮变色；
         * - 批注：两段批注拼接，相同批注去重，空批注跳过；
         * - 标识：合并条目沿用前者（既有高亮）id。
         */
        fun merge(a: List<Highlight>, b: Highlight): List<Highlight> {
            val rest = mutableListOf<Highlight>()
            var merged = b
            for (h in a) {
                if (h.chapterIndex == b.chapterIndex && h.overlaps(merged)) {
                    merged = Highlight(
                        id = h.id,
                        chapterIndex = h.chapterIndex,
                        startOffset = minOf(h.startOffset, merged.startOffset),
                        endOffset = maxOf(h.endOffset, merged.endOffset),
                        colorSlot = h.colorSlot,
                        note = joinDistinctNotes(h.note, merged.note),
                    )
                } else {
                    rest.add(h)
                }
            }
            rest.add(merged)
            return rest
        }

        /** 批注拼接去重：空段跳过，相同批注只留一份，中间用全角竖线分隔。 */
        private fun joinDistinctNotes(first: String, second: String): String {
            val left = first.trim()
            val right = second.trim()
            return when {
                left.isEmpty() -> right
                right.isEmpty() -> left
                left == right -> left
                else -> "$left｜$right"
            }
        }
    }
}
