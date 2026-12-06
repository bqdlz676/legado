package io.legado.app.core.globe

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.hypot
import kotlin.math.min

/**
 * 行军路线折线与沿线标注避让内核（纯 JVM 纯函数，零平台依赖）。
 *
 * 〔本件定位〕给定一帧行军节点序列（二维世界 / 屏幕坐标口径由上层定），只做几何：拐点
 * 圆弧化（保留原节点）、末段方向箭头按方向与长度等比排布、沿路线法向左右分档的标注候选位
 * 与逐档塌缩避让、多路线并行的平行线带间距偏移、共线段与自交检测合并。着色、描边、动画、
 * 文字测量、手势命中归渲染 / 皮肤层；本文件不持有运行时状态、不读平台上下文。
 *
 * 〔与 W52 / W117 的分工·冻结〕W52 [MapLabelPlacement] 管类别优先级、层级密度档位与同类
 * 矩形互斥；本件不判类别、不排优先级，只出「标注可放路线法向哪一侧、哪一档」的候选位交上层，
 * 最终落位 / 隐藏由 W52 与视觉链消费。W117 [io.legado.app.core.campaign.MarchSchedule]
 * 算逐日里程、粮草与抵达日程；本件不推演日程、不算粮账，只把给定可走节点序列画成折线几何，
 * 节点语义（出发 / 宿营 / 目标）由上层回灌。
 *
 * 〔边界口径〕节点 <2、坐标非有限、圆角半径 ≤0、标注档位 ≤0、并行偏移越界等非法输入进
 * [RouteResult.InsufficientData]；自交 / 共线段进 [RouteResult.Merged]；重合并行路线进
 * [RouteResult.Offset]；正常出折线进 [RouteResult.Routed]。全程无随机数，同输入两次逐位相同。
 */
object RoutePolyline {

    /** 退化段长度阈值（坐标单位）：段长低于此值视为重合点，不参与圆角 / 箭头计算。 */
    const val DEGENERATE_EPS: Double = 1e-9

    /** 默认拐点圆角半径（坐标单位）；单测经 [RouteGeometryConfig.copy] 覆盖。 */
    const val DEFAULT_CORNER_RADIUS: Double = 12.0

    /** 默认法向相邻档间距（坐标单位）：档与档之间中心线净距。 */
    const val DEFAULT_NORMAL_OFFSET: Double = 14.0

    /** 默认每侧标注候选档位数；≤0 落 INVALID_LABEL_TIERS 分支。 */
    const val DEFAULT_TIERS_PER_SIDE: Int = 3

    /** 默认并行带间距（坐标单位）：相邻并行路线中心线法向净距。 */
    const val DEFAULT_PARALLEL_BAND: Double = 10.0

    /** 默认并行带数硬上限：超出走并行偏移越界分支，不静默夹到末带。 */
    const val DEFAULT_MAX_PARALLEL_BANDS: Int = 4

    /** 默认末段箭头支数；≤0 落 INVALID_ARROW_COUNT 分支。 */
    const val DEFAULT_ARROWS_ON_LAST: Int = 2

    /** 默认标注估算宽（坐标单位）：候选位矩形避让用。 */
    const val DEFAULT_LABEL_WIDTH: Double = 48.0

    /** 默认标注估算高（坐标单位）。 */
    const val DEFAULT_LABEL_HEIGHT: Double = 20.0

    /** 重合判定容差（坐标单位）：对应点距小于此值视为完全重合，走并行偏移分支。 */
    const val COINCIDENCE_EPS: Double = 1e-6

    /** 共线判定容差（坐标单位）：点到直线距离小于此值视为落在同一直线上。 */
    const val COLLINEAR_EPS: Double = 1e-6

    /** 箭头长度占末段单槽长度比例；单支另封顶 [MAX_ARROW_LENGTH]。 */
    const val ARROW_LENGTH_SHARE: Double = 0.6

