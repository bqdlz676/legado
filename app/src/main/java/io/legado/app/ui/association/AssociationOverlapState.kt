package io.legado.app.ui.association

/**
 * 关系图节点 / 连线重叠检测与最小间距重排 · 状态机模型（纯 Kotlin，不接 Compose、不碰 Canvas、
 * 不引平台类型）。
 *
 * 为什么存在：力导向布局落位后，仍可能出现节点圆互相压盖、节点圆压在连线上的残留重叠；
 * 本件把「检测 → 按最小位移优先迭代推开 → 收敛 / 未收敛显式拒绝」的出口钉成 sealed 分支，
 * 输入硬伤（重合、半径非正、键重复、超量、悬空边、非法线宽、非法配置）与超迭代未收敛一律
 * 走拒绝态并携带原因与载荷，消费方按态穷尽分支，禁 null 兜底、禁静默部分放行。
 *
 * 〔分工〕本件只定义节点 / 连线模型、重叠对、原因码、集中阈值、三态与事件；两两几何判定与
 * 推开迭代规则见 [AssociationOverlapResolver]。标签避让见 [NodeLabelPlacer]、连线标签密度见
 * [EdgeLabelDensityResolver]、力导连续迭代见 [RelationLayoutStepper]，四者分域、互不引用。
 */

// ─────────────────────────── 输入模型 ───────────────────────────

/**
 * 待检测节点：身份键 [id]、圆心 ([centerX], [centerY]) 与半径 [radius]。
 * 姓名、阵营等展示字段归卡片层，本件不挂。
 */
data class AssociationOverlapNode(
    val id: String,
    val centerX: Double,
    val centerY: Double,
    val radius: Double,
)

/**
 * 待检测连线：身份键 [id]、两端节点键 [fromId]/[toId] 与线宽 [lineWidth]；
 * 几何半宽 = lineWidth / 2。悬空端在入口即拒，不静默挂成孤立点。
 */
data class AssociationOverlapEdge(
    val id: String,
    val fromId: String,
    val toId: String,
    val lineWidth: Double,
)

/** 重叠对种类：节点-节点 与 节点-连线两类，供残余清单按类分流提示。 */
enum class AssociationOverlapPairKind {
    /** 两个节点圆轮廓间距不足。 */
    NODE_NODE,

    /** 节点圆轮廓与连线（含线宽半宽）间距不足。 */
    NODE_LINE,
}

/**
 * 一条命中 / 残余的重叠对。
 *
 * @property kind 重叠种类。
 * @property firstId 节点-节点对为其一节点键；节点-连线对为被压节点键。
 * @property secondId 节点-节点对为另一节点键；节点-连线对留空。
 * @property edgeId 节点-连线对所属连线键；节点-节点对为 null。
 */
data class AssociationOverlapPair(
    val kind: AssociationOverlapPairKind,
    val firstId: String,
    val secondId: String?,
    val edgeId: String?,
)

// ─────────────────────────── 原因码 ───────────────────────────

/** 入口拒绝与运行期未收敛原因码：与 [AssociationOverlapResult.Rejected] 载荷一一对应。 */
enum class AssociationOverlapRejectReason {

    /** 两节点中心完全重合：零向量无法定推开方向，除零护栏先于几何迭代拒入，携带键对。 */
    COINCIDENT_CENTERS,

    /** 节点半径非正（≤0 或非有限）：圆无定义，入口即拒，携带节点键。 */
    RADIUS_NON_POSITIVE,

    /** 节点键重复：身份消歧失败，回显会错位，入口即拒，携带重复键。 */
    DUPLICATE_KEY,

    /** 节点数超 [AssociationOverlapLimits.MAX_NODES] 硬上限，未进入 O(n²) 两两检测。 */
    NODE_OVER_LIMIT,

    /** 连线端键不存在于节点集合，携带连线键与缺失节点键。 */
    DANGLING_EDGE,

    /** 迭代次数超上限仍有残余重叠对：显式拒绝并回带残余清单，不静默部分放行。 */
    ITERATION_LIMIT_UNCONVERGED,

    /** 节点圆心坐标含 NaN 或 ±Infinity：几何距离会被污染，入口即拒，携带节点键。 */
    NON_FINITE_COORD,

    /** 连线线宽非有限或为负：半宽无定义，入口即拒，携带连线键。 */
    LINE_WIDTH_INVALID,

    /** 间距 / 上限配置非法（间距为负、上限 ≤0）：判定方向或迭代出口无定义，入口即拒。 */
    INVALID_CONFIG,
}

// ─────────────────────────── 集中阈值 ───────────────────────────

/**
 * 重叠重排集中阈值：魔法数只在此处出现一次，改口径只改本对象，函数体与测试都回源这里。
 * 已锚定值回源既有件；规格未在册的兜底值在各常量 KDoc 写明取值理由。
 */
object AssociationOverlapLimits {

    /**
     * 节点硬上限：对齐同包 [LayoutLimits.MAX_NODES] = 60
     * （docs/路线-D14-力导向Compose.md:20「n<60，纯 Kotlin 计算在 16ms 预算内」）。
     */
    const val MAX_NODES: Int = 60

    /**
     * 迭代轮次兜底上限：对齐既有力模型 MAX_STEPS = 300
     * （app/src/main/java/io/legado/app/ui/components/graph/ForceGraphModel.kt:72；
     * 同包 RelationLayoutState.kt:117），防欠推振荡永不收敛。
     */
    const val MAX_ITERATIONS: Int = 300

