package io.legado.app.core.timeline.lane

/**
 * 泳道输入事件（不可变纯数据，纯 JVM，零平台依赖）。
 *
 * 为什么归 core：时间区间是否重叠、落在哪一道，是给定毫秒区间后的纯规则判定；不读系统
 * 钟、不持视图状态，不 import `android.*` / `androidx.*` / `java.io.*` / `java.time.*`
 * / 协程 / 日志 / 随机。时间一律以毫秒数值入参，本件不做任何时区换算。
 *
 * 〔边界口径〕
 * - 区间按闭区间处理：相邻事件 `endMs == next.startMs` 不算重叠，可落同一道。
 * - 入参可能给倒置区间（startMs > endMs）：本件不抛异常，归一为 [normalizedStart] /
 *   [normalizedEnd]；单点事件（两端相等）合法，单独占一道。
 * - [id] 为上层回查键；空串 / 重复串的拦截归 [LaneAssigner]，本数据件只做承载。
 */
data class LaneEvent(
    /** 事件回查键，确定性排序与结果回查都用它；判重由分配器收口。 */
    val id: String,
    /** 区间起始毫秒（原始入参，可能大于 [endMs]，归一取 [normalizedStart]）。 */
    val startMs: Long,
    /** 区间结束毫秒（原始入参，可能小于 [startMs]，归一取 [normalizedEnd]）。 */
    val endMs: Long,
) {

    /** 归一后的区间起点：倒置时取两端较小者，保证后续比较方向一致。 */
    val normalizedStart: Long
        get() = if (startMs <= endMs) startMs else endMs

    /** 归一后的区间终点：倒置时取两端较大者，与 [normalizedStart] 配对使用。 */
    val normalizedEnd: Long
        get() = if (startMs >= endMs) startMs else endMs

    /** 区间跨度（毫秒）；单点事件跨度为 0，不参与除零。 */
    val durationMs: Long
        get() = normalizedEnd - normalizedStart
}
