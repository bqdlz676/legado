package io.legado.app.ui.association

/**
 * 人物关系图力导布局 · 状态机模型（纯 Kotlin，不接 Compose、不碰 Canvas、不引平台类型）。
 *
 * 为什么存在：关系图布局在「未建图 → 迭代中 → 收敛 / 超量拒绝 / 失败」之间有五条出口。
 * 若用一个可变 loading 布尔加可空 error 串，边界会藏进可空字段；本件把每条出口钉成
 * sealed 分支，当前坐标快照、代数与位移随状态携带，消费方按态穷尽分支，禁 null 兜底、
 * 禁静默降级。
 *
 * 〔分工〕本件只定义节点/边模型、五态、事件与集中阈值；单步力学迭代与事件迁移规则见
 * [RelationLayoutStepper]。
 */

// ─────────────────────────── 输入与快照模型 ───────────────────────────

/** 布局节点：身份 [id] + 强度 [weight]；姓名、阵营等展示字段归卡片层，本件不挂。 */
data class LayoutNode(
    val id: String,
    val weight: Double,
)

/** 关系边：两端节点 id [a]/[b] 与共现强度 [weight]；悬空边入口即拒，不静默挂成孤立点。 */
data class LayoutEdge(
    val a: String,
    val b: String,
    val weight: Double,
)

/** 布局图：节点与边的不可变输入快照；迭代过程不修改本对象。 */
data class LayoutGraph(
    val nodes: List<LayoutNode>,
    val edges: List<LayoutEdge>,
)

/** 画布边界矩形：节点坐标每步被钳入该矩形，孤立点不得飞出画布。 */
data class LayoutBounds(
    val minX: Double,
    val minY: Double,
    val maxX: Double,
    val maxY: Double,
) {
    /** 四向边界必须全部有限；退化矩形在入口被拒，不进迭代。 */
    fun isFinite(): Boolean =
        minX.isFinite() && minY.isFinite() && maxX.isFinite() && maxY.isFinite()
}

/** 布局后单个节点坐标；[clamped] 留痕表示本步是否被边界矩形钳位过。 */
data class LayoutPoint(
    val id: String,
    val x: Double,
    val y: Double,
    val clamped: Boolean,
)

/** 一帧布局快照：[step] 步号 + 全体坐标 + 本步最大节点位移（收敛判据依据）。 */
data class LayoutSnapshot(
    val step: Int,
    val points: List<LayoutPoint>,
    val maxDisplacement: Double,
)

// ─────────────────────────── 原因码 ───────────────────────────

/** 入口拒绝原因码：与状态机拒绝/失败分支一一对应，供上层按码提示，不靠匹配字符串猜状态。 */
enum class LayoutRejectReason {
    /** 节点列表为空，无点可布。 */
    EMPTY_GRAPH,

    /** 节点数超 [LayoutLimits.MAX_NODES] 硬上限，未进入 O(n²) 斥力。 */
    OVER_LIMIT,

    /** 节点 id 重复，身份消歧失败。 */
    DUPLICATE_NODE,

    /** 边指向节点集合中不存在的 id。 */
    DANGLING_EDGE,

    /** 既有快照坐标含 NaN 或 ±Infinity。 */
    NON_FINITE_COORD,

    /** 边界矩形退化或非有限。 */
    INVALID_BOUNDS,

    /** 节点/边权重非有限或为负。 */
    INVALID_WEIGHT,

    /** 迭代事后坐标产生 NaN/Inf；按口径不把非有限值传出快照。 */
    NON_FINITE_RESULT,
}

/** 失败细分码：迭代运行期出现的不可归类出口。 */
enum class LayoutFailureCode {
    /** 迭代事后坐标产生 NaN/Inf；按口径不把非有限值传出快照。 */
    NON_FINITE_RESULT,

    /** 其余未归类失败。 */
    OTHER,
}

// ─────────────────────────── 集中阈值 ───────────────────────────

/**
 * 力导布局集中阈值：魔法数只在此处出现一次，改口径只改本对象，函数体与测试都回源这里。
 * 数值口径锚点见各常量 KDoc；规格未给的力学标度按兜底理由取值。
 */
object LayoutLimits {

    /** 节点硬上限：路线 §三.3「节点数上限 60」（docs/路线-D14-力导向Compose.md:20）。 */
    const val MAX_NODES: Int = 60

    /**
     * 迭代步数兜底上限：路线未给步数口径；对齐既有 D14 模型
     * `app/src/main/java/io/legado/app/ui/components/graph/ForceGraphModel.kt:72`
     * 「兜底步数上限 300」，防欠阻尼振荡永不收敛。
     */
    const val MAX_STEPS: Int = 300

