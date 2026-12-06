package io.legado.app.ui.components.graph

import io.legado.app.help.person.graph.Graph
import io.legado.app.help.person.graph.Node
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.sin

/**
 * D14 人物关系 / D18 概念地图 / D19 党史名册共用的力导向纯 Kotlin 模型层（平台无关，JVM 单测可直调）。
 *
 * 路线：`docs/路线-D14-力导向Compose.md` §三——斥力（库仑，k 按节点数归一）+ 弹簧（自然长度按共现
 * 权重收缩）+ 向心（防飞散）；Verlet 位置积分 + 阻尼 0.85；连续 30 帧位移 < 0.5px 判收敛，停计算只重绘。
 * 〔R4 口径回写：路线原写「随度归一」，最终口径定为按边 weight 收缩，理由见
 * `docs/修复-D14-验收缺陷修复-2026-11-29.md` §R4。〕
 * 本文件不引 Android / Compose 类型：力学步进、一层切片、截断规则、换中心状态迁移全部是纯函数，
 * 绘制与协程驱动在 [ForceGraphCanvas]。
 *
 * 下沉记录（D18 ⑥ / F-10）：本件由 `ui.main.RelationForceModel` 迁入共享 UI 层
 * `ui.components.graph`，供 D14 人物关系、D18 马克思概念地图、D19 党史名册同一套复用；
 * 力学 / 切片 / 截断规则一行未改，仅新增两个纯展示位标志（[ForceNode.goldRing]、[ForceLink.directed]），
 * 默认值保持 D14 原视觉不变。
 *
 * 边界口径（路线 §四）：不动人物数据层（`PersonProfile`/`PersonDirectory`/共现边抽取），
 * 本层只吃既有 [Graph]，切出「当前人物 + 直连一层」的展示子集。
 */

/** 展示节点：档案字段来自图谱层，位置 / 前位置由力模型持有。 */
data class ForceNode(
    val id: String,
    val name: String,
    val faction: String,
    val count: Int,
    val identity: String,
    val lifeSpan: String,
    val aliases: List<String>,
    var x: Float,
    var y: Float,
    var prevX: Float,
    var prevY: Float,
    /** 暖金描边位：D18 概念节点全金环；D14 人物节点默认 false（普通节点墨色细描边，中心节点另立暖金）。 */
    val goldRing: Boolean = false,
) {
    /** 半径随提及次数归一（dp 口径，绘制侧统一转 px）：基线 9dp，count 每档 +0.6dp，封顶 15dp；纯展示量，不参与力学。 */
    val radius: Float
        get() = NODE_RADIUS_BASE + min(count, 30) * NODE_RADIUS_PER_COUNT
}

/** 共现 / 概念边（展示口径）：source/target 为节点 id，weight 为次数，label 为关系标签。 */
data class ForceLink(
    val source: String,
    val target: String,
    val weight: Int,
    val label: String,
    /** 前驱→后继有向边位：true 时绘制目标端箭头（D18 概念地图口径）；D14/D19 共现边默认 false 无箭头。 */
    val directed: Boolean = false,
)

/** 一层展开后的视图模型：中心 + 直连一层节点与内部边 + 被截断人数。 */
data class RelationView(
    val centerId: String,
    val nodes: List<ForceNode>,
    val links: List<ForceLink>,
    val truncatedCount: Int,
)

/**
 * 力模型纯函数簇。常数只在本对象收口；步进就地改传入节点位置，调用方需要保留原件时先深拷贝。
 */
object ForcePhysics {

    /** Verlet 阻尼（路线 §三.2：0.85）。 */
    const val DAMPING: Float = 0.85f

    /** 收敛判据：连续 30 帧最大位移小于 0.5px 即停计算（路线 §三.2）。 */
    const val CONVERGENCE_FRAMES: Int = 30
    const val CONVERGENCE_MAX_DISPLACE_PX: Float = 0.5f

    /** 兜底步数上限：防欠阻尼振荡永不收敛；n<60 时 300 步内必落位。 */
    const val MAX_STEPS: Int = 300

    /** 斥力常数（库仑项分子，除以节点数归一，避免 n 增大时力爆掉）。 */
    private const val REPULSION_BASE: Float = 2600f

    /** 弹簧刚度：边把两端拉向自然长度。 */
    private const val SPRING_STIFFNESS: Float = 0.06f

    /** 向心刚度：把整团拉回画布中心，防飞散出界。 */
    private const val CENTER_GRAVITY: Float = 0.02f

