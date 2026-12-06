package io.legado.app.core.host.shelfstile

/**
 * 书架槛阶纯数据模型（为什么这样做：把门槛高与踏面深折算成跨越省力度与是否磕碰的
 * 不可变快照；适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 槛阶规格（不可变，外部只读）。
 *
 * @property thresholdHeightMm 门槛高（毫米），钳到 [0, 120]（判据①）。
 * @property treadDepthMm 踏面深（毫米），钳到 [80, 400]（判据②）。
 */
data class StileSpec(
    val thresholdHeightMm: Float,
    val treadDepthMm: Float,
)

/**
 * 槛阶状态快照（不可变，外部只读）。
 *
 * @property spec 当前槛阶规格；未设门槛时门槛高恒 0、踏面深恒 80（判据⑥ Empty 口径）。
 * @property ease 跨越省力度，按判据③折算并钳到 [0, 1]。
 * @property stubbed 门槛高 > 80mm 判为磕碰（判据④）。
 */
data class StileState(
    val spec: StileSpec,
    val ease: Float,
    val stubbed: Boolean,
)

/** 事件封闭集合：书架槛阶发动作，门槛高 / 踏面深规则收口在 [ShelfstileHost]。 */
sealed interface ShelfstileEvent {

    /** 设门槛高（毫米）；越界钳到 [0, 120]，连续同高同深幂等（判据①⑤）。 */
    data class SetHeight(val h: Float) : ShelfstileEvent

    /** 设踏面深（毫米）；越界钳到 [80, 400]，连续同深同高幂等（判据②⑤）。 */
    data class SetTread(val d: Float) : ShelfstileEvent

    /** 复位到未设门槛态；累计统计不清零。 */
    data object Reset : ShelfstileEvent
}

/** 本包内收口标记：常规接受 / 越界钳制 / 磕碰 / 同参幂等 / 空态拒入 / 非有限输入进 Failed。 */
enum class ShelfstileMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 门槛高或踏面深越界被钳回区间。 */
    CLAMPED,

    /** 门槛高 > 80mm，判为磕碰。 */
    STUBBED,

    /** 连续同高同深，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入进 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / stubbed）/ Empty（未设门槛）/ Failed。 */
enum class ShelfstileStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
