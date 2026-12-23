package io.legado.app.core.host.shelfquoin

/**
 * 书架隅石纯数据模型（为什么这样做：把隅石数与咬合度折算成结构稳固度与是否松动的
 * 不可变快照；适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 隅石规格（不可变，外部只读）。
 *
 * @property quoinCount 隅石数，钳到 [1, 24]（判据①）。
 * @property interlockRatio 咬合度，钳到 [0, 1]（判据②）。
 */
data class QuoinSpec(
    val quoinCount: Int,
    val interlockRatio: Float,
)

/**
 * 隅石状态快照（不可变，外部只读）。
 *
 * @property spec 当前隅石规格；未设石数时石数恒 1、咬合度恒 0（判据⑥ Empty 口径）。
 * @property stability 结构稳固度，按判据③折算并钳到 [0, 1]。
 * @property loose 稳固度 < 0.3 判为松动（判据④）。
 */
data class QuoinState(
    val spec: QuoinSpec,
    val stability: Float,
    val loose: Boolean,
)

/** 事件封闭集合：书架隅石发动作，石数 / 咬合度规则收口在 [ShelfquoinHost]。 */
sealed interface ShelfquoinEvent {

    /** 设隅石数；越界钳到 [1, 24]，连续同石数同咬合度幂等（判据①⑤）。 */
    data class SetCount(val n: Int) : ShelfquoinEvent

    /** 设咬合度；越界钳到 [0, 1]，连续同咬合度同石数幂等（判据②⑤）。 */
    data class SetInterlock(val r: Float) : ShelfquoinEvent

    /** 复位到未设石数态；累计统计不清零。 */
    data object Reset : ShelfquoinEvent
}

/** 本包内收口标记：常规接受 / 越界钳制 / 松动 / 同参幂等 / 空态拒入 / 非有限输入进 Failed。 */
enum class ShelfquoinMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 石数或咬合度越界被钳回区间。 */
    CLAMPED,

    /** 稳固度 < 0.3，判为松动。 */
    LOOSE,

    /** 连续同石数同咬合度，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入进 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / loose）/ Empty（未设石数）/ Failed。 */
enum class ShelfquoinStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
