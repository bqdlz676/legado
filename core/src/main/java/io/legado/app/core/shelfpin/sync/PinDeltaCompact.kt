package io.legado.app.core.shelfpin.sync

/**
 * 增量压缩：合并同一 bookId 的重复操作，减少回放负担。
 */
object PinDeltaCompact {

    // 同 bookId 只留 atMs 最大一条；用 LinkedHashMap 保留首次出现的原顺序，避免压缩后列表重排
    fun compact(deltas: List<PinDelta>): List<PinDelta> {
        val best = LinkedHashMap<String, PinDelta>()
        for (delta in deltas) {
            val prev = best[delta.bookId]
            if (prev == null || delta.atMs > prev.atMs) {
                best[delta.bookId] = delta
            }
        }
        return best.values.toList()
    }
}
