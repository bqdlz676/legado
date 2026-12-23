package io.legado.app.core.host.inkpalegreen

/**
 * 淡绿配色纯数据模型（为什么这样做：把铜绿底、白调比例与折算出的青翠清淡度 / 是否发灰收口成
 * 不可变快照；适用条件：纯 JVM 内核，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 淡绿规格（不可变，外部只读）。
 *
 * @property verdigrisBase 铜绿底成色，钳到 [0, 1]，越界计 clamped（判据①）。
 * @property whiteMix 白调掺入比例，钳到 [0, 1]，越界计 clamped（判据②）。
 */
data class PalegreenSpec(
    val verdigrisBase: Float,
    val whiteMix: Float,
)

/**
 * 淡绿状态快照（不可变，外部只读）。
 *
 * @property spec 当前规格。
 * @property freshness 清淡度 = 铜绿底×0.6 + (1 − 白调)×0.4，取 min(1) 后钳到 [0,1]（判据③）。
 * @property ashened 是否发灰；白调 > 0.85 时 ashened=true，计 ashened（判据④）。
 */
data class PalegreenState(
    val spec: PalegreenSpec,
    val freshness: Float,
    val ashened: Boolean,
)

/** 事件封闭集合：配色侧发动作，钳制、发灰与幂等校验规则收口在 [InkpalegreenHost]。 */
sealed interface InkpalegreenEvent {

    /** 设铜绿底成色；钳到 [0, 1]，越界计 clamped（判据①）。 */
    data class SetBase(val v: Float) : InkpalegreenEvent

    /** 设白调掺入比例；钳到 [0, 1]，越界计 clamped（判据②）。 */
    data class SetWhite(val v: Float) : InkpalegreenEvent

    /** 复位到未设铜绿态；累计统计不清零。 */
    data object Reset : InkpalegreenEvent
}

/** 本包内收口标记：常规接受 / 双向钳制 / 发灰 / 同值幂等 / 被拒 / 非法输入。 */
enum class InkpalegreenMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 铜绿底或白调越界被钳回区间。 */
    CLAMPED,

    /** 白调 > 0.85，青翠被冲淡发灰。 */
    ASHENED,

    /** 与当前已存值完全相同，未改状态。 */
    IDEMPOTENT,

    /** 未设铜绿 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入落 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / ashened）/ Empty（未设铜绿）/ Failed。 */
enum class InkpalegreenStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
