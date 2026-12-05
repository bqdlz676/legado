package io.legado.app.core.host.inkcrane

/**
 * 墨鹤纯数据模型（为什么这样做：把鹤颈弯曲角与墨浓折算成体态优雅度与是否走形的
 * 不可变快照；适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 墨鹤规格（不可变，外部只读）。
 *
 * @property neckAngleDeg 鹤颈弯曲角（度），钳到 [0, 90]（判据①）。
 * @property inkDensity 墨浓（0~1），钳到 [0, 1]（判据②）。
 */
data class CraneSpec(
    val neckAngleDeg: Float,
    val inkDensity: Float,
)

/**
 * 墨鹤状态快照（不可变，外部只读）。
 *
 * @property spec 当前墨鹤规格；未设颈角时颈角恒 0、墨浓 0（判据⑥ Empty 口径）。
 * @property elegance 体态优雅度，钳到 [0, 1]（判据③）。
 * @property distorted 优雅度 < 0.3 判为走形（判据④）。
 */
data class CraneState(
    val spec: CraneSpec,
    val elegance: Float,
    val distorted: Boolean,
)

/** 事件封闭集合：墨鹤发动作，颈角 / 墨浓规则收口在 [InkcraneHost]。 */
sealed interface InkcraneEvent {

    /** 设颈角；越界钳到 [0, 90]，连续同颈角同墨浓幂等（判据①⑤）。 */
    data class SetNeck(val a: Float) : InkcraneEvent

    /** 设墨浓；越界钳到 [0, 1]，连续同墨浓同颈角幂等（判据②⑤）。 */
    data class SetDensity(val d: Float) : InkcraneEvent

    /** 复位到未设颈角态；累计统计不清零。 */
    data object Reset : InkcraneEvent
}

/** 本包内收口标记：常规接受 / 越界钳制 / 体态走形 / 同参幂等 / 空态拒入 / 非有限输入进 Failed。 */
enum class InkcraneMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 颈角或墨浓越界被钳回。 */
    CLAMPED,

    /** 优雅度低于阈值，体态走形。 */
    DISTORTED,

    /** 连续同颈角同墨浓，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入进 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / distorted）/ Empty（未设颈角）/ Failed。 */
enum class InkcraneStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
