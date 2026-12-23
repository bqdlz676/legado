package io.legado.app.core.host.inkazurite3

/**
 * 石青（azurite）纯数据模型（为什么这样做：把研度、蓝比与折算出的湛蓝调 / 是否浮粉收口成
 * 不可变快照；适用条件：纯 JVM 内核，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 石青规格（不可变，外部只读）。
 *
 * @property grit 研度（研细档位），钳到 [0, 18]，越界计 clamped（判据①）。
 * @property blueRatio 蓝比（石青占比），钳到 [0, 1]，越界计 clamped（判据②）。
 */
data class Azurite3Spec(
    val grit: Int,
    val blueRatio: Float,
)

/**
 * 石青状态快照（不可变，外部只读）。
 *
 * @property spec 当前规格。
 * @property depthBlue 湛蓝调 = 研度/18×0.65 + 蓝比×0.35，取 min(1) 后钳到 [0,1]（判据③）。
 * @property powdery 是否浮粉；蓝比 > 0.88 时 powdery=true，计 powdery（判据④）。
 */
data class Azurite3State(
    val spec: Azurite3Spec,
    val depthBlue: Float,
    val powdery: Boolean,
)

/** 事件封闭集合：石青侧发动作，钳制、浮粉与幂等校验规则收口在 [Inkazurite3Host]。 */
sealed interface Inkazurite3Event {

    /** 设研度档位；钳到 [0, 18]，越界计 clamped（判据①）。 */
    data class SetGrit(val n: Int) : Inkazurite3Event

    /** 设蓝比；钳到 [0, 1]，非有限浮点值落 Failed（判据②）。 */
    data class SetBlue(val v: Float) : Inkazurite3Event

    /** 复位到未设研度态；累计统计不清零。 */
    data object Reset : Inkazurite3Event
}

/** 本包内收口标记：常规接受 / 双向钳制 / 浮粉 / 同值幂等 / 被拒 / 非法输入。 */
enum class Inkazurite3Mark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 研度或蓝比越界被钳回区间。 */
    CLAMPED,

    /** 蓝比 > 0.88，粉质上浮。 */
    POWDERY,

    /** 与当前已存值完全相同，未改状态。 */
    IDEMPOTENT,

    /** 未设研度 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入落 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / powdery）/ Empty（未设研度）/ Failed。 */
enum class Inkazurite3Stage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
