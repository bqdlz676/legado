package io.legado.app.ui.association

/**
 * 人物关系（边）变更时间线状态机模型（纯 Kotlin，不接 Compose、不碰 Canvas、不引平台类型）。
 *
 * 为什么存在：关系图上每条边的新增 / 删除 / 改标签都要按时刻记入一条可回滚的时间线，
 * 宿主可回到任一在册时刻撤销其后的变更；时间线长度有上限，满时淘汰最旧条目并显式回报淘汰数，
 * 淘汰与撤销都不允许静默。若用一个可变列表加几个可空计数，时刻倒退、边 id 空白、超上限、
 * 回滚时刻缺失这些边界会藏进默认值；本件把每条出口钉成 sealed 分支，已记录态携带时间线深度
 * 与时刻跨度，已回滚态携带回滚目标时刻与被撤销变更数，拒绝态携带原因码与前快照，消费方按态
 * 穷尽分支，禁 null 兜底、禁静默降级。
 *
 * 〔分工〕本件只定义变更模型、动作封闭集、三态、事件与集中阈值；按时刻追加、淘汰最旧、
 * 回滚撤销与拒绝判定见 [RelationTimelineMachine]。节点标签避让见 [NodeLabelPlacer]、
 * 分组着色见 [NodeColorAssigner]、视口缩放定档见 [GraphZoomResolver]，三者与本件正交、
 * 互不引用；批注区间合并归 core/annotate/AnnotationMerger，进度合并归 core/sync/
 * ProgressMergePolicy，分域不重叠。
 */

// ─────────────────────────── 变更模型 ───────────────────────────

/**
 * 关系边动作封闭集：只允许新增、删除、改标签三种；其余动作类型编译期不可构造，
 * 回滚与展示层按子类穷尽分支，不接受自由字符串动作。
 */
sealed class RelationChangeAction {

    /** 新增一条关系边；边身份由 [RelationChange.edgeId] 携带。 */
    object Added : RelationChangeAction()

    /** 删除一条关系边；被删边身份由 [RelationChange.edgeId] 携带。 */
    object Removed : RelationChangeAction()

    /**
     * 改标签：同一条边的关系类型词由 [oldLabel] 改为 [newLabel]；
     * 两标签原样回带，回滚展示层据此还原旧标签，不就地改写。
     */
    data class Relabeled(
        val oldLabel: String,
        val newLabel: String,
    ) : RelationChangeAction()
}

/**
 * 一条关系边变更记录：边身份、动作、发生时刻。
 *
 * @property edgeId 关系边稳定标识；空白（空串 / 纯空白）由机器落拒绝态，不进本记录的有效路径。
 * @property action 封闭动作集之一（新增 / 删除 / 改标签）。
 * @property moment 变更时刻（单调非递减时钟读数）；小于时间线最末时刻即时刻倒退，入口即拒。
 */
data class RelationChange(
    val edgeId: String,
    val action: RelationChangeAction,
    val moment: Long,
)

// ─────────────────────────── 集中阈值 ───────────────────────────

/**
 * 时间线集中阈值：魔法数只在此处出现一次，改口径只改本对象，机器与测试都回源这里。
 * 数值口径锚点见各常量 KDoc；规格未给的标兜底理由。
 */
object RelationTimelineLimits {

    /**
     * 时间线深度上限：现存变更条目数达到本值后再追加，淘汰等量最旧条目并回报淘汰数。
     *
     * 兜底取值：`docs/路线-D15-现代小说人物关系.md:143` / `:145` 只定节点边视觉色与
     * 三条交互口径，`:97` 只写边按 weight 截断 220（`PersonGraphExtractor.kt:199-212`），
     * 规格切片均未给历史回滚窗口的深度条目。取 128：覆盖单章整轮边改动的回滚窗口，又不至于
     * 无限累积；量级对齐边截断 220 的过半余量。B 段若规格补历史窗口口径，只改本常量。
     */
    const val MAX_DEPTH: Int = 128

    /**
     * 单批变更上限：一次追加事件携带的变更条数超过本值整批拒绝，不落半批、不逐条部分写入。
     *
     * 兜底取值：规格未给单批写入口径；一次章节重扫产出的边 diff 通常为几十条量级，取 32
     * 作为单批软顶，防止一次性灌入上百条把回滚窗口冲垮；超限整批退回，宿主可分批重放。
     */
    const val MAX_BATCH: Int = 32
}

// ─────────────────────────── 拒绝原因码 ───────────────────────────

/** 时间线拒绝原因码：与机器拒绝分支一一对应，供上层按码提示，不靠匹配字符串猜状态。 */
enum class RelationTimelineRejectReason {

    /** 时刻倒退：新变更时刻早于时间线最末时刻，时间线按时刻单调推进，不接受回插。 */
    MOMENT_REGRESSION,

