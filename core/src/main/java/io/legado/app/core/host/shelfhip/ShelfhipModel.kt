package io.legado.app.core.host.shelfhip

/**
 * 书架脊木纯数据模型（为什么这样做：把脊木厚度与全长折算成整体抗弯度与是否需分段的
 * 不可变快照；适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 脊木规格（不可变，外部只读）。
 *
 * @property hipThicknessMm 脊木厚（mm），钳到 [8, 50]（判据①）。
 * @property totalLengthMm 全长（mm），钳到 [600, 3600]（判据②）。
 */
data class HipSpec(
    val hipThicknessMm: Float,
    val totalLengthMm: Float,
)

/**
 * 脊木状态快照（不可变，外部只读）。
 *
 * @property spec 当前脊木规格；未设脊木厚时厚恒 0、长恒 0（判据⑥ Empty 口径）。
 * @property bendResist 整体抗弯度，钳到 [0, 1]（判据③）。
 * @property needsSegment 抗弯度 < 0.35 判为需分段（判据④）。
 */
data class HipState(
    val spec: HipSpec,
    val bendResist: Float,
    val needsSegment: Boolean,
)

/** 事件封闭集合：脊木发动作，厚 / 长规则收口在 [ShelfhipHost]。 */
sealed interface ShelfhipEvent {

    /** 设脊木厚；越界钳到 [8, 50]，连续同厚同长幂等（判据①⑤）。 */
    data class SetThickness(val t: Float) : ShelfhipEvent

    /** 设全长；越界钳到 [600, 3600]，连续同长同厚幂等（判据②⑤）。 */
    data class SetLength(val l: Float) : ShelfhipEvent

    /** 复位到未设脊木厚态；累计统计不清零。 */
    data object Reset : ShelfhipEvent
}

/** 本包内收口标记：常规接受 / 越界钳制 / 需分段 / 同参幂等 / 空态拒入 / 非有限输入进 Failed。 */
enum class ShelfhipMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 厚度或全长越界被钳回区间。 */
    CLAMPED,

    /** 整体抗弯度 < 0.35，判为需分段。 */
    NEEDS_SEGMENT,

    /** 连续同厚同长，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入进 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / needsSegment）/ Empty（未设脊木厚）/ Failed。 */
enum class ShelfhipStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
