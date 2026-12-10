package io.legado.app.ui.sandbox.port

import kotlin.math.cos
import kotlin.math.sin

/**
 * FU-126 关系网布局端口（乙组 W10 沙盘与路由依赖端口）。
 *
 * 〔边界〕Host 侧只消费 [layout] 产出的坐标快照，**不做迭代计算**：斥力 / 弹簧 /
 * 松弛等力导向迭代一律归端口实现；Host 不内联任何布局迭代，换内核只换端口实现。
 *
 * 〔三态口径〕
 *  - 无数据态：节点清单为空，[layout] 返回空表，Host 不画空网络；
 *  - 加载态：Host 等待端口回填坐标，端口未就绪前不上屏；
 *  - 失败态：画布尺寸非法或端口实现异常时，坐标回落到画布中心兜底，不抛穿透、不崩。
 */

/**
 * 二维平面坐标。Host 只回读 [x] / [y]，不依据坐标反推迭代参数。
 */
data class Float2(
    val x: Float,
    val y: Float,
)

/**
 * 关系网布局端口：输入节点与边，输出节点 id → 坐标 的快照。
 *
 * 实现纪律：可以做确定性排布，也可以接力导向内核；坐标必须落在 [0, w] × [0, h]
 * 画布内；节点清单为空时返回空表；不得向 Host 泄漏迭代中间状态。
 */
interface RelationLayoutPort {

    /**
     * 计算节点坐标。
     *
     * @param nodes 节点 id 清单。
     * @param edges 关系边（两端节点 id）。
     * @param w 画布宽（像素）。
     * @param h 画布高（像素）。
     * @return 节点 id → [Float2] 坐标；未覆盖的节点由 Host 按缺失口径降级。
     */
    fun layout(
        nodes: List<String>,
        edges: List<Pair<String, String>>,
        w: Int,
        h: Int,
    ): Map<String, Float2>
}

/**
 * 默认确定性环排布（非迭代）：节点均匀落在画布内接椭圆上，单点居中。
 *
 * 为什么不用力导向：默认壳只提供可上屏的确定性兜底排布；真实力导向内核由装配层
 * 替换端口实现。环排布不含任何迭代松弛，Host 与本壳都不做迭代计算。
 */
object RingRelationLayoutPort : RelationLayoutPort {

    override fun layout(
        nodes: List<String>,
        edges: List<Pair<String, String>>,
        w: Int,
        h: Int,
    ): Map<String, Float2> {
        // 坏画布回落：尺寸钳到默认画布，不抛穿透。
        val canvasW = if (w > 0) w else DEFAULT_CANVAS
        val canvasH = if (h > 0) h else DEFAULT_CANVAS
        val distinct = nodes.distinct()
        if (distinct.isEmpty()) return emptyMap()

        val centerX = canvasW / 2f
        val centerY = canvasH / 2f
        if (distinct.size == 1) {
            return mapOf(distinct.first() to Float2(centerX, centerY))
        }

        val radiusX = centerX.coerceAtMost(centerY.coerceAtMost(centerX))
        val radiusY = radiusX
        val result = LinkedHashMap<String, Float2>()
        distinct.forEachIndexed { index, id ->
            val angle = (TWO_PI * index) / distinct.size
            val cosV = cos(angle).toFloat()
            val sinV = sin(angle).toFloat()
            val x = centerX + radiusX * cosV
            val y = centerY + radiusY * sinV
            result[id] = Float2(
                x = x.coerceIn(0f, canvasW.toFloat()),
                y = y.coerceIn(0f, canvasH.toFloat()),
            )
        }
        // 边表仅登记关系；环排布不依据边做迭代，未知端点不影响节点坐标产出。
        return result
    }

    private const val DEFAULT_CANVAS: Int = 320
    private const val TWO_PI: Double = 2.0 * Math.PI
}
