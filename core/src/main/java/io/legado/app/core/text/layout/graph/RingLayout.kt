package io.legado.app.core.text.layout.graph

import kotlin.math.cos
import kotlin.math.sin

/**
 * 环形布局结果快照。
 *
 * @property nodes 落坐标后的节点（权重 / 圈层 / 钳制留痕原样保留，只回写 x、y）。
 * @property invalid 半径表不足三档的留痕：回落默认三档半径，布局照跑，不抛异常。
 * @property clamped 有半径 ≤0 被钳到 1.0 的留痕；半径非正会除零或落到圆心，先钳位再排布。
 */
data class RingLayoutResult(
    val nodes: List<GraphNode>,
    val invalid: Boolean,
    val clamped: Boolean,
)

/**
 * 圈层环形分配：各圈层落在同半径圆环上，同圈按权重降序均匀分布角度。
 *
 * 为什么先环形定拓扑再交力导向：纯力导向初值散乱，首几帧斥力大、易把节点推出屏外；
 * 环形初值把「谁在内圈」的语义先固定下来，力导向只做圈内微调，收敛路径短且不串圈。
 * 本件只算初始坐标，不做抖动、不做避让。
 */
object RingLayout {

    /** 默认三档半径（px）：内 / 中 / 外，对应 [GraphRing] 枚举序。 */
    private val DEFAULT_RADII = listOf(80.0, 160.0, 240.0)

    /** 半径钳位下限：半径 ≤0 无几何意义，钳到 1.0 保住圆环可画。 */
    private const val MIN_RADIUS = 1.0

    /** 角度起点：-π/2 即正上方，首节点落顶，顺时针展开。 */
    private const val START_ANGLE = -Math.PI / 2.0

    /**
     * @param nodes 待布局节点；入参序不改写，并列排序另定兜底次序。
     * @param centerX 圆心 x（px）。
     * @param centerY 圆心 y（px）。
     * @param radii 三档半径，依次对应 CORE / NEAR / OUTER；长度不足 3 判 invalid 回落默认。
     */
    fun assign(
        nodes: List<GraphNode>,
        centerX: Double,
        centerY: Double,
        radii: List<Double>,
    ): RingLayoutResult {
        val invalid = radii.size < GraphRing.values().size
        val rawRadii = if (invalid) DEFAULT_RADII else radii

        var clamped = false
        val safeRadii = rawRadii.map { r ->
            if (r <= 0.0) {
                clamped = true
                MIN_RADIUS
            } else {
                r
            }
        }

        val grouped = nodes.groupBy { it.ring }
        val positioned = nodes.map { node ->
            val peers = grouped.getValue(node.ring)
                .sortedWith(
                    compareByDescending<GraphNode> { it.weight }
                        .thenBy { it.id },
                )
            val index = peers.indexOfFirst { it.id == node.id }
            val radius = safeRadii[node.ring.ordinal]
            val angle = START_ANGLE + 2.0 * Math.PI * index / peers.size
            node.copy(
                x = centerX + radius * cos(angle),
                y = centerY + radius * sin(angle),
            )
        }
        return RingLayoutResult(positioned, invalid, clamped)
    }
}