    /** 单支箭头长度上限（坐标单位），避免长段被一支箭头占满变成整条线段。 */
    const val MAX_ARROW_LENGTH: Double = 18.0

    // ─────────────────────────── 入口 ───────────────────────────

    /**
     * 规划单条路线：校验 → 圆角折线 → 自交检测 → 末段箭头 → 标注候选位。
     * @param occupied 本帧已占用标注矩形；候选位逐档与此列表塌缩避让。
     */
    fun plan(
        nodes: List<RouteNode>,
        config: RouteGeometryConfig = RouteGeometryConfig.Default,
        occupied: List<RouteRect> = emptyList(),
    ): RouteResult {
        validate(nodes, config)?.let { return RouteResult.InsufficientData(it) }
        val shape = buildRoundedShape(nodes, config.cornerRadius)

        // ① 自交先于箭头 / 标注：拓扑存疑时交叉段并入共享清单收口。
        val selfCrossings = detectSelfIntersections(shape.points)
        if (selfCrossings.isNotEmpty()) {
            return RouteResult.Merged(
                polyline = shape,
                sharedSegments = selfCrossings,
                reason = "路线存在 ${selfCrossings.size} 处自交，交叉段并入共享清单",
            )
        }

        val arrows = placeLastSegmentArrows(shape.points, config)
        val labels = placeLabelSlots(shape.points, config, occupied)
        return RouteResult.Routed(polyline = shape, labels = labels, arrows = arrows)
    }

    /**
     * 规划多条并行路线：按请求顺序逐条落位，结果与请求顺序逐位对齐。完全重合者平移到并行带
     * （[RouteResult.Offset]）；共线重叠者并入共享段清单（[RouteResult.Merged]）；其余
     * [RouteResult.Routed]。
     */
    fun planParallel(
        requests: List<RouteRequest>,
        config: RouteGeometryConfig = RouteGeometryConfig.Default,
    ): List<RouteResult> {
        val results = mutableListOf<RouteResult>()
        val planned = mutableListOf<RouteShape>()

        requests.forEachIndexed { index, request ->
            validate(request.nodes, config)?.let {
                results += RouteResult.InsufficientData(it)
                return@forEachIndexed
            }
            if (index > config.maxParallelBands) {
                results += RouteResult.InsufficientData(RouteInsufficientReason.PARALLEL_SHIFT_OUT_OF_BOUNDS)
                return@forEachIndexed
            }

            val shape = buildRoundedShape(request.nodes, config.cornerRadius)
            val selfCrossings = detectSelfIntersections(shape.points)
            if (selfCrossings.isNotEmpty()) {
                results += RouteResult.Merged(
                    polyline = shape,
                    sharedSegments = selfCrossings,
                    reason = "路线「${request.routeId}」存在自交，交叉段并入共享清单",
                )
                planned += shape
                return@forEachIndexed
            }

            // ② 先判完全重合（偏移）再判共线（合并）；顺序不可互换：重合天然共线，先判共线
            //    会把应偏移的平行线错并进共享清单。
            val coincidentWith = planned.indexOfFirst { coincides(shape.points, it.points) }
            if (coincidentWith >= 0) {
                val band = coincidentWith + 1
                if (band > config.maxParallelBands) {
                    results += RouteResult.InsufficientData(RouteInsufficientReason.PARALLEL_SHIFT_OUT_OF_BOUNDS)
                    return@forEachIndexed
                }
                val shift = parallelShift(shape.points, band, config.bandSpacingPx)
                results += RouteResult.Offset(
                    polyline = shiftPolyline(shape, shift),
                    shift = shift,
                    reason = "路线「${request.routeId}」与在先路线 #$coincidentWith 重合，平移至第 $band 并行带",
                )
                planned += shape
                return@forEachIndexed
            }

            val shared = detectSharedSegments(shape.points, planned)
            if (shared.isNotEmpty()) {
                results += RouteResult.Merged(
                    polyline = shape,
                    sharedSegments = shared,
                    reason = "路线「${request.routeId}」与在先路线共线重叠 ${shared.size} 段",
                )
                planned += shape
                return@forEachIndexed
            }

            val arrows = placeLastSegmentArrows(shape.points, config)
            val labels = placeLabelSlots(shape.points, config, emptyList())
            results += RouteResult.Routed(polyline = shape, labels = labels, arrows = arrows)
            planned += shape
        }
        return results.toList()
    }

