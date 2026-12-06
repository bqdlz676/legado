package io.legado.app.core.host.shelfanta

/**
 * 壁柱端头纯数据模型（为什么这样做：把端头宽与收分率折算成立面收口与是否碰撞的
 * 不可变快照；适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 壁柱端头规格（不可变，外部只读）。
 *
 * @property endWidthMm 端头宽（毫米），钳到 [20, 260]（判据①）。
 * @property taperRatio 收分率，钳到 [0, 0.6]（判据②）。
 */
data class AntaSpec(
    val endWidthMm: Float,
    val taperRatio: Float,
)

/**
 * 壁柱端头状态快照（不可变，外部只读）。
 *
 * @property spec 当前规格；未设端宽时端宽恒下限 20、收分率恒下限 0（判据⑥ Empty 口径）。
 * @property closure 立面收口归一值，按判据③折算并钳到 [0, 1]。
 * @property collided 收分率 > 0.45 时判为碰撞（判据④）。
 */
data class AntaState(
    val spec: AntaSpec,
    val closure: Float,
    val collided: Boolean,
)

/** 事件封闭集合：壁柱端头发动作，端宽 / 收分率规则收口在 [ShelfantaHost]。 */
sealed interface ShelfantaEvent {

    /** 设端头宽（毫米）；越界钳到 [20, 260]，连续同宽同率幂等（判据①⑤）。 */
    data class SetWidth(val v: Float) : ShelfantaEvent

    /** 设收分率；越界钳到 [0, 0.6]，连续同率同宽幂等（判据②⑤）。 */
    data class SetTaper(val v: Float) : ShelfantaEvent

    /** 复位到未设端宽态；累计统计不清零。 */
    data object Reset : ShelfantaEvent
}

/** 本包内收口标记：常规接受 / 越界钳制 / 碰撞 / 同参幂等 / 空态拒入 / 非有限输入进 Failed。 */
enum class ShelfantaMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 端宽或收分率越界被钳回区间。 */
    CLAMPED,

    /** 收分率 > 0.45，判为碰撞。 */
    COLLIDED,

    /** 连续同宽同率，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入进 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / collided）/ Empty（未设端宽）/ Failed。 */
enum class ShelfantaStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
