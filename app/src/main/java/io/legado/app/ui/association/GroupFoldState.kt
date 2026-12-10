package io.legado.app.ui.association

/**
 * WB149 · 关系图节点分组折叠 / 展开状态机模型（纯 Kotlin，不接 Compose、不碰 Canvas、不引平台类型）。
 *
 * 为什么存在：关系图节点按家族 / 门派 / 其他等分组成簇展示时，折叠组把成员收进簇、展开组把
 * 成员回填回画布；折叠态与展开态互斥，折叠至少要留一组展开，保证画布可见节点数不为 0。若用
 * 一个可变折叠集合加可空计数，空白键、重复键、空组折叠、全折叠致可见 0、分组超上限这些边界会
 * 藏进默认值；本件把每条出口钉成 sealed 分支：已展开态携带展开分组与回填成员数，已折叠态携带
 * 折叠分组清单与折叠成员总数，拒绝态携带原因码、定位细节与拒绝前快照，消费方按态穷尽分支，
 * 禁 null 兜底、禁静默降级。
 *
 * 〔分工〕本件只定义成员 / 分组 / 簇模型、三态、事件、拒绝原因码与集中阈值；收簇稳定序、回填
 * 报数、各闸门判定与幂等归约见 [GroupFoldMachine]。分组着色见 [NodeColorAssigner]、标签避让
 * 见 [NodeLabelPlacer]、视口缩放见 [GraphZoomResolver]、时间线分域见 [RelationTimelineMachine]，
 * 四者与本件正交、互不引用。
 *
 * 〔纯度〕本件零平台依赖：不 import `android.*` / `androidx.*` / `io.legado.app.ui.*`
 * （包声明 `io.legado.app.ui.association` 非 import；同包类型可直接引用）。
 */

// ─────────────────────────── 输入与快照模型 ───────────────────────────

/**
 * 图上一个可折叠成员节点：身份 [nodeId] + 归属分组键 [groupKey]。
 *
 * [groupKey] 由机器 trim 归一；trim 后为空白的成员在入口被拒，不进有效路径。
 * [nodeId] 为成员稳定标识，接入层去重规则不在本件内。
 */
data class FoldMember(
    /** 成员节点身份；同组成员的稳定次序保留输入清单次序。 */
    val nodeId: String,
    /** 归属分组键（家族 / 门派 / 其他等）；归一后非空。 */
    val groupKey: String,
)

/**
 * 待登记分组：分组键 [groupKey] + 组内成员身份清单 [memberIds]。
 *
 * [memberIds] 允许为空清单（空组可在册，但折叠空组被机器拒绝，见
 * [GroupFoldRejectReason.EMPTY_GROUP_FOLD]）；清单次序即簇内成员次序，不参与分组排序。
 */
data class FoldGroup(
    /** 分组稳定键；trim 后空白、超长或与在册键重复均在入口被拒。 */
    val groupKey: String,
    /** 组内成员身份清单；保持输入次序，可为空。 */
    val memberIds: List<String>,
)

/**
 * 分组计数摘要：分组键 + 成员数；用于展开 / 仍展开分组的对账快照，不挂成员身份清单。
 *
 * @property groupKey 分组稳定键（归一形式）。
 * @property memberCount 组内成员数，恒等于该组成员清单大小，负数值不进本类型。
 */
data class FoldGroupSummary(
    val groupKey: String,
    val memberCount: Int,
)

/**
 * 折叠簇：一个被收起分组的键、簇内成员身份清单与成员总数。
 *
 * 簇清单按分组键字典序稳定输出；簇内成员保持登记次序。[memberCount] 恒等于 [memberIds] 大小，
 * 折叠成员总数由各簇计数汇总，不允许静默丢成员。
 *
 * @property groupKey 被折叠分组键。
 * @property memberIds 簇内成员身份清单（快照副本，调用方不得回写）。
 * @property memberCount 簇内成员总数，显式回报。
 */
data class FoldCluster(
    val groupKey: String,
    val memberIds: List<String>,
    val memberCount: Int,
)

// ─────────────────────────── 集中阈值 ───────────────────────────

/**
 * 折叠链路集中阈值：魔法数只在此处出现一次，改口径只改本对象，机器与测试都回源这里。
 * 数值口径锚点见各常量 KDoc；规格未给的标兜底理由。
 */
