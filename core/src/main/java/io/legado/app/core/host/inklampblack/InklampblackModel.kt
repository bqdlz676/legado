package io.legado.app.core.host.inklampblack

/**
 * 灯黑纯数据模型（为什么这样做：把烟炱收集量与油灯芯数折算成黑度与是否泛蓝的
 * 不可变快照；适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 灯黑规格（不可变，外部只读）。
 *
 * @property sootGrams 烟炱收集量（克），钳到 [0, 50]（判据①）。
 * @property wickCount 油灯芯数，钳到 [1, 12]（判据②）。
 */
data class LampblackSpec(
    val sootGrams: Float,
    val wickCount: Int,
)

/**
 * 灯黑状态快照（不可变，外部只读）。
 *
 * @property spec 当前灯黑规格；未设烟炱时烟炱恒 0、灯芯恒 1（判据⑥ Empty 口径）。
 * @property blackness 黑度归一值，钳到 [0, 1]（判据③）。
 * @property blueCast 烟炱量严格小于 5 克时判泛蓝（判据④）。
 */
data class LampblackState(
    val spec: LampblackSpec,
    val blackness: Float,
    val blueCast: Boolean,
)

/** 事件封闭集合：灯黑发动作，黑度与泛蓝规则收口在 [InklampblackHost]。 */
sealed interface InklampblackEvent {

    /** 设烟炱收集量；越界钳到 [0, 50]，连续同炱同芯幂等（判据①⑤）。 */
    data class SetSoot(val v: Float) : InklampblackEvent

    /** 设油灯芯数；越界钳到 [1, 12]，连续同芯同炱幂等（判据②⑤）。 */
    data class SetWicks(val n: Int) : InklampblackEvent

    /** 复位到未设烟炱态；累计统计不清零。 */
    data object Reset : InklampblackEvent
}

/** 本包内收口标记：常规接受 / 越界钳制 / 泛蓝 / 同参幂等 / 空态拒入 / 非有限输入进 Failed。 */
enum class InklampblackMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 烟炱量或灯芯数越界被钳回。 */
    CLAMPED,

    /** 烟炱量落泛蓝闸门以内，墨判泛蓝。 */
    BLUE,

    /** 连续同炱同芯，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入进 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / blueCast）/ Empty（未设烟炱）/ Failed。 */
enum class InklampblackStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
