package io.legado.app.core.host.inklace

/**
 * 紫胶（lac）纯数据模型（为什么这样做：把虫胶占比与熬煮时长折算成绛紫浓度与是否
 * 焦化的不可变快照；适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 紫胶规格（不可变，外部只读）。
 *
 * @property shellacRatio 虫胶占比，钳到 [0, 1]（判据①）。
 * @property boilMinutes 熬煮时长（分钟），钳到 [0, 90]（判据②）。
 */
data class LacSpec(
    val shellacRatio: Float,
    val boilMinutes: Int,
)

/**
 * 紫胶状态快照（不可变，外部只读）。
 *
 * @property spec 当前紫胶规格；未设胶比时胶比恒 0、熬煮恒 0（判据⑥ Empty 口径）。
 * @property purple 绛紫浓度归一值，钳到 [0, 1]（判据③）。
 * @property scorched 熬煮时长严格大于 75 分钟时判焦化（判据④）。
 */
data class LacState(
    val spec: LacSpec,
    val purple: Float,
    val scorched: Boolean,
)

/** 事件封闭集合：紫胶发动作，浓度规则收口在 [InklaceHost]。 */
sealed interface InklaceEvent {

    /** 设虫胶占比；越界钳到 [0, 1]，连续同比同煮幂等（判据①⑤）。 */
    data class SetRatio(val v: Float) : InklaceEvent

    /** 设熬煮时长；越界钳到 [0, 90]，连续同煮同比幂等（判据②⑤）。 */
    data class SetBoil(val n: Int) : InklaceEvent

    /** 复位到未设胶比态；累计统计不清零。 */
    data object Reset : InklaceEvent
}

/** 本包内收口标记：常规接受 / 越界钳制 / 焦化 / 同参幂等 / 空态拒入 / 非有限输入进 Failed。 */
enum class InklaceMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 胶比或熬煮时长越界被钳回。 */
    CLAMPED,

    /** 熬煮时长落焦化闸门以上，紫胶判焦化。 */
    SCORCHED,

    /** 连续同比同煮，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入进 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / scorched）/ Empty（未设胶比）/ Failed。 */
enum class InklaceStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
