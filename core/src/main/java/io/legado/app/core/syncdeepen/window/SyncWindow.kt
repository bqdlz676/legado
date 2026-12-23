package io.legado.app.core.syncdeepen.window

/**
 * 一次待同步的时间窗口：闭区间 [startMs, endMs]，毫秒时间戳全部由调用方入参，
 * 本件不读系统时钟。
 *
 * 为什么区间落成不可变数据类：窗口是纯计算裁决结果，调度层只消费不改写；
 * 可变区间会在合并 / 去重链路里被悄悄改动，难以回放。
 *
 * @param startMs 窗口起点（含）。
 * @param endMs 窗口终点（含）。
 * @param backtracked 是否处于时钟回拨兜底路径；true 表示区间基于安全口径而非上次成功时刻。
 * @param traces 本次窗口的裁决留痕，顺序与计算顺序一致。
 */
data class SyncWindow(
    val startMs: Long,
    val endMs: Long,
    val backtracked: Boolean,
    val traces: List<WindowTrace>,
) {
    /** 窗口宽度（毫秒）；终点早于起点时为负，调用方应先经 [WindowClock] 裁决。 */
    val spanMs: Long get() = endMs - startMs

    /**
     * 与另一窗口是否重叠（含首尾相接）。
     * 为什么相接也算重叠：相邻两段若各拉一次，接缝处条目会被重复同步，合并口径必须覆盖。
     */
    fun overlaps(other: SyncWindow): Boolean =
        other.startMs <= this.endMs && this.startMs <= other.endMs
}
