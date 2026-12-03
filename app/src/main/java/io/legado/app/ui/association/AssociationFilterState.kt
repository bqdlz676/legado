package io.legado.app.ui.association

/**
 * WB169 · 关系图节点类型过滤 / 可见集计算状态机模型（纯 Kotlin，不接 Compose、不碰 Canvas、
 * 不引平台类型）。
 *
 * 为什么存在：关系图节点按类型（主角 / 配角 / 阵营标签等）勾选显隐时，需要一份「在册节点 +
 * 类型勾选集 → 可见节点标识清单 + 被隐藏数量 + 是否全隐」的确定性归约。若用一个可变勾选集合
 * 加可空可见清单，空勾选（全隐）、空节点集、空白类型键、类型数超上限、节点数超上限、勾选到
 * 未知类型键这些边界会藏进默认值；本件把每条出口钉成 sealed 分支：已计算态携带可见标识清单、
 * 隐藏数量、是否全隐与本轮勾选键快照，拒绝态携带原因码、定位细节与拒绝前快照，消费方按态穷尽
 * 分支，禁 null 兜底、禁静默降级。
 *
 * 〔分工〕本件只管「按节点类型勾选集计算可见节点集与被隐藏数量、全选 / 全不选边界、类型键非法
 * 拒绝」。节点配色见 [NodeColorAssigner]、视口缩放见 [GraphZoomResolver]、连线标签密度见
 * [EdgeLabelDensityResolver]、分组折叠见 [GroupFoldMachine]，四者与本件正交、互不引用；
 * 本件不改配色、不改缩放、不改连线标签密度、不改分组簇归属。
 *
 * 〔纯度〕本件零平台依赖：不 import `android.*` / `androidx.*` / `io.legado.app.ui.*` /
 * `io.legado.app.ui.book.*`（包声明 `io.legado.app.ui.association` 非 import；同包类型可
 * 直接引用）。
 */

// ─────────────────────────── 输入模型 ───────────────────────────

/**
 * 图上一个待过滤节点：稳定标识 [nodeId] + 归属类型键 [typeKey]。
 *
 * [typeKey] 由归约器 trim 归一；trim 后为空白的节点在入口被拒，不进有效路径。
 * [nodeId] 为节点稳定标识，接入层去重规则不在本件内。
 *
 * @property nodeId 节点稳定标识；可见清单按本标识字典序稳定输出。
 * @property typeKey 节点类型键（主角 / 配角 / 阵营标签等）；归一后非空。
 */
data class AssociationFilterNode(
    val nodeId: String,
    val typeKey: String,
)

// ─────────────────────────── 集中阈值 ───────────────────────────

/**
 * 类型过滤链路集中阈值：魔法数只在此处出现一次，改口径只改本对象，归约器与测试都回源这里。
 * 数值口径锚点见各常量 KDoc；规格未给的标兜底理由。
 */
object AssociationFilterLimits {

    /**
     * 在册节点数上限：输入节点条数超过本值整批拒绝，不落半批。
     *
     * 〔W21 锚点〕`docs/落文-模块契约索引.md:209` D14/D15 行写「力导向 ≤30 节点」；
     * `docs/路线-D15-现代小说人物关系.md:153` 记载 D14 实现现状为 60、契约索引口径 30，
     * 30/60 差异回传总控裁定，本件取契约索引登记的 30 作为过滤入口软顶；裁定落地后只改本常量。
     */
    const val MAX_NODE_COUNT: Int = 30

    /**
     * 在册类型键数上限：节点清单去重后的类型键条数超过本值整批拒绝。
     *
     * 〔W21 兜底〕`docs/路线-D15-现代小说人物关系.md` §3.2（:75-87）只定主角 / 重要配角 /
     * 路人三档分层阈值（路人不进关系图），`docs/落文-规格切片/` 全目录检索「类型 / 分类 /
     * 勾选条数」无可勾选类型键条数条目。取 8：覆盖分层档（主角 / 配角）叠加阵营 / 势力标签双轴
     * 后仍留余量，又不至于类型键多到勾选面板失收敛；B 段若规格补类型条数口径，只改本常量。
     */
    const val MAX_TYPE_COUNT: Int = 8
}

// ─────────────────────────── 拒绝原因码 ───────────────────────────

/** 类型过滤拒绝原因码封闭集合：与归约器拒绝分支一一对应，供上层按码提示，不靠匹配字符串猜状态。 */
enum class AssociationFilterRejectReason {

    /** 节点集为空：在册节点清单为 0，无底数可计算可见集；显式拒绝，不生成空可见集默认态。 */
    EMPTY_NODE_SET,

