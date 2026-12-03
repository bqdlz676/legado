package io.legado.app.core.globe

import kotlin.math.abs
import kotlin.math.hypot

/**
 * 势力疆界 · 多边形几何与套色索引内核（纯 JVM 纯函数，零平台依赖，不联网、不读图形库）。
 *
 * 归属理由：各势力疆界线（经纬点列）经端口投影到屏幕平面后，本件只出四类纯产物——
 * 多边形面积 / 质心（供标注落位取锚点）、自交检测与道格拉斯-普克简化、相邻势力共用边界
 * 线段去重（避免双重描边加深）、四色启发式套色索引；画布绘制、取色、文字测量、手势命中
 * 归上层另单，本文件不持有画布、不读平台上下文。
 *
 * 与同包两件参考件的分工（边界互不越界）：
 *  - [PaintedMapProjection]（W97 手绘投影）：管「示意图坐标 ↔ 真实经纬」拟合与朝向判别；
 *    本件不拟合地标、不校正朝向，输入已是合法经纬，经纬→屏幕的动作由上层经
 *    [TerritoryProjector] 端口注入，内核不绑定任何投影口径。
 *  - [MapLabelPlacement]（W52 标注落位）：管层级密度、矩形避让、沿线取位与遮挡隐藏；
 *    本件只把质心作为几何参考产出，不排密度、不做避让矩形、不问遮挡，质心交标注层消费。
 *  - 一句话：W97 校正示意图到经纬，W52 排地名怎么落，本件管疆界多边形的形状、关系与配色索引。
 *
 * 边界口径：空数据 / 点列不足 / 自交 / 层级越界 / 套色超上限一律进 sealed 结果，禁 `null`、
 * 禁默认值兜底、禁静默降级。确定性：全程无随机数、无外部状态，同输入两次逐位相同。
 */
object TerritoryLayerContract {

    /** 闭合环最少点数：多边形三点定面；少于 3 个走 [TerritoryInsufficientReason.LOOP_TOO_SHORT]。 */
    const val MIN_LOOP_POINTS: Int = 3

    /** 层级硬下限：与 [MapLabelPlacement.HARD_MIN_ZOOM]、[TileCoordinateContract.MIN_ZOOM] 同口径。 */
    const val HARD_MIN_ZOOM: Int = 0

    /** 层级硬上限：与 [MapLabelPlacement.HARD_MAX_ZOOM]、[TileCoordinateContract.MAX_ZOOM] 同口径；越界拒入不夹取。 */
    const val HARD_MAX_ZOOM: Int = 18

    /** 默认套色槽位数：四色启发式上界；相邻同色判据在 [greedyColor] 内执行。 */
    const val TerritoryLayerContract.DEFAULT_PALETTE_SIZE: Int = 4

    /** 默认 DP 简化阈值（屏幕平面单位）：点到参考线段垂直距离平方低于此值即抽掉。 */
    const val TerritoryLayerContract.DEFAULT_SIMPLIFY_EPS: Double = 1e-6

    /** 默认基础描边宽度（屏幕 px）；随层级放大的系数见 [strokeWidth]。 */
    const val TerritoryLayerContract.DEFAULT_BASE_STROKE_PX: Double = 1.5

    /** 退化多边形判据：有向面积绝对值低于此值，质心退化为顶点平均，不按形心公式除零。 */
    private const val DEGENERATE_AREA_EPS: Double = 1e-12

    /** 共用边界端点重合判据：两端点平面距离低于此值视为同一点，反向线段视为同一段。 */
    private const val COINCIDENT_EPS: Double = 1e-9

    /** 低层描边最薄系数：层级 0 乘此系数，高层回到 1.0，避免整球视野疆界线糊成一团。 */
    private const val MIN_STROKE_FACTOR: Double = 0.75

    /** 无套色占位索引：Conflicted 分支不分配配色，-1 显式标记，不混进合法槽位。 */
    private const val NO_COLOR: Int = -1

