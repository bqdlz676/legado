package io.legado.app.core.host.inkblueverditer

/**
 * 铜绿蓝（blue verditer）纯数据模型（为什么这样做：把铜份、粉笔比与折算出的色相 /
 * 是否发粉收口成不可变快照；适用条件：纯 JVM 内核，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 铜绿蓝规格（不可变，外部只读）。
 *
 * @property copperParts 铜份份数，钳到 [0, 12]，越界计 clamped（判据①）。
 * @property chalkRatio 粉笔掺入比，钳到 [0, 1]，越界计 clamped（判据②）。
 */
data class BlueverditerSpec(
    val copperParts: Int,
    val chalkRatio: Float,
)

/**
 * 铜绿蓝状态快照（不可变，外部只读）。
 *
 * @property spec 当前规格。
 * @property hue 色相 = 铜份/12×0.75 + (1 − 粉笔比)×0.25，取 min(1) 后钳到 [0,1]（判据③）。
 * @property chalky 是否发粉；粉笔比 > 0.7 时 chalky=true，计 chalky（判据④）。
 */
data class BlueverditerState(
    val spec: BlueverditerSpec,
    val hue: Float,
    val chalky: Boolean,
)

/** 事件封闭集合：颜料侧发动作，钳制、发粉与幂等校验规则收口在 [InkblueverditerHost]。 */
sealed interface InkblueverditerEvent {

    /** 设铜份份数；钳到 [0, 12]，越界计 clamped（判据①）。 */
    data class SetCopper(val n: Int) : InkblueverditerEvent

    /** 设粉笔掺入比；钳到 [0, 1]，非有限浮点落 Failed，越界计 clamped（判据②）。 */
    data class SetChalk(val v: Float) : InkblueverditerEvent

    /** 复位到未设铜份态；累计统计不清零。 */
    data object Reset : InkblueverditerEvent
}

/** 本包内收口标记：常规接受 / 双向钳制 / 发粉 / 同值幂等 / 被拒 / 非法输入。 */
enum class InkblueverditerMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 铜份或粉笔比越界被钳回区间。 */
    CLAMPED,

    /** 粉笔比 > 0.7，青色被冲淡发粉。 */
    CHALKY,

    /** 与当前已存值完全相同，未改状态。 */
    IDEMPOTENT,

    /** 未设铜份 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入落 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / chalky）/ Empty（未设铜份）/ Failed。 */
enum class InkblueverditerStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