    // ─────────────────────────── 数据闸门 ───────────────────────────

    /** 数据闸门：返回拒入原因即 InsufficientData；null = 字段齐备可进几何计算。 */
    private fun validate(nodes: List<RouteNode>, config: RouteGeometryConfig): RouteInsufficientReason? {
        if (nodes.size < 2) return RouteInsufficientReason.INSUFFICIENT_NODES
        if (nodes.any { !it.x.isFinite() || !it.y.isFinite() }) return RouteInsufficientReason.NON_FINITE_COORD
        if (config.cornerRadius <= 0.0) return RouteInsufficientReason.INVALID_CORNER_RADIUS
        if (config.tiersPerSide <= 0) return RouteInsufficientReason.INVALID_LABEL_TIERS
        if (config.normalOffsetPx <= 0.0) return RouteInsufficientReason.INVALID_NORMAL_OFFSET
        if (config.arrowsOnLastSegment <= 0) return RouteInsufficientReason.INVALID_ARROW_COUNT
        if (config.labelWidth <= 0.0 || config.labelHeight <= 0.0) return RouteInsufficientReason.INVALID_LABEL_SIZE
        if (config.bandSpacingPx <= 0.0 || config.maxParallelBands < 1) return RouteInsufficientReason.INVALID_PARALLEL_CONFIG
        return null
    }

    // ─────────────────────────── 圆角折线 ───────────────────────────

    /**
     * 拐点圆弧化：原节点全部保留；每个内拐点沿两侧边各退一段切距，切距由圆角半径、两侧边长
     * 与转角共同取小——边越短、转角越急，切距与半径越小，避免圆角吃光短边或在 U 形弯外翻。
     */
    private fun buildRoundedShape(nodes: List<RouteNode>, radius: Double): RouteShape {
        val pts = nodes.map { GeoPoint(it.x, it.y) }
        if (pts.size == 2) return RouteShape(points = pts, corners = emptyList())

        val out = mutableListOf<GeoPoint>(pts.first())
        val corners = mutableListOf<RouteCorner>()

        for (i in 1 until pts.size - 1) {
            val a = pts[i - 1]
            val p = pts[i]
            val b = pts[i + 1]
            val lenIn = hypot(p.x - a.x, p.y - a.y)
            val lenOut = hypot(b.x - p.x, b.y - p.y)

            // 退化邻边：邻段长度不足阈值时圆角无意义，节点原样保留，不猜切距。
            if (lenIn < DEGENERATE_EPS || lenOut < DEGENERATE_EPS) {
                out += p
                corners += RouteCorner(nodeIndex = i, radius = 0.0, cutIn = p, cutOut = p)
                continue
            }

            val ux = (p.x - a.x) / lenIn
            val uy = (p.y - a.y) / lenIn
            val vx = (b.x - p.x) / lenOut
            val vy = (b.y - p.y) / lenOut
            val cosT = (ux * vx + uy * vy).coerceIn(-1.0, 1.0)
            val turn = acos(cosT)

            // 边长口径：切距不超任一侧边长一半；转角口径：直行 turn≈0 半径取满，急转 turn→π
            // 半径压到趋近 0。两口径取小。
            val sideLimit = min(lenIn, lenOut)
            val sideScale = min(1.0, sideLimit / radius)
            val turnScale = 1.0 - turn / PI
            val r = radius * min(sideScale, turnScale)
            val t = minOf(r, lenIn / 2.0, lenOut / 2.0)

            val cutIn = GeoPoint(p.x - ux * t, p.y - uy * t)
            val cutOut = GeoPoint(p.x + vx * t, p.y + vy * t)
            out += cutIn
            out += p
            out += cutOut
            corners += RouteCorner(nodeIndex = i, radius = r, cutIn = cutIn, cutOut = cutOut)
        }

        out += pts.last()
        return RouteShape(points = out.toList(), corners = corners.toList())
    }