object GroupFoldLimits {

    /**
     * 分组数上限：一次登记的分组条数超过本值整批拒绝，不落半批。
     *
     * 〔W21 兜底〕`docs/路线-D15-现代小说人物关系.md:143` 只定节点暖金圆环 / 铜色同现边 /
     * 朱砂敌对边的单点视觉口径，`:145` 只定三条交互；`docs/落文-规格切片/` 全目录检索
     * 「折叠 / 分组数 / 分组键 / 簇」无关系图分组成条目。节点条数口径见
     * `docs/路线-D15-现代小说人物关系.md:153`（契约索引 :209 写 ≤30 节点，D14 现状 60，
     * 30/60 差异待总控裁定）。分组比节点粗一档（家族 / 门派 / 其他等簇），取 12 作为分组簇
     * 软顶：覆盖一章主要人物阵营归集，又不至于簇多到折叠态失去收敛意义；B 段若规格补分组
     * 条数口径，只改本常量。
     */
    const val MAX_GROUP_COUNT: Int = 12

    /**
     * 分组键长度上限：trim 后键长超过本值入口拒绝；键是簇标题短标签，超长不截断、不归默认组。
     *
     * 〔W21 兜底〕规格未给分组键字符长度条目；`docs/落文-规格切片/切片-03-设计token与四层框架.md:146`
     * 只定分组标题 14sp 石青色，未限字数。取 24 个 Unicode 字符：容纳家族 / 门派 / 势力名等
     * 短标签而不把簇标题撑成两行；超长键说明上游分组口径失范，应回到分组源修，不在展示层截断。
     */
    const val MAX_GROUP_KEY_LENGTH: Int = 24
}

// ─────────────────────────── 拒绝原因码 ───────────────────────────

/** 折叠 / 展开拒绝原因码封闭集合：与机器拒绝分支一一对应，供上层按码提示，不靠匹配字符串猜状态。 */
enum class GroupFoldRejectReason {

    /** 分组键空白（空串或纯空白）：无法按键稳定归簇与回填，显式拒绝，不生成空键分组。 */
    BLANK_GROUP_KEY,

    /** 分组键重复：登记清单内两个分组 trim 后同键，或同一折叠批次内目标键重复出现。 */
    DUPLICATE_GROUP_KEY,

    /** 分组键超长：trim 后键长超过 [GroupFoldLimits.MAX_GROUP_KEY_LENGTH]，不静默截断。 */
    KEY_TOO_LONG,

    /** 空组折叠：目标分组成员数为 0，无成员可收进簇，拒绝折叠，保留前快照。 */
    EMPTY_GROUP_FOLD,

    /** 全折叠致可见节点 0：折叠后没有任何展开分组，画布可见成员为 0；至少留一组展开。 */
    ALL_FOLDED_VISIBLE_EMPTY,

    /** 分组数超上限：登记分组条数超过 [GroupFoldLimits.MAX_GROUP_COUNT]，整批不落半批。 */
    GROUP_COUNT_EXCEEDED,

    /** 折叠 / 展开目标键不在在册分组内：无底数可迁移，显式拒绝，不按最近邻键静默靠拢。 */
    UNREGISTERED_GROUP_KEY,
}

// ─────────────────────────── 三态 ───────────────────────────

/**
 * 分组折叠状态机三态（调用方按分支穷尽，禁 null 兜底、禁静默降级）。
 *
 * 上层 `when(state)` 须穷尽三分支：已展开与已折叠态都对外给出现存成员 / 簇快照；拒绝态回退到
 * 拒绝前快照继续归约。折叠态与展开态互斥：折叠分组清单非空即 [Folded]，为空即 [Expanded]。
 */
sealed interface GroupFoldState {

    /**
     * 已展开：在册分组全部回填可见，折叠分组清单为空。
     *
     * @property groups 在册分组计数摘要（按分组键字典序稳定输出）。
     * @property members 全部在册成员快照（回填态可见清单，保持登记次序）。
     * @property expandedGroupKeys 展开分组键清单（= [groups] 键序，显式携带展开分组）。
     * @property backfilledCount 回填成员数；载入落态时为全部成员数，展开事件回填时为本次
     * 回填的成员条数；无回填显式为 0，不静默省略。
     */
    data class Expanded(
        val groups: List<FoldGroupSummary>,
        val members: List<FoldMember>,
        val expandedGroupKeys: List<String>,
        val backfilledCount: Int,
    ) : GroupFoldState

