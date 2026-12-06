package io.legado.app.core.timelinedeepen.split

/**
 * 待跨年切开的事件（不可变纯数据，纯 JVM）。
 *
 * 为什么归 core：事件覆盖到哪些公历年、逐年切出几片，是给定年份区间后的纯规则切分；
 * 不读系统钟、不持视图状态，不 import `android.*` / `androidx.*` / `java.io.*` /
 * `java.time.*` / 协程 / 日志 / 随机。年份一律以整数数值入参。
 *
 * 〔边界口径〕
 * - 年份按闭区间计数：[startYear, endYear] 内公历年个数 = `endYear - startYear + 1`。
 * - 本件只做数值数轴：公元前记负数，不做「无公元 0 年」折算，也不做干支 / 年号换算；
 *   那部分口径归 chronicle 与 `timeline.EraAxisTicks`，本件不复制。
 * - 入参可能倒置（startYear > endYear）：归一取 [normalizedStart] / [normalizedEnd]，
 *   是否放行倒置事件归 [SplitEngine] 校验，本数据件只做承载与归一。
 */
data class SplitEvent(
    /** 事件回查键，确定性排序与结果回查都用它；判重由切分器收口。 */
    val id: String,
    /** 起始年（含，原始入参，可能大于 [endYear]）。 */
    val startYear: Int,
    /** 结束年（含，原始入参，可能小于 [startYear]）。 */
    val endYear: Int,
) {

    /** 归一后的起始年：倒置时取两端较小者，保证逐年遍历方向一致。 */
    val normalizedStart: Int
        get() = minOf(startYear, endYear)

    /** 归一后的结束年：倒置时取两端较大者，与 [normalizedStart] 配对。 */
    val normalizedEnd: Int
        get() = maxOf(startYear, endYear)

    /** 闭区间公历年个数；单点事件为 1，不参与除零。 */
    val yearCount: Int
        get() = normalizedEnd - normalizedStart + 1
}