    /**
     * 主入口：势力疆界清单 + 层级 + 投影端口 + 配置 → 四态结果之一。
     * 输入列表不可变，函数内不就地修改；投影矩阵不属本件，由端口注入。
     */
    fun resolve(
        territories: List<TerritoryBoundary>,
        zoom: Int,
        projector: TerritoryProjector,
        config: TerritoryConfig = TerritoryConfig.Default,
    ): TerritoryLayerResult {
        // ① 空清单：无势力可成层，显式不足分支，不产空列表兜底。
        if (territories.isEmpty()) {
            return TerritoryLayerResult.InsufficientData(TerritoryInsufficientReason.NO_TERRITORIES)
        }

        // ② 层级硬边界：低于根层级或高于 18 级属非法请求，入口即拒，不静默夹到 18。
        if (zoom < HARD_MIN_ZOOM || zoom > HARD_MAX_ZOOM) {
            return TerritoryLayerResult.InsufficientData(TerritoryInsufficientReason.ZOOM_OUT_OF_RANGE)
        }

        // ③ 配置合法性：槽位 ≤0 无配色定义；DP 阈值为负/非有限无距离语义；描边 ≤0 线不可见。
        if (config.paletteSize < 1 || !config.simplifyEpsilon.isFinite() ||
            config.simplifyEpsilon < 0.0 || config.baseStrokePx <= 0.0
        ) {
            return TerritoryLayerResult.InsufficientData(TerritoryInsufficientReason.INVALID_CONFIG)
        }

        // ④ 逐势力校验：点列 <3 或坐标非有限，任一非法整体拒入，不跳过单条。
        territories.forEach { t ->
            if (t.loop.size < MIN_LOOP_POINTS) {
                return TerritoryLayerResult.InsufficientData(TerritoryInsufficientReason.LOOP_TOO_SHORT)
            }
            if (t.loop.any { !it.lat.isFinite() || !it.lng.isFinite() }) {
                return TerritoryLayerResult.InsufficientData(TerritoryInsufficientReason.NON_FINITE_COORD)
            }
        }

        // ⑤ 投影：经纬环 → 屏幕平面环；投影动作全走端口，内核不持有投影矩阵。
        val projected = territories.map { t ->
            t.loop.map { projector.project(it.lat, it.lng) }
        }

        // ⑥ 自交检测：非相邻边 proper crossing 即判自交；命中走 Conflicted，几何保留供复核。
        val intersections = mutableListOf<SelfIntersection>()
        territories.forEachIndexed { index, t ->
            intersections += findSelfIntersections(t.id, projected[index])
        }
        if (intersections.isNotEmpty()) {
            val conflictedLayers = projected.mapIndexed { index, loop ->
                buildLayer(territories[index], loop, zoom, config, NO_COLOR, emptyList())
            }
            return TerritoryLayerResult.Conflicted(
                layers = conflictedLayers,
                intersections = intersections,
                reason = TerritoryConflictReason.SELF_INTERSECTION,
            )
        }

        // ⑦ 道格拉斯-普克简化：抽掉贴近参考线段的冗余描点；被抽点数计入 dropped。
        val simplified = projected.map { douglasPeucker(it, config.simplifyEpsilon) }
        val dropped = projected.zip(simplified).sumOf { (raw, kept) -> raw.size - kept.size }

        // ⑧ 共用边界去重：两两势力比对未定向边集，反向重合段记为邻接；同一段只描一次。
        val neighbors = sharedNeighbors(simplified)

        // ⑨ 四色启发式着色：面积降序（同面积按原下标）贪心取最小未占用槽位；槽位不够走超上限。
        val areas = simplified.map { polygonArea(it) }
        val totalArea = areas.sum()
        val color = greedyColor(areas, neighbors, config.paletteSize)
            ?: return TerritoryLayerResult.InsufficientData(TerritoryInsufficientReason.PALETTE_OVERFLOW)

        val layers = simplified.mapIndexed { index, loop ->
            buildLayer(
                boundary = territories[index],
                loop = loop,
                zoom = zoom,
                config = config,
                colorIndex = color[index],
                sharedWith = neighbors[index].map { territories[it].id },
                area = areas[index],
                areaShare = if (totalArea > DEGENERATE_AREA_EPS) areas[index] / totalArea else 0.0,
            )
        }

        val palette = (0 until config.paletteSize).toList()
        return if (dropped > 0) {
            TerritoryLayerResult.Simplified(layers, dropped, TerritorySimplifyReason.DP_DROPPED_POINTS)
        } else {
            TerritoryLayerResult.Layered(layers, palette)
        }
    }