    /** 收敛位移阈值：路线 §三.2「连续小位移 < 0.5px 判收敛」（docs/路线-D14-力导向Compose.md:19）。 */
    const val CONVERGENCE_EPS: Double = 0.5

    /** 阻尼（合力保留率）：路线 §三.2「阻尼 0.85」（docs/路线-D14-力导向Compose.md:19）。 */
    const val DAMPING: Double = 0.85

    /** 单步位移上限兜底：防初始堆叠合力爆发散；规格未给，取 8.0 参考量级。 */
    const val DEFAULT_MAX_STEP: Double = 8.0

    /** 斥力强度兜底：规格未给，取 80.0 参考量级。 */
    const val DEFAULT_REPULSION: Double = 80.0

    /** 弹簧刚度兜底：规格未给，取 0.1 参考量级。 */
    const val DEFAULT_ATTRACTION: Double = 0.1

    /** 弹簧自然长度兜底：规格未给，取 100.0（px 参考量级）。 */
    const val DEFAULT_REST_LENGTH: Double = 100.0
}

// ─────────────────────────── 五态 ───────────────────────────

/** 布局状态机五态（调用方按分支穷尽，禁 null 兜底、禁静默降级）。 */
sealed interface RelationLayoutState {

    /** 未初始化：无图、无坐标，等待 [RelationLayoutEvent.BuildGraph]。 */
    data object Uninitialized : RelationLayoutState

    /**
     * 迭代中：图已被接受，布局在跑。
     *
     * @property generation 代数：每次建图单调递增；迟到/重复的 Step 事件按代数不符丢弃。
     * @property graph 本轮布局图（节点 + 边），步骤推进时原样回带，保证状态自洽可续跑。
     * @property bounds 本轮画布边界矩形。
     * @property snapshot 当前坐标快照。
     * @property steps 已跑步数。
     * @property maxDisplacement 最近一步最大节点位移。
     */
    data class Iterating(
        val generation: Long,
        val graph: LayoutGraph,
        val bounds: LayoutBounds,
        val snapshot: LayoutSnapshot,
        val steps: Int,
        val maxDisplacement: Double,
    ) : RelationLayoutState

    /**
     * 已收敛：最近一步全体位移低于 [LayoutLimits.CONVERGENCE_EPS]，布局落定。
     *
     * @property snapshot 收敛时坐标快照。
     * @property steps 收敛时累计步数。
     * @property finalMaxDisplacement 最后一步最大位移。
     */
    data class Converged(
        val snapshot: LayoutSnapshot,
        val steps: Int,
        val finalMaxDisplacement: Double,
    ) : RelationLayoutState

    /**
     * 超量拒绝：节点数超 [LayoutLimits.MAX_NODES]，未进入力迭代。
     *
     * @property nodeCount 触发拒绝的实际节点数。
     * @property reason 拒绝原因（恒为 [LayoutRejectReason.OVER_LIMIT]）。
     * @property detail 可展示的拒绝说明，带上限数值。
     */
    data class RejectedOverLimit(
        val nodeCount: Int,
        val reason: LayoutRejectReason,
        val detail: String,
    ) : RelationLayoutState

    /**
     * 失败：入口非法（悬空边 / 非有限坐标 / 权重非法等）或迭代运行期不可归类出口。
     *
     * @property failureCode 失败细分码；入口拒绝时为 [LayoutFailureCode.OTHER]。
     * @property rejectReason 入口拒绝原因；运行期失败为 null。
     * @property detail 可展示的失败说明。
     */
    data class Failed(
        val failureCode: LayoutFailureCode,
        val rejectReason: LayoutRejectReason?,
        val detail: String,
    ) : RelationLayoutState
}

// ─────────────────────────── 事件 ───────────────────────────

/** 布局状态机事件：建图、推进一步、复位三类。 */
sealed interface RelationLayoutEvent {

    /**
     * 建图：提交节点、边与画布边界；每次调用代数 +1，旧代在途步骤随之作废。
     *
     * @property nodes 节点清单（id + 强度）。
     * @property edges 关系边清单。
     * @property bounds 画布边界矩形。
     */
    data class BuildGraph(
        val nodes: List<LayoutNode>,
        val edges: List<LayoutEdge>,
        val bounds: LayoutBounds,
    ) : RelationLayoutEvent

    /**
     * 推进一步：携带期望代数；与当前代数不符（迟到/重复）时原样保留当前态，不推进坐标。
     *
     * @property generation 本次步骤期望对应的代数。
     */
    data class Step(val generation: Long) : RelationLayoutEvent

    /** 复位：回到未初始化态，清空快照与代数。 */
    data object Reset : RelationLayoutEvent
}
