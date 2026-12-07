package io.legado.app.core.host.shelfsigillum

/**
 * 印章（sigillum）纯数据模型（为什么这样做：把印面宽、压印次数与折算出的印痕清晰度 /
 * 是否模糊收口成不可变快照；适用条件：纯 JVM 内核，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 印章规格（不可变，外部只读）。
 *
 * @property stampMm 印面宽（毫米），钳到 [10, 60]，越界计 clamped（判据①）。
 * @property presses 压印次数，钳到 [1, 5]，越界计 clamped（判据②）。
 */
data class SigillumSpec(
    val stampMm: Int,
    val presses: Int,
)

/**
 * 印章状态快照（不可变，外部只读）。
 *
 * @property spec 当前规格。
 * @property imprint 印痕清晰度 = 印面宽/60×0.5 + 压印次数/5×0.5，取 min(1) 后钳到 [0,1]（判据③）。
 * @property blurry 是否模糊；印面宽 > 45 时 blurry=true，计 blurry（判据④）。
 */
data class SigillumState(
    val spec: SigillumSpec,
    val imprint: Float,
    val blurry: Boolean,
)

/** 事件封闭集合：印章侧发动作，钳制、模糊与幂等校验规则收口在 [ShelfsigillumHost]。 */
sealed interface SigillumEvent {

    /** 设印面宽（毫米）；钳到 [10, 60]，越界计 clamped（判据①）。 */
    data class SetStamp(val mm: Int) : SigillumEvent

    /** 设压印次数；钳到 [1, 5]，越界计 clamped（判据②）。 */
    data class SetPresses(val n: Int) : SigillumEvent

    /** 复位到未设印面态；累计统计不清零。 */
    data object Reset : SigillumEvent
}

/** 本包内收口标记：常规接受 / 双向钳制 / 模糊 / 同值幂等 / 被拒 / 非法输入。 */
enum class ShelfsigillumMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 印面宽或压印次数越界被钳回区间。 */
    CLAMPED,

    /** 印面宽 > 45，印痕发糊。 */
    BLURRY,

    /** 与当前已存值完全相同，未改状态。 */
    IDEMPOTENT,

    /** 未设印面 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入落 Failed（本包入参为 Int，留口不可达）。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / blurry）/ Empty（未设印面）/ Failed。 */
enum class ShelfsigillumStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
