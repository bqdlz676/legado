package io.legado.app.core.host.inkprussian

/**
 * 普鲁士蓝纯数据模型（为什么这样做：把铁份份数、酸比与折算出的深蓝浓重度 / 是否泛铜
 * 收口成不可变快照；适用条件：纯 JVM 内核，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 普鲁士蓝规格（不可变，外部只读）。
 *
 * @property ironParts 铁份份数，钳到 [0, 16]，越界计 clamped（判据①）。
 * @property acidRatio 酸比，钳到 [0, 1]，越界计 clamped（判据②）。
 */
data class PrussianSpec(
    val ironParts: Int,
    val acidRatio: Float,
)

/**
 * 普鲁士蓝状态快照（不可变，外部只读）。
 *
 * @property spec 当前规格。
 * @property depth 深蓝浓重度 = 铁份/16×0.75 + 酸比×0.25，取 min(1) 后钳到 [0,1]（判据③）。
 * @property bronzing 是否泛铜；酸比 > 0.6 时 bronzing=true，计 bronzing（判据④）。
 */
data class PrussianState(
    val spec: PrussianSpec,
    val depth: Float,
    val bronzing: Boolean,
)

/** 事件封闭集合：颜料侧发动作，钳制、泛铜与幂等校验规则收口在 [InkprussianHost]。 */
sealed interface InkprussianEvent {

    /** 设铁份份数；钳到 [0, 16]，越界计 clamped（判据①）。 */
    data class SetIron(val n: Int) : InkprussianEvent

    /** 设酸比；须先设铁份，否则被拒；非有限浮点落 Failed；钳到 [0, 1]，越界计 clamped（判据②）。 */
    data class SetAcid(val v: Float) : InkprussianEvent

    /** 复位到未设铁份态；累计统计不清零。 */
    data object Reset : InkprussianEvent
}

/** 本包内收口标记：常规接受 / 双向钳制 / 泛铜 / 同值幂等 / 被拒 / 非法输入。 */
enum class InkprussianMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 铁份或酸比越界被钳回区间。 */
    CLAMPED,

    /** 酸比 > 0.6，蓝相泛起铜光。 */
    BRONZING,

    /** 与当前已存值完全相同，未改状态。 */
    IDEMPOTENT,

    /** 未设铁份 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入落 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / bronzing）/ Empty（未设铁份）/ Failed。 */
enum class InkprussianStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
