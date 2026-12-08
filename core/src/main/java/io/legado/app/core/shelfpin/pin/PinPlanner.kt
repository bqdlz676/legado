package io.legado.app.core.shelfpin.pin

/**
 * 置顶规划：决定一本新书固定后的槽位列表。
 */
object PinPlanner {

    // 置顶：已在位先移除再置顶（避免同书重复占位）；超限淘汰 pinnedAtMs 最旧者；maxSlots<=0 视为不限
    fun place(
        existing: List<PinEntry>,
        bookId: String,
        nowMs: Long,
        maxSlots: Int
    ): List<PinEntry> {
        val without = existing.filterNot { it.bookId == bookId } // 先移除旧条目，保证 bookId 唯一
        val withNew = listOf(PinEntry(bookId = bookId, pinnedAtMs = nowMs, slot = 0)) + without
        if (maxSlots <= 0 || withNew.size <= maxSlots) {
            return renumber(withNew)
        }
        // 超限：按 pinnedAtMs 升序稳定淘汰最旧；同时间戳保留原序，结果确定可复现
        val survivors = withNew
            .mapIndexed { index, entry -> index to entry }
            .sortedWith(compareBy({ it.second.pinnedAtMs }, { it.first }))
            .takeLast(maxSlots)
            .map { it.second }
        val survivorIds = survivors.map { it.bookId }.toSet()
        return renumber(withNew.filter { it.bookId in survivorIds })
    }

    // slot 从 0 起连续重排，避免淘汰后出现空洞编号
    private fun renumber(entries: List<PinEntry>): List<PinEntry> =
        entries.mapIndexed { index, entry -> entry.copy(slot = index) }
}
