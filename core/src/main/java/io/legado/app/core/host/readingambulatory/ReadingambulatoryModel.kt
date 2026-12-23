package io.legado.app.core.host.readingambulatory

/**
 * 回廊（ambulatory）纯数据模型（为什么这样做：把拱跨数与绕行路径长折算成行走顺畅度与是否
 * 迷向的不可变快照；适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 回廊规格（不可变，外部只读）。
 *
 * @property vaultBays 拱跨数，钳到 [4, 64]（判据①）。
 * @property pathMeters 绕行路径长（米），钳到 [10, 400]（判据②）。
 */
data class AmbulatorySpec(
    val vaultBays: Int,
    val pathMeters: Int,
)

/**
 * 回廊状态快照（不可变，外部只读）。
 *
 * @property spec 当前回廊规格；未设拱跨时拱跨恒 4、路径长恒 10（判据⑥ Empty 口径）。
 * @property ease 行走顺畅归一值，钳到 [0, 1]（判据③）。
 * @property disoriented 路径长严格大于 320 米时判迷向（判据④）。
 */
data class AmbulatoryState(
    val spec: AmbulatorySpec,
    val ease: Float,
    val disoriented: Boolean,
)

/** 事件封闭集合：回廊发动作，顺畅规则收口在 [ReadingambulatoryHost]。 */
sealed interface ReadingambulatoryEvent {

    /** 设拱跨数；越界钳到 [4, 64]，连续同跨同路径幂等（判据①⑤）。 */
    data class SetBays(val n: Int) : ReadingambulatoryEvent

    /** 设绕行路径长；越界钳到 [10, 400]，连续同路径同跨幂等（判据②⑤）。 */
    data class SetPath(val n: Int) : ReadingambulatoryEvent

    /** 复位到未设拱跨态；累计统计不清零。 */
    data object Reset : ReadingambulatoryEvent
}

/** 本包内收口标记：常规接受 / 越界钳制 / 迷向 / 同参幂等 / 空态拒入 / 非有限输入进 Failed。 */
enum class ReadingambulatoryMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 拱跨或路径长越界被钳回。 */
    CLAMPED,

    /** 路径长落迷向闸门以上，回廊判迷向。 */
    DISORIENTED,

    /** 连续同跨同路径，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入进 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / disoriented）/ Empty（未设拱跨）/ Failed。 */
enum class ReadingambulatoryStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
