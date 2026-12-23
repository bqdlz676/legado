package io.legado.app.core.host.shelfstring

/**
 * 书架拉线纯数据模型（为什么这样做：把线径与张紧力归一后的抗摆动、松弛判定收口成
 * 不可变快照；适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 拉线规格（不可变，外部只读）。
 *
 * @property wireDiameterMm 线径（毫米），钳到 [0.5, 4]（判据①）。
 * @property tensionN 张紧力（牛），钳到 [0, 200]（判据②）。
 */
data class StringSpec(
    val wireDiameterMm: Float,
    val tensionN: Float,
)

/**
 * 拉线状态快照（不可变，外部只读）。
 *
 * @property spec 当前拉线规格；未设线径时线径取下限、张力取下限（判据⑥ Empty）。
 * @property antiSway 抗摆动归一值，钳到 [0, 1]（判据③）。
 * @property slack 是否松弛；张力 < 30 为 true（判据④）。
 */
data class StringState(
    val spec: StringSpec,
    val antiSway: Float,
    val slack: Boolean,
)

/** 事件封闭集合：排版侧发动作，拉线规则收口在 [ShelfstringHost]。 */
sealed interface ShelfstringEvent {

    /** 设线径；越界钳到 [0.5, 4]，同径同力幂等（判据①⑤）。 */
    data class SetDiameter(val d: Float) : ShelfstringEvent

    /** 设张紧力；越界钳到 [0, 200]，同径同力幂等（判据②⑤）。 */
    data class SetTension(val t: Float) : ShelfstringEvent

    /** 复位到无线径态；累计统计不清零。 */
    data object Reset : ShelfstringEvent
}

/** 本包内收口标记：常规接受 / 越界钳制 / 松弛 / 同参幂等 / 拒入 / 非有限输入进 Failed。 */
enum class ShelfstringMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 线径或张力越界被钳回。 */
    CLAMPED,

    /** 张力低于阈值，拉线松弛。 */
    SLACK,

    /** 连续同径同力，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入进 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / slack）/ Empty（未设线径）/ Failed。 */
enum class ShelfstringStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