    // ─────────────────────────── 末段箭头 ───────────────────────────

    /**
     * 末段箭头：支数按配置沿末段弧长等比切槽，方向取末段单位切向；长度取单槽长 ×
     * [ARROW_LENGTH_SHARE] 并封顶 [MAX_ARROW_LENGTH]。末段退化时不出箭头，不造零长度方向。
     */
    private fun placeLastSegmentArrows(points: List<GeoPoint>, config: RouteGeometryConfig): List<RouteArrow> {
        val a = points[points.size - 2]
        val b = points.last()
        val len = hypot(b.x - a.x, b.y - a.y)
        if (len < DEGENERATE_EPS) return emptyList()

        val dx = (b.x - a.x) / len
        val dy = (b.y - a.y) / len
        val share = len / config.arrowsOnLastSegment
        val arrows = mutableListOf<RouteArrow>()

        for (k in 0 until config.arrowsOnLastSegment) {
            val t = (k + 0.5) / config.arrowsOnLastSegment
            val anchor = GeoPoint(a.x + (b.x - a.x) * t, a.y + (b.y - a.y) * t)
            arrows += RouteArrow(
                segmentIndex = points.size - 2,
                anchor = anchor,
                directionX = dx,
                directionY = dy,
                length = min(share * ARROW_LENGTH_SHARE, MAX_ARROW_LENGTH),
            )
        }
        return arrows.toList()
    }

    // ─────────────────────────── 标注候选位 ───────────────────────────

    /**
     * 标注候选位：弧长中点取锚，左法向（切向逆时针 90°）为正侧；左右各按档位从近到远逐档
     * 塌缩——矩形与已占用集相交即塌下一档；两侧全占满时该侧返回末档标记 `free = false`，
     * 不猜空白态。
     */
    private fun placeLabelSlots(
        points: List<GeoPoint>,
        config: RouteGeometryConfig,
        occupied: List<RouteRect>,
    ): List<RouteLabelSlot> {
        val mid = polylineMidpoint(points)
        val dir = tangentAt(points, mid)
        val left = GeoPoint(-dir.y, dir.x)
        val occupiedRects = occupied.map { LabelSlotRect(it, config.labelBorderPx) }

        val slots = mutableListOf<RouteLabelSlot>()
        for (side in LabelSide.values()) {
            var free: RouteLabelSlot? = null
            for (tier in 1..config.tiersPerSide) {
                val offset = tier * config.normalOffsetPx * side.sign
                val anchor = GeoPoint(mid.x + left.x * offset, mid.y + left.y * offset)
                val rect = LabelSlotRect(anchor, config.labelWidth, config.labelHeight, config.labelBorderPx)
                if (occupiedRects.none { it.overlaps(rect) }) {
                    free = RouteLabelSlot(anchor = anchor, side = side, tier = tier, free = true)
                    break
                }
            }
            slots += free ?: RouteLabelSlot(mid, side, config.tiersPerSide, free = false)
        }
        return slots.toList()
    }

