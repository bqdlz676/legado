package io.legado.app.ui.association

import kotlin.math.hypot

/**
 * 关系图重叠检测与最小间距重排纯函数求解器（纯 JVM，无平台 / Compose / Canvas 依赖）。
 *
 * 为什么存在：[AssociationOverlapState] 钉出口形状；本件把「先节点对重叠、再点到线段距离判
 * 节点-连线重叠 → 按位移量最小者优先逐推开 → 收敛回传 / 超迭代显式拒绝带残余对」收成无状态
 * 纯函数。同一输入两次调用逐字段一致：不读时钟、不用随机数、不持有可变累积态；遍历与输出
 * 一律按节点键字典序稳定序，不依赖集合 hash 序。
 *
 * 边界口径：键重复 / 半径非正 / 坐标非有限 / 超量 / 悬空边 / 线宽非法 / 配置非法 / 中心完全重合
 * 一律走 [AssociationOverlapResult.Rejected] 带原因与载荷；超迭代未收敛回带残余重叠对清单，
 * 不静默部分放行；中心重合在任何向量除法之前拒入，作除零护栏。
 */
object AssociationOverlapResolver {

    /**
     * 跑一轮重叠检测与最小间距重排。输入列表不可变，结果为纯数据快照；调用方不得回写返回节点。
     *
     * @param nodes 节点清单（键、圆心、半径）。
     * @param edges 连线清单（键、两端节点键、线宽）。
     * @param config 间距与上限集中配置，默认 [AssociationOverlapConfig.Default]。
     * @return [AssociationOverlapResult.Resolved] 已推开至无重叠；[AssociationOverlapResult.NoOverlap]
     *   原样无重叠；[AssociationOverlapResult.Rejected] 输入硬伤或超迭代未收敛。
     */
    fun resolve(
        nodes: List<AssociationOverlapNode>,
        edges: List<AssociationOverlapEdge>,
        config: AssociationOverlapConfig = AssociationOverlapConfig.Default,
    ): AssociationOverlapResult {
        // 闸门①：配置非法。负间距会让判定方向反转；上限 ≤0 没有合法出口，区别于设计内降级。
        if (config.nodeMinGap < 0.0 || config.nodeLineMinGap < 0.0 ||
            config.maxNodes <= 0 || config.maxIterations <= 0
        ) {
            return AssociationOverlapResult.Rejected(
                AssociationOverlapRejectReason.INVALID_CONFIG,
                "配置非法：nodeMinGap=${config.nodeMinGap}, nodeLineMinGap=${config.nodeLineMinGap}, " +
                    "maxNodes=${config.maxNodes}, maxIterations=${config.maxIterations}",
            )
        }

        // 空图：无点可检，原样回空态，不进两两 O(n²) 判定。
        if (nodes.isEmpty()) {
            return AssociationOverlapResult.NoOverlap(emptyList())
        }

        // 闸门②：节点键重复。身份消歧失败，回显位置会错位，入口即拒；集合只判存在性。
        val seenKeys = HashSet<String>()
        for (node in nodes) {
            if (!seenKeys.add(node.id)) {
                return AssociationOverlapResult.Rejected(
                    AssociationOverlapRejectReason.DUPLICATE_KEY,
                    "节点键重复：${node.id}",
                    badNodeKey = node.id,
                )
            }
        }

        // 闸门③：半径非正 / 圆心坐标非有限。半径 ≤0 圆无定义；NaN·Inf 会沿距离链污染整轮迭代。
        for (node in nodes) {
            if (!node.radius.isFinite() || node.radius <= 0.0) {
                return AssociationOverlapResult.Rejected(
                    AssociationOverlapRejectReason.RADIUS_NON_POSITIVE,
                    "节点「${node.id}」半径非正：radius=${node.radius}",
                    badNodeKey = node.id,
                )
            }
            if (!node.centerX.isFinite() || !node.centerY.isFinite()) {
                return AssociationOverlapResult.Rejected(
                    AssociationOverlapRejectReason.NON_FINITE_COORD,
                    "节点「${node.id}」圆心坐标非有限（NaN / 无穷）",
                    badNodeKey = node.id,
                )
            }
        }

        // 闸门④：节点数超硬上限，未进入 O(n²) 两两检测，也不做环形降级兜底。
        if (nodes.size > config.maxNodes) {
            return AssociationOverlapResult.Rejected(
                AssociationOverlapRejectReason.NODE_OVER_LIMIT,
                "节点 ${nodes.size} 超上限 ${config.maxNodes}",
                overLimitCount = nodes.size,
            )
        }

        // 闸门⑤：悬空边与非法线宽。任一端不在身份集合内即拒，不静默挂成孤立点。
        for (edge in edges) {
            val missing = when {
                !seenKeys.contains(edge.fromId) -> edge.fromId
                !seenKeys.contains(edge.toId) -> edge.toId
                else -> null
            }
            if (missing != null) {
                return AssociationOverlapResult.Rejected(
                    AssociationOverlapRejectReason.DANGLING_EDGE,
                    "连线「${edge.id}」端键不存在：$missing",
                    danglingEdgeId = edge.id,
                    missingNodeKey = missing,
                )
            }
            if (!edge.lineWidth.isFinite() || edge.lineWidth < 0.0) {
                return AssociationOverlapResult.Rejected(
                    AssociationOverlapRejectReason.LINE_WIDTH_INVALID,
                    "连线「${edge.id}」线宽非法：lineWidth=${edge.lineWidth}",
                    danglingEdgeId = edge.id,
                )
            }
        }

        // 稳定序排队：键字典序升序；后续判定、推开、输出全程不依赖输入顺序与 hash 序。
        val ids = nodes.map { it.id }.sorted()
        val byId = nodes.associateBy { it.id }
        val radius = ids.map { byId.getValue(it.id).radius }.toDoubleArray()
        val originalX = ids.map { byId.getValue(it.id).centerX }.toDoubleArray()
        val originalY = ids.map { byId.getValue(it.id).centerY }.toDoubleArray()
        val xs = originalX.copyOf()
        val ys = originalY.copyOf()
        val sortedEdges = edges.sortedBy { it.id }

        // 闸门⑥：中心完全重合（除零护栏）。零向量无法定推开方向，先于任何单位向量除法拒入。
        for (i in ids.indices) {
            for (j in i + 1 until ids.size) {
                if (hypot(xs[j] - xs[i], ys[j] - ys[i]) < AssociationOverlapLimits.COINCIDENT_EPS) {
                    return AssociationOverlapResult.Rejected(
                        AssociationOverlapRejectReason.COINCIDENT_CENTERS,
                        "节点中心完全重合：${ids[i]} ↔ ${ids[j]}",
                        coincidentPair = ids[i] to ids[j],
                    )
                }
            }
        }

        // 迭代推开：每轮先重新采集当前几何下的全部重叠对，空集即收敛；超轮次带残余对显式拒绝。
        var round = 0
        while (true) {
            val residual = collectOverlaps(xs, ys, radius, ids, sortedEdges, byId, config)
            if (residual.isEmpty()) break
            if (round >= config.maxIterations) {
                return AssociationOverlapResult.Rejected(
                    AssociationOverlapRejectReason.ITERATION_LIMIT_UNCONVERGED,
                    "迭代 ${config.maxIterations} 轮后仍有 ${residual.size} 对残余重叠",
                    residualPairs = residual,
                )
            }
            applyRound(xs, ys, radius, ids, sortedEdges, byId, residual, config)
            round += 1
        }

        // 出口分流：自原位位移超过重合阈值才算被推动；无推动原样回 NoOverlap。
        val pushedIds = mutableListOf<String>()
        var totalDisplacement = 0.0
        val snapshot = ids.mapIndexed { index, id ->
            val displacement = hypot(xs[index] - originalX[index], ys[index] - originalY[index])
            totalDisplacement += displacement
            if (displacement > AssociationOverlapLimits.COINCIDENT_EPS) pushedIds += id
            AssociationOverlapNode(id, xs[index], ys[index], radius[index])
        }
        return if (pushedIds.isEmpty()) {
            AssociationOverlapResult.NoOverlap(snapshot)
        } else {
            AssociationOverlapResult.Resolved(snapshot, totalDisplacement, pushedIds)
        }
    }

