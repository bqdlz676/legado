package io.legado.app.core.host.inkdragonblood2

/**
 * 龙血褐（inkdragonblood2）纯数据模型（为什么这样做：把树脂份、酒精比折算成红褐深沉度与
 * 是否发浑的不可变快照；适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 龙血褐规格（不可变，外部只读）。
 *
 * @property resinParts 树脂份，钳到 [0, 20]（判据①）。
 * @property spiritRatio 酒精比，钳到 [0, 1]（判据②）。
 */
data class Inkdragonblood2Spec(
    val resinParts: Int,
    val spiritRatio: Float,
)

/**
 * 龙血褐状态快照（不可变，外部只读）。
 *
 * @property spec 当前龙血褐规格；未设树脂份时树脂份恒 0、酒精比恒 0，不做 null 兜底。
 * @property depth 红褐深沉度归一值，按判据③折算并钳到 [0, 1]。
 * @property cloudy 酒精比严格大于 0.8 时判为发浑（判据④）。
 */
data class Inkdragonblood2State(
    val spec: Inkdragonblood2Spec,
    val depth: Float,
    val cloudy: Boolean,
)

/** 事件封闭集合：龙血褐侧发动作，树脂份 / 酒精比规则收口在 [Inkdragonblood2Host]。 */
sealed interface Inkdragonblood2Event {

    /** 设树脂份；越界钳到 [0, 20]，连续同份同比幂等（判据①⑤）。 */
    data class SetResin(val n: Int) : Inkdragonblood2Event

    /** 设酒精比；非有限值落 Failed，越界钳到 [0, 1]，连续同比同份幂等（判据②⑤）。 */
    data class SetSpirit(val v: Float) : Inkdragonblood2Event

    /** 复位到未设树脂份态；累计统计不清零。 */
    data object Reset : Inkdragonblood2Event
}

/** 本包内收口标记：常规接受 / 越界钳制 / 发浑 / 同参幂等 / 空态拒入 / 非有限输入进 Failed。 */
enum class Inkdragonblood2Mark {

    /** 常规接受并改了状态。 */
    PLAIN,

    /** 树脂份 / 酒精比越界被钳回区间。 */
    CLAMPED,

    /** 酒精比 > 0.8，成色被冲淡发浑。 */
    CLOUDY,

    /** 连续同份同比，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限输入进 Failed。 */
    INVALID,
}

/**
 * 宿主四态：[Ready] 规格齐备无降级；[Degraded] 越界钳制或发浑；
 * [Empty] 未设树脂份；[Failed] 输入非法。
 */
enum class Inkdragonblood2Stage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