    /** 弹簧自然长度（px）：一层展开的邻接间距基线。 */
    private const val SPRING_NATURAL_LENGTH: Float = 110f

    /** 斥力最小间距（px）：防零距离除零与节点完全重叠。 */
    private const val MIN_DIST: Float = 4f

    /** 积分时间步长（Verlet dt² 取 1，力常数已按此标定）。 */
    private const val DT: Float = 1f

    /**
     * 单步 Verlet 积分，返回本帧最大节点位移（px）。
     *
     * 力叠加：两两库仑斥力 + 相连节点弹簧拉力 + 指向画布中心的向心拉力；
     * 位置更新 `x' = x + (x - prevX)·阻尼 + a·dt²`，prevX 回写为旧位置（标准 Verlet）。
     */
    fun step(
        nodes: List<ForceNode>,
        links: List<ForceLink>,
        width: Float,
        height: Float,
    ): Float {
        val n = nodes.size
        if (n == 0) return 0f
        val ax = FloatArray(n)
        val ay = FloatArray(n)
        val index = nodes.indices.associateBy { nodes[it].id }

        // 斥力：两两库仑，k 按 1/n 归一（路线 §三.1）。
        val repK = REPULSION_BASE / n.coerceAtLeast(1)
        for (i in 0 until n) {
            val ni = nodes[i]
            for (j in i + 1 until n) {
                val nj = nodes[j]
                val dx = ni.x - nj.x
                val dy = ni.y - nj.y
                val d = hypot(dx, dy).coerceAtLeast(MIN_DIST)
                val f = repK / (d * d)
                val fx = f * dx / d
                val fy = f * dy / d
                ax[i] += fx; ay[i] += fy
                ax[j] -= fx; ay[j] -= fy
            }
        }

        // 弹簧：相连节点拉向自然长度；共现权重高的边自然长度略短（按 weight 收缩口径，R4 回写）。
        for (link in links) {
            val i = index[link.source] ?: continue
            val j = index[link.target] ?: continue
            val ni = nodes[i]
            val nj = nodes[j]
            val dx = ni.x - nj.x
            val dy = ni.y - nj.y
            val d = hypot(dx, dy).coerceAtLeast(MIN_DIST)
            val ideal = SPRING_NATURAL_LENGTH - min(link.weight, 10) * 2f
            // 符号口径：r̂=(dx/d,dy/d) 由 j 指向 i；拉伸(d>ideal)时 i 应被拉向 j，力沿 -r̂，故 f 必须带负号。
            // 为什么改：原正号把弹簧变成"越远越推"的反弹簧，节点被斥力+反弹簧甩到画布角落堆叠、沿墙慢爬，
            // 300 步内凑不齐连续 30 帧小位移，settle 返回 false（CI run 46296298673，RelationForceModelTest.kt:56 红）。
            val f = -SPRING_STIFFNESS * (d - ideal)
            val fx = f * dx / d
            val fy = f * dy / d
            ax[i] += fx; ay[i] += fy
            ax[j] -= fx; ay[j] -= fy
        }

        // 向心：指向画布中心。
        val cx = width / 2f
        val cy = height / 2f
        var maxDisplace = 0f
        for (i in 0 until n) {
            val node = nodes[i]
            ax[i] += CENTER_GRAVITY * (cx - node.x)
            ay[i] += CENTER_GRAVITY * (cy - node.y)

            val oldX = node.x
            val oldY = node.y
            val newX = oldX + (oldX - node.prevX) * DAMPING + ax[i] * DT * DT
            val newY = oldY + (oldY - node.prevY) * DAMPING + ay[i] * DT * DT
            node.prevX = oldX
            node.prevY = oldY
            node.x = newX.coerceIn(node.radius, width - node.radius)
            node.y = newY.coerceIn(node.radius, height - node.radius)
            maxDisplace = maxOf(maxDisplace, hypot(node.x - oldX, node.y - oldY))
        }
        return maxDisplace
    }

    /**
     * 迭代到收敛或步数上限。返回 true = 达到连续 [CONVERGENCE_FRAMES] 帧小位移判据；
     * false = 撞 [MAX_STEPS] 兜底步数（位置仍可用，只是未判收敛）。纯函数：节点位置被就地推进。
     */
    fun settle(
        nodes: List<ForceNode>,
        links: List<ForceLink>,
        width: Float,
        height: Float,
    ): Boolean {
        var quietFrames = 0
        repeat(MAX_STEPS) {
            val displace = step(nodes, links, width, height)
            quietFrames = if (displace < CONVERGENCE_MAX_DISPLACE_PX) quietFrames + 1 else 0
            if (quietFrames >= CONVERGENCE_FRAMES) return true
        }
        return false
    }
}