    /** 弧长中点：按累计长度走到总长一半处线性插值；退化折线（总长 ≤ 阈值）退回首点。 */
    private fun polylineMidpoint(points: List<GeoPoint>): GeoPoint {
        val lengths = DoubleArray(points.size - 1)
        var total = 0.0
        for (i in 0 until points.size - 1) {
            lengths[i] = hypot(points[i + 1].x - points[i].x, points[i + 1].y - points[i].y)
            total += lengths[i]
        }
        if (total <= DEGENERATE_EPS) return points.first()

        val half = total / 2.0
        var acc = 0.0
        for (i in lengths.indices) {
            val seg = lengths[i]
            if (acc + seg >= half) {
                val t = if (seg <= DEGENERATE_EPS) 0.0 else (half - acc) / seg
                val a = points[i]
                val b = points[i + 1]
                return GeoPoint(a.x + (b.x - a.x) * t, a.y + (b.y - a.y) * t)
            }
            acc += seg
        }
        return points.last()
    }

    /** 中点所在段的单位切向；段退化时退回末段方向，仍归一化返回。 */
    private fun tangentAt(points: List<GeoPoint>, mid: GeoPoint): GeoPoint {
        for (i in 0 until points.size - 1) {
            val a = points[i]
            val b = points[i + 1]
            val len = hypot(b.x - a.x, b.y - a.y)
            if (len < DEGENERATE_EPS) continue
            val proj = ((mid.x - a.x) * (b.x - a.x) + (mid.y - a.y) * (b.y - a.y)) / len
            if (proj in -DEGENERATE_EPS..len + DEGENERATE_EPS) {
                return GeoPoint((b.x - a.x) / len, (b.y - a.y) / len)
            }
        }
        val a = points[points.size - 2]
        val b = points.last()
        val len = hypot(b.x - a.x, b.y - a.y)
        if (len < DEGENERATE_EPS) return GeoPoint(1.0, 0.0)
        return GeoPoint((b.x - a.x) / len, (b.y - a.y) / len)
    }

    // ─────────────────────────── 并行与合并 ───────────────────────────

    /** 两路线逐点距离判定完全重合；点数不齐直接不重合，不猜对齐关系。 */
    private fun coincides(a: List<GeoPoint>, b: List<GeoPoint>): Boolean {
        if (a.size != b.size) return false
        return a.zip(b).all { (p, q) -> hypot(p.x - q.x, p.y - q.y) < COINCIDENCE_EPS }
    }

    /**
     * 并行带偏移：取首段单位法向，带号 1 左、2 右、3 左第二带……对称分布基准线两侧；
     * 偏移向量随快照回显，上层按平移后折线消费。
     */
    private fun parallelShift(points: List<GeoPoint>, band: Int, spacing: Double): RouteShift {
        val a = points[0]
        val b = points[1]
        val len = hypot(b.x - a.x, b.y - a.y)
        val n = if (len < DEGENERATE_EPS) GeoPoint(0.0, -1.0)
        else GeoPoint(-(b.y - a.y) / len, (b.x - a.x) / len)
        val side = if (band % 2 == 1) 1.0 else -1.0
        val dist = ((band + 1) / 2) * spacing * side
        return RouteShift(band = band, offsetX = n.x * dist, offsetY = n.y * dist)
    }

    /** 折线整体平移：节点与圆角切距随偏移同步移动，形状不变。 */
    private fun shiftPolyline(shape: RouteShape, shift: RouteShift): RouteShape = RouteShape(
        points = shape.points.map { GeoPoint(it.x + shift.offsetX, it.y + shift.offsetY) },
        corners = shape.corners,
    )

    /** 自交检测：仅比较非相邻段（相邻段本就共端，不算交叉）；命中交叉段记入共享清单。 */
    private fun detectSelfIntersections(points: List<GeoPoint>): List<SharedSegment> {
        val crossings = mutableListOf<SharedSegment>()
        for (i in 0 until points.size - 1) {
            for (j in i + 2 until points.size - 1) {
                if (segmentsCross(points[i], points[i + 1], points[j], points[j + 1])) {
                    crossings += SharedSegment(SharedSegmentKind.SELF_CROSSING, i, null, j, coverage = 1.0)
                }
            }
        }
        return crossings.toList()
    }