    /** 类型键空白：节点类型键 trim 后为空串，或勾选集内含空白键；无法按键稳定归组与匹配。 */
    BLANK_TYPE_KEY,

    /** 类型数超上限：去重后的在册类型键条数超过 [AssociationFilterLimits.MAX_TYPE_COUNT]，整批不落半批。 */
    TYPE_COUNT_EXCEEDED,

    /** 节点数超上限：在册节点条数超过 [AssociationFilterLimits.MAX_NODE_COUNT]，整批不落半批。 */
    NODE_COUNT_EXCEEDED,

    /** 未知类型键：勾选集中出现节点清单里不存在的类型键；不静默忽略、不按最近邻键靠拢。 */
    UNKNOWN_TYPE_KEY,
}

// ─────────────────────────── 两态 ───────────────────────────

/**
 * 类型过滤状态机两态（调用方按分支穷尽，禁 null 兜底、禁静默降级）。
 *
 * 上层 `when(state)` 须穷尽两分支：已计算态对外给可见标识清单、隐藏数量与全隐标记；拒绝态回退
 * 到拒绝前快照继续归约。全隐由 [Computed.hiddenAll] 显式携带，不靠「可见清单为空」这一歧义形态
 * 推断。
 */
sealed interface AssociationFilterState {

    /**
     * 已计算：在册节点按本轮勾选类型键归出可见集；隐藏数量与全隐标记显式回报。
     *
     * @property visibleNodeIds 可见节点标识快照（按 [AssociationFilterNode.nodeId] 字典序
     * 稳定输出；空勾选集或勾选类型均无命中时为空清单）。
     * @property hiddenCount 被隐藏节点数 = [totalCount] − [visibleNodeIds].size，显式回报，
     * 不静默丢节点。
     * @property hiddenAll 是否全隐：可见清单为空即全隐；空勾选集走本分支并置 true，与「节点集
     * 为空被拒」区分开。
     * @property selectedTypeKeys 本轮生效勾选键快照（trim 归一后按字典序稳定输出；空勾选集
     * 为空清单）。
     * @property totalCount 在册节点总数，恒等于输入节点清单大小。
     */
    data class Computed(
        val visibleNodeIds: List<String>,
        val hiddenCount: Int,
        val hiddenAll: Boolean,
        val selectedTypeKeys: List<String>,
        val totalCount: Int,
    ) : AssociationFilterState

    /**
     * 拒绝：节点集为空 / 类型键空白 / 类型数超上限 / 节点数超上限 / 未知类型键，未生效计算；
     * 拒绝前状态原样保留，改输入后可直接重试。
     *
     * @property reason 拒绝原因码。
     * @property detail 非空定位说明，带实际非法值与阈值口径，供上层留痕。
     * @property stateBefore 拒绝前快照；归约后从该态继续，首帧前为 null。
     */
    data class Rejected(
        val reason: AssociationFilterRejectReason,
        val detail: String,
        val stateBefore: AssociationFilterState?,
    ) : AssociationFilterState

    /**
     * 可见节点标识快照：已计算态直接给清单；拒绝态回退到拒绝前快照取值，无前快照返回空清单。
     * 归约器对账与上层渲染都经本口径取基线，不直读可空字段。
     */
    val snapshotVisibleNodeIds: List<String>
        get() = when (this) {
            is Computed -> visibleNodeIds
            is Rejected -> stateBefore?.snapshotVisibleNodeIds ?: emptyList()
        }

    /**
     * 被隐藏节点数：已计算态给计数；拒绝态回退前快照取值，无前快照返回 0。
     */
    val snapshotHiddenCount: Int
        get() = when (this) {
            is Computed -> hiddenCount
            is Rejected -> stateBefore?.snapshotHiddenCount ?: 0
        }
}

// ─────────────────────────── 事件 ───────────────────────────

/** 类型过滤事件封闭集：状态机唯一入口；宿主只发事件、不直接改 [AssociationFilterState]。 */
sealed interface AssociationFilterEvent {

    /**
     * 应用一轮类型勾选：整批校验（节点集 → 节点数上限 → 类型键空白 → 类型数上限 → 勾选键空白 →
     * 未知类型键），任一不过整批拒绝不落半批；通过后按勾选集归出可见集。
     *
     * @property nodes 在册节点清单；空清单走 [AssociationFilterRejectReason.EMPTY_NODE_SET]。
     * @property selectedTypeKeys 类型勾选集；空集视为全隐（显式 [Computed.hiddenAll] 态），
     * 不与空节点集混淆。
     */
    data class Apply(
        val nodes: List<AssociationFilterNode>,
        val selectedTypeKeys: Set<String>,
    ) : AssociationFilterEvent
}
