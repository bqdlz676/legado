package io.legado.app.core.host.shelfkeystone

/**
 * 书架拱顶石纯数据模型（为什么这样做：把拱顶石数与嵌紧度折算成合拢应力与是否错位的
 * 不可变快照；适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 拱顶石规格（不可变，外部只读）。
 *
 * @property stoneCount 拱顶石数，钳到 [1, 9]（判据①）。
 * @property wedgeFit 嵌紧度，钳到 [0, 1]（判据②）。
 */
data class KeystoneSpec(
    val stoneCount: Int,
    val wedgeFit: Float,
)

/**
 * 拱顶石状态快照（不可变，外部只读）。
 *
 * @property spec 当前拱顶石规格；未设石数时石数恒下限 1、嵌紧度恒下限 0（判据⑥ Empty 口径）。
 * @property stressFit 合拢应力，按判据③折算并钳到 [0, 1]。
 * @property slipped 嵌紧度 < 0.35 判为错位（判据④）。
 */
data class KeystoneState(
    val spec: KeystoneSpec,
    val stressFit: Float,
    val slipped: Boolean,
)

/** 事件封闭集合：拱顶石发动作，石数 / 嵌紧度规则收口在 [ShelfkeystoneHost]。 */
sealed interface ShelfkeystoneEvent {

    /** 设石数；越界钳到 [1, 9]，连续同石同紧幂等（判据①⑤）。 */
    data class SetCount(val n: Int) : ShelfkeystoneEvent

    /** 设嵌紧度；越界钳到 [0, 1]，连续同紧同石幂等（判据②⑤）。 */
    data class SetFit(val f: Float) : ShelfkeystoneEvent

    /** 复位到未设石数态；累计统计不清零。 */
    data object Reset : ShelfkeystoneEvent
}

/** 本包内收口标记：常规接受 / 越界钳制 / 错位 / 同参幂等 / 空态拒入 / 非有限输入进 Failed。 */
enum class ShelfkeystoneMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 石数或嵌紧度越界被钳回区间。 */
    CLAMPED,

    /** 嵌紧度 < 0.35，判为错位。 */
    SLIPPED,

    /** 连续同石同紧，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入进 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / slipped）/ Empty（未设石数）/ Failed。 */
enum class ShelfkeystoneStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