    /** 与在先路线逐段比对共线重叠；命中段记录双方段下标与投影覆盖率。 */
    private fun detectSharedSegments(points: List<GeoPoint>, planned: List<RouteShape>): List<SharedSegment> {
        val shared = mutableListOf<SharedSegment>()
        planned.forEachIndexed { planIndex, other ->
            for (i in 0 until points.size - 1) {
                for (j in 0 until other.points.size - 1) {
                    val coverage = collinearOverlap(points[i], points[i + 1], other.points[j], other.points[j + 1])
                    if (coverage > 0.0) {
                        shared += SharedSegment(SharedSegmentKind.COLLINEAR, i, "route#$planIndex", j, coverage)
                    }
                }
            }
        }
        return shared.toList()
    }

    /**
     * 两段共线重叠：先验四点同线（叉积近零），再沿首段投影求重叠长度；返回覆盖率
     * （重叠长 / 首段长，夹 [0,1]），不共线返回 0。
     */
    private fun collinearOverlap(p: GeoPoint, q: GeoPoint, r: GeoPoint, s: GeoPoint): Double {
        val abx = q.x - p.x
        val aby = q.y - p.y
        val abLen = hypot(abx, aby)
        if (abLen < DEGENERATE_EPS) return 0.0
        if (abs(cross(abx, aby, r.x - p.x, r.y - p.y)) > COLLINEAR_EPS) return 0.0
        if (abs(cross(abx, aby, s.x - p.x, s.y - p.y)) > COLLINEAR_EPS) return 0.0

        val ux = abx / abLen
        val uy = aby / abLen
        val tR = (r.x - p.x) * ux + (r.y - p.y) * uy
        val tS = (s.x - p.x) * ux + (s.y - p.y) * uy
        val lo = minOf(tR, tS)
        val hi = maxOf(tR, tS)
        val oStart = maxOf(0.0, lo).coerceIn(0.0, abLen)
        val oEnd = minOf(abLen, hi).coerceIn(0.0, abLen)
        return ((oEnd - oStart).coerceAtLeast(0.0) / abLen)
    }

    /** 两线段严格相交判定：标准朝向叉积，两端点分别落在对侧线段两侧；共端邻段由调用方排除。 */
    private fun segmentsCross(p: GeoPoint, q: GeoPoint, r: GeoPoint, s: GeoPoint): Boolean {
        val o1 = cross(q.x - p.x, q.y - p.y, r.x - p.x, r.y - p.y)
        val o2 = cross(q.x - p.x, q.y - p.y, s.x - p.x, s.y - p.y)
        val o3 = cross(s.x - r.x, s.y - r.y, p.x - r.x, p.y - r.y)
        val o4 = cross(s.x - r.x, s.y - r.y, q.x - r.x, q.y - r.y)
        return ((o1 > 0.0 && o2 < 0.0) || (o1 < 0.0 && o2 > 0.0)) &&
            ((o3 > 0.0 && o4 < 0.0) || (o3 < 0.0 && o4 > 0.0))
    }

    /** 二维叉积 OA × OB；纯几何辅助，不暴露到输出快照。 */
    private fun cross(ax: Double, ay: Double, bx: Double, by: Double): Double = ax * by - ay * bx
}

/** 行军节点（不可变纯数据）；[label] 仅随候选位快照回显，本件不排版文字。 */
data class RouteNode(val id: String, val x: Double, val y: Double, val label: String? = null)

/** 并行规划的单条路线请求；[routeId] 供合并 / 偏移理由回源。 */
data class RouteRequest(val routeId: String, val nodes: List<RouteNode>)

/** 已占用标注矩形（中心锚点 + 宽高，纯几何）；上层把 W52 已落位标注折算成本结构喂入。 */
data class RouteRect(val x: Double, val y: Double, val width: Double, val height: Double)

/** 圆角折线快照：[points] 圆弧化点序列（原节点全保留），[corners] 为各内拐点口径。 */
data class RouteShape(val points: List<GeoPoint>, val corners: List<RouteCorner>)