    // ─────────────────────────── 几何：面积 / 质心 ───────────────────────────

    /** 鞋带公式有向面积：Σ(xᵢ·yᵢ₊₁ − xᵢ₊₁·yᵢ) / 2；符号反映环绕方向，绝对值才是面积。 */
    private fun signedArea(loop: List<GeoPoint>): Double {
        var sum = 0.0
        val n = loop.size
        for (i in 0 until n) {
            val a = loop[i]
            val b = loop[(i + 1) % n]
            sum += a.x * b.y - b.x * a.y
        }
        return sum / 2.0
    }

    /** 多边形面积：鞋带有向面积取绝对值；退化环面积近零时调用方按顶点平均取质心。 */
    private fun polygonArea(loop: List<GeoPoint>): Double = abs(signedArea(loop))

    /**
     * 多边形质心：标准形心公式（有向面积为分母）；面积近零退化为顶点平均，避免除零溢出。
     * 确定性：不取样、不随机，同环两次质心逐位相同。
     */
    private fun polygonCentroid(loop: List<GeoPoint>): GeoPoint {
        val a = signedArea(loop)
        if (abs(a) <= DEGENERATE_AREA_EPS) {
            return GeoPoint(loop.sumOf { it.x } / loop.size, loop.sumOf { it.y } / loop.size)
        }
        var cx = 0.0
        var cy = 0.0
        val n = loop.size
        for (i in 0 until n) {
            val p = loop[i]
            val q = loop[(i + 1) % n]
            val cross = p.x * q.y - q.x * p.y
            cx += (p.x + q.x) * cross
            cy += (p.y + q.y) * cross
        }
        return GeoPoint(cx / (6.0 * a), cy / (6.0 * a))
    }

    // ─────────────────────────── 几何：自交检测 ───────────────────────────

    /** 二维叉积 (b−o)×(c−o)；符号判三点相对方位。 */
    private fun cross(o: GeoPoint, a: GeoPoint, b: GeoPoint): Double =
        (a.x - o.x) * (b.y - o.y) - (a.y - o.y) * (b.x - o.x)

    /** 两线段 proper crossing：四组方位异号共点；贴端点 / 共线接触不算自交（闭合环设计内）。 */
    private fun segmentsCross(a: GeoPoint, b: GeoPoint, c: GeoPoint, d: GeoPoint): Boolean {
        val d1 = cross(c, d, a)
        val d2 = cross(c, d, b)
        val d3 = cross(a, b, c)
        val d4 = cross(a, b, d)
        return ((d1 > 0.0 && d2 < 0.0) || (d1 < 0.0 && d2 > 0.0)) &&
            ((d3 > 0.0 && d4 < 0.0) || (d3 < 0.0 && d4 > 0.0))
    }

    /** 交点近似坐标：四点平均估读；只供复核回显，不参与几何计算。 */
    private fun crossingPoint(a: GeoPoint, b: GeoPoint, c: GeoPoint, d: GeoPoint): GeoPoint =
        GeoPoint((a.x + b.x + c.x + d.x) / 4.0, (a.y + b.y + c.y + d.y) / 4.0)

    /**
     * 环自交扫描：遍历非相邻边对；边 i 接 pᵢ→pᵢ₊₁，相邻边（含闭合回边）跳过。
     * 交叉逐条记 [SelfIntersection] 回显，供上层定位描点错误。
     */
    private fun findSelfIntersections(territoryId: String, loop: List<GeoPoint>): List<SelfIntersection> {
        val out = mutableListOf<SelfIntersection>()
        val n = loop.size
        for (i in 0 until n) {
            val a = loop[i]
            val b = loop[(i + 1) % n]
            for (j in i + 1 until n) {
                if (j == i + 1 || (i == 0 && j == n - 1)) continue
                val c = loop[j]
                val d = loop[(j + 1) % n]
                if (segmentsCross(a, b, c, d)) {
                    out += SelfIntersection(territoryId, crossingPoint(a, b, c, d), i, j)
                }
            }
        }
        return out
    }

    // ─────────────────────────── 几何：DP 简化 ───────────────────────────

