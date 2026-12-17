package io.legado.app.core.terrain

import java.util.PriorityQueue
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

/**
 * 沙盘网格 A* 寻路内核（纯 JVM，零平台依赖）。
 *
 * 〔规格依据〕切片-20：「行军路线：沙盘区域用 A* 寻路 + 贴地金色锋芒」「推演引擎：
 * 沙盘区域走现有引擎（A* + 规则意图 + 兰彻斯特结算）」。本件只负责在高程网格上
 * 搜一条贴地路径；锋芒绘制、金粒子、阵营配色归视觉层，本件不碰渲染。
 *
 * 〔归属理由〕core/terrain 既有 TerrainSampler / TerrainLod 等纯数学地形件；网格
 * 拓扑、八邻域代价、坡度 toll、节点爆搜兜底全是只吃标量快照的纯函数，故收口同包，
 * 不进 ui 回放层。
 *
 * 〔代价口径〕边代价 = 平面步距 + 坡度权重 × 高程差绝对值：平面步距正交 1、对角 √2；
 * 上下坡都计入 toll（陡坡无论方向都减速），不区分爬升 / 下降。启发式取平面欧氏距离，
 * 因边代价 ≥ 平面步距而保持可采纳（不会高估真实代价）。
 *
 * 〔兜底口径〕节点展开数超过 [DEFAULT_MAX_EXPANDED_NODES] 或目标不可达时，不抛异常、
 * 不混未知地形：返回起终直线插值路径，[GridRoute.fallback] 置 true，原因记在
 * [GridRoute.reason]；被封禁格（[TerrainGrid.blocked]）一律不进入候选，起点 / 终点
 * 自身封禁也强制可通行（部队可由封锁格内外出发）。
 *
 * 〔确定性〕开放表按 f → g → 节点序号三级 tie-break，同一网格同一对起终多次调用结果一致。
 */
object GridPathfinder {

    /** 单次寻路展开节点上限：防爆内存 / 爆搜，超限走直线兜底。 */
    const val DEFAULT_MAX_EXPANDED_NODES: Int = 4096

    /** 坡度 toll 权重：高程差（米）计入边代价的倍率。 */
    const val SLOPE_WEIGHT: Double = 1.0

    /** 八邻域偏移（x 东向、y 南向）。 */
    private val NEIGHBORS: Array<IntArray> = arrayOf(
        intArrayOf(1, 0), intArrayOf(-1, 0), intArrayOf(0, 1), intArrayOf(0, -1),
        intArrayOf(1, 1), intArrayOf(1, -1), intArrayOf(-1, 1), intArrayOf(-1, -1),
    )

    /**
     * 在 [grid] 上搜 [start] → [end] 的贴地路径。
     *
     * @param maxExpandedNodes 展开节点上限，默认 [DEFAULT_MAX_EXPANDED_NODES]
     * @return 不可变路径结果；`fallback=true` 表示未搜到网格路径，输出直线兜底
     */
    fun find(
        start: GridNode,
        end: GridNode,
        grid: TerrainGrid,
        maxExpandedNodes: Int = DEFAULT_MAX_EXPANDED_NODES,
    ): GridRoute {
        val s = GridNode(
            x = start.x.coerceIn(0, grid.cols - 1),
            y = start.y.coerceIn(0, grid.rows - 1),
        )
        val e = GridNode(
            x = end.x.coerceIn(0, grid.cols - 1),
            y = end.y.coerceIn(0, grid.rows - 1),
        )
        if (s == e) {
            return GridRoute(
                nodes = listOf(s),
                points = project(listOf(s), grid),
                fallback = false,
                reason = "起终同点，路径单点",
                expandedCount = 0,
            )
        }

        val startIdx = grid.index(s.x, s.y)
        val endIdx = grid.index(e.x, e.y)
        val gScore = HashMap<Int, Double>()
        val cameFrom = HashMap<Int, Int>()
        val closed = HashSet<Int>()
        val open = PriorityQueue<Scored>(compareBy({ it.f }, { it.g }, { it.idx }))

        gScore[startIdx] = 0.0
        open.add(Scored(startIdx, heuristic(s, e), 0.0))

        var expanded = 0
        var reached = -1
        var capHit = false
        while (open.isNotEmpty()) {
            val current = open.poll()
            if (closed.contains(current.idx)) continue
            closed.add(current.idx)
            expanded += 1
            if (current.idx == endIdx) {
                reached = endIdx
                break
            }
            if (expanded >= maxExpandedNodes) {
                capHit = true
                break
            }
            val curX = current.idx % grid.cols
            val curY = current.idx / grid.cols
            for (offset in NEIGHBORS) {
                val nx = curX + offset[0]
                val ny = curY + offset[1]
                if (!grid.inBounds(nx, ny)) continue
                val nIdx = grid.index(nx, ny)
                if (closed.contains(nIdx)) continue
                if (grid.blockedAt(nx, ny) && nIdx != startIdx && nIdx != endIdx) continue
                val tentative = gScore[current.idx]!! + edgeCost(current.idx, nIdx, grid)
                if (tentative < (gScore[nIdx] ?: Double.POSITIVE_INFINITY)) {
                    cameFrom[nIdx] = current.idx
                    gScore[nIdx] = tentative
                    val node = GridNode(nx, ny)
                    open.add(Scored(nIdx, tentative + heuristic(node, e), tentative))
                }
            }
        }

        if (reached < 0) {
            val line = straightLine(s, e)
            val reason = if (capHit) {
                "展开节点达上限 $maxExpandedNodes，网格内未收敛，兜底直线"
            } else {
                "目标被封禁格隔断不可达，兜底直线"
            }
            return GridRoute(
                nodes = line,
                points = project(line, grid),
                fallback = true,
                reason = reason,
                expandedCount = expanded,
            )
        }

        val path = reconstruct(reached, cameFrom, grid)
        return GridRoute(
            nodes = path,
            points = project(path, grid),
            fallback = false,
            reason = "A* 寻路完成",
            expandedCount = expanded,
        )
    }

