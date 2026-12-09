package io.legado.app.core.paginate.flow

/**
 * 分页流契约（sealed）：正常态给出按可用高切出的有序页跨度，每页记首尾块索引、行数与占高；
 * 三类边界态分别对应无块、可用高过小、孤行无法消除的降级，降级态仍带回已切出的页清单与原因。
 *
 * 为什么归 core：把测量后的块占高分配到各页是确定性装箱规则；不读系统钟、不触 IO、
 * 不持翻页状态，时间戳由 [atMs] 入参传入。
 */
sealed class FlowResult {

    /**
     * 分页成功：[pages] 顺序与块序一致，每页 [PageSpan.firstBlock]/[PageSpan.lastBlock]
     * 为页内首尾块索引；[totalPages]/[totalBlocks]/[totalLines] 为统计值；[atMs] 为
     * 上层传入的装配时刻。
     */
    data class Flowed(
        val pages: List<PageSpan>,
        val totalPages: Int,
        val totalBlocks: Int,
        val totalLines: Int,
        val atMs: Long,
    ) : FlowResult()

    /** 无块：待分配块清单为空，没有可切页内容，[reason] 说明入口为空。 */
    data class NoBlocks(val reason: String) : FlowResult()

    /** 可用高过小：高度非正，或连一行都放不下，[reason] 带高度与最小行高口径。 */
    data class HeightTooSmall(val reason: String) : FlowResult()

    /**
     * 孤行降级：页尾单行块无法下移到下一页（下一页剩余高度不足），孤行保留在原页；
     * [reason] 说明是哪一块、为何无法消除；已切出的 [pages] 仍随结果上交，不静默丢内容。
     */
    data class OrphanDegraded(
        val reason: String,
        val pages: List<PageSpan>,
        val totalPages: Int,
        val totalBlocks: Int,
        val totalLines: Int,
        val atMs: Long,
    ) : FlowResult()
}
