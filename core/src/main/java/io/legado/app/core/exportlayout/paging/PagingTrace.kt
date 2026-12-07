package io.legado.app.core.exportlayout.paging

/**
 * 分页留痕封闭族：孤行回收、末页填充、非法入参、空输入分别留结论。
 *
 * 为什么回收与填充分开留痕：前者是段内首尾行保护，后者是末页饱满度调整，
 * 触发条件与统计口径不同，回查时不能合并成一条「版式调整」。
 */
sealed interface PagingTrace {

    /** 孤行回收：页底残尾行被挪到下一页页首；[pageIndex] 为发生页，[moved] 为挪行数。 */
    data class WidowRecovered(val pageIndex: Int, val moved: Int) : PagingTrace

    /** 末页填充：末页行数不足下限，从前页尾拉回；[pulled] 为拉回行数。 */
    data class LastPageFilled(val pulled: Int) : PagingTrace

    /** 入参非法（每页行数 ≤0 或填充下限 ≤0）；不出分页结果。 */
    data class InvalidParameter(val reason: String) : PagingTrace

    /** 空输入：无行可排。 */
    object EmptyInput : PagingTrace
}
