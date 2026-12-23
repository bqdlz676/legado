package io.legado.app.core.host.shelpatera

/**
 * 书架盘饰纯数据模型（为什么这样做：把盘径与凹刻深折算成浮雕锐度与是否积垢的
 * 不可变快照；适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 盘饰规格（不可变，外部只读）。
 *
 * @property dishDiameterMm 盘径（mm），钳到 [20, 160]（判据①）。
 * @property intaglioDepthMm 凹刻深（mm），钳到 [0, 12]（判据②）。
 */
data class PateraSpec(
    val dishDiameterMm: Float,
    val intaglioDepthMm: Float,
)

/**
 * 盘饰状态快照（不可变，外部只读）。
 *
 * @property spec 当前盘饰规格；未设盘径时盘径恒 0、刻深 0（判据⑥ Empty 口径）。
 * @property relief 浮雕锐度归一值，钳到 [0, 1]（判据③）。
 * @property grimed 凹刻深严格大于 9 时判为积垢（判据④）。
 */
data class PateraState(
    val spec: PateraSpec,
    val relief: Float,
    val grimed: Boolean,
)

/** 事件封闭集合：书架盘饰发动作，盘饰规则收口在 [ShelpateraHost]。 */
sealed interface ShelpateraEvent {

    /** 设盘径；越界钳到 [20, 160]，连续同盘径同刻深幂等（判据①⑤）。 */
    data class SetDiameter(val d: Float) : ShelpateraEvent

    /** 设凹刻深；越界钳到 [0, 12]，连续同刻深同盘径幂等（判据②⑤）。 */
    data class SetDepth(val t: Float) : ShelpateraEvent

    /** 复位到未设盘径态；累计统计不清零。 */
    data object Reset : ShelpateraEvent
}

/** 本包内收口标记：常规接受 / 越界钳制 / 积垢 / 同参幂等 / 空态拒入 / 非有限输入进 Failed。 */
enum class ShelpateraMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 盘径或刻深越界被钳回。 */
    CLAMPED,

    /** 刻深超限，盘饰判积垢。 */
    GRIMED,

    /** 连续同盘径同刻深，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入进 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / grimed）/ Empty（未设盘径）/ Failed。 */
enum class ShelpateraStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
