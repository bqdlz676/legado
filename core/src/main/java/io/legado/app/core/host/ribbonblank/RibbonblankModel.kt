package io.legado.app.core.host.ribbonblank

/**
 * 书签空态纯数据模型（为什么这样做：把无书签 / 书签失效 / 页高为零三种空态的文案键、建议与原因码
 * 收口成不可变快照；适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与 core/host 其他子包互不 import）。
 */

/** 空态类别：正常 / 无书签 / 书签失效 / 页高为零。 */
enum class BlankKind {
    /** 有有效书签，非空态。 */
    None,

    /** 书签名下一条目都没有。 */
    NoBookmark,

    /** 书签条目存在但已失效（指向章节不存在等）。 */
    InvalidBookmark,

    /** 当前页高为零，无法落位。 */
    ZeroPage,
}

/**
 * 空态快照（不可变，外部只读）。
 *
 * @property kind 空态类别（判据①）。
 * @property copyKey 文案键，交壳层做本地化取值（判据①）。
 * @property suggestion 建议文案键，交壳层给出下一步引导（判据②）。
 * @property reasonCode 原因码：0 正常 / 1 无书签 / 2 失效 / 3 页高为零（判据③）。
 */
data class BlankState(
    val kind: BlankKind,
    val copyKey: String,
    val suggestion: String,
    val reasonCode: Int,
)

/** 事件封闭集合：评估一次空态 / 复位；回落与幂等规则收口在 [RibbonblankHost]。 */
sealed interface RibbonblankEvent {

    /** 评估当前空态：bookmarkCount 为书签条数，valid 为现存书签是否有效，pageH 为页高，nowMs 为注入时间戳。 */
    data class Assess(val bookmarkCount: Int, val valid: Boolean, val pageH: Int, val nowMs: Long) : RibbonblankEvent

    /** 复位到未评估态；累计统计不清零。 */
    data object Reset : RibbonblankEvent
}

/** 本包内收口标记：常规接受 / 评估非法回落 / 连续相同幂等 / 拒入 / 失败输入。 */
enum class RibbonblankMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 评估输入触发了回落分支。 */
    INVALID,

    /** 归一后评估结果完全相同，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 书签条数为负等非法输入，状态机进 Failed。 */
    FAILED_INPUT,
}

/** 宿主四态：Ready / Degraded（失效或页高为零）/ Empty（无书签）/ Failed。 */
enum class RibbonblankStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