    /** 边代价：平面步距 + 坡度权重 × 高程差绝对值。 */
    private fun edgeCost(aIdx: Int, bIdx: Int, grid: TerrainGrid): Double {
        val ax = aIdx % grid.cols
        val ay = aIdx / grid.cols
        val bx = bIdx % grid.cols
        val by = bIdx / grid.cols
        val plan = hypot((bx - ax).toDouble(), (by - ay).toDouble())
        val climb = abs(grid.elevationAt(bx, by) - grid.elevationAt(ax, ay))
        return plan + SLOPE_WEIGHT * climb
    }

    /** 启发式：平面欧氏距离（可采纳，不高估）。 */
    private fun heuristic(a: GridNode, b: GridNode): Double =
        hypot((b.x - a.x).toDouble(), (b.y - a.y).toDouble())

    /** 回溯 cameFrom 得起终顺序节点列。 */
    private fun reconstruct(endIdx: Int, cameFrom: HashMap<Int, Int>, grid: TerrainGrid): List<GridNode> {
        val path = ArrayList<GridNode>()
        var cursor: Int? = endIdx
        while (cursor != null) {
            val idx = cursor
            path.add(GridNode(idx % grid.cols, idx / grid.cols))
            cursor = cameFrom[idx]
        }
        path.reverse()
        return path
    }

    /** 兜底直线：按较大位移方向逐格插值，含起终两点。 */
    private fun straightLine(start: GridNode, end: GridNode): List<GridNode> {
        val steps = max(abs(end.x - start.x), abs(end.y - start.y))
        if (steps == 0) return listOf(start)
        val nodes = ArrayList<GridNode>(steps + 1)
        for (t in 0..steps) {
            val x = start.x + (end.x - start.x) * t / steps
            val y = start.y + (end.y - start.y) * t / steps
            nodes.add(GridNode(x, y))
        }
        return nodes
    }

    /** 网格节点 → 经纬度双线性投影；网格无地理边界时返回空点列，节点列仍保留。 */
    private fun project(nodes: List<GridNode>, grid: TerrainGrid): List<TerrainLatLng> {
        val bounds = grid.bounds ?: return emptyList()
        val latSpan = bounds.northLat - bounds.southLat
        val lngSpan = bounds.eastLng - bounds.westLng
        return nodes.map { node ->
            val lat = if (grid.rows <= 1) {
                bounds.northLat
            } else {
                bounds.northLat - latSpan * node.y / (grid.rows - 1)
            }
            val lng = if (grid.cols <= 1) {
                bounds.westLng
            } else {
                bounds.westLng + lngSpan * node.x / (grid.cols - 1)
            }
            TerrainLatLng(lat, lng)
        }
    }

    /** 开放表条目：f 总分 / g 已走代价 / 节点序号，tie-break 保确定性。 */
    private data class Scored(val idx: Int, val f: Double, val g: Double)
}

/** 网格节点（不可变）：x 东向、y 南向，下标 0 起。 */
data class GridNode(val x: Int, val y: Int)

/** 网格地理边界（不可变）：北纬 / 南纬 / 西经 / 东经。 */
data class GeoBounds(
    val northLat: Double,
    val southLat: Double,
    val westLng: Double,
    val eastLng: Double,
)

/**
 * 地形网格（不可变快照）。
 *
 * @param cols 东向格数；[rows] 南向格数
 * @param elevation 高程（米），行主序，长度必须等于 cols × rows
 * @param blocked 封禁格（陡壁 / 水域拦断），true 不可通行；长度同 [elevation]
 * @param bounds 地理边界；null 表示纯平面网格，不投影经纬度
 */
class TerrainGrid(
    val cols: Int,
    val rows: Int,
    val elevation: DoubleArray,
    val blocked: BooleanArray = BooleanArray(cols * rows) { false },
    val bounds: GeoBounds? = null,
) {
    init {
        require(cols > 0 && rows > 0) { "网格尺寸必须为正整数" }
        require(elevation.size == cols * rows) { "高程数组长度 ${elevation.size} 与网格 ${cols}×${rows} 不符" }
        require(blocked.size == cols * rows) { "封禁数组长度 ${blocked.size} 与网格 ${cols}×${rows} 不符" }
    }

    fun index(x: Int, y: Int): Int = y * cols + x

    fun inBounds(x: Int, y: Int): Boolean = x in 0 until cols && y in 0 until rows

    fun elevationAt(x: Int, y: Int): Double = elevation[index(x, y)]

    fun blockedAt(x: Int, y: Int): Boolean = blocked[index(x, y)]
}

/**
 * 寻路结果（不可变）。
 *
 * @param nodes 网格节点列（起终顺序）
 * @param points 贴地经纬度点列；网格无边界时为空，消费方不得据空点列判失败
 * @param fallback true = 未搜到网格路径，[nodes] 为直线兜底
 * @param reason 裁决 / 兜底原因（中文短句，可直接展示）
 * @param expandedCount 实际展开节点数（爆搜观测口径）
 */
data class GridRoute(
    val nodes: List<GridNode>,
    val points: List<TerrainLatLng>,
    val fallback: Boolean,
    val reason: String,
    val expandedCount: Int,
)
