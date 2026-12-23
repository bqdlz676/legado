package io.legado.app.core.host.shelfogee

/**
 * 书架葱形拱纯数据模型（为什么这样做：把拱高与矢跨比折算成曲线优雅度与是否失稳的
 * 不可变快照；适用条件：纯 JVM 调度层，不持有书架 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 葱形拱规格（不可变，外部只读）。
 *
 * @property archRiseMm 拱高（毫米），钳到 [40, 240]（判据①）。
 * @property riseSpanRatio 矢跨比（拱高 / 跨度），钳到 [0.1, 1.0]（判据②）。
 */
data class OgeeSpec(
    val archRiseMm: Float,
    val riseSpanRatio: Float,
)

/**
 * 葱形拱状态快照（不可变，外部只读）。
 *
 * @property spec 当前葱形拱规格；未设拱高时拱高恒下限 40、矢跨比恒下限 0.1（判据⑥ Empty 口径）。
 * @property elegance 曲线优雅度，按判据③折算并钳到 [0, 1]。
 * @property unstable 矢跨比 < 0.2 判为失稳（判据④）。
 */
data class OgeeState(
    val spec: OgeeSpec,
    val elegance: Float,
    val unstable: Boolean,
)

/** 事件封闭集合：葱形拱发动作，拱高 / 矢跨比规则收口在 [ShelfogeeHost]。 */
sealed interface ShelfogeeEvent {

    /** 设拱高（毫米）；越界钳到 [40, 240]，连续同拱高同比幂等（判据①⑤）。 */
    data class SetRise(val r: Float) : ShelfogeeEvent

    /** 设矢跨比；越界钳到 [0.1, 1.0]，连续同比同拱高幂等（判据②⑤）。 */
    data class SetRatio(val k: Float) : ShelfogeeEvent

    /** 复位到未设拱高态；累计统计不清零。 */
    data object Reset : ShelfogeeEvent
}

/** 本包内收口标记：常规接受 / 越界钳制 / 失稳 / 同参幂等 / 空态拒入 / 非有限输入进 Failed。 */
enum class ShelfogeeMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 拱高或矢跨比越界被钳回区间。 */
    CLAMPED,

    /** 矢跨比 < 0.2，判为失稳。 */
    UNSTABLE,

    /** 连续同拱高同比，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入进 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / unstable）/ Empty（未设拱高）/ Failed。 */
enum class ShelfogeeStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