    /** 一轮采集全部重叠对：先节点-节点两两，再节点-连线（跳过连线两端自身节点）。 */
    private fun collectOverlaps(
        xs: DoubleArray,
        ys: DoubleArray,
        radius: DoubleArray,
        ids: List<String>,
        edges: List<AssociationOverlapEdge>,
        byId: Map<String, AssociationOverlapNode>,
        config: AssociationOverlapConfig,
    ): List<AssociationOverlapPair> {
        val pairs = mutableListOf<AssociationOverlapPair>()

        // 节点-节点：轮廓间距 = 圆心距 − 两半径和；小于节点最小留白即重叠（贴边放行，严格不等式）。
        for (i in ids.indices) {
            for (j in i + 1 until ids.size) {
                val distance = hypot(xs[j] - xs[i], ys[j] - ys[i])
                val clearance = radius[i] + radius[j] + config.nodeMinGap
                if (distance < clearance) {
                    pairs += AssociationOverlapPair(
                        AssociationOverlapPairKind.NODE_NODE,
                        ids[i],
                        ids[j],
                        null,
                    )
                }
            }
        }

        // 节点-连线：点到线段距离 < 半径 + 半线宽 + 节点连线最小留白即压线；两端节点天然在本边上，跳过。
        for (edge in edges) {
            val a = byId.getValue(edge.fromId)
            val b = byId.getValue(edge.toId)
            val halfWidth = edge.lineWidth / 2.0
            for (index in ids.indices) {
                val id = ids[index]
                if (id == edge.fromId || id == edge.toId) continue
                val (distance, _, _) = pointToSegment(
                    xs[index], ys[index],
                    a.centerX, a.centerY, b.centerX, b.centerY,
                )
                val clearance = radius[index] + halfWidth + config.nodeLineMinGap
                if (distance < clearance) {
                    pairs += AssociationOverlapPair(
                        AssociationOverlapPairKind.NODE_LINE,
                        id,
                        null,
                        edge.id,
                    )
                }
            }
        }
        return pairs
    }

