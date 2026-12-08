package io.legado.app.core.shelfpin.sync

import io.legado.app.core.shelfpin.pin.PinEntry
import io.legado.app.core.shelfpin.pin.PinPlanner
import io.legado.app.core.shelfpin.pin.PinRelease

/**
 * 增量回放：把一批 delta 依次落到固定位列表上。
 */
object PinDeltaApply {

    // 按 atMs 升序回放；ADD 走置顶配额淘汰，REMOVE 解除固定；同一 bookId 后到覆盖先到
    fun apply(
        entries: List<PinEntry>,
        deltas: List<PinDelta>,
        maxSlots: Int
    ): List<PinEntry> {
        var current = entries
        for (delta in deltas.sortedBy { it.atMs }) {
            current = when (delta.op) {
                PinDelta.Op.ADD -> PinPlanner.place(current, delta.bookId, delta.atMs, maxSlots)
                PinDelta.Op.REMOVE -> PinRelease.remove(current, delta.bookId)
            }
        }
        return current
    }
}