/**
 * 单个内拐点口径快照：[nodeIndex] 原节点下标；[radius] 实际圆角半径（边长 / 转角压减后，
 * 退化邻边为 0）；[cutIn] 入边切点；[cutOut] 出边切点。
 */
data class RouteCorner(val nodeIndex: Int, val radius: Double, val cutIn: GeoPoint, val cutOut: GeoPoint)

/** 一支末段方向箭头几何快照；渲染侧只读摆放，不回写。 */
data class RouteArrow(val segmentIndex: Int, val anchor: GeoPoint, val directionX: Double, val directionY: Double, val length: Double)

/** 标注候选位方位：左法向（切向逆时针 90°）为正侧，右法向为负侧。 */
enum class LabelSide(val sign: Double) {
    /** 路线左侧：法向偏移取正号。 */
    LEFT(1.0),
    /** 路线右侧：法向偏移取负号。 */
    RIGHT(-1.0),
}

/** 一个标注候选位快照：[tier] 档位（1 起）；[free] false = 档位塌缩完毕仍无空位，锚点退回中点。 */
data class RouteLabelSlot(val anchor: GeoPoint, val side: LabelSide, val tier: Int, val free: Boolean)

/** 共享段类别：自交交叉段 / 与在先路线共线重叠段。 */
enum class SharedSegmentKind {
    /** 路线自身跨段交叉。 */
    SELF_CROSSING,
    /** 与在先路线共线且投影重叠。 */
    COLLINEAR,
}

/** 一条共享 / 交叉段快照；[routeB] 自交为 null，[coverage] 投影覆盖率 0~1。 */
data class SharedSegment(val kind: SharedSegmentKind, val segmentA: Int, val routeB: String?, val segmentB: Int, val coverage: Double)

/** 并行偏移快照：[band] 落定带号（1 起），[offsetX] / [offsetY] 为整体平移向量。 */
data class RouteShift(val band: Int, val offsetX: Double, val offsetY: Double)

/** 拒入原因枚举：数据 / 配置不足，未产出有效折线，reason 说明拒入分支。 */
enum class RouteInsufficientReason {
    /** 节点少于 2 个，构不成线段。 */
    INSUFFICIENT_NODES,
    /** 节点坐标含 NaN / ±Infinity。 */
    NON_FINITE_COORD,
    /** 圆角半径 ≤0，圆弧化口径无定义。 */
    INVALID_CORNER_RADIUS,
    /** 标注候选档位 ≤0，法向分档无方向。 */
    INVALID_LABEL_TIERS,
    /** 法向档间距 ≤0，档与档之间无净距。 */
    INVALID_NORMAL_OFFSET,
    /** 末段箭头支数 ≤0，箭头槽位无定义。 */
    INVALID_ARROW_COUNT,
    /** 标注估算宽或高 ≤0，避让矩形退化。 */
    INVALID_LABEL_SIZE,
    /** 并行带间距 ≤0 或带上限 <1，平行线带无口径。 */
    INVALID_PARALLEL_CONFIG,
    /** 并行偏移超出硬带数上限，不静默夹到末带。 */
    PARALLEL_SHIFT_OUT_OF_BOUNDS,
}

/**
 * 路线几何结论封闭分型：正常出折线 / 并行偏移 / 共线或自交合并 / 数据不足，四态互斥，
 * 禁 `null` 兜底；上层按 sealed 分支逐态接战，不得把 InsufficientData 解释为「路线正常」。
 */
sealed class RouteResult {

    /** 正常出折线：[labels] 左右两侧候选位，[arrows] 末段箭头序列。 */
    data class Routed(val polyline: RouteShape, val labels: List<RouteLabelSlot>, val arrows: List<RouteArrow>) : RouteResult()

    /** 并行偏移：与在先路线重合，整体平移到并行带；[reason] 写明偏移依据。 */
    data class Offset(val polyline: RouteShape, val shift: RouteShift, val reason: String) : RouteResult()

