package io.legado.app.core.host.statsheet.agg

import io.legado.app.core.host.statsheet.window.StatsWindow

/**
 * 单个统计窗口内的累计增量：窗口 + 已折叠的 [ReadingDelta]。
 *
 * 越窗口径：一笔事件只有时刻落在本窗半开区间 `[startMs, endMs)` 内才允许并入；
 * 越窗直接抛 [IllegalArgumentException]，禁止静默丢弃、禁止跨窗挂账——
 * 错挂到别的窗会污染守恒校验与趋势对比，宁可早炸不留脏数据。
 *
 * @param window 本桶归属窗口。
 * @param delta 本桶当前累计增量。
 */
class DeltaBucket(
    val window: StatsWindow,
    val delta: ReadingDelta,
) {

    /**
     * 折叠一笔事件增量到本桶。
     *
     * @param atMs 事件时刻；必须落在本窗半开区间内。
     * @param increment 本笔增量。
     * @return 并入后的新桶（本实例不变）。
     * @throws IllegalArgumentException 事件时刻越出本窗区间时抛出。
     */
    fun record(atMs: Long, increment: ReadingDelta): DeltaBucket {
        require(window.contains(atMs)) {
            "事件时刻越出统计窗口: atMs=$atMs, window=[${window.startMs},${window.endMs})"
        }
        return DeltaBucket(window, delta + increment)
    }
}
