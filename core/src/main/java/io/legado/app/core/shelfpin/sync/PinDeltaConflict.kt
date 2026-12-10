package io.legado.app.core.shelfpin.sync

// 冲突记录：keptAtMs 为最终保留的时间戳；droppedAtMs 为被覆盖的较早时间戳，供上层排查同步冲突
data class PinConflict(
    val bookId: String,
    val keptAtMs: Long,
    val droppedAtMs: Long
)

/**
 * 冲突检测：找出同 bookId 下被覆盖的旧操作。
 */
object PinDeltaConflict {

    // 同 bookId 多条 delta 时按 atMs 排序，最新一条保留，其余逐条记为被覆盖；单条 bookId 不产生冲突
    fun detect(deltas: List<PinDelta>): List<PinConflict> {
        val conflicts = mutableListOf<PinConflict>()
        for ((bookId, group) in deltas.groupBy { it.bookId }) {
            if (group.size <= 1) continue
            val sorted = group.sortedBy { it.atMs }
            val kept = sorted.last()
            for (dropped in sorted.dropLast(1)) {
                conflicts.add(PinConflict(bookId, kept.atMs, dropped.atMs))
            }
        }
        return conflicts
    }
}
