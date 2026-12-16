package io.legado.app.core.text.layout.excerpt

/**
 * 去重结果：保留下来的划线、被丢弃的重复条数。
 *
 * @property marks 去重后列表，保持首次出现的相对顺序。
 * @property dropped 被丢弃条数：同区间每多一条记 1，含被新保留位替换下来的旧条。
 */
data class MarkDedupResult(
    val marks: List<Mark>,
    val dropped: Int,
)

/**
 * 同区间划线去重：同章同区间只留一条。
 *
 * 〔保留优先级〕带批注者优先于无批注；同档（都带 / 都不带）留 `createdAt` 更早的；仍平手
 * 保留先遇到的那条，保证同一输入多次跑结果一致，不被遍历顺序随机翻供。
 * 〔为什么按区间判重〕同一段被反复划到是重复劳动，导出条目不该重复占位；批注是这段的附属信息，
 * 保留位优先选带批注的，避免把读者写的注丢掉。
 */
object MarkDedup {

    fun dedup(marks: List<Mark>): MarkDedupResult {
        val kept = mutableListOf<Mark>()
        var dropped = 0

        for (incoming in marks) {
            val incumbentIndex = kept.indexOfFirst { it.sameRangeAs(incoming) }
            if (incumbentIndex < 0) {
                kept.add(incoming)
                continue
            }
            val incumbent = kept[incumbentIndex]
            if (incoming.winsOver(incumbent)) {
                kept[incumbentIndex] = incoming
            }
            dropped += 1
        }

        return MarkDedupResult(marks = kept, dropped = dropped)
    }

    /** incoming 是否应当替换 incumbent；平手返回 false，保留先遇到的。 */
    private fun Mark.winsOver(other: Mark): Boolean {
        if (hasNote != other.hasNote) return hasNote
        if (createdAt != other.createdAt) return createdAt < other.createdAt
        return false
    }
}
