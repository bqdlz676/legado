package io.legado.app.core.host.battlemap

import kotlin.math.hypot

/**
 * 行军路径宿主（纯 JVM，无 IO / 协程 / 日志 / 随机 / 系统时钟）。
 *
 * 规则口径：
 * - 道路无向；路段里程 = 路阻系数 × 两端欧氏距离；Dijkstra 求起点到终点最短序列。
 * - 起点即终点：序列只含该点，里程 0.0，路段 0。
 * - 点位清单为空落 [BattlemapState.Empty]；端点不明、标识重复、系数为负判非法，落 Failed。
 * - 两址之间无通路（断链）落 [BattlemapState.Degraded]，序列留空等待补路。
 */
sealed interface BattlemapState {

    /** 正常求出最短路径。 */
    data class Ready(
        val route: MarchRoute,
    ) : BattlemapState

    /** 断链：两端点之间不存在通路；[reason] 记录所连两址。 */
    data class Degraded(
        val reason: String,
    ) : BattlemapState

    /** 点位清单为空，链路正常。 */
    data object Empty : BattlemapState

    /** 入参非法：携带可读原因，等待下一次演算恢复。 */
    data class Failed(
        val reason: String,
    ) : BattlemapState
}

/** 宿主显式状态枚举，供视觉层按态分流；与 [BattlemapState] 一一对应。 */
enum class BattlemapStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}

/**
 * 路径宿主：一次 [plan] 调用迁移一次状态；统计只读累计，不参与路径判定。
 */
class BattlemapHost {

    private var stats: BattlemapStats = BattlemapStats.Empty

    private var state: BattlemapState = BattlemapState.Empty

    /**
     * 演算 [origin] 到 [destination] 的最短行军序列；调用时刻 [nowMs] 由外部传入。
     * 返回迁移后的状态；非法入参不抛异常，落 Failed。
     */
    fun plan(
        points: List<Waypoint>,
        roads: List<Road>,
        origin: String,
        destination: String,
        nowMs: Long,
    ): BattlemapState {
        stats = stats.bumpProbe(nowMs)
        if (points.isEmpty()) {
            state = BattlemapState.Empty
            stats = stats.bumpMiss()
            return state
        }
        val invalid = validate(points, roads, origin, destination)
        if (invalid != null) {
            state = BattlemapState.Failed(invalid)
            stats = stats.bumpMiss()
            return state
        }
        if (origin == destination) {
            state = BattlemapState.Ready(MarchRoute(listOf(origin), 0.0, 0))
            stats = stats.bumpHit()
            return state
        }
        val coord = points.associateBy { it.id }
        val adj = points.associate { it.id to mutableListOf<Pair<String, Double>>() }
        for (r in roads) {
            val a = coord[r.from] ?: continue
            val b = coord[r.to] ?: continue
            val weight = r.coefficient * hypot(a.x - b.x, a.y - b.y)
            adj[r.from]?.add(r.to to weight)
            adj[r.to]?.add(r.from to weight)
        }
        val route = dijkstra(adj, origin, destination)
        if (route == null) {
            state = BattlemapState.Degraded("no road between $origin and $destination")
            stats = stats.bumpMiss()
            return state
        }
        state = BattlemapState.Ready(route)
        stats = stats.bumpHit()
        return state
    }

    /** 当前状态只读副本：外部拿不到可变引用，状态迁移只经 plan 收口一处。 */
    fun state(): BattlemapState = state

    /** 当前宿主显式状态：由内部状态映射出枚举供壳层分流，外部不直接改写状态机。 */
    fun stage(): BattlemapStage = when (state) {
        is BattlemapState.Ready -> BattlemapStage.Ready
        is BattlemapState.Degraded -> BattlemapStage.Degraded
        is BattlemapState.Empty -> BattlemapStage.Empty
        is BattlemapState.Failed -> BattlemapStage.Failed
    }

    /** 当前累计统计只读快照：计数字段不可变，调用方拿到副本不会反向改动宿主累计。 */
    fun stats(): BattlemapStats = stats

    private fun dijkstra(
        adj: Map<String, List<Pair<String, Double>>>,
        origin: String,
        destination: String,
    ): MarchRoute? {
        val dist = mutableMapOf<String, Double>(origin to 0.0)
        val prev = mutableMapOf<String, String>()
        val unvisited = adj.keys.toMutableSet()
        val inf = Double.POSITIVE_INFINITY
        while (unvisited.isNotEmpty()) {
            var current: String? = null
            var best = inf
            for (id in unvisited) {
                val d = dist[id] ?: inf
                if (d < best) {
                    best = d
                    current = id
                }
            }
            if (current == null || best.isInfinite()) break
            val u = current
            unvisited.remove(u)
            for ((v, weight) in adj[u].orEmpty()) {
                if (v in unvisited) {
                    val next = best + weight
                    if (next < (dist[v] ?: inf)) {
                        dist[v] = next
                        prev[v] = u
                    }
                }
            }
        }
        val total = dist[destination] ?: return null
        if (total.isInfinite()) return null
        val sequence = mutableListOf<String>()
        var cursor: String? = destination
        while (cursor != null) {
            sequence.add(cursor)
            if (cursor == origin) break
            cursor = prev[cursor]
        }
        if (sequence.last() != origin) return null
        sequence.reverse()
        return MarchRoute(sequence.toList(), total, sequence.size - 1)
    }

    private fun validate(
        points: List<Waypoint>,
        roads: List<Road>,
        origin: String,
        destination: String,
    ): String? {
        if (origin.isBlank()) return "origin must not be blank"
        if (destination.isBlank()) return "destination must not be blank"
        val ids = mutableSetOf<String>()
        for (p in points) {
            if (p.id.isBlank()) return "waypoint id must not be blank"
            if (!ids.add(p.id)) return "duplicate waypoint id: ${p.id}"
            if (!p.x.isFinite() || !p.y.isFinite()) return "waypoint ${p.id} coordinate not finite"
        }
        if (origin !in ids) return "origin unknown: $origin"
        if (destination !in ids) return "destination unknown: $destination"
        for (r in roads) {
            if (r.from !in ids) return "road endpoint unknown: ${r.from}"
            if (r.to !in ids) return "road endpoint unknown: ${r.to}"
            if (r.coefficient < 0.0) return "road ${r.from}-${r.to} coefficient negative: ${r.coefficient}"
            if (!r.coefficient.isFinite()) return "road ${r.from}-${r.to} coefficient not finite"
        }
        return null
    }
}
