package io.legado.app.core.srsreview.queue

/**
 * 队列配额拆分：把已编排条目拆成老卡与新增卡两组，各自保持队列原序，便于分桶展示。
 * 纯函数：不改变条目内容，只做稳定分组。
 */
object QueueQuota {

    /**
     * @return Pair(老卡列表, 新增卡列表)；老卡 intervalDays>0，新卡 intervalDays==0；
     *         两组顺序均沿用入参原序，不做二次排序。
     */
    fun split(entries: List<QueueEntry>): Pair<List<QueueEntry>, List<QueueEntry>> {
        val oldCards = ArrayList<QueueEntry>()
        val newCards = ArrayList<QueueEntry>()
        for (entry in entries) {
            // 判定口径与 QueuePlanner 一致：intervalDays==0 即新卡，避免两处口径漂移
            if (entry.item.intervalDays == 0) newCards.add(entry) else oldCards.add(entry)
        }
        return oldCards to newCards
    }
}