    /** 边 id 空白（空串或纯空白）：无法按边稳定归位与回滚，显式拒绝，不生成空身份记录。 */
    BLANK_EDGE_ID,

    /** 单批变更数超上限：一批条数超过 [RelationTimelineLimits.MAX_BATCH]，整批不落半批。 */
    BATCH_EXCEEDED,

    /** 回滚时刻不在时间线中：目标时刻无在册变更可锚定，拒绝回滚，保留前快照。 */
    ROLLBACK_MOMENT_NOT_FOUND,
}

// ─────────────────────────── 三态 ───────────────────────────

/**
 * 时间线状态机三态（调用方按分支穷尽，禁 null 兜底、禁静默降级）。
 *
 * 上层 `when(state)` 须穷尽三分支；已记录与已回滚态都对外给出现存变更快照，拒绝态回退到
 * 拒绝前快照继续归约。
 */
sealed interface RelationTimelineState {

    /**
     * 已记录：变更已按时刻追加进时间线；[changes] 为现存条目（按追加次序、时刻非递减），
     * [depth] 为现存条数，[span] 为时刻跨度（最末时刻 − 最初时刻；空线或单条均为 0），
     * [evictedThisTurn] 为本轮被淘汰的最旧条目数；无淘汰时显式为 0，不静默省略。
     *
     * @property changes 现存变更快照，不可变清单；调用方不得回写。
     * @property depth 现存条数，恒等于 [changes] 大小。
     * @property span 时刻跨度（最末时刻 − 最初时刻）；空线 / 单条为 0。
     * @property evictedThisTurn 本轮淘汰最旧条目数；未触发淘汰为 0。
     */
    data class Recorded(
        val changes: List<RelationChange>,
        val depth: Int,
        val span: Long,
        val evictedThisTurn: Int,
    ) : RelationTimelineState

    /**
     * 已回滚：撤销了 [targetMoment] 之后的变更；[undoneCount] 为被撤销变更条数，
     * [changes] 为回滚后留存（时刻 ≤ 目标时刻）的快照。撤销数为 0 时同样落本态，
     * 显式回报 0，不并入已记录态掩盖回滚动作。
     *
     * @property targetMoment 回滚锚定的在册时刻。
     * @property undoneCount 被撤销（时刻晚于目标时刻）的变更条数；无晚于条目为 0。
     * @property changes 回滚后留存的变更快照。
     */
    data class RolledBack(
        val targetMoment: Long,
        val undoneCount: Int,
        val changes: List<RelationChange>,
    ) : RelationTimelineState

    /**
     * 拒绝：时刻倒退 / 边 id 空白 / 单批超上限 / 回滚时刻缺失，未写入时间线；
     * 拒绝前状态原样保留，改输入后可直接重试。
     *
     * @property reason 拒绝原因码。
     * @property detail 非空定位说明，带实际非法值与阈值口径，供上层留痕。
     * @property stateBefore 拒绝前快照；归约后从该态继续，无前快照时为 null。
     */
    data class Rejected(
        val reason: RelationTimelineRejectReason,
        val detail: String,
        val stateBefore: RelationTimelineState?,
    ) : RelationTimelineState

    /**
     * 现存变更快照：已记录 / 已回滚态直接给出清单；拒绝态回退到拒绝前快照取值，
     * 无前快照返回空清单。机器追加与回滚判定都经本口径取基线，不直读可空字段。
     */
    val snapshot: List<RelationChange>
        get() = when (this) {
            is Recorded -> changes
            is RolledBack -> changes
            is Rejected -> stateBefore?.snapshot ?: emptyList()
        }
}

// ─────────────────────────── 事件 ───────────────────────────

/** 时间线事件：状态机唯一入口；宿主只发事件、不直接改 [RelationTimelineState]。 */
sealed interface RelationTimelineEvent {

    /**
     * 追加单条变更：先校验边身份与时刻，再按时刻记入时间线；深度满时淘汰最旧并回报淘汰数。
     *
     * @property change 待记录变更（边 id、动作、时刻）。
     */
    data class Append(
        val change: RelationChange,
    ) : RelationTimelineEvent

    /**
     * 追加一批变更：整批校验（条数上限 → 边身份 → 时刻单调），任一不过整批拒绝不落半批；
     * 通过后按清单次序逐条并入，深度满时按最旧次序淘汰。
     *
     * @property changes 待记录变更清单；空清单原样返回当前态。
     */
    data class AppendBatch(
        val changes: List<RelationChange>,
    ) : RelationTimelineEvent

    /**
     * 回滚到指定在册时刻：撤销时刻晚于该时刻的全部变更并回报撤销数；
     * 目标时刻不在时间线中落 [RelationTimelineRejectReason.ROLLBACK_MOMENT_NOT_FOUND]。
     *
     * @property moment 回滚锚定时刻，须与某条在册变更时刻相等。
     */
    data class Rollback(
        val moment: Long,
    ) : RelationTimelineEvent
}
