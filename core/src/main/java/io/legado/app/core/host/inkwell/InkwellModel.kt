package io.legado.app.core.host.inkwell

/**
 * 墨池纯数据模型（为什么这样做：把墨量 / 容量归一、消耗补水与干涩预警收口成不可变快照；
 * 适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 墨量规格（不可变，外部只读）。
 *
 * @property level 当前墨量 ml，钳到 [0, capacityMl]（判据③）。
 * @property capacityMl 容量 ml，钳到 [0.5, 50]（判据①）。
 */
data class WellSpec(
    val level: Float,
    val capacityMl: Float,
)

/**
 * 墨池状态快照（不可变，外部只读）。
 *
 * @property spec 当前墨量规格。
 * @property dryWarn 墨量低于容量 15% 时为 true（判据④）。
 */
data class InkwellState(
    val spec: WellSpec,
    val dryWarn: Boolean,
)

/** 事件封闭集合：书写 / 批注侧发动作，消耗与补水规则收口在 [InkwellHost]。 */
sealed interface InkwellEvent {

    /** 载入墨量规格；容量钳制、余量钳制、干涩判定（判据①③④）。 */
    data class DataReady(val spec: WellSpec) : InkwellEvent

    /** 消耗墨量；ml ≤ 0 被拒，余量不足按剩余扣减（判据②③）。 */
    data class Consume(val ml: Float) : InkwellEvent

    /** 补水；超过容量部分不累加（判据⑤）。 */
    data class Refill(val ml: Float) : InkwellEvent

    /** 复位到未设容量态；累计统计不清零。 */
    data object Reset : InkwellEvent
}

/** 本包内收口标记：常规接受 / 越界钳制 / 余量不足 / 补水溢出 / 空态拒入 / 非有限输入进 Failed。 */
enum class InkwellMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 容量 / 余量越界被钳回。 */
    CLAMPED,

    /** 消耗超过余量，按剩余扣减到 0。 */
    STARVED,

    /** 补水超过容量，溢出部分不累加。 */
    OVERFLOW,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入进 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / starved / overflow）/ Empty（未设容量）/ Failed。 */
enum class InkwellStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
