package io.legado.app.core.host.marginclash

/**
 * 批注纵向冲突排布宿主：多条批注区间 → 互相重叠对数、依次下移 minGap 的外移距离。
 * 为什么用贪心下移：页边批注按纵向顺序逐条让位，先到先得，后到的整体下压，
 * 二阶影响：下移结果被引线模块当作注框新位置，故 finalTop 必须保持整数像素。
 * 适用条件：纯内存整数区间运算，不做 IO，不取系统时钟。
 */
class MarginclashHost {

    /**
     * 主入口：入参闸 → 超限截断 → 数原始重叠对 → 贪心逐条让位。
     * 反例边界：两条区间在边界相接（a.bottom == b.top）不算重叠；
     * 间距本就大于等于 minGap 的条目不产生 delta。
     */
    fun arrange(input: MarginclashInput): MarginclashResult {
        if (input.minGap < 0) {
            return MarginclashResult.Failed(
                code = MarginclashKey.CODE_GAP_NEGATIVE,
                reasonKey = MarginclashKey.KEY_GAP_NEGATIVE,
                nowMs = input.nowMs
            )
        }
        if (input.notes.isEmpty()) {
            return MarginclashResult.Empty(
                reasonKey = MarginclashKey.KEY_NOTE_EMPTY,
                nowMs = input.nowMs
            )
        }
        for (note in input.notes) {
            if (note.top < 0 || note.height < 0) {
                return MarginclashResult.Failed(
                    code = MarginclashKey.CODE_NOTE_NEGATIVE,
                    reasonKey = MarginclashKey.KEY_NOTE_NEGATIVE,
                    nowMs = input.nowMs
                )
            }
        }
        val seenIds = mutableSetOf<Int>()
        for (note in input.notes) {
            if (!seenIds.add(note.id)) {
                return MarginclashResult.Failed(
                    code = MarginclashKey.CODE_DUP_ID,
                    reasonKey = MarginclashKey.KEY_DUP_ID,
                    nowMs = input.nowMs
                )
            }
        }

        val truncated = input.notes.size > MarginclashKey.MAX_NOTES
        val kept = if (truncated) {
            input.notes.take(MarginclashKey.MAX_NOTES)
        } else {
            input.notes
        }
        val overlapPairs = countOverlapPairs(kept)
        val shifted = place(kept, input.minGap)
        val maxShift = shifted.maxShiftOrZero()

        if (truncated) {
            return MarginclashResult.Degraded(
                kept = shifted,
                droppedCount = input.notes.size - kept.size,
                reasonKey = MarginclashKey.KEY_TOO_MANY,
                nowMs = input.nowMs
            )
        }
        return MarginclashResult.Ready(
            overlapPairs = overlapPairs,
            shifted = shifted,
            maxShift = maxShift,
            movedCount = shifted.size,
            nowMs = input.nowMs
        )
    }

    /** 原始区间两两重叠计数，左闭右开：a.top < b.bottom && b.top < a.bottom。 */
    private fun countOverlapPairs(notes: List<MarginclashNote>): Int {
        var pairs = 0
        for (i in notes.indices) {
            val a = notes[i]
            val aBottom = a.top + a.height
            for (j in i + 1 until notes.size) {
                val b = notes[j]
                val bBottom = b.top + b.height
                if (a.top < bBottom && b.top < aBottom) {
                    pairs += 1
                }
            }
        }
        return pairs
    }

    /** 贪心让位：按原上沿排序，逐条与已放条目比对，撞间距就下压到对方下沿加 minGap。 */
    private fun place(notes: List<MarginclashNote>, minGap: Int): List<ShiftedEntry> {
        val ordered = notes.sortedWith(compareBy({ it.top }, { it.id }))
        val placedTop = mutableListOf<Int>()
        val placedBottom = mutableListOf<Int>()
        val shifted = mutableListOf<ShiftedEntry>()
        for (note in ordered) {
            var cursor = note.top
            for (k in placedTop.indices) {
                val bottom = placedBottom[k]
                if (cursor < bottom + minGap && cursor + note.height > placedTop[k]) {
                    cursor = bottom + minGap
                }
            }
            val delta = cursor - note.top
            if (delta > 0) {
                shifted.add(
                    ShiftedEntry(
                        id = note.id,
                        originalTop = note.top,
                        finalTop = cursor,
                        delta = delta
                    )
                )
            }
            placedTop.add(cursor)
            placedBottom.add(cursor + note.height)
        }
        return shifted
    }

    /** 重叠对数口径：Ready 给实测，其余状态记 0。 */
    fun pairsOf(result: MarginclashResult): Int = when (result) {
        is MarginclashResult.Ready -> result.overlapPairs
        is MarginclashResult.Degraded -> 0
        is MarginclashResult.Empty -> 0
        is MarginclashResult.Failed -> 0
    }

    private fun List<ShiftedEntry>.maxShiftOrZero(): Int {
        if (isEmpty()) return 0
        var m = 0
        for (entry in this) {
            if (entry.delta > m) m = entry.delta
        }
        return m
    }
}
