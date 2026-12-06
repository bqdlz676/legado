package io.legado.app.core.host.inksaffron

/**
 * 番红花纯数据模型（为什么这样做：把花丝占比与浸提温度折算成金黄明度与是否褐变的
 * 不可变快照；适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 番红花规格（不可变，外部只读）。
 *
 * @property threadRatio 花丝占比，钳到 [0, 1]（判据①）。
 * @property steepTempC 浸提温度（摄氏度），钳到 [30, 100]（判据②）。
 */
data class SaffronSpec(
    val threadRatio: Float,
    val steepTempC: Int,
)

/**
 * 番红花状态快照（不可变，外部只读）。
 *
 * @property spec 当前番红花规格；未设花丝时占比恒 0、温度恒 30（判据⑥ Empty 口径）。
 * @property golden 金黄明度归一值，钳到 [0, 1]（判据③）。
 * @property browned 浸提温度严格大于 85 摄氏度时判褐变（判据④）。
 */
data class SaffronState(
    val spec: SaffronSpec,
    val golden: Float,
    val browned: Boolean,
)

/** 事件封闭集合：番红花发动作，金黄规则收口在 [InksaffronHost]。 */
sealed interface InksaffronEvent {

    /** 设花丝占比；越界钳到 [0, 1]，同占比同温度幂等（判据①⑤）。 */
    data class SetRatio(val v: Float) : InksaffronEvent

    /** 设浸提温度；越界钳到 [30, 100]，同温度同占比幂等（判据②⑤）。 */
    data class SetTemp(val n: Int) : InksaffronEvent

    /** 复位到未设花丝态；累计统计不清零。 */
    data object Reset : InksaffronEvent
}

/** 本包内收口标记：常规接受 / 越界钳制 / 褐变 / 同参幂等 / 空态拒入 / 非有限输入进 Failed。 */
enum class InksaffronMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 花丝占比或温度越界被钳回。 */
    CLAMPED,

    /** 浸提温度落褐变闸门以上，料判褐变。 */
    BROWNED,

    /** 同占比同温度，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入进 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / browned）/ Empty（未设花丝）/ Failed。 */
enum class InksaffronStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