    /**
     * 已折叠：[clusters] 为被收起的分组簇清单；簇外在册分组仍展开可见。
     *
     * @property clusters 折叠分组清单（按分组键字典序稳定序；每簇携成员清单与成员数）。
     * @property foldedMemberCount 折叠成员总数 = 各簇成员数之和，显式回报，不静默丢成员。
     * @property expandedGroups 仍处于展开态的分组摘要（按键字典序）。
     * @property expandedMemberCount 仍可见（回填）成员数 = [visibleMembers] 大小；至少为 1，
     * 为 0 的折叠迁移在入口被 [ALL_FOLDED_VISIBLE_EMPTY] 拒绝。
     * @property visibleMembers 仍可见成员快照（簇外分组成员，保持登记次序）。
     * @property foldedThisTurn 本轮新收进簇的分组数；重复折叠已在册簇不增量，显式为 0。
     */
    data class Folded(
        val clusters: List<FoldCluster>,
        val foldedMemberCount: Int,
        val expandedGroups: List<FoldGroupSummary>,
        val expandedMemberCount: Int,
        val visibleMembers: List<FoldMember>,
        val foldedThisTurn: Int,
    ) : GroupFoldState

    /**
     * 拒绝：空白键 / 重复键 / 超长键 / 空组折叠 / 全折叠致可见 0 / 分组超上限 / 目标未在册，
     * 未生效迁移；拒绝前状态原样保留，改输入后可直接重试。
     *
     * @property reason 拒绝原因码。
     * @property detail 非空定位说明，带实际非法值与阈值口径，供上层留痕。
     * @property stateBefore 拒绝前快照；归约后从该态继续，首帧前为 null。
     */
    data class Rejected(
        val reason: GroupFoldRejectReason,
        val detail: String,
        val stateBefore: GroupFoldState?,
    ) : GroupFoldState

    /**
     * 现存成员快照：已展开态直接给成员清单；已折叠态给仍可见成员；拒绝态回退到拒绝前快照取值，
     * 无前快照返回空清单。机器闸门与对账都经本口径取基线，不直读可空字段。
     */
    val snapshotMembers: List<FoldMember>
        get() = when (this) {
            is Expanded -> members
            is Folded -> visibleMembers
            is Rejected -> stateBefore?.snapshotMembers ?: emptyList()
        }

    /**
     * 折叠分组键清单：已折叠态给簇键序；已展开态为空；拒绝态回退前快照取值。
     */
    val foldedGroupKeys: List<String>
        get() = when (this) {
            is Expanded -> emptyList()
            is Folded -> clusters.map { it.groupKey }
            is Rejected -> stateBefore?.foldedGroupKeys ?: emptyList()
        }
}

// ─────────────────────────── 事件 ───────────────────────────

/** 折叠 / 展开事件封闭集：状态机唯一入口；宿主只发事件、不直接改 [GroupFoldState]。 */
sealed interface GroupFoldEvent {

    /**
     * 载入在册分组：整批校验（分组数上限 → 键空白 → 键长 → 键重复），任一不过整批拒绝不落半批；
     * 通过后全部分组落已展开态，成员回填可见。
     *
     * @property groups 待登记分组清单；空清单落空已展开态。
     */
    data class Load(
        val groups: List<FoldGroup>,
    ) : GroupFoldEvent

    /**
     * 折叠一批分组：目标组成员收进簇，簇清单按键稳定序；闸门依次查空白键、批内重复键、
     * 目标未在册、空组折叠、折叠后可见成员为 0。
     *
     * @property groupKeys 待折叠分组键清单；空清单原样返回当前态。
     */
    data class Fold(
        val groupKeys: List<String>,
    ) : GroupFoldEvent

    /**
     * 展开单个分组：把目标簇成员回填回可见清单并报回填数；目标未在册 / 空白拒绝，
     * 已展开分组重复展开幂等无操作。
     *
     * @property groupKey 待展开分组键。
     */
    data class Expand(
        val groupKey: String,
    ) : GroupFoldEvent
}
