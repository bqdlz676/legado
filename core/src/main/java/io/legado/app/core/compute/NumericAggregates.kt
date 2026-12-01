package io.legado.app.core.compute

import kotlin.math.max

/**
 * 数值 / 区间聚合（纯函数内核，零状态、零平台依赖）。
 *
 * 为什么归 core：区间合并、进度归一化是纯算术规则，可在纯 JVM 下单测；不读时钟、
 * 不读配置、不抛业务异常，非法输入落明确兜底值。
 */
object NumericAggregates {

    /**
     * 合并区间列表：按起点排序后，重叠或首尾相接的区间并成一条；返回按起点升序的结果。
     *
     * 边界口径：
     * - 空列表 → 空列表；
     * - 起止倒置的区间由 [TimeInterval.of] 归一，本函数不二次交换；
     * - 相接（后区间起点 == 前区间终点）也合并为一条；
     * - 同一区间重复出现不会堆叠（合并后只留一条）。
     */
    fun mergeIntervals(intervals: List<TimeInterval>): List<TimeInterval> {
        if (intervals.isEmpty()) return emptyList()
        val sorted = intervals.sortedWith(compareBy({ it.startMs }, { it.endMs }))
        val out = mutableListOf<TimeInterval>()
        var current = sorted.first()
        for (next in sorted.drop(1)) {
            current = if (next.startMs <= current.endMs) {
                TimeInterval(current.startMs, max(current.endMs, next.endMs))
            } else {
                out += current
                next
            }
        }
        out += current
        return out
    }

    /**
     * 进度归一化：把 `[min, max]` 区间内的原始值压到 `[0f, 1f]`，越界夹紧。
     *
     * 边界口径：
     * - `raw` / `min` / `max` 为 NaN → 返回 0f（不传播 NaN 给视觉侧）；
     * - `max <= min`（退化区间）→ 返回 0f（无进度语义，不做除零）；
     * - `raw < min` → 0f；`raw > max` → 1f；
     * - 入参为 Inf 时按夹紧口径处理，结果落在 [0, 1]。
     */
    fun normalizeProgress(raw: Float, min: Float, max: Float): Float {
        if (raw.isNaN() || min.isNaN() || max.isNaN()) return 0f
        if (max <= min) return 0f
        val t = (raw - min) / (max - min)
        return t.coerceIn(0f, 1f)
    }
}

/**
 * 闭区间（epoch 毫秒，不可变）。
 *
 * 构造器保留原始起止；倒置区间请走 [of] 工厂交换归一，避免调用方各写一套比较口径。
 */
data class TimeInterval(
    val startMs: Long,
    val endMs: Long,
) {
    companion object {
        /** 区间工厂：`start > end` 时交换两端，保证返回值起点 ≤ 终点。 */
        fun of(startMs: Long, endMs: Long): TimeInterval =
            if (startMs <= endMs) TimeInterval(startMs, endMs) else TimeInterval(endMs, startMs)
    }
}
