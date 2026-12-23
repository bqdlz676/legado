package io.legado.app.core.host.readingloggia2

/**
 * 阅读外廊纯数据模型（为什么这样做：把廊柱距与檐口高折算成遮阳度与是否曝晒的
 * 不可变快照；适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 外廊规格（不可变，外部只读）。
 *
 * @property pillarSpacingDp 廊柱距（dp），钳到 [300, 1500]（判据①）。
 * @property corniceHeightDp 檐口高（dp），钳到 [400, 1800]（判据②）。
 */
data class Loggia2Spec(
    val pillarSpacingDp: Float,
    val corniceHeightDp: Float,
)

/**
 * 外廊状态快照（不可变，外部只读）。
 *
 * @property spec 当前外廊规格；未设柱距时柱距恒上限 1500、檐口高恒下限 400（判据⑥ Empty 口径）。
 * @property sunShade 遮阳度，按判据③折算并钳到 [0, 1]。
 * @property exposedToSun 遮阳度 < 0.3 判为曝晒（判据④）。
 */
data class Loggia2State(
    val spec: Loggia2Spec,
    val sunShade: Float,
    val exposedToSun: Boolean,
)

/** 事件封闭集合：阅读外廊发动作，柱距 / 檐口高规则收口在 [Readingloggia2Host]。 */
sealed interface Readingloggia2Event {

    /** 设廊柱距（dp）；越界钳到 [300, 1500]，连续同距同高幂等（判据①⑤）。 */
    data class SetSpacing(val s: Float) : Readingloggia2Event

    /** 设檐口高（dp）；越界钳到 [400, 1800]，连续同高同距幂等（判据②⑤）。 */
    data class SetCornice(val h: Float) : Readingloggia2Event

    /** 复位到未设柱距态；累计统计不清零。 */
    data object Reset : Readingloggia2Event
}

/** 本包内收口标记：常规接受 / 越界钳制 / 曝晒 / 同参幂等 / 空态拒入 / 非有限输入进 Failed。 */
enum class Readingloggia2Mark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 柱距或檐口高越界被钳回区间。 */
    CLAMPED,

    /** 遮阳度 < 0.3，判为曝晒。 */
    EXPOSED,

    /** 连续同距同高，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入进 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / exposed）/ Empty（未设柱距）/ Failed。 */
enum class Readingloggia2Stage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
