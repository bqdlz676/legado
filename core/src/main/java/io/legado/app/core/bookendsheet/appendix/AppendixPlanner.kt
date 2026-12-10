package io.legado.app.core.bookendsheet.appendix

/** 容量规划结果：kept 为装入附页的条目 key，pushed 为溢出推迟的条目 key，usedPages 为已用页数。 */
data class PlanResult(
    val kept: List<String>,
    val pushed: List<String>,
    val usedPages: Int
)

object AppendixPlanner {

    /**
     * 权重降序贪心装填：先装高权重条目，超预算者进 pushed 而非丢弃。
     * pageCapacity <= 0 兜底为 1，避免除零；budgetPages < 0 视同 0 页预算。
     */
    fun plan(entries: List<AppendixEntry>, budgetPages: Int, pageCapacity: Int): PlanResult {
        val capacity = if (pageCapacity <= 0) 1 else pageCapacity // 容量非法兜底 1 页/批
        val budget = if (budgetPages < 0) 0 else budgetPages
        val kept = mutableListOf<String>()
        val pushed = mutableListOf<String>()
        var usedPages = 0
        for (entry in entries.sortedByDescending { it.weight }) { // 高权重优先，贪心不回滚
            val pages = AppendixCapacity.pagesFor(entry.body, capacity)
            if (usedPages + pages <= budget) {
                kept += entry.key
                usedPages += pages
            } else {
                pushed += entry.key // 超预算只推迟不删除，保证正文信息不丢
            }
        }
        return PlanResult(kept, pushed, usedPages)
    }
}
