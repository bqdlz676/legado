package io.legado.app.core.text.layout.graph

/**
 * 关系图圈层：核心 / 近邻 / 外围。越靠内权重越高，环间距由环形布局件统一给定。
 */
enum class GraphRing {

    /** 核心圈：全书关联最强的一批节点，落最内环。 */
    CORE,

    /** 近邻圈：与核心有直接关联的次强节点，落中环。 */
    NEAR,

    /** 外围圈：弱关联或独立提及节点，落最外环。 */
    OUTER,
}

/**
 * 圈层判定结果快照。
 *
 * @property ring 落档圈层；阈值逆序时回落 [GraphRing.OUTER] 默认外圈。
 * @property invalid 两阈值相对顺序倒置的留痕：统计层据实计数，不在判定层静默改档。
 */
data class RingAssignment(
    val ring: GraphRing,
    val invalid: Boolean,
)

/**
 * 圈层与权重口径常量集中处：默认阈值、默认回落圈层均在此一处，函数体内不散落魔法数。
 */
object RingDefaults {

    /** 阈值逆序时的回落圈层：最弱一档，避免逆序配置把节点误抬进内圈。 */
    val DEFAULT_RING: GraphRing = GraphRing.OUTER

    /** 默认近邻圈下沿权重（低阈值，见 [GraphNode.ringOf] 参数口径）。 */
    const val DEFAULT_CORE_CUT: Double = 0.4

    /** 默认核心圈下沿权重（高阈值，见 [GraphNode.ringOf] 参数口径）。 */
    const val DEFAULT_NEAR_CUT: Double = 0.7
}

/**
 * 关系图节点纯数据快照：id、归一化权重、圈层、二维坐标。
 *
 * @property id 实体稳定标识；同一图内不重复，排序并列时按 id 字典序兜底保证确定性。
 * @property weight 归一化权重 ∈ [0,1]；越界入参在工厂内钳制并留 [clamped] 痕。
 * @property ring 所属圈层，由 [GraphNode.ringOf] 落档。
 * @property x 世界坐标 x（px）；环形布局与力导向步进只回写坐标，不改权重与圈层。
 * @property y 世界坐标 y（px）。
 * @property clamped 权重曾越 [0,1] 被钳制的留痕：供统计层回查异常读数，节点不被丢弃。
 */
data class GraphNode(
    val id: String,
    val weight: Double,
    val ring: GraphRing,
    val x: Double,
    val y: Double,
    val clamped: Boolean = false,
) {

    companion object {

        /**
         * 工厂入口：原始权重越 [0,1] 即钳到边界并置 [clamped]；圈层由调用方先经
         * [ringOf] 落档后传入。坐标缺省原点，环形布局件再统一分配。
         */
        fun create(
            id: String,
            rawWeight: Double,
            ring: GraphRing,
            x: Double = 0.0,
            y: Double = 0.0,
        ): GraphNode {
            val clamped = rawWeight < 0.0 || rawWeight > 1.0
            val weight = rawWeight.coerceIn(0.0, 1.0)
            return GraphNode(id, weight, ring, x, y, clamped)
        }

        /**
         * 权重落档圈层：可注入双阈值，高权重进内圈。
         *
         * 参数口径：[coreCut] 为近邻圈下沿（低阈值），[nearCut] 为核心圈下沿（高阈值）；
         * 合法序为 coreCut ≤ nearCut。coreCut > nearCut 即两阈值倒置（逆序），判
         * [RingAssignment.invalid] 并回落 [RingDefaults.DEFAULT_RING]，不按错序硬分圈。
         *
         * @param weight 已归一化权重；调用方未钳制时本函数按 [0,1] 再收一道。
         * @param coreCut 近邻圈下沿权重（低阈值）。
         * @param nearCut 核心圈下沿权重（高阈值）。
         */
        fun ringOf(
            weight: Double,
            coreCut: Double = RingDefaults.DEFAULT_CORE_CUT,
            nearCut: Double = RingDefaults.DEFAULT_NEAR_CUT,
        ): RingAssignment {
            if (coreCut > nearCut) {
                return RingAssignment(RingDefaults.DEFAULT_RING, invalid = true)
            }
            val w = weight.coerceIn(0.0, 1.0)
            val ring = when {
                w >= nearCut -> GraphRing.CORE
                w >= coreCut -> GraphRing.NEAR
                else -> GraphRing.OUTER
            }
            return RingAssignment(ring, invalid = false)
        }
    }
}