    /** 两点距离平方；避免在 DP 循环里反复开方。 */
    private fun distSq(p: GeoPoint, q: GeoPoint): Double {
        val dx = p.x - q.x
        val dy = p.y - q.y
        return dx * dx + dy * dy
    }

    /** 点到线段（含端点投影）距离平方；退化线段退化为到端点距离。 */
    private fun perpDistSq(p: GeoPoint, a: GeoPoint, b: GeoPoint): Double {
        val dx = b.x - a.x
        val dy = b.y - a.y
        val len2 = dx * dx + dy * dy
        if (len2 <= COINCIDENT_EPS * COINCIDENT_EPS) return distSq(p, a)
        val t = ((p.x - a.x) * dx + (p.y - a.y) * dy) / len2
        val tc = t.coerceIn(0.0, 1.0)
        return distSq(p, GeoPoint(a.x + tc * dx, a.y + tc * dy))
    }

    /**
     * 道格拉斯-普克抽稀（自行实现，不依赖外部几何库）：栈式遍历保留首末点，距离参考段最远
     * 且超阈值的点入保留集，再向两端递归；阈值按平方距离比较免开方，首尾不抽。
     */
    private fun douglasPeucker(points: List<GeoPoint>, epsilon: Double): List<GeoPoint> {
        if (points.size < MIN_LOOP_POINTS) return points
        val eps2 = epsilon * epsilon
        val keep = BooleanArray(points.size)
        keep[0] = true
        keep[points.size - 1] = true
        val stack = ArrayDeque<Pair<Int, Int>>()
        stack.addLast(0 to points.size - 1)
        while (stack.isNotEmpty()) {
            val (lo, hi) = stack.removeLast()
            var maxDist = -1.0
            var idx = -1
            for (k in lo + 1 until hi) {
                val d = perpDistSq(points[k], points[lo], points[hi])
                if (d > maxDist) {
                    maxDist = d
                    idx = k
                }
            }
            if (idx >= 0 && maxDist > eps2) {
                keep[idx] = true
                stack.addLast(lo to idx)
                stack.addLast(idx to hi)
            }
        }
        return points.filterIndexed { i, _ -> keep[i] }
    }

    // ─────────────────────────── 关系：共用边界去重 ───────────────────────────

    /** 未定向边判等：两端点近重合即同段；反向重合视为同一段共用边界。 */
    private fun sameSegment(a: GeoPoint, b: GeoPoint, c: GeoPoint, d: GeoPoint): Boolean {
        val direct = hypot(a.x - c.x, a.y - c.y) < COINCIDENT_EPS &&
            hypot(b.x - d.x, b.y - d.y) < COINCIDENT_EPS
        val reversed = hypot(a.x - d.x, a.y - d.y) < COINCIDENT_EPS &&
            hypot(b.x - c.x, b.y - c.y) < COINCIDENT_EPS
        return direct || reversed
    }

    /** 邻接关系表：两两势力命中 ≥1 段未定向重合边即互为邻接；共用段渲染层只描一次。 */
    private fun sharedNeighbors(loops: List<List<GeoPoint>>): List<MutableList<Int>> {
        val adjacency = List(loops.size) { mutableListOf<Int>() }
        for (i in loops.indices) {
            for (j in i + 1 until loops.size) {
                if (sharesEdge(loops[i], loops[j])) {
                    adjacency[i] += j
                    adjacency[j] += i
                }
            }
        }
        return adjacency
    }

    /** 两环是否存在共用边：任一边对未定向重合即真；边数小，两两比对够用。 */
    private fun sharesEdge(a: List<GeoPoint>, b: List<GeoPoint>): Boolean {
        val aEdges = edgePairs(a)
        val bEdges = edgePairs(b)
        return aEdges.any { ae -> bEdges.any { be -> sameSegment(ae.first, ae.second, be.first, be.second) } }
    }

    /** 环 → 闭合边列表（末点回连首点）；边顺序与点列一致。 */
    private fun edgePairs(loop: List<GeoPoint>): List<Pair<GeoPoint, GeoPoint>> {
        val n = loop.size
        return List(n) { i -> loop[i] to loop[(i + 1) % n] }
    }

