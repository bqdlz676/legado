package io.legado.app.core.host.shelfquirk

/**
 * 书架折角纯数据模型（为什么这样做：把折角半径与折角角度折算成柔化程度与是否崩角的
 * 不可变快照；适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 折角规格（不可变，外部只读）。
 *
 * @property filletRadiusMm 折角半径（毫米），钳到 [0, 25]（判据①）。
 * @property cornerAngleDeg 折角角度（度），钳到 [30, 90]（判据②）。
 */
data class QuirkSpec(
    val filletRadiusMm: Float,
    val cornerAngleDeg: Float,
)

/**
 * 折角状态快照（不可变，外部只读）。
 *
 * @property spec 当前折角规格；未设折角时半径恒 0、角度恒 90（判据⑥ Empty 口径）。
 * @property softening 柔化程度，按判据③折算并钳到 [0, 1]。
 * @property chipped 半径 < 1mm 且角度 > 85° 判为崩角（判据④）。
 */
data class QuirkState(
    val spec: QuirkSpec,
    val softening: Float,
    val chipped: Boolean,
)

/** 事件封闭集合：书架折角发动作，半径 / 角度规则收口在 [ShelfquirkHost]。 */
sealed interface ShelfquirkEvent {

    /** 设折角半径（毫米）；越界钳到 [0, 25]，连续同半径同角度幂等（判据①⑤）。 */
    data class SetRadius(val r: Float) : ShelfquirkEvent

    /** 设折角角度（度）；越界钳到 [30, 90]，连续同角度同半径幂等（判据②⑤）。 */
    data class SetAngle(val a: Float) : ShelfquirkEvent

    /** 复位到未设折角态；累计统计不清零。 */
    data object Reset : ShelfquirkEvent
}

/** 本包内收口标记：常规接受 / 越界钳制 / 崩角 / 同参幂等 / 空态拒入 / 非有限输入进 Failed。 */
enum class ShelfquirkMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 半径或角度越界被钳回区间。 */
    CLAMPED,

    /** 半径 < 1mm 且角度 > 85°，判为崩角。 */
    CHIPPED,

    /** 连续同半径同角度，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入进 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / chipped）/ Empty（未设折角）/ Failed。 */
enum class ShelfquirkStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
