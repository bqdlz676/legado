package io.legado.app.ui.association

/**
 * 关系图连线标签（关系类型词）显示密度状态机模型（纯 Kotlin，不接 Compose、不碰 Canvas、不引平台类型）。
 *
 * 为什么存在：缩放档位只给出「本档开 / 关边标签」的布尔开关（见 [GraphZoomState]），
 * 同一档内可见边数量仍会从单边堆到几十条：边少全显、边多抽稀（每隔几条留一条）、
 * 边过多整层隐藏。本件把三档出口与拒绝原因钉成 sealed 分支，阈值集中在 [EdgeLabelBudget]，
 * 消费方按态穷尽分支，禁 null 兜底、禁静默降级；抽稀与全隐都必须回报被藏条数。
 *
 * 〔分工〕本件只定义状态形状、事件与阈值口径；分流规则、抽稀间隔与守恒计数见
 * [EdgeLabelDensityResolver]。节点标签避让见 [NodeLabelPlacer]（登记「节点标签」一套密度），
 * 本件登记「连线标签」另一套密度，两套口径分域、互不引用；分组折叠见 [GroupFoldMachine]。
 */

// ─────────────────────────── 原因码 ───────────────────────────

/** 连线标签密度求解拒绝原因码：与状态机拒绝分支一一对应，供上层按码提示，不靠匹配字符串猜状态。 */
enum class EdgeLabelRejectReason {

    /** 可见边数为负：计数方向无定义，未静默钳成 0。 */
    EDGE_COUNT_NEGATIVE,

    /** 节点数为负：计数方向无定义，未静默钳成 0。 */
    NODE_COUNT_NEGATIVE,

    /** 缩放档未知：档位为 null，或档序号不在已定档表内；无档可依，不出默认档兜底。 */
    UNKNOWN_ZOOM_TIER,

    /** 密度上限非正：上限 ≤0 时抽稀间隔无定义，入口即拒。 */
    INVALID_DENSITY_CAP,
}

// ─────────────────────────── 集中阈值 ───────────────────────────

/**
 * 连线标签密度集中阈值：魔法数只在此处出现一次，改口径只改本对象，求解器与测试都回源这里。
 * 数值口径锚点见各常量 KDoc；规格无条目处标兜底理由。
 */
object EdgeLabelLimits {

    /**
     * 全显边数上限：可见边数 ≤ 本值且节点数 ≤ [NODE_FULL_MAX] 时全显。
     * 兜底：`docs/路线-D15-现代小说人物关系.md:143` 只定节点 / 边视觉色，`:145` 只写「两指缩放」
     * 交互；`docs/落文-规格切片/切片-19-3D地球仪细节.md:55`、`切片-20-3D沙盘与地球仪合并.md:72`
     * 仅定性写「近距浮现、远距淡出、按重要性分级」，未给 ego-network 边标签密度数值条目。
     * 取 12：一期只做「当前人物 + 直连一层」ego-network（`docs/路线-D15-现代小说人物关系.md:214`），
     * 一层直连 12 条关系词在一屏内不堆字。
     */
    const val FULL_MAX_EDGES: Int = 12

    /**
     * 抽稀边数上限：可见边数 ≤ 本值走抽稀，> 本值整层隐藏。
     * 兜底：规格未给抽稀上限；取 40——超过 40 条边标签即便抽稀仍会互相叠压成字团，
     * 整层隐藏，待放大到更高档再露出。
     */
    const val SPARSE_MAX_EDGES: Int = 40

    /**
     * 全显节点数上限：节点数 > 本值时即便边数少也降级抽稀。
     * 兜底：规格未给节点规模分级；取 24——节点过密时全显边标签会被节点名挤撞，
     * 与节点标签避让层分域计数，不在本件内做框位避让。
     */
    const val NODE_FULL_MAX: Int = 24

    /**
     * 密度上限（一屏同时可读的边标签条数）：抽稀间隔 = 向上取整(边数 / 本上限)。
     * 兜底：规格未给可读标签条数；取 12，与 [FULL_MAX_EDGES] 同量级，保证抽稀后
     * 同屏留存的标签不超过一屏可读条数。
     */
    const val DENSITY_CAP: Int = 12
}

