package io.legado.app.core.srsreview.queue

import io.legado.app.core.srsreview.item.ReviewItem

/**
 * 复习队列编排：从全量卡片里挑出到期卡，按到期时间升序排队，并按新老卡配额裁剪。
 * 纯函数：nowMs 由入参给定，不读系统时钟；limit<=0 视为不限总条数。
 */
object QueuePlanner {

    /**
     * @param items    全量卡片
     * @param nowMs    当前时间戳（毫秒），外部传入
     * @param limit    本次复习总条数上限，<=0 表示不限
     * @param newLimit 新增卡（intervalDays==0）条数上限；新卡先排队再被配额裁剪，老卡不受此限
     */
    fun plan(
        items: List<ReviewItem>,
        nowMs: Long,
        limit: Int,
        newLimit: Int
    ): List<QueueEntry> {
        // 只保留到期卡：dueAtMs<=nowMs；逾期时长为 nowMs - dueAtMs，刚到期为 0
        val dueEntries = items
            .filter { it.dueAtMs <= nowMs }
            .map { QueueEntry(it, nowMs - it.dueAtMs) }
            .sortedBy { it.item.dueAtMs } // 升序：最逾期的排最前，先救急

        val afterNewQuota = applyNewQuota(dueEntries, newLimit)

        // 总条数配额：limit<=0 不限；否则截断到前 limit 条，保证单次复习量可控
        return if (limit <= 0) afterNewQuota else afterNewQuota.take(limit)
    }

    /** 按 newLimit 裁剪新增卡，老卡全部保留；保持升序原序，配额只减不重排。 */
    private fun applyNewQuota(entries: List<QueueEntry>, newLimit: Int): List<QueueEntry> {
        var newSeen = 0
        val result = ArrayList<QueueEntry>(entries.size)
        for (entry in entries) {
            val isNew = entry.item.intervalDays == 0 // 新卡判定：间隔为 0 即尚未完成首答
            if (isNew) {
                if (newSeen >= newLimit) continue // 新卡已达配额：跳过后续新卡，老卡照常入队
                newSeen++
            }
            result.add(entry)
        }
        return result
    }
}
