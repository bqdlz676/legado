package io.legado.app.core.host.searchflip

/**
 * 分页只读快照：总量、页大小、游标、当前页条目、是否还有下一页、是否到底。
 *
 * @param total 结果总条数
 * @param pageSize 每页条数；恒为正整数
 * @param cursor 当前页首条在全量结果中的下标
 * @param page 当前页条目词面，切片闭开区间 [cursor, cursor+pageSize)
 * @param hasMore 当前页之后是否还有未装载条目
 * @param isEnd 当前页是否已是最后一页
 * @param nowMs 回执时刻入参；本包不读系统钟，只原样留痕
 */
data class FlipState(
    val total: Int,
    val pageSize: Int,
    val cursor: Int,
    val page: List<String>,
    val hasMore: Boolean,
    val isEnd: Boolean,
    val nowMs: Long,
)

/**
 * 分页状态机输入事件封闭集合。
 *
 * 视觉层只把翻页动作与结果回执翻译成这些事件；游标推进、越界判定、到底标记
 * 全部收口在 [SearchflipHost]，渲染层不得自行切片。
 */
sealed interface FlipEvent {

    /** 装载全量结果并设定页大小；[nowMs] 由上游时间源注入。 */
    data class Seed(
        val titles: List<String>,
        val pageSize: Int,
        val nowMs: Long,
    ) : FlipEvent

    /** 翻到下一页：游标按页大小前移一页。 */
    data object Next : FlipEvent

    /** 翻回上一页：游标按页大小后移一页。 */
    data object Prev : FlipEvent

    /** 直接跳页：游标落到指定下标；负下标被拦截。 */
    data class Goto(
        val cursor: Int,
    ) : FlipEvent

    /** 清空结果与游标。 */
    data object Clear : FlipEvent

    /** 复位：回到初始空态；累计统计不清零。 */
    data object Reset : FlipEvent
}
