package io.legado.app.core.a2.march2

import kotlin.math.hypot

/**
 * 行军途经点。
 *
 * @param x 横坐标（推演单位）
 * @param y 纵坐标（推演单位）
 */
data class Waypoint(
    val x: Double,
    val y: Double,
)

/**
 * 行军折线结果快照。
 *
 * @param points 去重后的途经点序列；非法入参返空表
 * @param length 折线总里程（相邻点直线段累加）；非法或单点为 0
 * @param degenerate 相邻点重合被去重
 * @param invalid 点少于 2，构不成折线
 * @param removedCount 被去重的重合相邻点个数
 */
data class RoutePath(
    val points: List<Waypoint>,
    val length: Double,
    val degenerate: Boolean,
    val invalid: Boolean,
    val removedCount: Int,
)

/**
 * 路线编排器：校验点序列、去重相邻重合点并量算折线里程。
 *
 * 为什么重合点只去相邻而不全局去重：绕圈行军会合法回到同一地点，全局去重会把
 * 回路截断；相邻重合属于录入抖动，压成一点不改变走向。
 */
object RoutePlanner {

    /**
     * 由原始点序列 [raw] 成线：少于 2 点判 invalid 返空；相邻重合点去重并标 degenerate。
     */
    fun route(raw: List<Waypoint>): RoutePath {
        if (raw.size < 2) {
            return RoutePath(points = emptyList(), length = 0.0, degenerate = false, invalid = true, removedCount = 0)
        }

        val deduped = mutableListOf<Waypoint>()
        var removed = 0
        for (point in raw) {
            val last = deduped.lastOrNull()
            if (last != null && last.x == point.x && last.y == point.y) {
                removed++
                continue
            }
            deduped.add(point)
        }

        // 去重后只剩一点，说明整串原地踏步：同样构不成折线，按非法返空。
        if (deduped.size < 2) {
            return RoutePath(
                points = emptyList(),
                length = 0.0,
                degenerate = removed > 0,
                invalid = true,
                removedCount = removed,
            )
        }

        var length = 0.0
        for (i in 1 until deduped.size) {
            val a = deduped[i - 1]
            val b = deduped[i]
            length += hypot(b.x - a.x, b.y - a.y)
        }

        return RoutePath(
            points = deduped,
            length = length,
            degenerate = removed > 0,
            invalid = false,
            removedCount = removed,
        )
    }
}