    // ─────────────────────────── 配色：四色启发式 ───────────────────────────

    /**
     * 贪心四色启发式：面积降序（同面积按原下标升序）先着色，取邻色未占用的最小槽位。
     * 四色定理保证平面图四色可染；这里是确定性贪心近似，槽位不足返回 null 走超上限分支。
     */
    private fun greedyColor(
        areas: List<Double>,
        neighbors: List<List<Int>>,
        paletteSize: Int,
    ): IntArray? {
        val color = IntArray(areas.size) { -1 }
        val order = areas.indices.sortedWith(compareByDescending<Int> { areas[it] }.thenBy { it })
        for (idx in order) {
            val used = neighbors[idx].filter { color[it] >= 0 }.map { color[it] }.toSet()
            val pick = (0 until paletteSize).firstOrNull { it !in used } ?: return null
            color[idx] = pick
        }
        return color
    }

    // ─────────────────────────── 组装：层快照与描边 ───────────────────────────

    /** 描边粗细随层级：低层收窄到 [MIN_STROKE_FACTOR] 系数，高层回基础宽度；层级入口已闸过。 */
    private fun strokeWidth(zoom: Int, basePx: Double): Double {
        val factor = MIN_STROKE_FACTOR + (1.0 - MIN_STROKE_FACTOR) *
            (zoom - HARD_MIN_ZOOM).toDouble() / (HARD_MAX_ZOOM - HARD_MIN_ZOOM)
        return basePx * factor
    }

    /** 单势力层快照组装：几何、面积占比、质心、槽位索引、邻接清单一次成型。 */
    private fun buildLayer(
        boundary: TerritoryBoundary,
        loop: List<GeoPoint>,
        zoom: Int,
        config: TerritoryConfig,
        colorIndex: Int,
        sharedWith: List<String>,
        area: Double = polygonArea(loop),
        areaShare: Double = 0.0,
    ): TerritoryLayer = TerritoryLayer(
        id = boundary.id,
        name = boundary.name,
        loop = loop,
        area = area,
        areaShare = areaShare,
        centroid = polygonCentroid(loop),
        colorIndex = colorIndex,
        strokeWidthPx = strokeWidth(zoom, config.baseStrokePx),
        sharedWith = sharedWith,
    )
}

// ─────────────────────────── 输入数据 ───────────────────────────

/**
 * 势力疆界输入（不可变快照）。
 * @param loop 闭合疆界经纬点列；< [TerritoryLayerContract.MIN_LOOP_POINTS] 走 LOOP_TOO_SHORT。
 */
data class TerritoryBoundary(
    val id: String,
    val name: String,
    val loop: List<GeoLatLng>,
)

/**
 * 经纬 → 屏幕平面投影端口（纯 JVM 函数式接口）。
 * 为什么用端口注入：投影矩阵属 GlobeProjection 域，疆界内核不直读投影网格；上层把当前
 * 视野投影结果以纯函数喂入，B 段可换任意投影实现，本内核不绑口径。
 */
fun interface TerritoryProjector {
    /** 经纬单点 → 屏幕平面二维点；返回坐标必须有限。 */
    fun project(lat: Double, lng: Double): GeoPoint
}

// ─────────────────────────── 输出数据 ───────────────────────────

/**
 * 单势力层快照（不可变）。
 * @param loop 投影并简化后的屏幕平面闭合环；顺序与输入点列一致
 * @param area 平面多边形面积（屏幕单位平方，鞋带公式）
 * @param areaShare 占全部势力面积比；总面积退化时为 0
 * @param centroid 多边形质心；供标注层取锚点，不做避让决策
 * @param colorIndex 套色槽位索引；Conflicted 分支为 -1 占位
 * @param strokeWidthPx 随层级算定的描边宽度；颜色与实际画笔归上层
 * @param sharedWith 邻接势力 id 清单；共用边界在渲染层只描一次
 */
data class TerritoryLayer(
    val id: String,
    val name: String,
    val loop: List<GeoPoint>,
    val area: Double,
    val areaShare: Double,
    val centroid: GeoPoint,
    val colorIndex: Int,
    val strokeWidthPx: Double,
    val sharedWith: List<String>,
)