/**
 * 一层切片与截断规则（纯函数）。
 *
 * 路线 §三.3：节点数上限 60，超限按共现权重（边 weight 降序）截断；中心人物必保留。
 */
object RelationLayerSelect {

    /** 节点上限（路线 §三.3：当前人 + 直连一层 < 60，硬顶 60）。 */
    const val MAX_NODES: Int = 60

    /**
     * 从全量 [Graph] 切「中心 + 直连一层」。
     *
     * @param centerId 路由透传的当前人物 id/name；为空或未命中时回退提及次数最高的节点。
     * @return 一层视图；图谱为空时返回空视图（centerId 为空、节点边皆空），不留空白态崩溃。
     */
    fun select(graph: Graph, centerId: String?): RelationView {
        if (graph.nodes.isEmpty()) return RelationView("", emptyList(), emptyList(), 0)

        val center = resolveCenter(graph, centerId)
        val neighborIds = graph.edges
            .filter { it.source == center.id || it.target == center.id }
            .map { if (it.source == center.id) it.target else it.source }
            .distinct()

        // 候选 = 中心 + 直连邻居；中心必留，邻居按与中心连边的共现权重降序截断。
        val neighborWeights = graph.edges
            .filter { it.source == center.id || it.target == center.id }
            .associate { edge ->
                val other = if (edge.source == center.id) edge.target else edge.source
                other to edge.weight
            }
        val orderedNeighbors = neighborIds.sortedByDescending { neighborWeights[it] ?: 0 }

        val kept = LinkedHashSet<String>()
        kept.add(center.id)
        val budget = MAX_NODES - 1
        orderedNeighbors.take(budget).forEach { kept.add(it) }
        val truncated = neighborIds.size - (kept.size - 1)

        val keptNodes = graph.nodes.filter { it.id in kept }.map { it.toForceNode() }
        val keptLinks = graph.edges
            .filter { it.source in kept && it.target in kept }
            .map { ForceLink(it.source, it.target, it.weight, it.label) }

        return RelationView(
            centerId = center.id,
            nodes = keptNodes,
            links = keptLinks,
            truncatedCount = truncated.coerceAtLeast(0),
        )
    }

    /** 点击换中心：以 [newId] 为新中心重新切一层；旧一层中非新直连的节点随之收回。 */
    fun switchCenter(graph: Graph, newId: String): RelationView = select(graph, newId)

    private fun resolveCenter(graph: Graph, centerId: String?): Node {
        if (!centerId.isNullOrBlank()) {
            graph.nodes.firstOrNull { it.id == centerId || it.name == centerId }?.let { return it }
        }
        return graph.nodes.maxByOrNull { it.count } ?: graph.nodes.first()
    }

    private fun Node.toForceNode(): ForceNode = ForceNode(
        id = id,
        name = name,
        faction = faction,
        count = count,
        identity = identity,
        lifeSpan = lifeSpan,
        aliases = aliases,
        x = 0f,
        y = 0f,
        prevX = 0f,
        prevY = 0f,
    )
}

/** 初始布局：中心落画布正中，邻居绕圈均匀分布；确定性角度，无随机态泄漏。 */
fun RelationView.initialLayout(width: Float, height: Float): RelationView {
    if (nodes.isEmpty()) return this
    val cx = width / 2f
    val cy = height / 2f
    val ringRadius = minOf(width, height) * 0.28f
    val neighbors = nodes.filter { it.id != centerId }
    nodes.firstOrNull { it.id == centerId }?.apply {
        x = cx; y = cy; prevX = cx; prevY = cy
    }
    neighbors.forEachIndexed { i, node ->
        val angle = (i * 2.0 * Math.PI / neighbors.size).toFloat()
        node.x = cx + ringRadius * cos(angle)
        node.y = cy + ringRadius * sin(angle)
        node.prevX = node.x
        node.prevY = node.y
    }
    return this
}

/** 节点半径基线（dp，绘制侧转 px）。 */
private const val NODE_RADIUS_BASE: Float = 9f

/** 半径随 count 每档增量（dp）。 */
private const val NODE_RADIUS_PER_COUNT: Float = 0.6f