    /** 合并：自交或共线重叠；[sharedSegments] 共享 / 交叉段清单，[reason] 写明依据。 */
    data class Merged(val polyline: RouteShape, val sharedSegments: List<SharedSegment>, val reason: String) : RouteResult()

    /** 数据 / 配置不足；上层走待补数据分支，不得解释为「行军顺利」。 */
    data class InsufficientData(val reason: RouteInsufficientReason) : RouteResult()
}

/**
 * 圆角 / 档位 / 箭头 / 避让留白集中配置。阈值系数钉在这一处，函数体内不散落魔法数；
 * 调参只动本类（单测以 `copy()` 覆盖个别档）。
 */
data class RouteGeometryConfig(
    /** 拐点圆角半径上限（坐标单位）；≤0 落 INVALID_CORNER_RADIUS。 */
    val cornerRadius: Double = RoutePolyline.DEFAULT_CORNER_RADIUS,
    /** 法向相邻档间距（坐标单位）；≤0 落 INVALID_NORMAL_OFFSET。 */
    val normalOffsetPx: Double = RoutePolyline.DEFAULT_NORMAL_OFFSET,
    /** 每侧标注候选档位数；≤0 落 INVALID_LABEL_TIERS。 */
    val tiersPerSide: Int = RoutePolyline.DEFAULT_TIERS_PER_SIDE,
    /** 并行带间距（坐标单位）；≤0 落 INVALID_PARALLEL_CONFIG。 */
    val bandSpacingPx: Double = RoutePolyline.DEFAULT_PARALLEL_BAND,
    /** 并行带数硬上限；<1 落 INVALID_PARALLEL_CONFIG。 */
    val maxParallelBands: Int = RoutePolyline.DEFAULT_MAX_PARALLEL_BANDS,
    /** 末段箭头支数；≤0 落 INVALID_ARROW_COUNT。 */
    val arrowsOnLastSegment: Int = RoutePolyline.DEFAULT_ARROWS_ON_LAST,
    /** 标注估算宽（坐标单位）；≤0 落 INVALID_LABEL_SIZE。 */
    val labelWidth: Double = RoutePolyline.DEFAULT_LABEL_WIDTH,
    /** 标注估算高（坐标单位）；≤0 落 INVALID_LABEL_SIZE。 */
    val labelHeight: Double = RoutePolyline.DEFAULT_LABEL_HEIGHT,
    /** 候选矩形避让留白（坐标单位）；与 W52 避让留白同口径量级。 */
    val labelBorderPx: Double = 4.0,
) {
    companion object {
        /** 默认配置实例；单测可调参拷贝（copy）后传入。 */
        val Default: RouteGeometryConfig = RouteGeometryConfig()
    }
}

/** 候选位避让矩形（纯几何相交判定，不持有平台文字测量）；[overlaps] 严格不等式，贴边不判冲突。 */
private data class LabelSlotRect(
    val x0: Double,
    val y0: Double,
    val x1: Double,
    val y1: Double,
) {
    constructor(anchor: GeoPoint, width: Double, height: Double, pad: Double) : this(
        x0 = anchor.x - width / 2.0 - pad,
        y0 = anchor.y - height / 2.0 - pad,
        x1 = anchor.x + width / 2.0 + pad,
        y1 = anchor.y + height / 2.0 + pad,
    )

    constructor(rect: RouteRect, pad: Double) : this(
        x0 = rect.x - rect.width / 2.0 - pad,
        y0 = rect.y - rect.height / 2.0 - pad,
        x1 = rect.x + rect.width / 2.0 + pad,
        y1 = rect.y + rect.height / 2.0 + pad,
    )

    /** 矩形相交判定：严格不等式，贴边不判冲突。 */
    fun overlaps(other: LabelSlotRect): Boolean =
        x0 < other.x1 && x1 > other.x0 && y0 < other.y1 && y1 > other.y0
}
