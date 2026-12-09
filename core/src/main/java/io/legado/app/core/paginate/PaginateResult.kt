package io.legado.app.core.paginate

/**
 * 分页策略结果（sealed）：正常态给出按容量切分的有序页计划；边界态带非空 [reason]，
 * 空输入、非法容量、坏块均显式分流，不造空白占位页。
 *
 * 为什么归 core：页计划只依赖块清单与每页容量，是确定性切分规则；不触测量、不读时钟，
 * 时间戳由 [atMs] 入参传入，本层不解释时钟来源。
 */
sealed class PaginateResult {

    /** 分页成功：[pages] 顺序与原块清单一致，每页块数不超过容量；[totalPages]/[totalItems] 为统计值。 */
    data class Paginated(
        val pages: List<List<String>>,
        val totalPages: Int,
        val totalItems: Int,
        val atMs: Long,
    ) : PaginateResult()

    /** 块清单为空：没有可分页内容，[reason] 说明入口为空。 */
    data class ItemsEmpty(val reason: String) : PaginateResult()

    /** 每页容量非法：容量必须为正整数，[reason] 带传入取值。 */
    data class CapacityInvalid(val reason: String) : PaginateResult()

    /** 存在坏块：空串或全空白块无法独立成页，[reason] 带块序号。 */
    data class BlockInvalid(val reason: String) : PaginateResult()
}
