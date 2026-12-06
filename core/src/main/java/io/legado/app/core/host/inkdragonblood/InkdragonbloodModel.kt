package io.legado.app.core.host.inkdragonblood

/**
 * 龙血竭纯数据模型（为什么这样做：把树脂纯度与研磨温度折算成殷红沉稳度与是否结疤的
 * 不可变快照；适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 龙血竭规格（不可变，外部只读）。
 *
 * @property resinPurity 树脂纯度，钳到 [0, 1]（判据①）。
 * @property millTempC 研磨温度（摄氏度），钳到 [10, 80]（判据②）。
 */
data class DragonbloodSpec(
    val resinPurity: Float,
    val millTempC: Int,
)

/**
 * 龙血竭状态快照（不可变，外部只读）。
 *
 * @property spec 当前龙血竭规格；未设纯度时纯度恒 0、温度恒 10（判据⑥ Empty 口径）。
 * @property crimson 殷红沉稳归一值，钳到 [0, 1]（判据③）。
 * @property scarred 研磨温度严格大于 70 摄氏度时判结疤（判据④）。
 */
data class DragonbloodState(
    val spec: DragonbloodSpec,
    val crimson: Float,
    val scarred: Boolean,
)

/** 事件封闭集合：龙血竭发动作，沉稳规则收口在 [InkdragonbloodHost]。 */
sealed interface InkdragonbloodEvent {

    /** 设树脂纯度；越界钳到 [0, 1]，连续同比同温幂等（判据①⑤）。 */
    data class SetPurity(val v: Float) : InkdragonbloodEvent

    /** 设研磨温度；越界钳到 [10, 80]，连续同温同比幂等（判据②⑤）。 */
    data class SetTemp(val n: Int) : InkdragonbloodEvent

    /** 复位到未设纯度态；累计统计不清零。 */
    data object Reset : InkdragonbloodEvent
}

/** 本包内收口标记：常规接受 / 越界钳制 / 结疤 / 同参幂等 / 空态拒入 / 非有限输入进 Failed。 */
enum class InkdragonbloodMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 纯度或温度越界被钳回。 */
    CLAMPED,

    /** 温度落结疤闸门以上，龙血竭判结疤。 */
    SCARRED,

    /** 连续同比同温，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入进 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / scarred）/ Empty（未设纯度）/ Failed。 */
enum class InkdragonbloodStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
