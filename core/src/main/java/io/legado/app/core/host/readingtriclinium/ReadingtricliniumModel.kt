package io.legado.app.core.host.readingtriclinium

/**
 * 三榻厅（triclinium）纯数据模型（为什么这样做：把榻数、灯距与折算出的闲谈氛围 / 是否昏暗收口成
 * 不可变快照；适用条件：纯 JVM 内核，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 三榻厅规格（不可变，外部只读）。
 *
 * @property couches 榻数，钳到 [1, 9]，越界计 clamped（判据①）。
 * @property lampMm 灯距（毫米），钳到 [200, 1600]，越界计 clamped（判据②）。
 */
data class TricliniumSpec(
    val couches: Int,
    val lampMm: Int,
)

/**
 * 三榻厅状态快照（不可变，外部只读）。
 *
 * @property spec 当前规格。
 * @property conviviality 闲谈氛围 = 榻数/9×0.45 + 灯距/1600×0.55，取 min(1) 后钳到 [0,1]（判据③）。
 * @property dim 是否昏暗；灯距 < 400 时 dim=true，计 dim（判据④）。
 */
data class TricliniumState(
    val spec: TricliniumSpec,
    val conviviality: Float,
    val dim: Boolean,
)

/** 事件封闭集合：三榻厅侧发动作，钳制、昏暗与幂等校验规则收口在 [ReadingtricliniumHost]。 */
sealed interface ReadingtricliniumEvent {

    /** 设榻数；钳到 [1, 9]，越界计 clamped（判据①）。 */
    data class SetCouches(val n: Int) : ReadingtricliniumEvent

    /** 设灯距（毫米）；钳到 [200, 1600]，越界计 clamped（判据②）。 */
    data class SetLamp(val mm: Int) : ReadingtricliniumEvent

    /** 复位到未设榻数态；累计统计不清零。 */
    data object Reset : ReadingtricliniumEvent
}

/** 本包内收口标记：常规接受 / 双向钳制 / 昏暗 / 同值幂等 / 被拒 / 非法输入。 */
enum class ReadingtricliniumMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 榻数或灯距越界被钳回区间。 */
    CLAMPED,

    /** 灯距 < 400，厅内照度不足判昏暗。 */
    DIM,

    /** 与当前已存值完全相同，未改状态。 */
    IDEMPOTENT,

    /** 未设榻数 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入落 Failed（Int-only 预留收口，当前不可达）。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / dim）/ Empty（未设榻数）/ Failed。 */
enum class ReadingtricliniumStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
