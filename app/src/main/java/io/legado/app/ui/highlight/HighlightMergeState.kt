package io.legado.app.ui.highlight

/**
 * WB330 · 划线区间归并判定的状态模型：区间数据、合并段模型、封闭裁决结果与拒绝原因码。
 *
 * 为什么存在：阅读页同一章节内相邻 / 重叠的两条划线，是否折成一个展示段，需要一处不依赖
 * 视图与持久化的纯区间口径；本件只持有数据类型与状态封闭面，相邻判定与贪心成段的纯函数
 * 实现见 [HighlightMergePlanner]。零平台依赖：不绑定平台 API、不碰排版引擎对象。
 *
 * 〔口径冻结〕
 * - 章节下标 0 起始；合并只在同一 [HighlightSpanInterval.chapterIndex] 内发生，跨章即使
 *   首尾相接也各自成段，绝不跨章合并。
 * - 颜色 token 不同即不合并：同章相邻但色档不同，各自成段，不按优先级互相压盖。
 * - 可并入条件：同章、同色，且下一条起下标 ≤ 当前段止下标 + 间隙容差；重叠区间同样满足。
 * - 起止倒序 / 下标为负、区间条数超上限均为显式拒绝分支，禁 null 兜底、禁默认值降级。
 */
object HighlightMergeLimits {

    /**
     * 相邻间隙容差（字符）：同章同色两段起点相距不超过此值即可并入同一段；超出即另起一段。
     *
     * 规格核对（W21）：已检索 `docs/落文-规格切片/` 全部切片与
     * `docs/落文-规格切片/落文-原文-04-八项新功能.md`，规格未单列划线区间合并的间隙容差，
     * 故取兜底值 1 字符：字符偏移在片段切分边界存在 ±1 误差，保留 1 字符松量；相隔 2 字及
     * 以上视为两段独立划线。阈值集中此处定义，不在分支散落魔法数。
     */
    const val DEFAULT_GAP_TOLERANCE: Int = 1

    /**
     * 一次归并允许收录的区间条数上限（兜底：规格无条目；取 20 条，与同包跨页片段上限同档，
     * 超出整批拒绝、不截断后段；参考 `CrossPageHighlightLimits.MAX_FRAGMENT_COUNT = 20`）。
     */
    const val MAX_INTERVAL_COUNT: Int = 20
}

/**
 * 一条划线区间（不可变纯数据；拒绝分支也保留原值，供上层回显核对）。
 *
 * @property id 划线唯一标识；拒绝留痕按它指认条目
 * @property chapterIndex 章节下标（0 起始）；合并只在同章内发生
 * @property start 区间起下标（字符偏移，非负）
 * @property end 区间止下标（字符偏移，不小于 [start]）
 * @property colorToken 色档 token 名；同色才可并入，色档不同各自成段
 */
data class HighlightSpanInterval(
    val id: String,
    val chapterIndex: Int,
    val start: Int,
    val end: Int,
    val colorToken: String,
)

/**
 * 合并段：同章同色首尾相接 / 重叠的划线折成一段；段内原始条目原样保留，可展开还原。
 *
 * @property chapterIndex 所属章节下标；一段只属一章
 * @property start 段起点（段内最小起下标）
 * @property end 段终点（段内最大止下标）
 * @property colorToken 段内统一色档 token；成段保证同色
 * @property sourceIds 段内原始划线标识清单，按段内次序保留，用于回溯不丢条目
 */
data class HighlightMergedSegment(
    val chapterIndex: Int,
    val start: Int,
    val end: Int,
    val colorToken: String,
    val sourceIds: List<String>,
) {
    /** 段内原始划线条数。 */
    val memberCount: Int get() = sourceIds.size
}

/** 归并拒绝原因；每个分支对应一类显式边界，禁 null、禁静默降级兜底。 */
enum class HighlightMergeRejectReason {

    /** 区间列表为空：没有任何可归并的划线区间。 */
    EMPTY_INTERVALS,

    /** 区间下标为负：起点或终点小于 0；字符偏移必须非负。 */
    INTERVAL_NEGATIVE,

    /** 区间起止倒序：起点大于终点；无法判定相邻关系。 */
    INTERVAL_REVERSED,

