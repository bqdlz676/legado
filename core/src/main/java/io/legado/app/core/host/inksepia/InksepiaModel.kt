package io.legado.app.core.host.inksepia

/**
 * 墨褐纯数据模型（为什么这样做：把乌贼墨量与保存温度折算成褐调稳度与是否褪色的
 * 不可变快照；适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 墨褐规格（不可变，外部只读）。
 *
 * @property sepiaMl 乌贼墨量（毫升），钳到 [0, 50]（判据①）。
 * @property storeTempC 保存温度（摄氏度），钳到 [-10, 40]（判据②）。
 */
data class SepiaSpec(
    val sepiaMl: Float,
    val storeTempC: Float,
)

/**
 * 墨褐状态快照（不可变，外部只读）。
 *
 * @property spec 当前墨褐规格；未设墨量时墨量恒下限 0、温度恒下限 -10（判据⑥ Empty 口径）。
 * @property stability 褐调稳度，按判据③折算并钳到 [0, 1]。
 * @property faded 保存温度 > 32℃ 判为褪色（判据④）。
 */
data class SepiaState(
    val spec: SepiaSpec,
    val stability: Float,
    val faded: Boolean,
)

/** 事件封闭集合：墨褐发动作，墨量 / 温度规则收口在 [InksepiaHost]。 */
sealed interface InksepiaEvent {

    /** 设乌贼墨量；越界钳到 [0, 50]，连续同墨同温幂等（判据①⑤）。 */
    data class SetSepia(val v: Float) : InksepiaEvent

    /** 设保存温度（摄氏度）；越界钳到 [-10, 40]，连续同温同墨幂等（判据②⑤）。 */
    data class SetTemp(val t: Float) : InksepiaEvent

    /** 复位到未设墨量态；累计统计不清零。 */
    data object Reset : InksepiaEvent
}

/** 本包内收口标记：常规接受 / 越界钳制 / 褪色 / 同参幂等 / 空态拒入 / 非有限输入进 Failed。 */
enum class InksepiaMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 墨量或温度越界被钳回区间。 */
    CLAMPED,

    /** 保存温度 > 32℃，判为褪色。 */
    FADED,

    /** 连续同墨同温，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入进 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / faded）/ Empty（未设墨量）/ Failed。 */
enum class InksepiaStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
