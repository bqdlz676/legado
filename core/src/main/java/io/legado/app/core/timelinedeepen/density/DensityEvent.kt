package io.legado.app.core.timelinedeepen.density

/**
 * 密度带输入事件（不可变纯数据，纯 JVM，零平台依赖）。
 *
 * 为什么归 core：某事件落在哪一桶、与桶重叠多少时长，是给定毫秒区间后的纯规则归集；
 * 不读系统钟、不持视图状态，不 import `android.*` / `androidx.*` / `java.io.*` /
 * `java.time.*` / 协程 / 日志 / 随机。时间一律以毫秒数值入参，本件不做时区换算。
 *
 * 〔边界口径〕
 * - 区间按半开归集：相邻事件 `endMs == next.startMs` 不算重叠，可分落相邻两桶。
 * - 入参可能给倒置区间（startMs > endMs）：本件不抛异常，归一为 [normalizedStart] /
 *   [normalizedEnd]；单点事件（两端相等）合法，时长记 0 但仍占其起点所在桶。
 * - [id] 为上层回查键；空串 / 重复串的拦截归 [DensityBand]，本数据件只做承载。
 */
data class DensityEvent(
    /** 事件回查键，确定性排序与结果回查都用它；判重由归集器收口。 */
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