    /** 一轮推开：把每个重叠对拆成单节点推力，按位移量最小者优先排序后依次施加。 */
    private fun applyRound(
        xs: DoubleArray,
        ys: DoubleArray,
        radius: DoubleArray,
        ids: List<String>,
        edges: List<AssociationOverlapEdge>,
        byId: Map<String, AssociationOverlapNode>,
        pairs: List<AssociationOverlapPair>,
        config: AssociationOverlapConfig,
    ) {
        val indexById = ids.withIndex().associate { it.value to it.index }
        val pushes = mutableListOf<Push>()

        for (pair in pairs) {
            when (pair.kind) {
                AssociationOverlapPairKind.NODE_NODE -> {
                    val i = indexById.getValue(pair.firstId)
                    val j = indexById.getValue(pair.secondId!!)
                    val dx = xs[j] - xs[i]
                    val dy = ys[j] - ys[i]
                    val distance = hypot(dx, dy)
                    if (distance < AssociationOverlapLimits.COINCIDENT_EPS) continue
                    val penetration = radius[i] + radius[j] + config.nodeMinGap - distance
                    if (penetration <= 0.0) continue
                    val ux = dx / distance
                    val uy = dy / distance
                    // 重叠量全量外推：两端各沿圆心连线退 penetration，一步落到留白线外；
                    // 半量拆分在对称链上会渐近贴线不收敛，故不取半。
                    pushes += Push(i, -ux * penetration, -uy * penetration)
                    pushes += Push(j, ux * penetration, uy * penetration)
                }
                AssociationOverlapPairKind.NODE_LINE -> {
                    val k = indexById.getValue(pair.firstId)
                    val edge = edges.first { it.id == pair.edgeId }
                    val a = byId.getValue(edge.fromId)
                    val b = byId.getValue(edge.toId)
                    val (distance, qx, qy) = pointToSegment(
                        xs[k], ys[k],
                        a.centerX, a.centerY, b.centerX, b.centerY,
                    )
                    val clearance = radius[k] + edge.lineWidth / 2.0 + config.nodeLineMinGap
                    val penetration = clearance - distance
                    if (penetration <= 0.0) continue
                    var nx = xs[k] - qx
                    var ny = ys[k] - qy
                    val norm = hypot(nx, ny)
                    if (norm >= AssociationOverlapLimits.COINCIDENT_EPS) {
                        nx /= norm
                        ny /= norm
                    } else {
                        // 圆心落在线段上：取线段法向兜底方向，不用随机数，保确定性。
                        val abx = b.centerX - a.centerX
                        val aby = b.centerY - a.centerY
                        val len = hypot(abx, aby)
                        if (len >= AssociationOverlapLimits.COINCIDENT_EPS) {
                            nx = -aby / len
                            ny = abx / len
                        } else {
                            nx = 1.0
                            ny = 0.0
                        }
                    }
                    pushes += Push(k, nx * penetration, ny * penetration)
                }
            }
        }

        // 位移量最小者优先：先推所需位移小的冲突；并列时按节点下标稳定破平，不依赖 hash 序。
        pushes.sortWith(compareBy({ it.magnitude }, { it.index }))
        for (push in pushes) {
            xs[push.index] += push.dx
            ys[push.index] += push.dy
        }
    }

    /** 单节点推力记录：[index] 节点下标，[dx]/[dy] 本步位移分量，[magnitude] 位移量用于优先排序。 */
    private data class Push(
        val index: Int,
        val dx: Double,
        val dy: Double,
    ) {
        val magnitude: Double get() = hypot(dx, dy)
    }

    /**
     * 点到线段的最近距离与最近点坐标；垂足落在线段外时钳到端点。
     *
     * @return 三元组：距离、最近点 x、最近点 y。
     */
    private fun pointToSegment(
        px: Double, py: Double,
        ax: Double, ay: Double,
        bx: Double, by: Double,
    ): Triple<Double, Double, Double> {
        val abx = bx - ax
        val aby = by - ay
        val len2 = abx * abx + aby * aby
        val t = if (len2 < AssociationOverlapLimits.COINCIDENT_EPS) {
            0.0
        } else {
            ((px - ax) * abx + (py - ay) * aby) / len2
        }.coerceIn(0.0, 1.0)
        val qx = ax + t * abx
        val qy = ay + t * aby
        return Triple(hypot(px - qx, py - qy), qx, qy)
    }
}