    /** 区间条数超过 [HighlightMergeLimits.MAX_INTERVAL_COUNT]；整批拒绝、不截断后段。 */
    OVER_LIMIT,
}

/**
 * 归并封闭裁决结果：已成段 / 无可并入 / 拒绝 三态互斥，禁 `null`。
 *
 * 消费方必须穷尽 [Merged]、[Separate] 与 [HighlightMergeRejected] 三类分支，
 * 漏分支不得回退默认合并结果。
 */
sealed interface HighlightMergePlan {

    /**
     * 已成段合并：至少两条划线并入同一段；[segments] 为最终段清单，已按章节下标与起下标升序排定。
     *
     * @property segments 合并段清单；每段成员见 [HighlightMergedSegment.sourceIds]
     * @property mergedCount 被合并掉的条数 = 原始条目数 − 段数；单条自成段不计入
     * @property orderedIntervals 归一升序后的区间清单；供上层回显与对账
     */
    data class Merged(
        val segments: List<HighlightMergedSegment>,
        val mergedCount: Int,
        val orderedIntervals: List<HighlightSpanInterval>,
    ) : HighlightMergePlan

    /**
     * 无可并入：输入合法，但没有任何两条满足同章同色相邻 / 重叠条件；每条自成一段，段数等于
     * 原始条目数。
     *
     * @property segments 各自独立的段清单
     * @property reason 无可并入原因中文短句，可直接展示给上层核对
     */
    data class Separate(
        val segments: List<HighlightMergedSegment>,
        val reason: String,
    ) : HighlightMergePlan
}

/**
 * 拒绝态父接口：数据非法，整批不并入任何段；原值在原因串留痕，待数据补齐后可重试。
 *
 * 为什么独立顶层 sealed interface：拒绝分支与成段分支同属裁决结果面，兄弟件按顶层路径引用，
 * 不嵌套在其他状态类型内部。
 */
sealed interface HighlightMergeRejected : HighlightMergePlan {

    /** 拒绝归类原因码；消费方按分支给提示，不做笼统报错。 */
    val code: HighlightMergeRejectReason

    /** 非法原因中文短句，可直接展示给上层核对。 */
    val reason: String

    /** 触发拒绝的条目标识清单；无标识可指认时为空表。 */
    val offendingIds: List<String>
}

/**
 * 区间列表为空：没有可归并条目，整批不落任何段。
 *
 * @property code 拒绝归类原因码
 * @property reason 拒绝原因短句
 * @property offendingIds 空表：空输入无条目可指认
 */
data class EmptyIntervals(
    override val code: HighlightMergeRejectReason,
    override val reason: String,
    override val offendingIds: List<String>,
) : HighlightMergeRejected

/**
 * 下标为负：起点或终点小于 0，字符偏移非法，整批拒绝。
 *
 * @property code 拒绝归类原因码
 * @property reason 拒绝原因短句
 * @property offendingIds 触发非法的条目标识清单
 * @property start 触发条目记录的起下标
 * @property end 触发条目记录的止下标
 */
data class IntervalNegative(
    override val code: HighlightMergeRejectReason,
    override val reason: String,
    override val offendingIds: List<String>,
    val start: Int,
    val end: Int,
) : HighlightMergeRejected

/**
 * 起止倒序：起点大于终点，无法判定相邻关系，整批拒绝。
 *
 * @property code 拒绝归类原因码
 * @property reason 拒绝原因短句
 * @property offendingIds 触发非法的条目标识清单
 * @property start 触发条目记录的起下标
 * @property end 触发条目记录的止下标
 */
data class IntervalReversed(
    override val code: HighlightMergeRejectReason,
    override val reason: String,
    override val offendingIds: List<String>,
    val start: Int,
    val end: Int,
) : HighlightMergeRejected

/**
 * 区间条数超上限：整批拒绝、不截断后段。
 *
 * @property code 拒绝归类原因码
 * @property reason 拒绝原因短句
 * @property offendingIds 空表：超上限不指认单条条目
 * @property received 实际收到的区间条数
 * @property limit 本次允许的条数上限
 */
data class OverLimit(
    override val code: HighlightMergeRejectReason,
    override val reason: String,
    override val offendingIds: List<String>,
    val received: Int,
    val limit: Int,
) : HighlightMergeRejected