/** 自交记录（不可变）：[edgeA]/[edgeB] 为交叉边下标（接 loop[edge]→loop[edge+1]），[point] 为交点估读。 */
data class SelfIntersection(
    val territoryId: String,
    val point: GeoPoint,
    val edgeA: Int,
    val edgeB: Int,
)

/** 自交原因枚举；几何仍保留，上层不得把自交环当合法疆界描边。 */
enum class TerritoryConflictReason {
    /** 环内非相邻边 proper crossing：描点串位或疆界回绕，需人工复核点列。 */
    SELF_INTERSECTION,
}

/** 简化原因枚举；几何产物仍可用，dropped 记录被 DP 抽掉的点数。 */
enum class TerritorySimplifyReason {
    /** 道格拉斯-普克抽掉了贴近参考线段的冗余描点。 */
    DP_DROPPED_POINTS,
}

/** 拒入原因枚举：数据 / 配置不足，未产出有效层，reason 说明拒入分支。 */
enum class TerritoryInsufficientReason {
    /** 势力清单为空：无势力可成层。 */
    NO_TERRITORIES,

    /** 单点列少于 [TerritoryLayerContract.MIN_LOOP_POINTS] 个顶点，多边形无定义。 */
    LOOP_TOO_SHORT,

    /** 经纬含 NaN / ±Infinite，几何计算无定义。 */
    NON_FINITE_COORD,

    /** 请求层级在硬边界 [TerritoryLayerContract.HARD_MIN_ZOOM, TerritoryLayerContract.HARD_MAX_ZOOM] 之外。 */
    ZOOM_OUT_OF_RANGE,

    /** 邻接关系所需槽位超过套色上限：贪心找不到未占用槽位，需扩槽位或重排邻接。 */
    PALETTE_OVERFLOW,

    /** 配置非法：槽位 ≤0、DP 阈值为负 / 非有限、描边宽度 ≤0。 */
    INVALID_CONFIG,
}

/** 疆界图层结果（sealed 四态；恒非 null，四态之外不抛异常、不返 `null`）。 */
sealed interface TerritoryLayerResult {

    /** 正常成层：无自交、未抽点，几何与配色索引齐备；[palette] 为可用槽位索引全集。 */
    data class Layered(
        val layers: List<TerritoryLayer>,
        val palette: List<Int>,
    ) : TerritoryLayerResult

    /** 自交分支：几何层回显供复核，[intersections] 逐条记录交叉边；不得当合法疆界描边。 */
    data class Conflicted(
        val layers: List<TerritoryLayer>,
        val intersections: List<SelfIntersection>,
        val reason: TerritoryConflictReason,
    ) : TerritoryLayerResult

    /** 简化分支：DP 抽掉冗余点，[dropped] 为抽掉点数；去重、配色照常完成。 */
    data class Simplified(
        val layers: List<TerritoryLayer>,
        val dropped: Int,
        val reason: TerritorySimplifyReason,
    ) : TerritoryLayerResult

    /** 数据 / 配置不足：未产出有效层，[reason] 说明拒入原因。 */
    data class InsufficientData(val reason: TerritoryInsufficientReason) : TerritoryLayerResult
}

/** 套色槽位 / DP 阈值 / 基础描边集中配置；阈值系数钉在这一处，调参只动本类。 */
data class TerritoryConfig(
    /** 套色槽位上限；<1 走 INVALID_CONFIG；四色启发式默认 [TerritoryLayerContract.DEFAULT_PALETTE_SIZE]。 */
    val paletteSize: Int = TerritoryLayerContract.DEFAULT_PALETTE_SIZE,
    /** DP 简化阈值（屏幕平面单位）；<0 或非有限走 INVALID_CONFIG。 */
    val simplifyEpsilon: Double = TerritoryLayerContract.DEFAULT_SIMPLIFY_EPS,
    /** 基础描边宽度（屏幕 px）；≤0 走 INVALID_CONFIG，层级系数在契约内算定。 */
    val baseStrokePx: Double = TerritoryLayerContract.DEFAULT_BASE_STROKE_PX,
) {
    companion object {
        /** 默认配置实例；单测可调参拷贝（copy）后传入。 */
        val Default: TerritoryConfig = TerritoryConfig()
    }
}
