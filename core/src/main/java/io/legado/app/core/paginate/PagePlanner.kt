package io.legado.app.core.paginate

/**
 * 纯函数分页策略器（纯 JVM）：按每页容量把块清单顺序切分为连续页。
 *
 * 为什么归 core：分页计划是给定块清单与容量后的确定性分组，同输入两次调用逐字一致；
 * 不依赖布局测量、不读系统钟、不触 IO，时间戳由 [atMs] 入参传入。
 */
object PagePlanner {

    /**
     * 分页入口：[blocks] 每 [maxPerPage] 个块切一页，末尾余量不补空页。
     * 适用条件：[blocks] 非空且不含空白块；[maxPerPage] 为正整数。
     *
     * @param blocks 待分页块清单，顺序即阅读顺序
     * @param maxPerPage 每页块数，必须大于 0
     * @param atMs 装配时刻（毫秒），由上层入参传入，本层不取系统钟
     */
    fun paginate(blocks: List<String>, maxPerPage: Int, atMs: Long): PaginateResult {
        if (blocks.isEmpty()) {
            return PaginateResult.ItemsEmpty("待分页块列表为空，没有可分页内容")
        }
        if (maxPerPage <= 0) {
            return PaginateResult.CapacityInvalid("每页容量必须为正整数，当前 $maxPerPage")
        }
        blocks.forEachIndexed { index, block ->
            if (block.isBlank()) {
                return PaginateResult.BlockInvalid("第 $index 个块为空或全空白，无法独立成页")
            }
        }
        val pages = blocks.chunked(maxPerPage)
        return PaginateResult.Paginated(pages, pages.size, blocks.size, atMs)
    }
}