    /**
     * 节点轮廓间最小留白（px）兜底：规格未在册（docs/路线-D15-现代小说人物关系.md:154
     * 物理参数属 F-73 待裁）；对齐既有力模型最小间距守卫 MIN_DIST 4px
     * （ForceGraphModel.kt:87），取 4.0px 轮廓到轮廓留白。
     */
    const val DEFAULT_NODE_MIN_GAP_PX: Double = 4.0

    /**
     * 节点轮廓到连线中心线最小留白（px）兜底：规格未在册（同上 F-73 待裁）；
     * 取 2.0px，小于节点间留白，避免边贴圆即被推开。
     */
    const val DEFAULT_NODE_LINE_MIN_GAP_PX: Double = 2.0

    /** 中心重合判定阈值：距离小于此值按完全重合处理；对齐 RelationLayoutStepper.COINCIDENT_EPS。 */
    const val COINCIDENT_EPS: Double = 1e-9
}

/**
 * 间距与上限配置：节点-节点、节点-连线两套最小间距，节点数与迭代轮次两个上限。
 * 调参走 [copy]，函数体内不散落魔法数。
 */
data class AssociationOverlapConfig(
    /** 两节点轮廓之间的最小留白（px）；<0 走 [AssociationOverlapRejectReason.INVALID_CONFIG]。 */
    val nodeMinGap: Double = AssociationOverlapLimits.DEFAULT_NODE_MIN_GAP_PX,

    /** 节点轮廓到连线中心线的最小留白（px）；<0 走 [AssociationOverlapRejectReason.INVALID_CONFIG]。 */
    val nodeLineMinGap: Double = AssociationOverlapLimits.DEFAULT_NODE_LINE_MIN_GAP_PX,

    /** 节点数硬上限；≤0 走 [AssociationOverlapRejectReason.INVALID_CONFIG]。 */
    val maxNodes: Int = AssociationOverlapLimits.MAX_NODES,

    /** 迭代轮次上限；≤0 走 [AssociationOverlapRejectReason.INVALID_CONFIG]。 */
    val maxIterations: Int = AssociationOverlapLimits.MAX_ITERATIONS,
) {
    companion object {
        /** 默认配置实例；单测可 copy 后覆盖单项。 */
        val Default: AssociationOverlapConfig = AssociationOverlapConfig()
    }
}

// ─────────────────────────── 三态 ───────────────────────────

/** 求解出口 sealed：已重排 / 已无重叠 / 拒绝，调用方按分支穷尽，禁 null 兜底、禁静默降级。 */
sealed interface AssociationOverlapResult {

    /**
     * 已重排：输入存在重叠，经迭代推开至全体无重叠。
     *
     * @property nodes 位移后节点位置（按节点键字典序稳定回带，不依赖输入顺序与 hash 序）。
     * @property totalDisplacement 全体节点自原位置起的位移量之和（欧氏距离，px）。
     * @property pushedIds 本轮被推动过的节点键列表（字典序稳定回带）。
     */
    data class Resolved(
        val nodes: List<AssociationOverlapNode>,
        val totalDisplacement: Double,
        val pushedIds: List<String>,
    ) : AssociationOverlapResult

    /**
     * 已无重叠：原样返回，节点位置与输入逐点一致；位置按节点键字典序稳定回带。
     */
    data class NoOverlap(
        val nodes: List<AssociationOverlapNode>,
    ) : AssociationOverlapResult

    /**
     * 拒绝：输入硬伤或超迭代未收敛；[reason] 定因，[detail] 可展示说明，
     * 结构化载荷按原因携带，不靠匹配字符串猜状态。
     */
    data class Rejected(
        val reason: AssociationOverlapRejectReason,
        val detail: String,
        /** [AssociationOverlapRejectReason.COINCIDENT_CENTERS] 命中的完全重合键对。 */
        val coincidentPair: Pair<String, String>? = null,
        /** [AssociationOverlapRejectReason.DUPLICATE_KEY] / [AssociationOverlapRejectReason.RADIUS_NON_POSITIVE] / [AssociationOverlapRejectReason.NON_FINITE_COORD] 节点键。 */
        val badNodeKey: String? = null,
        /** [AssociationOverlapRejectReason.NODE_OVER_LIMIT] 实际节点数。 */
        val overLimitCount: Int? = null,
        /** [AssociationOverlapRejectReason.DANGLING_EDGE] 连线键。 */
        val danglingEdgeId: String? = null,
        /** [AssociationOverlapRejectReason.DANGLING_EDGE] 缺失节点键。 */
        val missingNodeKey: String? = null,
        /** [AssociationOverlapRejectReason.ITERATION_LIMIT_UNCONVERGED] 残余重叠对清单。 */
        val residualPairs: List<AssociationOverlapPair> = emptyList(),
    ) : AssociationOverlapResult
}

// ─────────────────────────── 事件 ───────────────────────────

/** 状态机事件：提交一轮重叠检测与重排求解、复位两类。 */
sealed interface AssociationOverlapEvent {

    /**
     * 提交一轮求解：节点清单、连线清单与集中配置；同一输入两次求解结论逐字段一致。
     */
    data class Resolve(
        val nodes: List<AssociationOverlapNode>,
        val edges: List<AssociationOverlapEdge>,
        val config: AssociationOverlapConfig = AssociationOverlapConfig.Default,
    ) : AssociationOverlapEvent

    /** 复位：回到等待新求解请求的出口，不持有在途快照。 */
    data object Reset : AssociationOverlapEvent
}