/**
 * 密度阈值配置：四项阈值全部钉在这一处，函数体不散落魔法数；调参走 [copy]，
 * 测试可传自定义配置逼出边界分支，不改默认口径。
 *
 * @property fullMaxEdges 全显边数上限，见 [EdgeLabelLimits.FULL_MAX_EDGES]。
 * @property sparseMaxEdges 抽稀边数上限，见 [EdgeLabelLimits.SPARSE_MAX_EDGES]。
 * @property nodeFullMax 全显节点数上限，见 [EdgeLabelLimits.NODE_FULL_MAX]。
 * @property densityCap 密度上限（一屏可读边标签条数），≤0 走 [EdgeLabelRejectReason.INVALID_DENSITY_CAP]。
 */
data class EdgeLabelBudget(
    val fullMaxEdges: Int = EdgeLabelLimits.FULL_MAX_EDGES,
    val sparseMaxEdges: Int = EdgeLabelLimits.SPARSE_MAX_EDGES,
    val nodeFullMax: Int = EdgeLabelLimits.NODE_FULL_MAX,
    val densityCap: Int = EdgeLabelLimits.DENSITY_CAP,
) {
    companion object {
        /** 默认配置：回源 [EdgeLabelLimits] 四项常量。 */
        val Default: EdgeLabelBudget = EdgeLabelBudget()
    }
}

// ─────────────────────────── 三态 ───────────────────────────

/** 连线标签密度求解状态机四态（调用方按分支穷尽，禁 null 兜底、禁静默降级）。 */
sealed interface EdgeLabelState {

    /**
     * 全显：本档开启边标签，且边数 / 节点数都在全显上限内，全部 [edgeCount] 条边标签绘制。
     *
     * @property edgeCount 本轮可见边数，原样回带不改写。
     */
    data class FullShown(
        val edgeCount: Int,
    ) : EdgeLabelState

    /**
     * 抽稀：边数超全显上限但未到隐藏上限；每隔 [interval] 条留一条，留 [shownCount] 条，
     * 藏 [hiddenCount] 条；显示数与隐藏数守恒：shownCount + hiddenCount = 原始边数。
     *
     * @property interval 抽稀间隔（≥1）：第 1、1+interval、1+2·interval… 条保留。
     * @property shownCount 本轮保留显示的边标签条数。
     * @property hiddenCount 本轮被抽稀隐藏的边标签条数，禁静默丢条。
     */
    data class Sparse(
        val interval: Int,
        val shownCount: Int,
        val hiddenCount: Int,
    ) : EdgeLabelState

    /**
     * 全隐：档位开关关闭，或边数超抽稀上限；[hiddenCount] 为本轮被隐藏的边标签条数，
     * 必须显式报数，禁静默并入全显掩盖隐藏。
     *
     * @property hiddenCount 本轮隐藏的边标签条数。
     */
    data class Hidden(
        val hiddenCount: Int,
    ) : EdgeLabelState

    /**
     * 拒绝：边数负 / 节点数负 / 缩放档未知 / 密度上限非正，未产出有效密度快照。
     *
     * @property reason 拒绝原因码。
     * @property detail 可展示的拒绝说明，带上非法输入或档位信息。
     */
    data class Rejected(
        val reason: EdgeLabelRejectReason,
        val detail: String,
    ) : EdgeLabelState
}

// ─────────────────────────── 事件 ───────────────────────────

/** 连线标签密度状态机事件：提交一轮节点 / 边计数观测与当前缩放档。 */
sealed interface EdgeLabelEvent {

    /**
     * 计数观测：本轮画布内 [nodeCount] 个节点、[edgeCount] 条可见边，所属缩放档 [tier]；
     * [tier] 为 null 表示档位未知，求解器按拒绝分支处理，不猜默认档。
     *
     * @property nodeCount 本轮可见节点数（非负为有效输入）。
     * @property edgeCount 本轮可见边数（非负为有效输入）。
     * @property tier 当前缩放档；null 或档序号未知走 [EdgeLabelRejectReason.UNKNOWN_ZOOM_TIER]。
     */
    data class Observe(
        val nodeCount: Int,
        val edgeCount: Int,
        val tier: ZoomTier?,
    ) : EdgeLabelEvent
}
